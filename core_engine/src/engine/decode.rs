// core_engine/src/engine/decode.rs
//
// From bytes to interleaved `f32` PCM, through Symphonia, plus Ogg Opus via `opus-pure`.
//
// What Symphonia reads here: FLAC, MP3, AAC and ALAC in MP4/M4A, Vorbis in Ogg, WAV/PCM, and the
// Matroska/WebM container. Symphonia 0.5 has no Opus codec, so Ogg Opus files (the Ponify library
// and yt-dlp's .opus outputs) are decoded by the pure-Rust `opus-pure` crate: Ogg demux with
// `OpusHead` pre-skip and end-trim. Detection sniffs the `OggS` + `OpusHead` headers before the
// Symphonia probe so FLAC/MP3/AAC/Vorbis paths are untouched.

use std::io::{self, ErrorKind as IoErrorKind, Read, Seek, SeekFrom};
use std::sync::{Arc, Mutex};

use opus_pure::{OggOpusReader, OggPacket, OpusDecoder as PureOpusDecoder, Trim, MAX_PACKET_SAMPLES};
use symphonia::core::audio::SampleBuffer;
use symphonia::core::codecs::{DecoderOptions, CODEC_TYPE_NULL};
use symphonia::core::errors::Error as SymphoniaError;
use symphonia::core::formats::{FormatOptions, FormatReader, SeekMode, SeekTo};
use symphonia::core::io::{MediaSource, MediaSourceStream};
use symphonia::core::meta::MetadataOptions;
use symphonia::core::probe::Hint;
use symphonia::core::units::Time;

use super::EngineError;

/// A block of decoded audio at the track's own rate and channel count.
#[derive(Debug, Clone, PartialEq)]
pub struct Block {
    pub samples: Vec<f32>,
    pub sample_rate: u32,
    pub channels: usize,
}

enum Backend {
    Symphonia {
        format: Box<dyn FormatReader>,
        decoder: Box<dyn symphonia::core::codecs::Decoder>,
        track_id: u32,
        /// After an accurate seek: frames before this timestamp are decoded but not returned.
        skip_until_ts: Option<u64>,
        /// Reused between packets so a track does not allocate per block.
        scratch: Option<SampleBuffer<f32>>,
    },
    Opus(OpusBackend),
}

pub struct Decoder {
    backend: Backend,
    sample_rate: u32,
    channels: usize,
    /// In frames, when the container says.
    n_frames: Option<u64>,
}

impl Decoder {
    /// Opens `source`. `hint` is a file extension or MIME type when one is known; probing works
    /// without it, it is just faster and less ambiguous with it.
    pub fn open(mut source: Box<dyn MediaSource>, hint: Option<&str>) -> Result<Self, EngineError> {
        if looks_like_ogg_opus(&mut source) {
            let shared = Arc::new(Mutex::new(source));
            match OpusBackend::open(SharedSource(shared.clone())) {
                Ok(backend) => {
                    let sample_rate = backend.sample_rate;
                    let channels = backend.channels;
                    return Ok(Decoder {
                        backend: Backend::Opus(backend),
                        sample_rate,
                        channels,
                        n_frames: None,
                    });
                }
                Err(_) => {
                    // False positive (or an Ogg stream opus-pure refuses): reclaim the source and
                    // let the Symphonia probe report its own error/format instead of failing here.
                    source = match Arc::try_unwrap(shared) {
                        Ok(mutex) => mutex.into_inner().unwrap_or_else(|poisoned| poisoned.into_inner()),
                        Err(still_shared) => {
                            let mut guard = still_shared.lock().unwrap_or_else(|poisoned| poisoned.into_inner());
                            std::mem::replace(&mut *guard, Box::new(io::Cursor::new(Vec::new())))
                        }
                    };
                    let _ = source.seek(SeekFrom::Start(0));
                }
            }
        }

        let stream = MediaSourceStream::new(source, Default::default());
        let mut probe_hint = Hint::new();
        if let Some(h) = hint {
            if h.contains('/') {
                probe_hint.mime_type(h);
            } else {
                probe_hint.with_extension(h);
            }
        }
        let format_options = FormatOptions {
            // Encoder delay and padding trimmed, so an album plays without a gap between tracks.
            enable_gapless: true,
            ..Default::default()
        };
        let probed = symphonia::default::get_probe()
            .format(&probe_hint, stream, &format_options, &MetadataOptions::default())
            .map_err(|e| EngineError::Unsupported(format!("unrecognised stream: {e}")))?;
        let format = probed.format;

        let track = format
            .tracks()
            .iter()
            .find(|t| t.codec_params.codec != CODEC_TYPE_NULL)
            .ok_or_else(|| EngineError::Unsupported("no audio track".into()))?;
        let params = track.codec_params.clone();
        let track_id = track.id;
        let decoder = symphonia::default::get_codecs()
            .make(&params, &DecoderOptions::default())
            .map_err(|e| EngineError::Unsupported(format!("codec not supported: {e}")))?;
        let sample_rate = params
            .sample_rate
            .ok_or_else(|| EngineError::Unsupported("no sample rate".into()))?;
        let channels = params.channels.map(|c| c.count()).unwrap_or(2).max(1);

        Ok(Decoder {
            backend: Backend::Symphonia {
                format,
                decoder,
                track_id,
                skip_until_ts: None,
                scratch: None,
            },
            sample_rate,
            channels,
            n_frames: params.n_frames,
        })
    }

