package com.nego.ai.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.nego.ai.data.MarketOffer
import com.nego.ai.data.Marketplace
import com.nego.ai.data.NegoAuth
import com.nego.ai.data.OrderHistory
import com.nego.ai.data.OrderRecord
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

internal data class OrdersUiState(
    val loading: Boolean = true,
    val error: String? = null,
    val orders: List<OrderRecord> = emptyList(),
    val marketplaceOrders: List<MarketOffer> = emptyList(),
    val guest: Boolean = false,
)

internal class OrdersViewModel : ViewModel() {
    private val _state = MutableStateFlow(OrdersUiState())
    val state: StateFlow<OrdersUiState> = _state
    private var loadJob: Job? = null

    init { load() }

    fun load() {
        loadJob?.cancel()
        _state.value = OrdersUiState()
        loadJob = viewModelScope.launch {
            try {
                val user = NegoAuth.ensureSignedIn()
                val cart = async { runCatching { OrderHistory.fetchOrders(user.uid) } }
                val market = async { runCatching { Marketplace.paidBuyerOrders(user.uid) } }
                val cartResult = cart.await()
                val marketResult = market.await()
                currentCoroutineContext().ensureActive()
                if (Firebase.auth.currentUser?.uid != user.uid) {
                    _state.value = OrdersUiState(loading = false, error = "Your account changed. Try again.")
                    return@launch
                }
                _state.value = OrdersUiState(
                    loading = false,
                    orders = cartResult.getOrDefault(emptyList()),
                    marketplaceOrders = marketResult.getOrDefault(emptyList()),
                    guest = user.isAnonymous,
                    error = if (cartResult.isFailure || marketResult.isFailure) "Some orders couldn’t be loaded." else null,
                )
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                _state.value = OrdersUiState(loading = false, error = "Couldn’t load your orders.")
            }
        }
    }
}
