# BiciRadar Design System

This document is the source of truth for visual decisions in the shared Compose UI
(`shared/mobile-ui`). It also records the 2026-12 design audit and the recommendations
for platforms that do not render the shared Compose UI (Wear OS, Apple widgets and the
watch app).

## Principles: everyday things, no thinking required

BiciRadar is used on a bike, on the street, often one-handed and in bright light. The
interface should behave like everyday objects rather than like a dashboard:

- **A door looks like a door.** A card is always a card: same shape, same border, same
  inner padding, and a pressed state that visibly reacts. A toggle looks like a toggle
  and announces its selected state.
- **One rhythm.** Page margins, card padding and gaps follow one 4dp scale, the same way
  printed pages share one margin grid. Nothing is 13dp or 17dp because a screen felt
  special that day.
- **Don't make me think.** Each screen has one obvious primary action; secondary actions
  are visually quieter; status is carried by color + text + icon, never by color alone.
- **Readable before decorative.** Body text stays regular weight; hierarchy comes from
  Material's emphasized display/headline/title/label roles, not from boldening half the
  screen.
- **Touch first.** Every interactive target is at least 48dp; icons can be 20dp, hit
  areas cannot be.
- **Use the framework first.** Material 3 Expressive already ships shapes, motion,
  typography, color roles and interactive component sizing. We configure them; we do not
  re-declare them.

## What comes from Material 3 Expressive (do not reinvent)

`BiziTheme.kt` applies `MaterialExpressiveTheme` with `MotionScheme.expressive()`. The
following are provided by Material and must be consumed directly:

| Concern | Source of truth | Notes |
| --- | --- | --- |
| Corner shapes | `MaterialTheme.shapes` (Expressive default scale: `extraSmall` 4, `small` 8, `medium` 12, `large` 16, `largeIncreased` 20, `extraLarge` 28, `extraLargeIncreased` 32, `extraExtraLarge` 48) | Do not declare app shape tokens. Use `LocalBiziCardShape` only for the documented iOS 24dp card adaptation. |
| Special shapes | `MaterialShapes` + `toShape()` | e.g. `Cookie9Sided` for the splash/rail brand badge, `Cookie6Sided` for station availability. |
| Typography | `MaterialTheme.typography` and its `*Emphasized` variants | `biziTypography()` maps display/headline/title/label roles to their Expressive emphasized variants; body roles stay regular. |
| Motion | `MaterialTheme.motionScheme` (`fastSpatialSpec`, `fastEffectsSpec`, `defaultSpatialSpec`, …) | Component shape morphs and transitions use the scheme. `BiziMotion` only holds the custom chip spring. |
| Color roles | `MaterialTheme.colorScheme` (`surfaceContainer*`, `outlineVariant`, `primaryContainer`, `errorContainer`, …) | Status colors (`BiziColors`) stay semantic because bike availability colors are brand-meaningful; borders/tints derive from them or Material roles. |
| Component sizing | `minimumInteractiveComponentSize()`, Material component defaults | Never pass `.size(< 48dp)` to an `IconButton`; let Material keep the 48dp target. |
| Expressive components | `ShortNavigationBar`, `WideNavigationRail`, `ToggleButton`/`ButtonGroup`, `LoadingIndicator`, `LinearWavyProgressIndicator`, `FilledTonalIconButton` | Prefer these over hand-built equivalents. |

## App-owned tokens (`BiziDesignTokens.kt`)

Material does not publish a spacing token API, so the app owns only what Material does not
provide:

### Spacing — 4dp grid

| Token | Value | Semantic alias |
| --- | --- | --- |
| `extraExtraSmall` | 2dp | hairline title/subtitle separation |
| `extraSmall` | 4dp | `tightGap` |
| `small` | 8dp | `rowGap`, `inlineGap` |
| `medium` | 12dp | `cardGap`, `contentGap` |
| `large` | 16dp | `screenPadding`, `sectionGap`, `cardPadding` |
| `extraLarge` | 24dp | `sheetPadding` |
| `extraExtraLarge` | 32dp | hero/splash horizontal margin |

Chip and badge paddings are semantic aliases (`chipHorizontal` 16, `chipVertical` 12,
`badgeHorizontal` 12, `badgeVertical` 4). Fixed visual dimensions (map height, chart
height, segmented control width) may stay local to their component.