    pub fn sample_rate(&self) -> u32 {
        self.sample_rate
    }

    /// As the container's header has it. A mono AAC in an MP4 says two: what counts is each [`Block`]'s.
    pub fn channels(&self) -> usize {
        self.channels
    }

    /// The length, when the container states it.
    pub fn duration_ms(&self) -> Option<u64> {
        self.n_frames
            .map(|frames| frames * 1000 / self.sample_rate.max(1) as u64)
    }

    /// The next block, `Ok(None)` at the end.
    ///
    /// A packet that fails to decode is skipped rather than ending the track: one corrupt frame in
    /// an MP3 is a click, not a reason to stop.
    pub fn next_block(&mut self) -> Result<Option<Block>, EngineError> {
        match &mut self.backend {
            Backend::Opus(opus) => opus.next_block(),
            Backend::Symphonia {
                format,
                decoder,
                track_id,
                skip_until_ts,
                scratch,
            } => loop {
                let packet = match format.next_packet() {
                    Ok(packet) => packet,
                    Err(SymphoniaError::IoError(e)) if e.kind() == IoErrorKind::UnexpectedEof => {
                        return Ok(None)
                    }
                    Err(SymphoniaError::ResetRequired) => {
                        // A chained stream changed its parameters. Rare for music; treat as the end
                        // rather than guess at a new decoder.
                        return Ok(None);
                    }
                    Err(e) => return Err(EngineError::Decode(e.to_string())),
                };
                if packet.track_id() != *track_id {
                    continue;
                }
                let ts = packet.ts();
                let dur = packet.dur();
                let decoded = match decoder.decode(&packet) {
                    Ok(decoded) => decoded,
                    Err(SymphoniaError::DecodeError(_)) => continue,
                    Err(SymphoniaError::IoError(e)) if e.kind() == IoErrorKind::UnexpectedEof => {
                        return Ok(None)
                    }
                    Err(e) => return Err(EngineError::Decode(e.to_string())),
                };
                let spec = *decoded.spec();
                let frames = decoded.frames();
                if frames == 0 {
                    continue;
                }
                let needs_new = scratch
                    .as_ref()
                    .is_none_or(|b| b.capacity() < decoded.capacity());
                if needs_new {
                    *scratch = Some(SampleBuffer::<f32>::new(decoded.capacity() as u64, spec));
                }
                let Some(scratch_buf) = scratch.as_mut() else {
                    continue;
                };
                scratch_buf.copy_interleaved_ref(decoded);
                let channels = spec.channels.count().max(1);
                let mut samples = scratch_buf.samples().to_vec();

                // Trim what precedes an accurate seek's target inside this packet.
                if let Some(target) = *skip_until_ts {
                    if ts + dur <= target {
                        continue;
                    }
                    if ts < target {
                        let drop_frames = ((target - ts) as usize).min(frames);
                        samples.drain(..drop_frames * channels);
                    }
                    *skip_until_ts = None;
                }
                if samples.is_empty() {
                    continue;
                }
                return Ok(Some(Block {
                    samples,
                    sample_rate: spec.rate,
                    channels,
                }));
            },
        }
    }

