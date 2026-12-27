package com.gcaguilar.biciradar.mobileui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import java.util.prefs.Preferences

@Composable
internal actual fun rememberMarkSwipeHintSeen(): (() -> Unit)? {
  val prefs = remember { Preferences.userRoot().node("com/gcaguilar/biciradar") }
  return remember(prefs) {
    if (prefs.getBoolean(SWIPE_HINT_KEY, false)) null else ({ prefs.putBoolean(SWIPE_HINT_KEY, true) })
  }
}
