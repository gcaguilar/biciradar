package com.gcaguilar.biciradar

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.gcaguilar.biciradar.core.ObserveFavorites
import com.gcaguilar.biciradar.core.ObserveSurfaceMonitoring
import com.gcaguilar.biciradar.core.StopStationMonitoring
import com.gcaguilar.biciradar.core.SurfaceMonitoringSession
import com.gcaguilar.biciradar.core.SurfaceMonitoringStatus
import com.gcaguilar.biciradar.core.ToggleFavoriteStation
import com.gcaguilar.biciradar.core.TripRepository
import com.gcaguilar.biciradar.core.formatMonitoringCountdown
import com.gcaguilar.biciradar.core.remainingSeconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class TripMonitorService : Service() {
  private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
  private val notificationManager by lazy {
    getSystemService(NotificationManager::class.java)
  }

  private val observeSurfaceMonitoring: ObserveSurfaceMonitoring
    get() = BiziAppGraph.graph.observeSurfaceMonitoring
  private val observeFavorites: ObserveFavorites
    get() = BiziAppGraph.graph.observeFavorites
  private val stopStationMonitoring: StopStationMonitoring
    get() = BiziAppGraph.graph.stopStationMonitoring
  private val toggleFavoriteStation: ToggleFavoriteStation
    get() = BiziAppGraph.graph.toggleFavoriteStation

  @Suppress("DEPRECATION")
  private val tripRepository: TripRepository
    get() = BiziAppGraph.graph.tripRepository

  private var countdownJob: Job? = null
  private var currentSessions: Map<String, SurfaceMonitoringSession> = emptyMap()

  private fun activeSessions(): List<SurfaceMonitoringSession> = currentSessions.values.filter { it.isActive }

  override fun onBind(intent: Intent?): IBinder? = null

  override fun onCreate() {
    super.onCreate()
    ensureNotificationChannel()
    startForeground(
      FOREGROUND_NOTIFICATION_ID,
      buildForegroundNotification(text = "Preparando monitorización..."),
    )
    // Observar estado de monitorización una única vez durante el ciclo de vida del Service.
    // No llamar desde onStartCommand: cada intent reentrega acumularía un collector adicional.
    observeMonitoringState()
  }

  override fun onStartCommand(
    intent: Intent?,
    flags: Int,
    startId: Int,
  ): Int {
    when (intent?.action) {
      ACTION_STOP_MONITORING -> {
        val stationId = intent.getStringExtra(EXTRA_STATION_ID)
        serviceScope.launch {
          // Si la sesión pertenece al viaje activo, hay que cerrarlo también:
          // de lo contrario la UI seguiría mostrando una cuenta atrás sin avisos.
          if (stationId == null || tripRepository.state.value.nearestStationWithSlots
              ?.id == stationId
          ) {
            tripRepository.stopMonitoring()
          }
          stopStationMonitoring.execute(stationId = stationId)
        }
        // Sin stopSelf(): el observer de sesiones detiene el servicio cuando ya
        // no queda ninguna activa. Parar aquí cancelaría serviceScope antes de
        // que la corrutina anterior llegue a ejecutarse.
        return START_NOT_STICKY
      }

      ACTION_TOGGLE_FAVORITE -> {
        val stationId = intent.getStringExtra(EXTRA_STATION_ID)
        if (stationId != null) {
          serviceScope.launch {
            toggleFavoriteStation.execute(stationId)
            updateNotification()
          }
        }
        return START_STICKY
      }

      ACTION_SHARE -> {
        val stationId = intent.getStringExtra(EXTRA_STATION_ID)
        val stationName = intent.getStringExtra(EXTRA_STATION_NAME)
        if (stationId != null && stationName != null) {
          shareStation(stationId, stationName)
        }
        return START_STICKY
      }
    }
    return START_STICKY
  }

  override fun onDestroy() {
    countdownJob?.cancel()
    serviceScope.cancel()
    super.onDestroy()
  }

  private fun observeMonitoringState() {
    observeSurfaceMonitoring.state
      .onEach { sessions: Map<String, SurfaceMonitoringSession> ->
        currentSessions = sessions
        if (sessions.values.none { it.isActive }) {
          countdownJob?.cancel()
          updateWidgets()
          stopSelf()
          return@onEach
        }
        startCountdown()
        updateWidgets()
      }.launchIn(serviceScope)
  }

  /**
   * Inicia la cuenta regresiva que actualiza la notificación cada segundo.
   */
  private fun startCountdown() {
    if (countdownJob?.isActive == true) return
    countdownJob =
      serviceScope.launch {
        while (isActive && activeSessions().isNotEmpty()) {
          notificationManager.notify(
            FOREGROUND_NOTIFICATION_ID,
            buildForegroundNotification(sessions = activeSessions()),
          )
          delay(1000)
        }
      }
  }

  private fun updateNotification() {
    if (activeSessions().isEmpty()) return
    notificationManager.notify(
      FOREGROUND_NOTIFICATION_ID,
      buildForegroundNotification(sessions = activeSessions()),
    )
  }

  private suspend fun updateWidgets() {
    withContext(Dispatchers.Default) {
      WidgetRefreshWorker.updateAllWidgets(applicationContext)
    }
  }

  /**
   * Construye la notificación con estilo Material You.
   * Soporta una o varias sesiones de monitorización concurrentes.
   */
  private fun buildForegroundNotification(
    sessions: List<SurfaceMonitoringSession> = emptyList(),
    text: String? = null,
  ): Notification {
    val active = sessions.filter { it.isActive }.ifEmpty { sessions }
    val primary = active.firstOrNull()
    val singleSession = primary?.takeIf { active.size == 1 }
    val bodyText =
      text
        ?: if (active.size > 1) {
          active.joinToString("\n") { session ->
            "${session.stationName} · ${formatMonitoringCountdown(session.remainingSeconds())}"
          }
        } else {
          primary?.let { monitoringNotificationBody(it, it.remainingSeconds()) }.orEmpty()
        }

    val title =
      if (active.size > 1) {
        getString(R.string.notification_monitoring_multiple_title, active.size)
      } else {
        primary?.let(::monitoringNotificationTitle) ?: "BiciRadar"
      }

    val openIntent =
      primary?.stationId?.let(::stationPendingIntent)
        ?: appPendingIntent(Uri.parse("biciradar://favorites"))

    val isFavorite =
      singleSession?.stationId?.let {
        observeFavorites.favoriteIds.value.contains(it)
      } ?: false

    val builder =
      NotificationCompat
        .Builder(this, CHANNEL_ID)
        .setSmallIcon(android.R.drawable.ic_menu_directions)
        .setContentTitle(title)
        .setContentText(bodyText)
        .setContentIntent(openIntent)
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .setPriority(NotificationCompat.PRIORITY_LOW)
        // Material You styling
        .setColor(getColor(R.color.brand_primary))
        .setColorized(true)
        .setCategory(NotificationCompat.CATEGORY_SERVICE)
        .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        .setShowWhen(false)

    // Acción: Detener. Con una sola sesión detiene solo esa estación; con
    // varias el botón sigue significando "detener todas".
    builder.addAction(
      android.R.drawable.ic_menu_close_clear_cancel,
      getString(R.string.notification_action_stop),
      stopPendingIntent(singleSession?.stationId),
    )

    // Acción: Favorito (sólo con una sesión activa)
    singleSession?.stationId?.let { stationId ->
      val favoriteIcon =
        if (isFavorite) {
          android.R.drawable.btn_star_big_on
        } else {
          android.R.drawable.btn_star_big_off
        }
      val favoriteLabel =
        if (isFavorite) {
          getString(R.string.notification_action_remove_favorite)
        } else {
          getString(R.string.notification_action_add_favorite)
        }

      builder.addAction(
        favoriteIcon,
        favoriteLabel,
        toggleFavoritePendingIntent(stationId),
      )
    }

    // Acción: Compartir (sólo con una sesión activa)
    singleSession?.let { s ->
      builder.addAction(
        android.R.drawable.ic_menu_share,
        getString(R.string.notification_action_share),
        sharePendingIntent(s.stationId, s.stationName),
      )
    }

    // Acción: Mapa
    builder.addAction(
      android.R.drawable.ic_dialog_map,
      getString(R.string.notification_action_map),
      appPendingIntent(Uri.parse("biciradar://map")),
    )

    // Acción: Alternativa (sólo con una sesión activa)
    singleSession?.alternativeStationId?.let { stationId ->
      builder.addAction(
        android.R.drawable.ic_menu_mylocation,
        getString(R.string.notification_action_alternative),
        stationPendingIntent(stationId),
      )
    }

    // Android 16+ (API 36+) Live Updates: promoted ongoing notification with
    // progress for a single active monitoring session. On older versions, or
    // when several sessions are monitored at once, falls back to BigTextStyle.
    val progressSession =
      singleSession?.takeIf {
        it.isActive && it.status == SurfaceMonitoringStatus.Monitoring
      }
    if (progressSession != null && Build.VERSION.SDK_INT >= 36) {
      val totalSeconds =
        ((progressSession.expiresAtEpoch - progressSession.startedAtEpoch) / 1000L)
          .coerceAtLeast(1L)
      val remainingSeconds = progressSession.remainingSeconds().coerceAtLeast(0).toLong()
      val elapsedSeconds = (totalSeconds - remainingSeconds).coerceIn(0L, totalSeconds)
      val progress = ((elapsedSeconds * 100L) / totalSeconds).toInt().coerceIn(0, 100)
      builder
        .setCategory(NotificationCompat.CATEGORY_PROGRESS)
        .setStyle(
          NotificationCompat
            .ProgressStyle()
            .setProgress(progress)
            .setStyledByProgress(true),
        ).setShortCriticalText(formatMonitoringCountdown(progressSession.remainingSeconds()))
        .setRequestPromotedOngoing(true)
    } else if (bodyText.isNotBlank()) {
      builder.setStyle(
        NotificationCompat
          .BigTextStyle()
          .bigText(bodyText)
          .setBigContentTitle(title),
      )
    }

    return builder.build()
  }

  private fun shareStation(
    stationId: String,
    stationName: String,
  ) {
    val shareIntent =
      Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(
          Intent.EXTRA_TEXT,
          "Mira esta estación de BiciMAD: $stationName - https://biciradar.com/station/$stationId",
        )
        putExtra(Intent.EXTRA_SUBJECT, "Estación de BiciMAD: $stationName")
      }
    val chooser = Intent.createChooser(shareIntent, "Compartir estación")
    chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    startActivity(chooser)
  }

  private fun stopPendingIntent(stationId: String?): PendingIntent {
    val intent =
      Intent(this, TripMonitorService::class.java).apply {
        action = ACTION_STOP_MONITORING
        stationId?.let { putExtra(EXTRA_STATION_ID, it) }
      }
    return PendingIntent.getService(
      this,
      STOP_REQUEST_CODE,
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
  }

  private fun toggleFavoritePendingIntent(stationId: String): PendingIntent {
    val intent =
      Intent(this, TripMonitorService::class.java).apply {
        action = ACTION_TOGGLE_FAVORITE
        putExtra(EXTRA_STATION_ID, stationId)
      }
    return PendingIntent.getService(
      this,
      TOGGLE_FAVORITE_REQUEST_CODE,
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
  }

  private fun sharePendingIntent(
    stationId: String,
    stationName: String,
  ): PendingIntent {
    val intent =
      Intent(this, TripMonitorService::class.java).apply {
        action = ACTION_SHARE
        putExtra(EXTRA_STATION_ID, stationId)
        putExtra(EXTRA_STATION_NAME, stationName)
      }
    return PendingIntent.getService(
      this,
      SHARE_REQUEST_CODE,
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
  }

  private fun stationPendingIntent(stationId: String): PendingIntent =
    appPendingIntent(Uri.parse("biciradar://station/$stationId"))

  private fun appPendingIntent(uri: Uri): PendingIntent {
    val intent =
      Intent(Intent.ACTION_VIEW, uri, this, MainActivity::class.java).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
      }
    return PendingIntent.getActivity(
      this,
      uri.hashCode(),
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
  }

  private fun ensureNotificationChannel() {
    val channel =
      NotificationChannel(
        CHANNEL_ID,
        getString(R.string.notification_channel_monitoring_title),
        NotificationManager.IMPORTANCE_LOW,
      ).apply {
        description = getString(R.string.notification_channel_monitoring_description)
        setShowBadge(false)
        enableLights(false)
        enableVibration(false)
      }
    notificationManager.createNotificationChannel(channel)
  }

  companion object {
    private const val ACTION_STOP_MONITORING = "com.gcaguilar.biciradar.action.STOP_MONITORING"
    private const val ACTION_TOGGLE_FAVORITE = "com.gcaguilar.biciradar.action.TOGGLE_FAVORITE"
    private const val ACTION_SHARE = "com.gcaguilar.biciradar.action.SHARE"
    private const val EXTRA_STATION_ID = "station_id"
    private const val EXTRA_STATION_NAME = "station_name"
    private const val CHANNEL_ID = "bizi_station_monitoring_v2"
    private const val FOREGROUND_NOTIFICATION_ID = 1001
    private const val STOP_REQUEST_CODE = 401
    private const val TOGGLE_FAVORITE_REQUEST_CODE = 402
    private const val SHARE_REQUEST_CODE = 403

    /**
     * Inicia el servicio de monitorización.
     * Las dependencias se obtienen automáticamente de BiziAppGraph.
     *
     * @param context El contexto de Android
     */
    fun start(context: Context) {
      val intent = Intent(context, TripMonitorService::class.java)
      context.startForegroundService(intent)
    }

    fun stop(context: Context) {
      val intent = Intent(context, TripMonitorService::class.java)
      context.stopService(intent)
    }
  }
}