    /// Seeks to `position_ms`. Answers where it actually landed, in milliseconds.
    pub fn seek(&mut self, position_ms: u64) -> Result<u64, EngineError> {
        match &mut self.backend {
            Backend::Opus(opus) => opus.seek(position_ms),
            Backend::Symphonia {
                format,
                decoder,
                track_id,
                skip_until_ts,
                ..
            } => {
                let time = Time::new(position_ms / 1000, (position_ms % 1000) as f64 / 1000.0);
                let seeked = format
                    .seek(
                        SeekMode::Accurate,
                        SeekTo::Time {
                            time,
                            track_id: Some(*track_id),
                        },
                    )
                    .map_err(|e| EngineError::Decode(format!("seek failed: {e}")))?;
                decoder.reset();
                *skip_until_ts = Some(seeked.required_ts);
                Ok(seeked.required_ts * 1000 / self.sample_rate.max(1) as u64)
            }
        }
    }
}

/// Ogg Opus: `OpusHead` lives in the first Ogg page right after the 27-byte page header, so a small
/// read of the start (rewound afterwards) is enough to recognise it before Symphonia probes.
fn looks_like_ogg_opus(source: &mut Box<dyn MediaSource>) -> bool {
    if !source.is_seekable() {
        return false;
    }
    let mut head = [0u8; 4096];
    let mut total = 0;
    while total < head.len() {
        match source.read(&mut head[total..]) {
            Ok(0) => break,
            Ok(n) => total += n,
            Err(_) => break,
        }
    }
    if source.seek(SeekFrom::Start(0)).is_err() {
        return false;
    }
    let hay = &head[..total];
    contains(hay, b"OggS") && contains(hay, b"OpusHead")
}

fn contains(hay: &[u8], needle: &[u8]) -> bool {
    hay.windows(needle.len()).any(|w| w == needle)
}

/// A source shared with `OpusBackend` through an `Arc<Mutex<..>>` so `Decoder::open` can reclaim and
/// rewind it if the Opus reader fails to open the stream (fallback to Symphonia).
struct SharedSource(Arc<Mutex<Box<dyn MediaSource>>>);

impl Read for SharedSource {
    fn read(&mut self, buf: &mut [u8]) -> io::Result<usize> {
        let mut guard = self
            .0
            .lock()
            .map_err(|_| io::Error::new(io::ErrorKind::Other, "opus source lock poisoned"))?;
        guard.read(buf)
    }
}

impl Seek for SharedSource {
    fn seek(&mut self, pos: SeekFrom) -> io::Result<u64> {
        let mut guard = self
            .0
            .lock()
            .map_err(|_| io::Error::new(io::ErrorKind::Other, "opus source lock poisoned"))?;
        guard.seek(pos)
    }
}

/// Decodes Ogg Opus streams through `opus-pure`. Seeks rewind and decode/discard up to the target,
/// which is fast for library tracks (Opus packets are 20 ms) and needs no byte-level seek index.
struct OpusBackend {
    reader: OggOpusReader<SharedSource>,
    decoder: PureOpusDecoder,
    trim: Trim,
    packet: OggPacket,
    block: Vec<f32>,
    pending: Option<std::ops::Range<usize>>,
    channels: usize,
    sample_rate: u32,
    emitted_frames: u64,
}