### Icons and accessibility

| Token | Value | Use |
| --- | --- | --- |
| `BiziIconSize.small` | 16dp | leading icon inside chips/pills and compact actions |
| `BiziIconSize.medium` | 20dp | dense inline icon (buttons, rows, measurement icons) |
| `BiziIconSize.large` | 24dp | standard Material icon size |
| `BiziIconSize.extraLarge` | 32dp | activity/loading cue, hero badge glyph |
| `BiziIconSize.hero` | 40dp | empty/onboarding illustration |
| `BiziSize.touchTarget` | 48dp | minimum hit target |
| `BiziSize.statusDotSmall` | 6dp | freshness/updated dot |
| `BiziSize.statusDot` | 8dp | live-status dot |
| `BiziSize.colorDot` | 10dp | map filter color key |
| `BiziSize.timelineWidth` | 20dp | trip route timeline column |

### Alpha / tint tokens

`BiziAlpha` centralizes the repeating tint and outline alphas: `tintSubtle` 0.08,
`tint` 0.10, `tintMedium` 0.16, `selectedBorder` 0.18, `strongSelectedBorder` 0.25,
`borderDefault` 0.32, `borderStrong` 0.80, `mutedBorder` 0.50. Prefer Material color roles
where one exists (`outlineVariant`, `primaryContainer`, `secondaryContainer`,
`errorContainer`); use `BiziAlpha` only over semantic status hues.

## Audit findings and fixes applied

### Margins and padding

| Problem found | Resolution |
| --- | --- |
| Spacing token object was a non-standard 2/4/6/8/10/12/14 scale with `cardPadding = 18` | Rebuilt on 4dp steps with semantic aliases; `cardPadding` is now 16 everywhere. |
| Screen gutters mixed 16 and 24dp | All scrolling screens use `BiziSpacing.screenPadding` (16dp); onboarding gate screens align to the same gutter. |
| Card padding ranged 14 / 16 / 18 / 20dp | All shared cards (`BiziCard`, `BiziStatusCard`, `BiziSectionCard`, `EmptyStatePlaceholder`, `ShortcutGuideCard`, saved-place, trip, routine and changelog cards) use `cardPadding` 16dp. |
| One-off gaps 6 / 7 / 10 / 13 / 14 / 18dp | Normalized to 8 / 12 / 16 tokens; sheet content consistently uses 24dp `sheetPadding` and 16dp `sectionGap`. |
| Icon sizes were 14/16/18/20/22/24/28/32/36/44dp | Consolidated to `BiziIconSize` steps (16/20/24/32/40). |
| Fixed dimension used as icon size (`SuggestionRow` icon = `cardPadding`) | Uses `BiziIconSize.large` (24dp). |

### Borders and shapes

| Problem found | Resolution |
| --- | --- |
| Raw `Card` instances omitted `shape`, falling back to 12dp while cards are 24/28dp | All card-like surfaces use `BiziCard` or pass `LocalBiziCardShape`; status-tinted cards reuse `BiziCard` via `containerColor`/`borderColor`. |
| `BiziShapes` duplicated Material 3 Expressive defaults | Removed; `MaterialExpressiveTheme` supplies the shape scale. |
| Border width 1dp repeated with ad-hoc alphas (0.12–0.80) | Card outlines use `biziCardBorder()`; status borders use `BiziAlpha`; all remain 1dp hairlines. Map filter selected border keeps 0.80 for contrast over the map. |
| iOS-only borders vs Android cards | Kept the iOS surface treatment but routed it through `BiziAlpha.borderSubtle` and the shared card shape. |

### Touch targets and interaction

| Problem found | Resolution |
| --- | --- |
| `IconButton` sized 28/32/40/44dp, shrinking the hit area | Removed size overrides; buttons use Material's 48dp target (`TripScreen` keeps a 32dp visual circle inside a 48dp `IconButton`). |
| Custom chips had ~40dp visual height with no guaranteed hit area | Chips now delegate to Material `FilterChip`/`AssistChip`, which own the 48dp target and native selected semantics. |
| `StationAlertsMarker`, alert rows and map markers were under 48dp | Added `minimumInteractiveComponentSize()` to the marker/row; map markers keep their visual diameter while reserving a 48dp target. |
| `StatusPill` clickable surface missed the minimum target | Added `minimumInteractiveComponentSize()`. |

