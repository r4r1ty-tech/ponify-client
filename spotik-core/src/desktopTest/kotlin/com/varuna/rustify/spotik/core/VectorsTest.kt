package com.varuna.rustify.spotik.core

import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assume.assumeTrue
import java.nio.file.Files
import java.nio.file.Paths
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class VectorsTest {
    /** Bundled inside the fork so the module does not depend on `../docs` existing. */
    private fun embeddedVectors(name: String = "protocol-test-vectors.json"): ByteArray =
        javaClass.getResourceAsStream("/$name")?.use { it.readBytes() }
            ?: error("$name missing from test resources")

    @Test
    fun allEightProtocolVectorsMatchExactly() {
        val root = SpotikJson.parseToJsonElement(embeddedVectors().decodeToString()).jsonObject
        val cases = root.getValue("cases").jsonArray
        assertEquals(8, cases.size, "expected 8 protocol cases")

        for (case in cases) {
            val obj = case.jsonObject
            val name = obj.getValue("name").jsonPrimitive.content
            val ops = SpotikJson.decodeFromString(
                ListSerializer(StoredOp.serializer()),
                obj.getValue("ops").toString(),
            )
            val expected = SpotikJson.decodeFromString(
                Snapshot.serializer(),
                obj.getValue("expected_snapshot").toString(),
            )
            val actual = Reducer.reduce(ops)
            assertEquals(
                SpotikJson.encodeToJsonElement(Snapshot.serializer(), expected),
                SpotikJson.encodeToJsonElement(Snapshot.serializer(), actual),
                "case $name diverged",
            )
            // Order independence: reducing in reverse must yield the same snapshot.
            val reversed = Reducer.reduce(ops.reversed())
            assertEquals(
                SpotikJson.encodeToJsonElement(Snapshot.serializer(), expected),
                SpotikJson.encodeToJsonElement(Snapshot.serializer(), reversed),
                "case $name is order dependent",
            )
            // The snapshot JSON has the canonical shape the server emits.
            val actualJson = SpotikJson.encodeToJsonElement(Snapshot.serializer(), actual).jsonObject
            val expectedJson = SpotikJson.encodeToJsonElement(Snapshot.serializer(), expected).jsonObject
            assertEquals(expectedJson.keys, actualJson.keys, "case $name top-level keys")
            val expectedTracks = expectedJson.getValue("tracks").jsonArray
            val actualTracks = actualJson.getValue("tracks").jsonArray
            assertEquals(expectedTracks.size, actualTracks.size, "case $name track count")
            for (i in expectedTracks.indices) {
                assertEquals(
                    expectedTracks[i].jsonObject.keys,
                    actualTracks[i].jsonObject.keys,
                    "case $name track[$i] keys",
                )
            }
        }
        assertEquals(8, cases.size)
    }

    @Test
    fun allElevenV2ProtocolVectorsMatchExactly() {
        val root = SpotikJson.parseToJsonElement(embeddedVectors("protocol-test-vectors-v2.json").decodeToString()).jsonObject
        assertEquals(2, root.getValue("version").jsonPrimitive.content.toInt())
        val cases = root.getValue("cases").jsonArray
        assertEquals(11, cases.size, "expected 11 v2 album_completion cases")
        for (case in cases) {
            val obj = case.jsonObject
            val name = obj.getValue("name").jsonPrimitive.content
            val ops = SpotikJson.decodeFromString(ListSerializer(StoredOp.serializer()), obj.getValue("ops").toString())
            val expected = SpotikJson.decodeFromString(Snapshot.serializer(), obj.getValue("expected_snapshot").toString())
            val actual = Reducer.reduce(ops)
            assertEquals(SpotikJson.encodeToJsonElement(Snapshot.serializer(), expected), SpotikJson.encodeToJsonElement(Snapshot.serializer(), actual), "v2 case $name diverged")
            val reverse = Reducer.reduce(ops.reversed())
            assertEquals(SpotikJson.encodeToJsonElement(Snapshot.serializer(), expected), SpotikJson.encodeToJsonElement(Snapshot.serializer(), reverse), "v2 case $name is order dependent")
            // Exact per-field clocks exported by ReducerState must reproduce the same snapshot after materialization.
            val state = Reducer.reduceState(ops)
            val resumed = Reducer.stateFromSnapshot(actual, state.fieldClocks()).snapshot()
            assertEquals(SpotikJson.encodeToJsonElement(Snapshot.serializer(), expected), SpotikJson.encodeToJsonElement(Snapshot.serializer(), resumed), "v2 case $name clocks roundtrip")
        }
    }

    @Test
    fun embeddedV2VectorsMatchDocsWhenDocsArePresent() {
        val docsPath = System.getProperty("spotik.vectors.v2.docs")
        val file = docsPath?.let { Paths.get(it) }
        assumeTrue("docs/protocol-test-vectors-v2.json not present; parity skipped", file != null && Files.exists(file))
        assertEquals(Files.readAllBytes(file!!).decodeToString().trim(), embeddedVectors("protocol-test-vectors-v2.json").decodeToString().trim())
    }

    @Test
    fun incrementalOpsOnSnapshotMatchFullReduce() {
        val root = SpotikJson.parseToJsonElement(embeddedVectors().decodeToString()).jsonObject
        val cases = root.getValue("cases").jsonArray
        for (case in cases) {
            val obj = case.jsonObject
            val name = obj.getValue("name").jsonPrimitive.content
            val ops = SpotikJson.decodeFromString(
                ListSerializer(StoredOp.serializer()),
                obj.getValue("ops").toString(),
            )
            if (ops.size < 2) continue
            val first = Reducer.reduce(ops.take(1))
            val incremental = Reducer.applyOpsToSnapshot(first, ops.drop(1))
            val full = Reducer.reduce(ops)
            assertEquals(
                SpotikJson.encodeToJsonElement(Snapshot.serializer(), full),
                SpotikJson.encodeToJsonElement(Snapshot.serializer(), incremental),
                "incremental merge diverged for $name",
            )
        }
    }

    @Test
    fun v2UnknownFieldsAreIgnored() {
        val withV2 = """
            {"seq":1,"tracks":[{
              "id":"trk_TEST00000001","isrc":null,"title":"T","artists":[],"album":null,
              "album_artist":null,"release_date":null,"duration_ms":null,"track_no":null,
              "disc_no":null,"label":null,"path":null,"format":null,"size_bytes":null,
              "sha256":null,"source":null,"alt_sources":[],"ids":{},"contexts":[],
              "top_rank":null,"added_at":null,"aliases":[],"deleted":false,"deleted_at":null,
              "updated_at":"2026-12-29T12:00:00.000Z","updated_by":"laptop",
              "album_completion":{"album":"A","album_artist":null,"complete":true,"expected_total":1,"expected_track_ids":["trk_TEST00000001"]}
            }]}
        """.trimIndent()
        val snapshot = SpotikJson.decodeFromString(Snapshot.serializer(), withV2)
        assertEquals(1, snapshot.tracks.size)
        assertNotNull(snapshot.tracks[0].id)

        val health = SpotikJson.decodeFromString(HealthResponse.serializer(), """{"status":"ok","version":"0.2.0","max_seq":1,"protocol":2,"features":["album_completion"]}""")
        assertEquals(2, health.protocolVersion)
        assertTrue("album_completion" in health.features)
        val v1 = SpotikJson.decodeFromString(HealthResponse.serializer(), """{"status":"ok","version":"0.1.0","max_seq":1}""")
        assertEquals(1, v1.protocolVersion)

        val a = SpotikJson.parseToJsonElement("""{"type":"http","url":"u","quality":"flac"}""").jsonObject
        val b = SpotikJson.parseToJsonElement("""{"quality":"flac","url":"u","type":"http"}""").jsonObject
        val canonical = CanonicalJson.canonicalRecipeList(listOf(a, b))
        assertEquals(1, canonical.size)
        assertEquals("""{"quality":"flac","type":"http","url":"u"}""", CanonicalJson.compact(canonical[0]))
    }

    @Test
    fun embeddedVectorsMatchDocsWhenDocsArePresent() {
        val docsPath = System.getProperty("spotik.vectors.docs")
        val file = docsPath?.let { Paths.get(it) }
        assumeTrue(
            "docs/protocol-test-vectors.json not present next to the fork; parity check skipped",
            file != null && Files.exists(file),
        )
        assertEquals(
            Files.readAllBytes(file!!).decodeToString().trim(),
            embeddedVectors().decodeToString().trim(),
            "bundled vectors drifted from docs/protocol-test-vectors.json",
        )
    }
}