impl OpusBackend {
    fn open(source: SharedSource) -> Result<Self, EngineError> {
        const RATE: u32 = 48_000;
        let reader = OggOpusReader::new_strict(source)
            .map_err(|e| EngineError::Unsupported(format!("opus stream: {e}")))?;
        let channels = reader.head().channel_count as usize;
        if channels == 0 || channels > 8 {
            return Err(EngineError::Unsupported(format!("opus channels: {channels}")));
        }
        let decoder = reader
            .head()
            .decoder(RATE as i32)
            .map_err(|e| EngineError::Unsupported(format!("opus decoder: {e}")))?;
        let trim = Trim::new(reader.head(), RATE as i32, channels)
            .map_err(|e| EngineError::Unsupported(format!("opus trim: {e}")))?;
        let block = vec![0.0f32; MAX_PACKET_SAMPLES * channels];
        Ok(Self {
            reader,
            decoder,
            trim,
            packet: OggPacket::default(),
            block,
            pending: None,
            channels,
            sample_rate: RATE,
            emitted_frames: 0,
        })
    }

    fn rewind(&mut self) -> Result<(), EngineError> {
        self.reader
            .rewind()
            .map_err(|e| EngineError::Decode(format!("opus rewind: {e}")))?;
        self.decoder
            .reset_state()
            .map_err(|e| EngineError::Decode(format!("opus reset: {e}")))?;
        self.trim = Trim::new(self.reader.head(), self.sample_rate as i32, self.channels)
            .map_err(|e| EngineError::Decode(format!("opus trim: {e}")))?;
        self.pending = None;
        self.emitted_frames = 0;
        Ok(())
    }

    /// Decodes until one packet has audible (post pre-skip/end-trim) samples; `None` at the end.
    fn decode_next(&mut self) -> Result<Option<std::ops::Range<usize>>, EngineError> {
        loop {
            let has = self
                .reader
                .read_packet_into(&mut self.packet)
                .map_err(|e| EngineError::Decode(format!("opus packet: {e}")))?;
            if !has {
                return Ok(None);
            }
            let frames = match self
                .decoder
                .decode(&self.packet.data, MAX_PACKET_SAMPLES, &mut self.block)
            {
                Ok(frames) => frames,
                // One corrupt packet must not stop the track: skip it and keep decoding, the same
                // policy as the Symphonia branch (which skips DecodeError packets). The next packet
                // carries its own state; full PLC would need the packet duration, which is lost here.
                // Known limitation: Trim does not account for the skipped packet's duration, so the
                // end-trim against the final page granule can leave padding (or shift the decoded
                // length) when a packet near the end is skipped; playback still reaches the end.
                Err(_) => continue,
            };
            let range = self.trim.keep_range(&self.packet, frames * self.channels);
            if !range.is_empty() {
                return Ok(Some(range));
            }
        }
    }

    fn next_block(&mut self) -> Result<Option<Block>, EngineError> {
        let range = match self.pending.take() {
            Some(range) => range,
            None => match self.decode_next()? {
                Some(range) => range,
                None => return Ok(None),
            },
        };
        let samples = self.block[range].to_vec();
        if samples.is_empty() {
            return Ok(None);
        }
        self.emitted_frames += (samples.len() / self.channels) as u64;
        Ok(Some(Block {
            samples,
            sample_rate: self.sample_rate,
            channels: self.channels,
        }))
    }

    fn seek(&mut self, position_ms: u64) -> Result<u64, EngineError> {
        self.rewind()?;
        let rate = self.sample_rate as u64;
        let target_frames = position_ms * rate / 1000;
        if target_frames == 0 {
            return Ok(0);
        }
        loop {
            let Some(range) = self.decode_next()? else {
                return Ok(self.emitted_frames * 1000 / rate);
            };
            let frames = (range.len() / self.channels) as u64;
            if self.emitted_frames + frames <= target_frames {
                self.emitted_frames += frames;
                continue;
            }
            let skip = (target_frames - self.emitted_frames) as usize;
            let start = range.start + skip * self.channels;
            if start < range.end {
                self.pending = Some(start..range.end);
            }
            self.emitted_frames = target_frames;
            return Ok(target_frames * 1000 / rate);
        }
    }
}

