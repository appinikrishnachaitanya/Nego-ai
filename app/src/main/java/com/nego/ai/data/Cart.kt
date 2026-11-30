package com.nego.ai.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.mutableStateListOf
import com.nego.ai.data.model.CatalogProduct
import org.json.JSONArray
import org.json.JSONObject

data class CartLine(
    val productId: String,
    val name: String,
    val unitPriceCents: Int,
    val quantity: Int,
)

object Cart {
    private lateinit var preferences: SharedPreferences
    private val cartLines = mutableStateListOf<CartLine>()
    val lines: List<CartLine> get() = cartLines.toList()

    fun initialize(context: Context) {
        preferences = context.getSharedPreferences("shopping_cart", Context.MODE_PRIVATE)
        val saved = runCatching { JSONArray(preferences.getString("items", "[]") ?: "[]") }.getOrNull()
            ?: return
        cartLines.clear()
        for (index in 0 until saved.length()) {
            val entry = saved.optJSONObject(index) ?: continue
            val id = entry.optString("id")
            val name = entry.optString("name")
            val price = entry.optInt("price", -1)
            val quantity = entry.optInt("quantity")
            if (id.startsWith(ProductCatalog.LIVE_PRODUCT_PREFIX) && name.isNotBlank() && price > 0 && quantity > 0) {
                cartLines.add(CartLine(id, name, price, quantity))
            }
        }
    }

    fun add(product: CatalogProduct) {
        val index = cartLines.indexOfFirst { it.productId == product.id }
        if (index == -1) {
            cartLines.add(CartLine(product.id, product.name, product.price, 1))
        } else {
            val line = cartLines[index]
            cartLines[index] = CartLine(product.id, product.name, product.price, line.quantity + 1)
        }
        save()
    }

    fun setQuantity(productId: String, quantity: Int) {
        val index = cartLines.indexOfFirst { it.productId == productId }
        if (index < 0) return
        if (quantity <= 0) {
            cartLines.removeAt(index)
        } else {
            cartLines[index] = cartLines[index].copy(quantity = quantity)
        }
        save()
    }

    fun itemCount(): Int = cartLines.sumOf { it.quantity }

    fun subtotalCents(): Int = cartLines.sumOf { it.unitPriceCents * it.quantity }

    private fun save() {
        val saved = JSONArray()
        cartLines.forEach { line ->
            saved.put(JSONObject().put("id", line.productId).put("name", line.name)
                .put("price", line.unitPriceCents).put("quantity", line.quantity))
        }
        preferences.edit().putString("items", saved.toString()).apply()
    }
}
