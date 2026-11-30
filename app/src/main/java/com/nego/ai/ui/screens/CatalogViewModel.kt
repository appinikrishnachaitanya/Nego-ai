package com.nego.ai.ui.screens

import android.app.Application
import android.graphics.Bitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.nego.ai.ai.DiscoveryResult
import com.nego.ai.ai.Lane
import com.nego.ai.ai.NegoAgents
import com.nego.ai.ai.PriceTagReading
import com.nego.ai.data.ConnectivityStatus
import com.nego.ai.data.ProductCatalog
import com.nego.ai.data.SelectedProduct
import com.nego.ai.data.model.CatalogProduct
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CatalogUiState(
    val error: String? = null,
    val products: List<CatalogProduct> = emptyList(),
    val query: String = "",
    val searching: Boolean = false,
    val searched: Boolean = false,
    val discoveryResult: DiscoveryResult? = null,
    val compareSelection: Set<String> = emptySet(),
    val comparing: Boolean = false,
    val comparisonText: String? = null,
    val comparisonLane: Lane? = null,
    val online: Boolean = true,

    val scanningTag: Boolean = false,
    val scanResult: PriceTagReading? = null,
)

class CatalogViewModel(application: Application) : AndroidViewModel(application) {

    private val _state = MutableStateFlow(CatalogUiState())
    val state: StateFlow<CatalogUiState> = _state

    init {
        viewModelScope.launch {
            ConnectivityStatus.observe(getApplication()).collect { online ->
                _state.update { it.copy(online = online) }
            }
        }
    }

    fun setQuery(query: String) = _state.update { it.copy(query = query.take(500)) }

    fun search() {
        val query = _state.value.query.trim()
        if (query.isBlank() || _state.value.searching) return
        _state.update { it.copy(searching = true, searched = true, error = null, discoveryResult = null) }
        viewModelScope.launch {
            try {
                val products = ProductCatalog.search(query)
                val result = products.takeIf { it.isNotEmpty() }?.let { NegoAgents.discoverProducts(query, it) }
                val ids = products.map { it.id }.toSet()
                _state.update {
                    it.copy(
                        searching = false,
                        products = products,
                        discoveryResult = result,
                        compareSelection = it.compareSelection.intersect(ids),
                        comparisonText = null,
                    )
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                _state.update {
                    it.copy(
                        searching = false,
                        products = emptyList(),
                        compareSelection = emptySet(),
                        comparisonText = null,
                        error = "Live product search is unavailable. Try again, or post a request for the item.",
                    )
                }
            }
        }
    }

    fun clearSearch() = _state.update {
        it.copy(query = "", searched = false, products = emptyList(), discoveryResult = null,
            compareSelection = emptySet(), comparisonText = null, error = null)
    }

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

    /** Carries a scanned price tag into a private Live Deal. */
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
