package com.nego.ai.navigation

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.nego.ai.data.NegoAuth
import com.nego.ai.data.SelectedProduct
import com.nego.ai.data.SellerRequests
import com.nego.ai.ui.screens.CartScreen
import com.nego.ai.ui.screens.CatalogScreen
import com.nego.ai.ui.screens.CheckoutScreen
import com.nego.ai.ui.screens.CheckoutSetupScreen
import com.nego.ai.ui.screens.LiveDealScreen
import com.nego.ai.ui.screens.MarketOrderSummaryScreen
import com.nego.ai.ui.screens.MarketShoppingScreen
import com.nego.ai.ui.screens.OrderSummaryScreen
import com.nego.ai.ui.screens.OrdersScreen
import com.nego.ai.ui.screens.ReceiptScreen
import com.nego.ai.ui.screens.RoutingInspectorScreen
import com.nego.ai.ui.screens.SellerRequestsScreen
import com.nego.ai.ui.screens.SellerDashboardScreen
import com.nego.ai.ui.screens.SellerSignInScreen
import com.nego.ai.ui.screens.WelcomeScreen

object Routes {
    const val WELCOME = "welcome"
    const val CATALOG = "catalog"
    const val NEGOTIATION = "negotiation"
    const val ROUTING_INSPECTOR = "routing"
    const val ORDERS = "orders"
    const val CHECKOUT_SETUP = "checkout_setup"
    const val CHECKOUT = "checkout"
    const val RECEIPT = "receipt"
    const val CART = "cart"
    const val ORDER_SUMMARY = "order_summary"
    const val LIVE_DEAL = "live_deal"
    const val DIRECT_REQUEST = "direct_request"
    const val SELLER_BOARD = "seller_board"
    const val SELLER_DEALS = "seller_deals"
    const val SELLER_SIGN_IN = "seller_sign_in"
    const val SELLER_DASHBOARD = "seller_dashboard"
    const val MARKET_SHOP = "market_shop"
    const val MARKET_ORDER = "market_order"
}

