package com.example.ui.viewmodel

import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.AiLandmarkInsight
import com.example.data.model.AiPhotoExploration
import com.example.data.model.ChatTurn
import com.example.data.model.LandmarkCategory
import com.example.data.model.LatLon
import com.example.data.model.UiState
import com.example.data.repository.AiGeoRepository
import com.example.data.repository.GeoCloudRepository
import com.google.firebase.ai.type.QuotaExceededException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

private const val TAG = "PhotoExplorerVM"

class PhotoExplorerViewModel(
    private val aiGeoRepository: AiGeoRepository,
    private val cloudRepository: GeoCloudRepository
) : ViewModel() {

    private val _selectedBitmap = MutableStateFlow<Bitmap?>(null)
    val selectedBitmap: StateFlow<Bitmap?> = _selectedBitmap.asStateFlow()

    private val _userHint = MutableStateFlow("")
    val userHint: StateFlow<String> = _userHint.asStateFlow()

    private val _exploreState = MutableStateFlow<UiState<AiPhotoExploration>>(UiState.Idle)
    val exploreState: StateFlow<UiState<AiPhotoExploration>> = _exploreState.asStateFlow()

    private val _chatHistory = MutableStateFlow<List<ChatTurn>>(emptyList())
    val chatHistory: StateFlow<List<ChatTurn>> = _chatHistory.asStateFlow()

    private val _followUpState = MutableStateFlow<UiState<String>>(UiState.Idle)
    val followUpState: StateFlow<UiState<String>> = _followUpState.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    fun setPhoto(bitmap: Bitmap) {
        _selectedBitmap.value = bitmap
        _exploreState.value = UiState.Idle
        _chatHistory.value = emptyList()
        _followUpState.value = UiState.Idle
    }

    fun updateHint(hint: String) {
        _userHint.value = hint
    }

    fun analyzePhoto() {
        val bmp = _selectedBitmap.value ?: return
        viewModelScope.launch {
            _exploreState.value = UiState.Loading
            _chatHistory.value = emptyList()
            try {
                val result = aiGeoRepository.explorePhoto(bmp, _userHint.value.trim())
                _exploreState.value = UiState.Success(result)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Photo exploration timed out", e)
                _exploreState.value = UiState.Error("Analysis timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: QuotaExceededException) {
                Log.e(TAG, "Quota exceeded", e)
                _exploreState.value = UiState.Error("Gemini quota reached. Please try again shortly.")
            } catch (e: Exception) {
                Log.e(TAG, "Photo analysis failed", e)
                _exploreState.value = UiState.Error(e.localizedMessage ?: "Could not analyze photo.")
            }
        }
    }

    fun askFollowUp(question: String) {
        val trimmed = question.trim()
        val exploration = (_exploreState.value as? UiState.Success)?.data ?: return
        if (trimmed.isEmpty()) return

        val contextText = "${exploration.landmarkName} (${exploration.locationLabel}) — ${exploration.eraOrStyle}. ${exploration.story}"
        val priorHistory = _chatHistory.value

        viewModelScope.launch {
            _followUpState.value = UiState.Loading
            try {
                val reply = aiGeoRepository.streamPhotoFollowUp(
                    question = trimmed,
                    landmarkContext = contextText,
                    history = priorHistory
                ) { partial ->
                    _followUpState.value = UiState.Streaming(partial)
                }
                _chatHistory.value = priorHistory + ChatTurn(isUser = true, text = trimmed) + ChatTurn(isUser = false, text = reply)
                _followUpState.value = UiState.Success(reply)
            } catch (e: TimeoutCancellationException) {
                _followUpState.value = UiState.Error("Reply timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Follow-up failed", e)
                _followUpState.value = UiState.Error(e.localizedMessage ?: "Failed to answer question.")
            }
        }
    }

    fun saveExploredPlaceToCloud() {
        val exploration = (_exploreState.value as? UiState.Success)?.data ?: return
        viewModelScope.launch {
            val insight = AiLandmarkInsight(
                title = exploration.landmarkName,
                eraOrStyle = exploration.eraOrStyle,
                summary = exploration.story,
                highlights = exploration.visitorTips,
                bestTimeToVisit = exploration.photoAngles,
                photographyTip = exploration.photoAngles,
                nearbyGem = ""
            )
            cloudRepository.saveLandmark(
                name = exploration.landmarkName,
                category = LandmarkCategory.LANDMARK,
                position = LatLon(exploration.estimatedLat, exploration.estimatedLon),
                address = exploration.locationLabel,
                notes = "Discovered with GeoMap AI Photo Lens (${exploration.confidenceLabel})",
                aiInsight = insight,
                offlineCached = true
            ).onSuccess {
                _statusMessage.value = "Saved \"${exploration.landmarkName}\" to your map & offline trips!"
            }.onFailure { err ->
                _statusMessage.value = err.localizedMessage ?: "Failed to save landmark."
            }
        }
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }
}
