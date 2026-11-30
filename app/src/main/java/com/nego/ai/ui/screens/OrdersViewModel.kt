package com.nego.ai.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nego.ai.data.OrderHistory
import com.nego.ai.data.OrderRecord
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class OrdersUiState(
    val loading: Boolean = true,
    val error: String? = null,
    val orders: List<OrderRecord> = emptyList(),
)

class OrdersViewModel : ViewModel() {
    private val _state = MutableStateFlow(OrdersUiState())
    val state: StateFlow<OrdersUiState> = _state

    init { load() }

    fun load() {
        _state.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            runCatching { OrderHistory.fetchOrders() }
                .onSuccess { orders ->
                    _state.update { it.copy(loading = false, orders = orders) }
                }
                .onFailure { e -> _state.update { it.copy(loading = false, error = e.message ?: "Couldn't load orders") } }
        }
    }
}
