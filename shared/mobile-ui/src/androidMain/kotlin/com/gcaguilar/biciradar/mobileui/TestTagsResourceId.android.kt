package com.gcaguilar.biciradar.mobileui

import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId

internal actual fun Modifier.biziTestTagsAsResourceId(): Modifier = semantics { testTagsAsResourceId = true }
