package com.varuna.rustify.ui.spotik

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect

actual val ponifySupportsInAppWebView: Boolean = false

@Composable
actual fun PonifyServiceLoginWebView(
    service: PonifyExternalService,
    onAuthSuccess: (PonifyExternalAuthResult) -> Unit,
    onCancel: () -> Unit,
) {
    LaunchedEffect(Unit) { onCancel() }
}
