package com.gcaguilar.biciradar.mobileui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.gcaguilar.biciradar.mobileui.LocalBiziColors
import com.gcaguilar.biciradar.mobileui.MobileUiPlatform
import com.gcaguilar.biciradar.mobileui.layout.BiziWindowInfo
import com.gcaguilar.biciradar.mobileui.layout.BiziWindowLayout
import com.gcaguilar.biciradar.mobileui.navigation.BiziBottomBar
import com.gcaguilar.biciradar.mobileui.navigation.MobileNavigationRail
import com.gcaguilar.biciradar.mobileui.pageBackgroundColor

/**
 * Height reserved for a natively rendered tab bar (UIKit/SwiftUI `TabView`), measured
 * above the bottom safe-area inset. iOS uses 49pt for a standard tab bar; iOS 26's
 * floating glass bar adds a little breathing room around it.
 */
private val NativeTabBarHeight = 56.dp

@Composable
internal fun BiziNavigationShell(
  mobilePlatform: MobileUiPlatform,
  navController: NavHostController,
  windowInfo: BiziWindowInfo,
  /**
   * True when a native host (the iOS `UITabBar` overlay rendered by NativeNavContentView.swift,
   * with iOS 26 Liquid Glass) already draws the tab bar chrome for the *current* window, so
   * Compose must not draw its own on top of it. The caller only sets it on Compact windows:
   * a bottom `UITabBar` is not a wide-window chrome, so from Medium width on this stays false
   * and the [MobileNavigationRail] below is used instead (SwiftUI removes the native bar from
   * the hierarchy in that case). Defaults to false: Android and any iOS build without the
   * native shell keep today's Compose-drawn bottom bar / rail exactly as before.
   */
  useNativeChrome: Boolean = false,
  modifier: Modifier = Modifier,
  content: @Composable (PaddingValues) -> Unit,
) {
  if (useNativeChrome) {
    // The native tab bar floats *over* this Compose content and the SwiftUI host uses
    // `.ignoresSafeArea()`, so Compose owns both insets:
    //   • Top status bar: applied AND consumed via `windowInsetsPadding` here, so screens
    //     with their own `Scaffold`/`TopAppBar` (which by default query
    //     `WindowInsets.statusBars`) don't add the inset a second time — that was the
    //     "huge gap over 'Elegir destino'" bug. Screens without a top bar (Cerca) just
    //     start below the notch, which is what we want.
    //   • Bottom: navigation bar + the room reserved for the native tab bar, passed as
    //     `PaddingValues` so bottom-anchored UI (sheets, snackbars, dismiss buttons)
    //     doesn't end up physically under the glass bar and lose touches.
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    Box(
      modifier =
        modifier
          .fillMaxSize()
          .windowInsetsPadding(WindowInsets.statusBars),
    ) {
      content(
        PaddingValues(
          bottom = navBarBottom + NativeTabBarHeight,
        ),
      )
    }
    return
  }

  if (windowInfo.layout == BiziWindowLayout.Compact) {
    Scaffold(
      modifier = modifier.fillMaxSize(),
      containerColor = pageBackgroundColor(mobilePlatform),
      bottomBar = {
        BiziBottomBar(
          mobilePlatform = mobilePlatform,
          navController = navController,
        )
      },
    ) { innerPadding ->
      content(innerPadding)
    }
    return
  }

  // Wide (Medium/Expanded) layouts draw the navigation rail themselves, so nothing else
  // applies the system bars to the content. Pass them here (and let `BiziNavHost` consume
  // them) or every screen would start under the status bar / navigation bar.
  val contentInsets = WindowInsets.systemBars.asPaddingValues()
  Row(
    modifier =
      modifier
        .fillMaxSize()
        .background(pageBackgroundColor(mobilePlatform)),
  ) {
    MobileNavigationRail(
      mobilePlatform = mobilePlatform,
      navController = navController,
    )
    VerticalDivider(color = LocalBiziColors.current.panel)
    // Foldables in book posture report a separating vertical hinge: keep the seam out of
    // both the rail and the content by reserving its width as a gutter. The list-detail
    // scaffolds used by the list screens additionally avoid the hinge themselves.
    windowInfo.separatingHinge?.takeIf { it.isVertical }?.let { hinge ->
      Spacer(Modifier.width(hinge.size))
    }
    Box(
      modifier =
        Modifier
          .weight(1f)
          .fillMaxHeight(),
    ) {
      content(contentInsets)
    }
  }
}