### Typography

- `biziTypography()` now maps display/headline/title/label to Material's Expressive
  emphasized variants and leaves body roles regular. This removed the need for 77
  hardcoded `fontWeight` overrides across components/screens; all of them were removed.
- Direct `displaySmallEmphasized` / `headlineMediumEmphasized` call sites now use
  `displaySmall` / `headlineMedium` because the theme already applies the emphasized
  variant.
- Card and row titles use consistent roles: card/section titles `titleMedium`, station
  row names `titleMedium`, supporting copy `bodySmall`/`bodyMedium`, actions `labelLarge`.
- Long station/city/category names gained `maxLines` + `TextOverflow.Ellipsis` in the row
  components touched by the audit.

### Icons and semantics

- Standardized content on the Rounded icon family; selected/unselected pairs stay
  Filled/Outlined for navigation and notifications.
- Replaced semantically wrong affordances: dropdown `Navigation` → `ArrowDropDown`;
  selected city `Favorite` → `Check`.
- Profile tab uses `Settings` instead of `Tune`, leaving `Tune` exclusively for filters.
- `PrimaryTabIcon` no longer duplicates the visible tab label in `contentDescription`.
- Favorite-row alert bells announce the station name instead of “favorite”.
- Selection is no longer encoded only by font-weight flips; chips expose selected state to
  accessibility services.

## Typography guidance (Material 3 Expressive)

1. **Use roles, not weights.** `MaterialTheme.typography.headlineSmall`, `titleMedium`,
   `bodyMedium`, `labelLarge` already carry the right weight and tracking. Do not add
   `fontWeight` to a `Text` unless a single moment must stand out (e.g. the countdown in
   `TripMonitoringActiveCard` uses tabular figures, not extra weight).
2. **Emphasized roles are for hierarchy moments.** The theme gives display, headline,
   title and label the Expressive emphasized styles. Body roles remain regular for long
   station names and descriptions. If a component already uses `titleLarge`, do not reach
   for `titleLargeEmphasized`; it is the same style.
3. **One title scale per level.** Page titles use `headlineSmall` (or `headlineMedium` on
   the Nearby top section); top app bar titles use `titleLarge`; card titles use
   `titleMedium`; list row titles use `titleMedium`; section labels use `titleSmall` or
   `labelMedium`; supporting copy uses `bodySmall`/`bodyMedium`.
4. **Numbers should not jitter.** Apply `fontFeatureSettings = "tnum"` when numeric text
   updates live (countdown, animated availability). Consider it for station metrics.
5. **Avoid locale-sensitive casing.** Prefer string resources over `.uppercase()` for
   labels (existing `.uppercase()` calls on countdown/route/section labels are candidates
   to move into resources).
6. **Bound long text.** Station, city and category names should use `maxLines` + ellipsis
   in rows/cards. Full-detail screens may wrap to 2 lines.

Recommended next typography steps (behavioral, not visual churn):
- Normalize TopAppBar titles on the remaining screens to `titleLarge`.
- Unify empty/error states: both use `titleMedium` + `bodyMedium` and the same alignment.
- Move supporting copy from `bodySmall` to `bodyMedium` where it is actionable
  information (permission errors, trip failure details), reserving `bodySmall` for
  captions/overlines.

## Icon guidance (Material 3 Expressive)

1. **Family:** use `Icons.Rounded.*` / `Icons.AutoMirrored.Rounded.*` for actions and
   inline content. Keep Filled/Outlined pairs for selected/unselected navigation and
   notification states.
2. **Mirroring:** always use `AutoMirrored` variants for directional icons
   (`ArrowBack`, `ArrowForward`, `DirectionsBike`, `DirectionsWalk`,
   `KeyboardArrowRight`).
3. **Sizes:** 20dp dense inline, 24dp standard, 32dp loading/activity cue, 40dp hero.
   Leading icons inside chips/pills are 16–18dp visual; the chip itself provides the 48dp
   hit area.
4. **Icon-only controls:** use Material `IconButton`/`FilledTonalIconButton` without
   shrinking modifiers and provide a `contentDescription` from resources. Decorative icons
   next to visible text use `null`.
5. **State:** selected navigation/notification icons use filled variants; unselected use
   outlined. Toggle chips expose `selected` semantics, not only color.
