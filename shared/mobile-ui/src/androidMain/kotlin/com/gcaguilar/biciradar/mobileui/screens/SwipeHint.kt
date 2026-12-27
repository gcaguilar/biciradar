package com.gcaguilar.biciradar.mobileui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

@Composable
internal actual fun rememberMarkSwipeHintSeen(): (() -> Unit)? {
  val context = LocalContext.current
  val prefs = remember(context) { context.getSharedPreferences("nearby", 0) }
  return remember(prefs) {
    if (prefs.getBoolean(SWIPE_HINT_KEY, false)) null else ({ prefs.edit().putBoolean(SWIPE_HINT_KEY, true).apply() })
  }
}
