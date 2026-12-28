package com.gcaguilar.biciradar.mobileui.components.map

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gcaguilar.biciradar.core.Station
import com.gcaguilar.biciradar.core.formatDistance
import com.gcaguilar.biciradar.mobile_ui.generated.resources.Res
import com.gcaguilar.biciradar.mobile_ui.generated.resources.close
import com.gcaguilar.biciradar.mobile_ui.generated.resources.details
import com.gcaguilar.biciradar.mobile_ui.generated.resources.mapNearestFallbackSummary
import com.gcaguilar.biciradar.mobile_ui.generated.resources.mapNearestStationLabel
import com.gcaguilar.biciradar.mobile_ui.generated.resources.mapNoStationsWithinRadius
import com.gcaguilar.biciradar.mobile_ui.generated.resources.mapSelectedStationLabel
import com.gcaguilar.biciradar.mobile_ui.generated.resources.mapStationDistanceSummary
import com.gcaguilar.biciradar.mobile_ui.generated.resources.route
import com.gcaguilar.biciradar.mobile_ui.generated.resources.save
import com.gcaguilar.biciradar.mobile_ui.generated.resources.saved
import com.gcaguilar.biciradar.mobile_ui.generated.resources.savedPlaceAlertsBellFor
import com.gcaguilar.biciradar.mobileui.BiziAlpha
import com.gcaguilar.biciradar.mobileui.BiziCard
import com.gcaguilar.biciradar.mobileui.BiziIconSize
import com.gcaguilar.biciradar.mobileui.BiziSpacing
import com.gcaguilar.biciradar.mobileui.BiziTestTags
import com.gcaguilar.biciradar.mobileui.LocalBiziColors
import com.gcaguilar.biciradar.mobileui.MobileUiPlatform
import com.gcaguilar.biciradar.mobileui.components.station.FavoritePill
import com.gcaguilar.biciradar.mobileui.components.station.OutlineActionPill
import com.gcaguilar.biciradar.mobileui.components.station.RoutePill
import com.gcaguilar.biciradar.mobileui.components.station.addressSubtitleOrNull
import com.gcaguilar.biciradar.mobileui.components.station.stationAlertCountLabel
import org.jetbrains.compose.resources.stringResource

/**
 * Tarjeta de estación seleccionada en el mapa (Bottom sheet).
 *
 * @param station La estación seleccionada
 * @param isFavorite Si la estación es favorita
 * @param isShowingNearestSelection Si se está mostrando la selección más cercana
 * @param isFallbackSelection Si es una selección fallback
 * @param searchRadiusMeters Radio de búsqueda en metros
 * @param onFavoriteToggle Callback al alternar favorito
 * @param onOpenStationDetails Callback al abrir detalles
 * @param onQuickRoute Callback al pedir ruta rápida
 * @param onDismiss Callback al cerrar la tarjeta
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StationDetailBottomSheet(
  station: Station,
  isFavorite: Boolean,
  isShowingNearestSelection: Boolean,
  isFallbackSelection: Boolean,
  searchRadiusMeters: Int,
  mobilePlatform: MobileUiPlatform,
  routeIcon: ImageVector,
  onFavoriteToggle: () -> Unit,
  onOpenStationDetails: (Station) -> Unit,
  onQuickRoute: (Station) -> Unit,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
  /** Alerts on this station, whatever they were created from. The marker is hidden at 0. */
  alertCount: Int = 0,
) {
  val c = LocalBiziColors.current
  StationDetailCard(
    modifier = modifier,
    nameTrailing =
      if (alertCount > 0) {
        {
          StationAlertsMarker(
            count = alertCount,
            stationName = station.name,
            mobilePlatform = mobilePlatform,
            onClick = { onOpenStationDetails(station) },
          )
        }
      } else {
        null
      },
    station = station,
    headerLabel = getHeaderLabel(isFallbackSelection, isShowingNearestSelection, searchRadiusMeters),
    useFallbackSummary = isFallbackSelection,
    mobilePlatform = mobilePlatform,
    onDismiss = onDismiss,
  ) {
    // Botones de acción
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(BiziSpacing.rowGap),
      verticalArrangement = Arrangement.spacedBy(BiziSpacing.rowGap),
    ) {
      RoutePill(
        label = stringResource(Res.string.route),
        onDarkBackground = mobilePlatform != MobileUiPlatform.IOS,
        icon = routeIcon,
        onClick = { onQuickRoute(station) },
        modifier = Modifier.testTag(BiziTestTags.StationSheetRoute),
      )
      if (mobilePlatform == MobileUiPlatform.IOS) {
        FavoritePill(
          active = isFavorite,
          onClick = onFavoriteToggle,
          label = if (isFavorite) stringResource(Res.string.saved) else stringResource(Res.string.save),
          modifier = Modifier.testTag(BiziTestTags.StationSheetSave),
        )
      } else {
        OutlineActionPill(
          label = if (isFavorite) stringResource(Res.string.saved) else stringResource(Res.string.save),
          tint = c.onAccent,
          borderTint = c.onAccent.copy(alpha = BiziAlpha.borderStrong),
          onClick = onFavoriteToggle,
          modifier = Modifier.testTag(BiziTestTags.StationSheetSave),
          icon = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
        )
      }
      OutlineActionPill(
        label = stringResource(Res.string.details),
        tint = if (mobilePlatform == MobileUiPlatform.IOS) c.red else c.onAccent,
        borderTint =
          if (mobilePlatform ==
            MobileUiPlatform.IOS
          ) {
            c.red.copy(alpha = 0.16f)
          } else {
            c.onAccent.copy(alpha = BiziAlpha.borderStrong)
          },
        onClick = { onOpenStationDetails(station) },
        modifier = Modifier.testTag(BiziTestTags.StationSheetDetails),
      )
    }
  }
}