6. **Future move:** `material-icons-extended` works today, but migrating to Material
   Symbols (variable font / optical sizes) would allow the Rounded family to switch
   between outlined and filled without mixing families, and would align icon optical
   weight with Material 3 Expressive typography. This is a follow-up, not required to
   keep current contrast and hierarchy.

## Component inventory: custom vs Material 3 Expressive

This inventory reviews every component in `shared/mobile-ui/components` (plus inline
custom controls in screens). It separates components that duplicate Material 3 Expressive
from justified app wrappers and domain compositions.

### Migrated to Material 3 Expressive

| Component | Migration |
| --- | --- |
| `BiziSelectableChip` (`components/BiziChip.kt`) | Toggles/filters now use `FilterChip` with `FilterChipDefaults.shapes()`; one-shot actions use `AssistChip`. Custom corner animation, scale morph, `Surface` and manual selected semantics were removed. Consumers: `MapFiltersPanel`, `Pills`, `SavedPlacePill`, `RadiusSelectionButton`. |
| Dropdown selectors | `SearchRadiusSelector`, `ProfileScreen.CitySelector`, `RoutineEditorScreen.LabeledDropdown`/`TimeDropdown` and `FavoritesSearchScreen.StationCategoryMenu` now use `ExposedDropdownMenuBox` + `menuAnchor` + `ExposedDropdownMenu` instead of raw `DropdownMenu`. |
| `MapControls` recenter button | Replaced custom circular `Surface` with `FilledTonalIconButton` (CircleShape, Material disabled/color handling and 48dp target). |
| `SuggestionRow` | Now renders a Material `ListItem` inside its clickable surface. |
| `SettingsActionRow` | Now uses Material `ListItem` with headline/supporting/trailing slots. |
| `CountBadge` | Now uses Material `Badge`. |
| `StatusPill` | Now uses Material `AssistChip` (`CircleShape`, custom container/label colors). |
| Raw cards in screens | `CitySelectionScreen`, `FavoritesScreen`, `FavoritesSearchScreen`, `StationDetailScreen`, `TripMapPickerScreen` and `StationDetailBottomSheet` now use `BiziCard` instead of configuring `Card`/`CardDefaults` by hand. |

### Still custom on purpose

| Component | Reason |
| --- | --- |
| `SectionPill` | Non-interactive label. Material chips are interactive; using `AssistChip`/`FilterChip` would add click semantics. `Badge` is too small for the section label role. |
| `TripModeSelector` / `ChoiceGroup` | Already compose Material `ToggleButton` + `ButtonGroupDefaults.connected*` shapes. Migrating to `ButtonGroup` is optional and changes overflow behaviour. |
| `BiziCard`, `BiziStatusCard`, `BiziSectionCard` | App-level wrappers over Material `Card`; Material has no pressed shape morph preset and no status/section card. |
| `BiziLoadingIndicator`, `BiziSwitch`, `BiziBottomSheet`, navigation wrappers | Thin wrappers over Material components adding defaults, semantics or responsive sizing. |
| Domain cards and rows (`StationRow`, `Trip*`, `StationAlertsCard`, `EmptyStatePlaceholder`, `ErrorState`, …) | Encode product-specific information; kept custom but built from Material primitives. |

### Thin wrappers around Material (keep; not reinvention)

| Component | Material base | Decision |
| --- | --- | --- |
| `BiziLoadingIndicator` | `LoadingIndicator` | Keep as small wrapper to centralize the experimental opt-in and default brand color; could be inlined without behavior change. |
| `BiziSwitch` | `Switch` + `thumbContent` | Keep: adds a check icon and a screen-reader label; if inlined, use Material `Switch` directly with `thumbContent`. |
| `BiziBottomSheet` | `ModalBottomSheet` | Keep: adds the 560dp wide-window max width and adaptive bottom anchoring; Material has no responsive preset. |
| `BiziCard` / `biziCardColors` / `biziCardBorder` / `biziCardElevation` | `Card` + `CardDefaults` | Keep: centralizes shared shape/border/elevation and the press feedback. Material's `Card` has no built-in Expressive press morph. `BiziStatusCard` / `BiziSectionCard` are domain wrappers over it. |
| `BiziNavigationShell`, `BiziBottomBar`, `MobileNavigationRail` | `ShortNavigationBar`, `WideNavigationRail`, `Short/WideNavigationRailItem` | Keep: already Material 3 Expressive; only adaptive shell logic is custom. |
| `AlertsBellButton`, `StationDetailAlertBell`, `RefreshButtonWithCountdown` | `FilledTonalIconButton`, `IconButton`, `BadgedBox`, `Badge`, `LoadingIndicator` | Keep domain wrappers; base controls are Material. |
| `StationSearchField`, `MapSearchBar` | `OutlinedTextField` | Keep: platform-specific label/placeholder behavior. Material `SearchBar` is an expanding search surface, not an inline field. |
| `FavoriteDismissBackground` | `SwipeToDismissBox` background slot | Keep: domain swipe action; the container is already Material. |
| `BiziTopAppBarDefaults` | `TopAppBarDefaults` / `TopAppBarColors` | Keep configuration helper. |

