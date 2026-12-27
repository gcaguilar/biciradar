package com.gcaguilar.biciradar.mobileui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import platform.Foundation.NSUserDefaults

@Composable
internal actual fun rememberMarkSwipeHintSeen(): (() -> Unit)? {
  val prefs = NSUserDefaults.standardUserDefaults
  return remember(prefs) {
    if (prefs.boolForKey(SWIPE_HINT_KEY)) null else ({ prefs.setBool(true, forKey = SWIPE_HINT_KEY) })
  }
}
