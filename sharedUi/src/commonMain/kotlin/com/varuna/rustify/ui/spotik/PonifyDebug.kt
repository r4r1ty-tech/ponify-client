package com.varuna.rustify.ui.spotik

/** Debug/automation environment hook used by rebrand/UI screenshots (null on mobile/web). */
expect fun ponifyDebugEnv(name: String): String?

/** True only on desktop where the PixelPlayer Ponify shell is supported (Android/iOS/web false). */
expect fun PonifyShellSupported(): Boolean
