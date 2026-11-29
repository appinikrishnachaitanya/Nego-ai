package com.nego.ai.ui.screens

import android.app.Application
import android.graphics.Bitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.nego.ai.ai.DiscoveryResult
import com.nego.ai.ai.Lane
import com.nego.ai.ai.NegoAgents
import com.nego.ai.ai.PriceTagReading
import com.nego.ai.data.BackendClient
import com.nego.ai.data.ConnectivityStatus
import com.nego.ai.data.SelectedProduct
import com.nego.ai.data.model.CatalogProduct
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CatalogUiState(
    val loading: Boolean = true,
    val error: String? = null,
    val products: List<CatalogProduct> = emptyList(),
    val query: String = "",
    val searching: Boolean = false,
    val discoveryResult: DiscoveryResult? = null,
    val compareSelection: Set<String> = emptySet(),
    val comparing: Boolean = false,
    val comparisonText: String? = null,
    val comparisonLane: Lane? = null,
    val online: Boolean = true,

    val scanningTag: Boolean = false,
    val scanResult: PriceTagReading? = null,
)

/**
 * The shopping layer that was missing before: real products from the
 * already-deployed backend's catalog, with two Firebase AI Logic-powered
 * features that are deliberately *not* the negotiation agents — there is no
 * secret anywhere in "what should I buy," so this is where the AI is
 * trusted to reason freely (see [NegoAgents.discoverProducts] and
 * [NegoAgents.compareProducts]).
 */
class CatalogViewModel(application: Application) : AndroidViewModel(application) {

    private val _state = MutableStateFlow(CatalogUiState())
    val state: StateFlow<CatalogUiState> = _state

    init {
        loadCatalog()
        viewModelScope.launch {
            ConnectivityStatus.observe(getApplication()).collect { online ->
                _state.update { it.copy(online = online) }
            }
        }
    }

    fun loadCatalog() {
        _state.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            runCatching { BackendClient.api.getCatalog() }
                .onSuccess { products -> _state.update { it.copy(loading = false, products = products) } }
                .onFailure { e ->
                    _state.update { it.copy(loading = false, error = e.message ?: "Couldn't load the catalog") }
                }
        }
    }

    fun setQuery(query: String) = _state.update { it.copy(query = query) }

    fun search() {
        val query = _state.value.query
        if (query.isBlank()) {
            _state.update { it.copy(discoveryResult = null) }
            return
        }
        _state.update { it.copy(searching = true) }
        viewModelScope.launch {
            val result = NegoAgents.discoverProducts(query, _state.value.products)
            _state.update { it.copy(searching = false, discoveryResult = result) }
        }
    }

    fun clearSearch() = _state.update { it.copy(query = "", discoveryResult = null) }

    fun toggleCompare(productId: String) = _state.update { s ->
        val selection = s.compareSelection.toMutableSet()
        when {
            productId in selection -> selection.remove(productId)
            selection.size < 3 -> selection.add(productId)
            else -> return@update s
        }
        s.copy(compareSelection = selection, comparisonText = null)
    }

    fun runComparison() {
        val chosen = _state.value.products.filter { it.id in _state.value.compareSelection }
        if (chosen.size < 2) return
        _state.update { it.copy(comparing = true) }
        viewModelScope.launch {
            val result = NegoAgents.compareProducts(chosen)
            _state.update {
                it.copy(
                    comparing = false,
                    comparisonText = result.getOrNull()?.text ?: "Comparison unavailable right now.",
                    comparisonLane = result.getOrNull()?.lane ?: Lane.UNAVAILABLE,
                )
            }
        }
    }

    fun selectProduct(product: CatalogProduct) {
        SelectedProduct.name = product.name
        SelectedProduct.listPriceCents = product.price
    }

    /**
     * Scans a physical price tag — the one feature that lets a shopper
     * negotiate on something no catalog ever listed. On success, carries the
     * read price straight into the Negotiation screen, same as picking a
     * catalog item.
     */
    fun scanPriceTag(bitmap: Bitmap, onReady: () -> Unit) {
        _state.update { it.copy(scanningTag = true, scanResult = null) }
        viewModelScope.launch {
            val reading = NegoAgents.readPriceTag(bitmap)
            _state.update { it.copy(scanningTag = false, scanResult = reading) }
            if (reading.priceCents != null) {
                SelectedProduct.name = reading.productName ?: "Scanned item"
                SelectedProduct.listPriceCents = reading.priceCents
                onReady()
            }
        }
    }

    fun clearScan() = _state.update { it.copy(scanResult = null) }
}