/// Decodes an audio file into a standard 16-bit PCM WAV file.
pub fn decode_to_wav<E: crate::env::Env + 'static>(src_path: &str, dst_path: &str) -> Result<(), EngineError> {
    let (source, hint) = super::source::open::<E>(src_path)?;
    let mut decoder = Decoder::open(source, hint.as_deref())?;
    let mut sample_rate = decoder.sample_rate();
    let mut channels = decoder.channels() as u16;

    let mut all_samples: Vec<i16> = Vec::new();
    while let Ok(Some(block)) = decoder.next_block() {
        // What the header says is not always so: see [`Decoder::channels`].
        (sample_rate, channels) = (block.sample_rate, block.channels as u16);
        for s in block.samples {
            let clamped = s.clamp(-1.0, 1.0);
            all_samples.push((clamped * 32_767.0) as i16);
        }
    }

    if all_samples.is_empty() {
        return Err(EngineError::Unsupported("empty audio".into()));
    }

    let data_len = (all_samples.len() * 2) as u32;
    let mut out = Vec::with_capacity(44 + data_len as usize);
    out.extend_from_slice(b"RIFF");
    out.extend_from_slice(&(36 + data_len).to_le_bytes());
    out.extend_from_slice(b"WAVEfmt ");
    out.extend_from_slice(&16u32.to_le_bytes());
    out.extend_from_slice(&1u16.to_le_bytes()); // PCM format
    out.extend_from_slice(&channels.to_le_bytes());
    out.extend_from_slice(&sample_rate.to_le_bytes());
    let byte_rate = sample_rate * channels as u32 * 2;
    out.extend_from_slice(&byte_rate.to_le_bytes());
    let block_align = channels * 2;
    out.extend_from_slice(&block_align.to_le_bytes());
    out.extend_from_slice(&16u16.to_le_bytes()); // bits per sample
    out.extend_from_slice(b"data");
    out.extend_from_slice(&data_len.to_le_bytes());
    for s in all_samples {
        out.extend_from_slice(&s.to_le_bytes());
    }

    std::fs::write(dst_path, out).map_err(|e| EngineError::Open(e.to_string()))?;
    Ok(())
}

#[cfg(test)]
pub(crate) mod tests {
    use super::*;
    use std::io::Cursor;

    /// A 16-bit PCM WAV in memory: `seconds` of a sine on every channel.
    pub(crate) fn wav(rate: u32, channels: u16, seconds: f64, hz: f64) -> Vec<u8> {
        let frames = (rate as f64 * seconds) as u32;
        let data_len = frames * channels as u32 * 2;
        let mut out = Vec::with_capacity(44 + data_len as usize);
        out.extend_from_slice(b"RIFF");
        out.extend_from_slice(&(36 + data_len).to_le_bytes());
        out.extend_from_slice(b"WAVEfmt ");
        out.extend_from_slice(&16u32.to_le_bytes());
        out.extend_from_slice(&1u16.to_le_bytes()); // PCM
        out.extend_from_slice(&channels.to_le_bytes());
        out.extend_from_slice(&rate.to_le_bytes());
        out.extend_from_slice(&(rate * channels as u32 * 2).to_le_bytes());
        out.extend_from_slice(&(channels * 2).to_le_bytes());
        out.extend_from_slice(&16u16.to_le_bytes());
        out.extend_from_slice(b"data");
        out.extend_from_slice(&data_len.to_le_bytes());
        for i in 0..frames {
            let x = (2.0 * std::f64::consts::PI * hz * i as f64 / rate as f64).sin() * 0.5;
            let s = (x * i16::MAX as f64) as i16;
            for _ in 0..channels {
                out.extend_from_slice(&s.to_le_bytes());
            }
        }
        out
    }

    fn open(bytes: Vec<u8>) -> Decoder {
        Decoder::open(Box::new(Cursor::new(bytes)), Some("wav")).expect("a valid WAV opens")
    }

    fn drain(d: &mut Decoder) -> Vec<f32> {
        let mut all = Vec::new();
        while let Some(block) = d.next_block().expect("decodes") {
            all.extend(block.samples);
        }
        all
    }