### Domain components without a Material equivalent (keep)

`StationRow`, `StationPickerRow`, `StationMetrics`, `StationPatternCard`,
`StationPatternChart`, `StationMapMarker`, `StationAlertsCard`,
`StationDetailBottomSheet`, `StationDetailCard`, `QuickRouteActionCard`,
`HomeWorkSuggestionCard`, `ShortcutGuideCard`, `NearbyLocationBanner`,
`DataFreshnessBanner`, `TripMonitoringCard`, `TripMonitoringSetupCard`,
`TripMonitoringActiveCard`, `TripRouteFlowCard`, `TripStationCard`,
`EmptyStatePlaceholder`, `ErrorState`, `SavedPlaceCard`, `StationListItem`.

They encode product meaning (bike availability, station alerts, trip monitoring) rather
than a generic control. Keep them custom, but build their internals from Material
primitives (`ListItem`, `AssistChip`, `FilledTonalButton`, `Card`, `FilterChip`). Two
consolidations are still worthwhile: merge `EmptyStatePlaceholder` and `ErrorState` into
one state component, and merge `TripModeSelector` with `ChoiceGroup` into one connected
single-choice control.

### Remaining optional follow-ups

1. `TripModeSelector` + `ChoiceGroup` → M3 `ButtonGroup` (optional; already built on
   `ToggleButton` + connected shapes).
2. Merge `EmptyStatePlaceholder` and `ErrorState` into a single state component.
3. `SectionPill` → keep until Material ships a non-interactive chip/tag; alternatively
   redesign the section label as plain `labelMedium` text.

## Cross-platform audit (Wear OS and Apple)

These surfaces are outside `shared/mobile-ui` and were documented, not visually changed
in this pass:

- **Wear OS (`wearApp/.../WearTheme.kt`)**: uses the light-mode brand primary
  `#1D74BD` on an always-dark watch face while shared dark uses `#1070CA`; surfaces use a
  custom blue-violet palette instead of shared dark `#0F172A`/`#172033`/`#263149`;
  error is the legacy Material 2 `#CF6679` instead of shared dark `#FFB4AB`; the Wear
  theme does not apply `MaterialExpressiveTheme` (shapes/typography/motion).
  *Recommendation:* derive `WearColorScheme` from the shared dark roles, apply
  `MaterialExpressiveTheme` on Wear, and replace emoji/`★` prefixes in `WearRootScreen`
  and `StationComplicationProvider` with the existing vector icons.
- **Apple watch (`apple/watchApp/BiciRadarWatchApp.swift`)** and widgets
  (`apple/iosWidgets/BiciRadarWidgets.swift`, `apple/watchWidgets/BiciRadarWatchWidgets.swift`):
  three separate status palettes exist (e.g. three different error reds, two greens).
  iOS widgets are fixed-light with a widget-only green `#359445` and 18pt card radius.
  Apple surfaces use `.rounded` bold system fonts while Compose uses the default font
  family with emphasized weights.
  *Recommendation:* centralize Apple status colors in one asset/catalog shared by app,
  widgets and watch complications; add dark-mode color sets to widgets; align widget
  card radius with the 24pt/28pt card scale; pick either `.rounded` or default design and
  mirror the Compose type weights.
- **Native shells**: iOS `ComposeRootView`/`BiciRadarApp` use `.systemBackground` behind
  Compose while the shared iOS page uses `groupedBackground` (`#F2F2F7` / `#111827`).
  *Recommendation:* use the grouped background token in native containers to avoid a
  visible color seam around the Compose surface.
