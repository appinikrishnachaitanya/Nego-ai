package com.nego.ai.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nego.ai.data.BackendClient
import com.nego.ai.data.model.CreateRoomRequest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface RoomCreationState {
    data object Idle : RoomCreationState
    data object Creating : RoomCreationState
    data class Created(val roomId: String, val invite: String) : RoomCreationState
    data class Failed(val message: String) : RoomCreationState
}

/**
 * `payer()` on the backend requires being the exact account that created
 * the room (`actor == s['payer']`), not just any authenticated member — so
 * pasting in a room ID someone else created can never pass checkout, no
 * matter how the cookie jar is wired. This view model creates the room
 * from inside the app instead, so the session this app's OkHttp client
 * already holds (see BackendClient's cookie jar) *is* the payer's session.
 *
 * The seller offer still has to come from the existing Deal Rescue /
 * merchant flow — that part is correctly out of scope for a from-scratch
 * Android client to reimplement before a deadline, and nothing about it
 * needs a backend change.
 */
class CheckoutSetupViewModel : ViewModel() {

    private val _state = MutableStateFlow<RoomCreationState>(RoomCreationState.Idle)
    val state: StateFlow<RoomCreationState> = _state

    fun createRoom(shopperName: String, productGoal: String) {
        _state.update { RoomCreationState.Creating }
        viewModelScope.launch {
            runCatching {
                BackendClient.api.createRoom(
                    CreateRoomRequest(
                        name = shopperName.ifBlank { "Nego shopper" },
                        title = productGoal.ifBlank { "Nego negotiation" },
                        mode = "general",
                        initialRequest = productGoal,
                    ),
                )
            }.fold(
                onSuccess = { envelope ->
                    _state.update { RoomCreationState.Created(envelope.room.id, envelope.invite) }
                },
                onFailure = { e ->
                    _state.update { RoomCreationState.Failed(e.message ?: "Could not reach the backend") }
                },
            )
        }
    }
}