    #[test]
    fn a_wav_decodes_to_every_frame_it_holds() {
        let mut d = open(wav(44_100, 2, 1.0, 440.0));
        assert_eq!(d.sample_rate(), 44_100);
        assert_eq!(d.channels(), 2);
        assert_eq!(d.duration_ms(), Some(1000));
        let samples = drain(&mut d);
        assert_eq!(samples.len(), 44_100 * 2);
        let peak = samples.iter().fold(0f32, |m, x| m.max(x.abs()));
        assert!((peak - 0.5).abs() < 0.01, "peak {peak}");
    }

    #[test]
    fn seeking_lands_where_asked_and_returns_only_what_follows() {
        let mut d = open(wav(48_000, 1, 2.0, 440.0));
        let landed = d.seek(1500).expect("seeks");
        assert_eq!(landed, 1500);
        let rest = drain(&mut d);
        assert_eq!(rest.len(), 24_000, "exactly the last half second");
    }

    #[test]
    fn garbage_is_unsupported_not_a_panic() {
        let err = Decoder::open(Box::new(Cursor::new(vec![7u8; 4096])), None)
            .err()
            .expect("refused");
        assert!(matches!(err, EngineError::Unsupported(_)), "{err:?}");
    }

    /// A second of mono AAC whose MP4 says two channels, as nearly every encoder writes it.
    #[test]
    fn a_mono_song_in_an_mp4_lasts_what_it_lasts() {
        let mut d = open(include_bytes!("../../tests/fixtures/mono.m4a").to_vec());
        assert_eq!(d.channels(), 2, "the header");
        let (mut frames, mut channels) = (0, 0);
        while let Some(block) = d.next_block().unwrap() {
            channels = block.channels;
            frames += block.samples.len() / block.channels;
        }
        assert_eq!(channels, 1);
        assert!((44_100..47_000).contains(&frames), "{frames}");
        let dst = std::env::temp_dir().join(format!("mono_{}.wav", std::process::id()));
        let src = concat!(env!("CARGO_MANIFEST_DIR"), "/tests/fixtures/mono.m4a");
        decode_to_wav::<crate::env::mock::MockEnv>(src, dst.to_str().unwrap()).unwrap();
        assert_eq!(open(std::fs::read(&dst).unwrap()).channels(), 1);
        let _ = std::fs::remove_file(dst);
    }

    #[test]
    fn decode_to_wav_writes_playable_pcm_wav() {
        let tmp = std::env::temp_dir();
        let id = std::time::SystemTime::now().duration_since(std::time::UNIX_EPOCH).unwrap().as_nanos();
        let src = tmp.join(format!("input_{id}.wav"));
        let dst = tmp.join(format!("output_{id}.wav"));
        std::fs::write(&src, wav(44_100, 2, 0.5, 440.0)).unwrap();
        decode_to_wav::<crate::env::mock::MockEnv>(src.to_str().unwrap(), dst.to_str().unwrap()).unwrap();
        assert!(dst.is_file());
        let mut d = open(std::fs::read(&dst).unwrap());
        assert_eq!(d.sample_rate(), 44_100);
        assert_eq!(d.channels(), 2);
        assert!(!drain(&mut d).is_empty());
        let _ = std::fs::remove_file(src);
        let _ = std::fs::remove_file(dst);
    }

    #[test]
    fn an_opus_file_decodes_to_every_frame_it_holds() {
        let bytes = include_bytes!("../../tests/fixtures/opus.opus").to_vec();
        let mut d = Decoder::open(Box::new(Cursor::new(bytes)), Some("opus")).expect("opus opens");
        assert_eq!(d.sample_rate(), 48_000);
        assert_eq!(d.channels(), 2);
        let samples = drain(&mut d);
        let frames = samples.len() / 2;
        // Fixture: OpusHead pre_skip = 312, final granule = 48312 -> Trim keeps exactly 48000 frames
        // (1.0 s at 48 kHz), proving both pre-skip and end-trim.
        assert_eq!(frames, 48_000, "pre-skip/end-trim mismatch");
        assert_eq!(samples.len(), 96_000);
        let peak = samples.iter().fold(0f32, |m, x| m.max(x.abs()));
        assert!(peak > 0.05, "peak={peak}");
    }

