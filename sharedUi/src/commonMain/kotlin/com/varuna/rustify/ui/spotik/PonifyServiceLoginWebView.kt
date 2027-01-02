package com.varuna.rustify.ui.spotik

import androidx.compose.runtime.Composable

expect val ponifySupportsInAppWebView: Boolean

@Composable
expect fun PonifyServiceLoginWebView(
    service: PonifyExternalService,
    onAuthSuccess: (PonifyExternalAuthResult) -> Unit,
    onCancel: () -> Unit,
)
