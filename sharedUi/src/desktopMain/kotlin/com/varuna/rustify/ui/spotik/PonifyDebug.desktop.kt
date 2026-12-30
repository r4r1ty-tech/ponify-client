package com.varuna.rustify.ui.spotik

actual fun ponifyDebugEnv(name: String): String? = System.getenv(name)
actual fun PonifyShellSupported(): Boolean = com.varuna.rustify.platform.SpotikMode.ENABLED