    #[test]
    fn opus_seek_lands_exactly_on_target_and_returns_the_rest() {
        let bytes = include_bytes!("../../tests/fixtures/opus.opus").to_vec();
        let mut d = Decoder::open(Box::new(Cursor::new(bytes)), Some("opus")).expect("opus opens");
        let landed = d.seek(500).expect("seeks");
        // 500 ms at 48 kHz = 24000 frames; the fixture has 48000 frames, so exactly half remains.
        assert_eq!(landed, 500);
        let rest = drain(&mut d);
        assert_eq!(rest.len() / 2, 24_000, "rest frames after 500 ms seek");
    }

    #[test]
    fn opus_false_positive_falls_back_to_symphonia() {
        let mut bytes = Vec::new();
        bytes.extend_from_slice(b"OggS");
        bytes.extend_from_slice(&[0u8; 20]);
        bytes.extend_from_slice(b"OpusHead");
        bytes.resize(8192, 0u8);
        let err = Decoder::open(Box::new(Cursor::new(bytes)), None)
            .err()
            .expect("garbage is refused");
        let msg = err.to_string();
        assert!(
            msg.contains("unrecognised stream"),
            "expected Symphonia probe error after fallback, got: {msg}"
        );
        assert!(
            !msg.contains("opus stream"),
            "must not surface the opus-pure open error after fallback: {msg}"
        );
    }

    #[test]
    fn opus_skips_a_corrupt_packet_and_keeps_playing() {
        use opus_pure::{Application, OggOpusWriter, OpusEncoder, OpusHead};
        let mut encoder = OpusEncoder::new(48_000, 2, Application::Audio).expect("encoder");
        encoder.bitrate_bps = 96_000;
        let mut packet = vec![0u8; 4000];
        let mut writer =
            OggOpusWriter::new(Vec::new(), OpusHead::new(2, 48_000).expect("head")).expect("writer");
        for frame in 0..3 {
            let pcm: Vec<f32> = (0..960 * 2)
                .map(|i| {
                    let t = (frame * 960 + i / 2) as f32 / 48_000.0;
                    (2.0 * std::f32::consts::PI * 440.0 * t).sin() * 0.25
                })
                .collect();
            let n = encoder.encode(&pcm, 960, &mut packet).expect("encode");
            if frame == 1 {
                // One-byte code-3 TOC without a frame count: opus-pure returns InvalidPacket.
                writer
                    .write_packet_with_duration(&[0x03], 960)
                    .expect("corrupt packet");
            } else {
                let data = packet[..n].to_vec();
                writer.write_packet(&data).expect("valid packet");
            }
        }
        let bytes = writer.finish().expect("finish");
        let mut d = Decoder::open(Box::new(Cursor::new(bytes)), Some("opus")).expect("opus opens");
        let samples = drain(&mut d);
        // Two valid 960-frame packets remain; the header pre-skip (312) trims the front:
        // 1920 - 312 = 1608 frames, and the corrupt middle packet is skipped rather than fatal.
        assert_eq!(samples.len() / 2, 1608);
        let peak = samples.iter().fold(0f32, |m, x| m.max(x.abs()));
        assert!(peak > 0.05, "peak={peak}");
    }

    #[test]
    fn decode_to_wav_handles_opus() {
        let src = concat!(env!("CARGO_MANIFEST_DIR"), "/tests/fixtures/opus.opus");
        let dst = std::env::temp_dir().join(format!("opus_{}.wav", std::process::id()));
        decode_to_wav::<crate::env::mock::MockEnv>(src, dst.to_str().unwrap()).unwrap();
        let mut d = open(std::fs::read(&dst).unwrap());
        assert_eq!(d.sample_rate(), 48_000);
        assert_eq!(d.channels(), 2);
        assert!(!drain(&mut d).is_empty());
        let _ = std::fs::remove_file(dst);
    }
}
