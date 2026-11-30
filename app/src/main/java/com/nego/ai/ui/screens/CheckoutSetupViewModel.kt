package com.nego.ai.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nego.ai.data.BackendClient
import com.nego.ai.data.model.CreateRoomRequest
import com.nego.ai.data.model.MerchantOfferAcceptance
import com.nego.ai.data.model.MerchantOfferConsent
import com.nego.ai.data.model.SellerOffer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.util.UUID

sealed interface RoomCreationState {
    data object Idle : RoomCreationState
    data object Creating : RoomCreationState
    data class Created(
        val roomId: String,
        val offers: List<SellerOffer> = emptyList(),
        val busy: Boolean = false,
        val requestSent: Boolean = false,
        val message: String? = null,
    ) : RoomCreationState
    data class Failed(val message: String) : RoomCreationState
}

class CheckoutSetupViewModel : ViewModel() {
    private val api get() = BackendClient.api
    private val _state = MutableStateFlow<RoomCreationState>(RoomCreationState.Idle)
    val state: StateFlow<RoomCreationState> = _state

    fun requestSellerOffers(shopperName: String, productGoal: String) {
        if (_state.value == RoomCreationState.Creating || productGoal.isBlank()) return
        _state.value = RoomCreationState.Creating
        viewModelScope.launch {
            try {
                val envelope = api.createRoom(
                    CreateRoomRequest(
                        name = shopperName.trim().ifBlank { "Nego shopper" },
                        title = productGoal.trim().take(80),
                        initialRequest = productGoal.trim().take(2000),
                    ),
                )
                val room = RoomCreationState.Created(envelope.room.id, busy = true)
                _state.value = room
                try {
                    _state.value = submitRequest(room.copy(busy = false))
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    _state.value = room.copy(busy = false, message = "Couldn’t send your request. Try again.")
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                _state.value = RoomCreationState.Failed("Couldn’t open the shopping room. Check your connection and try again.")
            }
        }
    }

    fun requestOffers() = updateRoom { submitRequest(it) }

    private suspend fun submitRequest(room: RoomCreationState.Created): RoomCreationState.Created {
        api.enableMerchantOffers(room.roomId, MerchantOfferConsent(commandId = UUID.randomUUID().toString()))
        val result = api.requestMerchantOffers(room.roomId)
        val updated = room.copy(requestSent = true)
        return try {
            val offers = api.merchantOffers(room.roomId).offers
            updated.copy(
                offers = offers,
                message = when {
                    offers.isNotEmpty() -> null
                    result.opportunityCount > 0 -> "Request sent. Refresh to check for offers."
                    else -> "No merchant matched this request yet."
                },
            )
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            updated.copy(message = "Request sent. Couldn’t check for offers. Tap Refresh offers to try again.")
        }
    }

    fun refreshOffers() = updateRoom { room ->
        val offers = api.merchantOffers(room.roomId).offers
        room.copy(offers = offers, message = if (offers.isEmpty()) "No offers have arrived yet." else null)
    }

    fun acceptOffer(offer: SellerOffer, onAccepted: (String, String) -> Unit) = updateRoom { room ->
        val response = api.acceptMerchantOffer(
            room.roomId,
            MerchantOfferAcceptance(commandId = UUID.randomUUID().toString(), offerId = offer.id),
        )
        check(response.offers.any { it.id == offer.id && it.status == "ACCEPTED" })
        onAccepted(room.roomId, offer.id)
        room.copy(offers = response.offers)
    }

    private fun updateRoom(action: suspend (RoomCreationState.Created) -> RoomCreationState.Created) {
        val room = _state.value as? RoomCreationState.Created ?: return
        if (room.busy) return
        _state.value = room.copy(busy = true, message = null)
        viewModelScope.launch {
            _state.value = try {
                action(room.copy(message = null))
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                room.copy(message = "Couldn’t update seller offers. Refresh and try again.")
            }
        }
    }
}
