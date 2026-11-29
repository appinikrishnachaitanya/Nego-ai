package com.nego.ai.navigation

import androidx.compose.runtime.Composable
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.nego.ai.data.SelectedProduct
import com.nego.ai.ui.screens.CatalogScreen
import com.nego.ai.ui.screens.CheckoutScreen
import com.nego.ai.ui.screens.CheckoutSetupScreen
import com.nego.ai.ui.screens.NegotiationScreen
import com.nego.ai.ui.screens.OrdersScreen
import com.nego.ai.ui.screens.ReceiptScreen
import com.nego.ai.ui.screens.RoutingInspectorScreen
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
}

private const val DEMO_PRODUCT = "Standing Desk + Chair Bundle"

@Composable
fun NegoNavGraph(navController: NavHostController = rememberNavController()) {
    NavHost(navController = navController, startDestination = Routes.WELCOME) {
        composable(Routes.WELCOME) {
            WelcomeScreen(onContinue = { navController.navigate(Routes.CATALOG) })
        }
        composable(Routes.CATALOG) {
            CatalogScreen(
                onProductChosen = { navController.navigate(Routes.NEGOTIATION) },
                onOpenRoutingInspector = { navController.navigate(Routes.ROUTING_INSPECTOR) },
                onOpenOrders = { navController.navigate(Routes.ORDERS) },
            )
        }
        composable(Routes.ORDERS) {
            OrdersScreen(onBack = { navController.popBackStack() })
        }
        composable(Routes.NEGOTIATION) {
            NegotiationScreen(
                onOpenRoutingInspector = { navController.navigate(Routes.ROUTING_INSPECTOR) },
                onProceedToCheckout = { navController.navigate(Routes.CHECKOUT_SETUP) },
            )
        }
        composable(Routes.ROUTING_INSPECTOR) {
            RoutingInspectorScreen(onBack = { navController.popBackStack() })
        }
        composable(Routes.CHECKOUT_SETUP) {
            CheckoutSetupScreen(
                onContinue = { roomId, offerId ->
                    navController.navigate("${Routes.CHECKOUT}/$roomId/$offerId")
                },
            )
        }
        composable("${Routes.CHECKOUT}/{roomId}/{offerId}") { backStackEntry ->
            val roomId = backStackEntry.arguments?.getString("roomId") ?: ""
            val offerId = backStackEntry.arguments?.getString("offerId") ?: ""
            CheckoutScreen(
                roomId = roomId,
                offerId = offerId,
                onCaptured = { paymentId, captureId ->
                    navController.navigate("${Routes.RECEIPT}/$paymentId/${captureId ?: "none"}")
                },
            )
        }
        composable("${Routes.RECEIPT}/{paymentId}/{captureId}") { backStackEntry ->
            val paymentId = backStackEntry.arguments?.getString("paymentId") ?: ""
            val captureId = backStackEntry.arguments?.getString("captureId")?.takeIf { it != "none" }
            ReceiptScreen(
                productName = SelectedProduct.name ?: DEMO_PRODUCT,
                paymentId = paymentId,
                captureId = captureId,
                savedCents = SelectedProduct.savedCents ?: 4_000,
            )
        }
    }
}