@Composable
fun NegoNavGraph(navController: NavHostController = rememberNavController(), sellerInboxVisit: Int = 0) {
    val context = LocalContext.current
    NavHost(navController = navController, startDestination = Routes.WELCOME) {
        composable(Routes.WELCOME) {
            WelcomeScreen(
                onBuy = { navController.navigate(Routes.CATALOG) },
                onSell = { navController.navigate(Routes.SELLER_SIGN_IN) },
                onJoinPrivateDeal = { navController.navigate(Routes.SELLER_DEALS) },
            )
        }
        composable(Routes.CATALOG) {
            CatalogScreen(
                onProductChosen = { navController.navigate(Routes.NEGOTIATION) },
                onRequestSellerOffers = { product ->
                    navController.navigate(
                        if (product.isBlank()) Routes.DIRECT_REQUEST else "${Routes.DIRECT_REQUEST}/${Uri.encode(product)}",
                    )
                },
                onSignedOut = { navController.popBackStack(Routes.WELCOME, inclusive = false) },
                onOpenMarketplace = { listingId, showOffers ->
                    val route = when {
                        showOffers -> "${Routes.MARKET_SHOP}?showOffers=true"
                        listingId != null -> "${Routes.MARKET_SHOP}?listingId=${Uri.encode(listingId)}"
                        else -> Routes.MARKET_SHOP
                    }
                    navController.navigate(route)
                },
                onOpenRoutingInspector = { navController.navigate(Routes.ROUTING_INSPECTOR) },
                onOpenOrders = { navController.navigate(Routes.ORDERS) },
                onOpenCart = { navController.navigate(Routes.CART) },
                onOpenLiveDeal = { navController.navigate(Routes.LIVE_DEAL) },
            )
        }
        composable(Routes.CART) {
            CartScreen(
                onBack = { navController.popBackStack() },
                onProceedToOrderSummary = { navController.navigate(Routes.ORDER_SUMMARY) },
            )
        }
        composable(Routes.LIVE_DEAL) {
            LiveDealScreen(
                onBack = { navController.popBackStack() },
                onRequestSellerOffers = { navController.navigate(Routes.DIRECT_REQUEST) },
            )
        }
        composable("${Routes.DIRECT_REQUEST}/{product}") { entry ->
            LiveDealScreen(
                onBack = { navController.popBackStack() },
                initialItem = entry.arguments?.getString("product").orEmpty().take(80),
                postToSellers = true,
            )
        }
        composable(Routes.DIRECT_REQUEST) {
            LiveDealScreen(onBack = { navController.popBackStack() }, postToSellers = true)
        }
        composable(Routes.SELLER_BOARD) {
            SellerRequestsScreen(
                onBack = { navController.popBackStack() },
                onOpenSellerDeals = { navController.navigate(Routes.SELLER_DEALS) },
                onOfferSent = { code -> navController.navigate("${Routes.LIVE_DEAL}/${Uri.encode(code)}") },
            )
        }
        composable(Routes.SELLER_SIGN_IN) {
            val canEnter = remember {
                Firebase.auth.currentUser == null || NegoAuth.isSellerSession(context)
            }
            if (!canEnter) {
                LaunchedEffect(Unit) { navController.popBackStack(Routes.WELCOME, inclusive = false) }
                return@composable
            }
            SellerSignInScreen(
                onBack = { navController.popBackStack() },
                onApproved = {
                    NegoAuth.markSellerSession(context)
                    navController.navigate(Routes.SELLER_DASHBOARD) { popUpTo(Routes.SELLER_SIGN_IN) { inclusive = true } }
                },
            )
        }
        composable("${Routes.SELLER_DASHBOARD}?inbox={inbox}", arguments = listOf(navArgument("inbox") {
            type = NavType.BoolType
            defaultValue = false
        })) { entry ->
            SellerDashboardScreen(
                onBack = { navController.popBackStack(Routes.WELCOME, inclusive = false) },
                onBoard = { navController.navigate(Routes.SELLER_BOARD) },
                onLogout = { navController.popBackStack(Routes.WELCOME, inclusive = false) },
                initialOffers = entry.arguments?.getBoolean("inbox") == true,
            )
        }
        composable(
            "${Routes.MARKET_SHOP}?listingId={listingId}&showOffers={showOffers}",
            arguments = listOf(
                navArgument("listingId") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("showOffers") {
                    type = NavType.BoolType
                    defaultValue = false
                },
            ),
        ) { entry ->
            MarketShoppingScreen(
                onBack = { navController.popBackStack() },
                onOpenOrder = { offerId -> navController.navigate("${Routes.MARKET_ORDER}/${Uri.encode(offerId)}") },
                initialListingId = entry.arguments?.getString("listingId"),
                initialShowOffers = entry.arguments?.getBoolean("showOffers") == true,
            )
        }
        composable("${Routes.MARKET_ORDER}/{offerId}") { entry ->
            val offerId = entry.arguments?.getString("offerId") ?: return@composable
            MarketOrderSummaryScreen(offerId = offerId, onBack = { navController.popBackStack() })
        }
        composable(Routes.SELLER_DEALS) {
            LiveDealScreen(onBack = { navController.popBackStack() }, sellerMode = true)
        }
        composable("${Routes.LIVE_DEAL}/{code}") { entry ->
            LiveDealScreen(
                onBack = { navController.popBackStack() },
                initialDealCode = entry.arguments?.getString("code").orEmpty(),
            )
        }
        composable(Routes.ORDER_SUMMARY) {
            OrderSummaryScreen(
                onBack = { navController.popBackStack() },
                onRequestOffer = { navController.navigate(Routes.CHECKOUT_SETUP) },
            )
        }
        composable(Routes.ORDERS) {
            OrdersScreen(
                onBack = { navController.popBackStack() },
                onOpenMarketOrder = { offerId -> navController.navigate("${Routes.MARKET_ORDER}/${Uri.encode(offerId)}") },
            )
        }
        composable(Routes.NEGOTIATION) {
            LiveDealScreen(
                onBack = { navController.popBackStack() },
                initialItem = SelectedProduct.name.orEmpty().take(80),
                listPriceCents = SelectedProduct.listPriceCents,
            )
        }
        composable(Routes.ROUTING_INSPECTOR) {
            RoutingInspectorScreen(onBack = { navController.popBackStack() })
        }
        composable(Routes.CHECKOUT_SETUP) {
            CheckoutSetupScreen(
                onBack = { navController.popBackStack() },
                onContinue = { roomId, offerId ->
                    navController.navigate("${Routes.CHECKOUT}/${Uri.encode(roomId)}/${Uri.encode(offerId)}")
                },
            )
        }
        composable("${Routes.CHECKOUT}/{roomId}/{offerId}") { backStackEntry ->
            val roomId = backStackEntry.arguments?.getString("roomId") ?: ""
            val offerId = backStackEntry.arguments?.getString("offerId") ?: ""
            CheckoutScreen(
                onBack = { navController.popBackStack() },
                roomId = roomId,
                offerId = offerId,
                onCaptured = { checkout, captureId ->
                    val product = checkout.items.joinToString(", ") { it.name }.take(120)
                    val savings = ((checkout.referenceTotal ?: checkout.total) - checkout.total).coerceAtLeast(0)
                    val captureRoute = "${Routes.RECEIPT}/${Uri.encode(checkout.id)}/${Uri.encode(captureId)}"
                    navController.navigate("$captureRoute/${checkout.total}/$savings/${Uri.encode(product)}") {
                        popUpTo(Routes.CATALOG)
                    }
                },
            )
        }
        composable("${Routes.RECEIPT}/{paymentId}/{captureId}/{total}/{savings}/{product}") { backStackEntry ->
            val paymentId = backStackEntry.arguments?.getString("paymentId") ?: ""
            val captureId = backStackEntry.arguments?.getString("captureId") ?: return@composable
            ReceiptScreen(
                productName = backStackEntry.arguments?.getString("product") ?: "Merchant order",
                paymentId = paymentId,
                captureId = captureId,
                savedCents = backStackEntry.arguments?.getString("savings")?.toIntOrNull() ?: 0,
                totalCents = backStackEntry.arguments?.getString("total")?.toIntOrNull(),
                onContinueShopping = { navController.popBackStack(Routes.CATALOG, inclusive = false) },
            )
        }
    }
    LaunchedEffect(sellerInboxVisit) {
        if (sellerInboxVisit > 0 && NegoAuth.isSellerSession(context) &&
            runCatching { SellerRequests.isApprovedSeller() }.getOrDefault(false)) {
            navController.navigate("${Routes.SELLER_DASHBOARD}?inbox=true") { popUpTo(Routes.WELCOME) }
        }
    }
}
