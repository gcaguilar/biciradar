@file:Suppress("ktlint:standard:property-naming")

package com.gcaguilar.biciradar.mobileui

import androidx.compose.animation.core.Spring
import androidx.compose.ui.unit.dp

/**
 * Spacing scale on the 4dp grid used by Material 3 Expressive. Material does not
 * publish a public spacing token API, so this is the app's own rhythm. Use the
 * numeric steps for layout and the semantic aliases for repeated UI patterns.
 */
internal object BiziSpacing {
  val none = 0.dp

  /** Hairline separation, e.g. a title directly above its subtitle. */
  val extraExtraSmall = 2.dp
  val extraSmall = 4.dp
  val small = 8.dp
  val medium = 12.dp
  val large = 16.dp
  val extraLarge = 24.dp
  val extraExtraLarge = 32.dp

  /** Horizontal page margin used by every scrolling screen. */
  val screenPadding = large

  /** Vertical gap between top-level sections/cards in a page. */
  val sectionGap = large

  /** Inner padding of cards, banners and list rows. */
  val cardPadding = large

  /** Gap between sibling cards in a grid or column. */
  val cardGap = medium

  /** Default vertical rhythm inside a card. */
  val contentGap = medium

  /** Horizontal/vertical gap between icon and text or inline controls. */
  val rowGap = small
  val inlineGap = small

  /** Tight pair such as title + supporting line. */
  val tightGap = extraSmall

  /** Padding around modal bottom-sheet content. */
  val sheetPadding = extraLarge

  /** Padding of pill controls (filters, inline actions, area tags). */
  val chipHorizontal = large
  val chipVertical = medium

  /** Padding of compact count/status badges. */
  val badgeHorizontal = medium
  val badgeVertical = extraSmall
}

/**
 * Icon sizes aligned with Material Symbols optical steps (20dp dense, 24dp default,
 * 32-40dp for hero surfaces). Prefer these over one-off sizes.
 */
internal object BiziIconSize {
  val small = 16.dp
  val medium = 20.dp
  val large = 24.dp
  val extraLarge = 32.dp
  val hero = 40.dp
}

/** App-level accessibility and indicator dimensions not covered by Material. */
internal object BiziSize {
  /** Minimum touch target required by Material accessibility guidance. */
  val touchTarget = 48.dp

  /** Small status dot (freshness/updated lines). */
  val statusDotSmall = 6.dp

  /** Standard live-status dot. */
  val statusDot = 8.dp

  /** Decorative color dot in filter chips. */
  val colorDot = 10.dp

  /** Width reserved for the vertical route timeline. */
  val timelineWidth = 20.dp
}

internal object BiziAlpha {
  const val subtleTint = 0.10f
  const val selectedTint = 0.10f
  const val selectedBorder = 0.18f
  const val strongSelectedBorder = 0.25f
  const val overlay = 0.58f
  const val accentTrack = 0.15f

  /** Light accent wash used behind icons, cards and metric cells. */
  const val tintSubtle = 0.08f
  const val tint = 0.10f
  const val tintMedium = 0.16f

  /** Shared outline alphas for custom status-tinted borders. */
  const val borderSubtle = 0.16f
  const val borderDefault = 0.32f
  const val borderStrong = 0.80f
  const val mutedBorder = 0.50f

  /** Selected background/border for the map filter chips, which sit over the map. */
  const val mapFilterSelectedTint = 0.22f
  const val mapFilterSelectedBorder = 0.80f
}

internal object BiziMotion {
  const val quickDurationMillis = 180
  const val chipSelectionDampingRatio = 0.82f
  const val chipSelectionStiffness = 700f
  const val emphasizedSelectionDampingRatio = 0.78f
  const val emphasizedSelectionStiffness = 720f
}

internal val BiziChipSpring =
  Spring.DampingRatioNoBouncy to Spring.StiffnessMedium
