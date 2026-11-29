package com.nego.ai.ai

import com.google.firebase.ai.DownloadStatus
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.OnDeviceModelStatus
import com.google.firebase.ai.type.PublicPreviewAPI
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collect

/**
 * Tracks whether Gemini Nano is present on this device, via the model's own
 * [GenerativeModel.onDeviceExtension] (the current, non-deprecated API —
 * the standalone `FirebaseAIOnDevice` object is deprecated in favor of this).
 *
 * Firebase AI Logic's hybrid [com.google.firebase.ai.InferenceMode.PREFER_ON_DEVICE]
 * mode falls back to the cloud automatically when Nano isn't ready, so the
 * app never blocks on this — it's surfaced in the UI purely so a judge can
 * see *why* a particular call landed on-device vs. in the cloud.
 *
 * Per Firebase's docs, starting the download must be triggered from (or
 * after) a user interaction such as a button tap — never automatically at
 * app launch.
 */
@OptIn(PublicPreviewAPI::class)
class OnDeviceReadiness(private val model: GenerativeModel) {

    sealed interface State {
        data object Unknown : State
        data object Unavailable : State
        data object Downloadable : State
        data class Downloading(val progress: Float) : State
        data object Available : State
    }

    private val _state = MutableStateFlow<State>(State.Unknown)
    val state: StateFlow<State> = _state

    suspend fun refresh() {
        val extension = model.onDeviceExtension ?: run {
            _state.value = State.Unavailable
            return
        }
        _state.value = when (extension.checkStatus()) {
            OnDeviceModelStatus.UNAVAILABLE -> State.Unavailable
            OnDeviceModelStatus.DOWNLOADABLE -> State.Downloadable
            OnDeviceModelStatus.DOWNLOADING -> State.Downloading(0f)
            OnDeviceModelStatus.AVAILABLE -> State.Available
            else -> State.Unknown
        }
    }

    /** Call this from a button tap handler, per Firebase's user-gesture requirement. */
    suspend fun startDownload() {
        val extension = model.onDeviceExtension ?: return
        var totalBytes = 0L
        extension.download().collect { status ->
            _state.value = when (status) {
                is DownloadStatus.DownloadStarted -> {
                    totalBytes = status.bytesToDownload
                    State.Downloading(0f)
                }
                is DownloadStatus.DownloadInProgress -> {
                    val fraction = if (totalBytes > 0) {
                        status.totalBytesDownloaded.toFloat() / totalBytes
                    } else 0f
                    State.Downloading(fraction.coerceIn(0f, 1f))
                }
                is DownloadStatus.DownloadCompleted -> State.Available
                is DownloadStatus.DownloadFailed -> State.Unavailable
                else -> State.Unknown
            }
        }
    }
}
