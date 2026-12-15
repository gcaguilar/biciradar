package com.gcaguilar.biciradar.mobileui

import androidx.compose.ui.Modifier

/**
 * Exposes Compose `Modifier.testTag` values to Android UiAutomator/Maestro as
 * `resource-id` values. It is a no-op on iOS and desktop, where Compose/Swift
 * accessibility identifiers are used directly.
 */
internal expect fun Modifier.biziTestTagsAsResourceId(): Modifier
