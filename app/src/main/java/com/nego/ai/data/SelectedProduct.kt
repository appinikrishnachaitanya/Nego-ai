package com.nego.ai.data

/**
 * The product the shopper picked on the Catalog screen, carried into the
 * Negotiation screen and the Receipt screen. Deliberately not nav-route
 * state: a product name can contain characters that complicate route
 * encoding, and nothing here is secret, so a simple in-memory holder is
 * the honest amount of machinery for a single-activity demo app.
 */
object SelectedProduct {
    var name: String? = null
    var listPriceCents: Int? = null
}
