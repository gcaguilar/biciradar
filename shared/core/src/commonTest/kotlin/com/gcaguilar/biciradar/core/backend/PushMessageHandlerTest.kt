package com.gcaguilar.biciradar.core.backend

import com.gcaguilar.biciradar.core.NoOpLogger
import com.gcaguilar.biciradar.core.RefreshWidgetDataUseCase
import com.gcaguilar.biciradar.core.SurfaceMonitoringKind
import com.gcaguilar.biciradar.core.SurfaceMonitoringSession
import com.gcaguilar.biciradar.core.SurfaceMonitoringStatus
import com.gcaguilar.biciradar.core.SurfaceStatusLevel
import com.gcaguilar.biciradar.testutils.FakeStationsRepository
import com.gcaguilar.biciradar.testutils.FakeSurfaceMonitoringRepository
import com.gcaguilar.biciradar.testutils.FakeSurfaceSnapshotRepository
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PushMessageHandlerTest {
  @Test
  fun `terminal push stops the surface session for its station`() =
    runTest {
      val surfaceMonitoring =
        FakeSurfaceMonitoringRepository().apply {
          state.value = mapOf("station-1" to session("station-1"))
        }
      val handler =
        PushMessageHandler(
          pushMessageBus = PushMessageBus(),
          stationsRepository = FakeStationsRepository(),
          refreshWidgetDataUseCase = RefreshWidgetDataUseCase(FakeSurfaceSnapshotRepository(), NoOpLogger),
          surfaceMonitoringRepository = surfaceMonitoring,
          json = Json,
        )
      val payload =
        Json.encodeToString(
          PushMessage.serializer(),
          PushMessage(
            cityId = "zaragoza",
            stationId = "station-1",
            event = "DOCKS_EMPTY",
            routineId = "window-1",
          ),
        )

      handler.onDataMessage(mapOf("payload" to payload))

      assertNull(surfaceMonitoring.sessionFor("station-1"))
    }

  @Test
  fun `terminal push forwards status alternative and emptied counts to surface monitoring`() =
    runTest {
      val completed = mutableListOf<CompletedMonitoring>()
      val surfaceMonitoring =
        object : FakeSurfaceMonitoringRepository() {
          override suspend fun completeMonitoringFromPush(
            stationId: String,
            status: SurfaceMonitoringStatus,
            bikesAvailable: Int?,
            docksAvailable: Int?,
            alternativeStationId: String?,
            alternativeStationName: String?,
            alternativeDistanceMeters: Int?,
          ) {
            completed +=
              CompletedMonitoring(
                stationId = stationId,
                status = status,
                bikesAvailable = bikesAvailable,
                docksAvailable = docksAvailable,
                alternativeStationId = alternativeStationId,
                alternativeStationName = alternativeStationName,
                alternativeDistanceMeters = alternativeDistanceMeters,
              )
          }
        }.apply {
          state.value = mapOf("station-1" to session("station-1"))
        }
      val handler =
        PushMessageHandler(
          pushMessageBus = PushMessageBus(),
          stationsRepository = FakeStationsRepository(),
          refreshWidgetDataUseCase = RefreshWidgetDataUseCase(FakeSurfaceSnapshotRepository(), NoOpLogger),
          surfaceMonitoringRepository = surfaceMonitoring,
          json = Json,
        )
      val payload =
        Json.encodeToString(
          PushMessage.serializer(),
          PushMessage(
            cityId = "zaragoza",
            stationId = "station-1",
            event = "DOCKS_EMPTY",
            routineId = "window-1",
            alternative =
              PushAlternative(
                stationId = "station-1",
                bikesAvailable = 4,
                slotsFree = 9,
                distanceMeters = 210,
              ),
          ),
        )

      handler.onDataMessage(mapOf("payload" to payload))

      val completion = completed.single()
      assertEquals("station-1", completion.stationId)
      assertEquals(SurfaceMonitoringStatus.AlternativeAvailable, completion.status)
      assertEquals(0, completion.docksAvailable)
      assertNull(completion.bikesAvailable)
      assertEquals("station-1", completion.alternativeStationId)
      assertEquals("Plaza Espana", completion.alternativeStationName)
      assertEquals(210, completion.alternativeDistanceMeters)
    }

  private data class CompletedMonitoring(
    val stationId: String,
    val status: SurfaceMonitoringStatus,
    val bikesAvailable: Int?,
    val docksAvailable: Int?,
    val alternativeStationId: String?,
    val alternativeStationName: String?,
    val alternativeDistanceMeters: Int?,
  )

  private fun session(stationId: String) =
    SurfaceMonitoringSession(
      stationId = stationId,
      stationName = "Plaza España",
      cityId = "zaragoza",
      kind = SurfaceMonitoringKind.Docks,
      status = SurfaceMonitoringStatus.Monitoring,
      bikesAvailable = 3,
      docksAvailable = 0,
      statusLevel = SurfaceStatusLevel.Full,
      startedAtEpoch = 0,
      expiresAtEpoch = 1,
      lastUpdatedEpoch = 0,
      isActive = true,
    )
}
