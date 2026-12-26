package com.gcaguilar.biciradar.mobileui.usecases

import com.gcaguilar.biciradar.core.AutocompleteResult
import com.gcaguilar.biciradar.core.GeoPoint
import com.gcaguilar.biciradar.core.GooglePlacesApi
import com.gcaguilar.biciradar.core.PlaceDetails
import com.gcaguilar.biciradar.core.PlacePrediction
import com.gcaguilar.biciradar.core.geo.GeoApi
import com.gcaguilar.biciradar.core.geo.GeoError
import com.gcaguilar.biciradar.core.geo.GeoResult
import com.gcaguilar.biciradar.core.geo.GeoSearchUseCase
import com.gcaguilar.biciradar.core.geo.ReverseGeocodeUseCase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class GeoLocationUseCaseCancellationTest {
  private val location = GeoPoint(41.6492, -0.8833)

  @Test
  fun `reverse geocode rethrows cancellation instead of returning fallback`() =
    runTest {
      val useCase =
        geoLocationUseCase(
          geoApi =
            object : GeoApi {
              override suspend fun search(query: String): List<GeoResult> = emptyList()

              override suspend fun reverseGeocode(location: GeoPoint): GeoResult? =
                throw CancellationException("cancelled")
            },
        )

      assertFailsWith<CancellationException> {
        useCase.reverseGeocode(location)
      }
    }

  @Test
  fun `reverse geocode still falls back on non-cancellation failures`() =
    runTest {
      val useCase =
        geoLocationUseCase(
          geoApi =
            object : GeoApi {
              override suspend fun search(query: String): List<GeoResult> = emptyList()

              override suspend fun reverseGeocode(location: GeoPoint): GeoResult? = throw GeoError.Server(500, "failed")
            },
        )

      assertEquals(
        GeoLocationUseCase.ReverseGeocodeResult.Fallback("${location.latitude}, ${location.longitude}"),
        useCase.reverseGeocode(location),
      )
    }

  private fun geoLocationUseCase(geoApi: GeoApi): GeoLocationUseCase =
    GeoLocationUseCase(
      geoSearchUseCase =
        GeoSearchUseCase(
          geoApi = geoApi,
          googlePlacesApi = NoOpGooglePlacesApi(),
          googleMapsApiKey = null,
        ),
      reverseGeocodeUseCase =
        ReverseGeocodeUseCase(
          geoApi = geoApi,
          googlePlacesApi = NoOpGooglePlacesApi(),
          googleMapsApiKey = null,
        ),
    )

  private class NoOpGooglePlacesApi : GooglePlacesApi {
    override suspend fun autocomplete(
      query: String,
      biasLocation: GeoPoint?,
      apiKey: String,
    ): List<PlacePrediction> = emptyList()

    override suspend fun placeDetails(
      placeId: String,
      apiKey: String,
    ): PlaceDetails? = null

    override suspend fun reverseGeocode(
      location: GeoPoint,
      apiKey: String,
    ): String? = null

    override suspend fun autocompleteWithStatus(
      query: String,
      biasLocation: GeoPoint?,
      apiKey: String,
    ) = AutocompleteResult(predictions = emptyList(), status = "OK")
  }
}