/**
 * Contenido visual compartido de la tarjeta de estación seleccionada en el mapa.
 *
 * Se reutiliza desde el mapa (con las píldoras de acciones) y desde el selector de
 * estación del viaje (con un único botón de confirmar), para que ambos muestren el
 * mismo aspecto: etiqueta de cabecera, nombre, dirección y resumen de disponibilidad.
 *
 * @param station La estación seleccionada
 * @param headerLabel Etiqueta de cabecera (p. ej. "Estación seleccionada")
 * @param useFallbackSummary Si el resumen debe ser el de "sin estaciones cerca"
 * @param mobilePlatform Plataforma para adaptar colores y borde
 * @param onDismiss Callback de cierre; si es null no se muestra el icono de cerrar
 * @param actions Contenido de la fila inferior de acciones
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun StationDetailCard(
  station: Station,
  headerLabel: String,
  useFallbackSummary: Boolean,
  mobilePlatform: MobileUiPlatform,
  modifier: Modifier = Modifier,
  onDismiss: (() -> Unit)? = null,
  nameTrailing: (@Composable () -> Unit)? = null,
  actions: @Composable () -> Unit = {},
) {
  val c = LocalBiziColors.current
  val overlayTitle = if (mobilePlatform == MobileUiPlatform.IOS) c.ink else c.onAccent
  val overlayBody = if (mobilePlatform == MobileUiPlatform.IOS) c.muted else c.onAccent

  BiziCard(
    modifier =
      modifier.animateContentSize(
        animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
      ),
    containerColor = if (mobilePlatform == MobileUiPlatform.IOS) c.surface else c.red,
    borderColor =
      if (mobilePlatform == MobileUiPlatform.IOS) {
        c.red.copy(alpha = BiziAlpha.borderSubtle)
      } else {
        null
      },
  ) {
    Column(
      modifier =
        Modifier
          .padding(BiziSpacing.cardPadding),
      verticalArrangement = Arrangement.spacedBy(BiziSpacing.contentGap),
    ) {
      // Header con etiqueta y botón cerrar
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = headerLabel,
          color = if (mobilePlatform == MobileUiPlatform.IOS) c.red else overlayBody,
          style = MaterialTheme.typography.labelMedium,
        )
        if (onDismiss != null) {
          // Default IconButton keeps the 48dp touch target.
          IconButton(onClick = onDismiss) {
            Icon(
              imageVector = Icons.Rounded.Close,
              contentDescription = stringResource(Res.string.close),
              tint = if (mobilePlatform == MobileUiPlatform.IOS) c.muted else overlayBody,
              modifier = Modifier.size(BiziIconSize.medium),
            )
          }
        }
      }

      // Información de la estación
      Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(BiziSpacing.tightGap),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(BiziSpacing.rowGap),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = station.name,
            style = MaterialTheme.typography.titleLarge,
            color = overlayTitle,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
          )
          nameTrailing?.invoke()
        }
        station.addressSubtitleOrNull()?.let { address ->
          Text(
            text = address,
            style = MaterialTheme.typography.bodySmall,
            color = overlayBody,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      // Resumen con distancia, bicis y slots
      Text(
        text =
          if (useFallbackSummary) {
            stringResource(
              Res.string.mapNearestFallbackSummary,
              formatDistance(station.distanceMeters),
              station.bikesAvailable,
              station.slotsFree,
            )
          } else {
            stringResource(
              Res.string.mapStationDistanceSummary,
              formatDistance(station.distanceMeters),
              station.bikesAvailable,
              station.slotsFree,
            )
          },
        color = overlayBody,
        style = MaterialTheme.typography.bodyMedium,
      )

      actions()
    }
  }
}

@Composable
private fun getHeaderLabel(
  isFallbackSelection: Boolean,
  isShowingNearestSelection: Boolean,
  searchRadiusMeters: Int,
): String =
  when {
    isFallbackSelection -> stringResource(Res.string.mapNoStationsWithinRadius, searchRadiusMeters)
    isShowingNearestSelection -> stringResource(Res.string.mapNearestStationLabel)
    else -> stringResource(Res.string.mapSelectedStationLabel)
  }

/** Small bell + "N alertas" next to the station name; opens the station, where alerts are managed. */
@Composable
private fun StationAlertsMarker(
  count: Int,
  stationName: String,
  mobilePlatform: MobileUiPlatform,
  onClick: () -> Unit,
) {
  val c = LocalBiziColors.current
  val onColoredCard = mobilePlatform != MobileUiPlatform.IOS
  val contentTint = c.red
  val containerColor = if (onColoredCard) c.onAccent else contentTint.copy(alpha = BiziAlpha.tintMedium)
  val description =
    stringResource(Res.string.savedPlaceAlertsBellFor, stationName) + ", " + stationAlertCountLabel(count)
  Row(
    modifier =
      Modifier
        .minimumInteractiveComponentSize()
        .clip(CircleShape)
        .background(containerColor)
        .clickable(onClick = onClick)
        .padding(horizontal = BiziSpacing.rowGap, vertical = BiziSpacing.extraSmall)
        .semantics { contentDescription = description }
        .testTag(BiziTestTags.StationAlertsMarker),
    horizontalArrangement = Arrangement.spacedBy(BiziSpacing.extraSmall),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(
      Icons.Rounded.Notifications,
      contentDescription = null,
      tint = contentTint,
      modifier = Modifier.size(BiziIconSize.small),
    )
    Text(stationAlertCountLabel(count), style = MaterialTheme.typography.labelMedium, color = contentTint)
  }
}
