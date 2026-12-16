package com.gcaguilar.biciradar.mobileui.viewmodel

import com.gcaguilar.biciradar.core.suggestions.HomeWorkSuggestion
import com.gcaguilar.biciradar.core.suggestions.HomeWorkSuggestionRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

internal class FakeHomeWorkSuggestionRepository(
  initial: HomeWorkSuggestion? = null,
) : HomeWorkSuggestionRepository {
  val suggestion = MutableStateFlow(initial)
  val recorded = mutableListOf<String>()
  val dismissed = mutableListOf<HomeWorkSuggestion>()
  var cleared = false

  override fun observeSuggestion(): Flow<HomeWorkSuggestion?> = suggestion

  override suspend fun recordStationOpened(stationId: String) {
    recorded += stationId
  }

  override suspend fun dismiss(suggestion: HomeWorkSuggestion) {
    dismissed += suggestion
    this.suggestion.value = null
  }

  override suspend fun clear() {
    cleared = true
  }
}
