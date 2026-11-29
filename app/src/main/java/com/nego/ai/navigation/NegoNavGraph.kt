package com.nego.ai.navigation

import androidx.compose.runtime.Composable
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.nego.ai.ui.screens.CheckoutScreen
import com.nego.ai.ui.screens.NegotiationScreen
import com.nego.ai.ui.screens.ReceiptScreen
import com.nego.ai.ui.screens.RoutingInspectorScreen
import com.nego.ai.ui.screens.WelcomeScreen

object Routes {
    const val WELCOME = "welcome"
    const val NEGOTIATION = "negotiation"
    const val ROUTING_INSPECTOR = "routing"
    const val CHECKOUT = "checkout"
    const val RECEIPT = "receipt"
}

// Demo room/offer — wire these to the real room-creation flow once the
// collaborative room screen is built; the negotiate -> pay -> receipt path
// below is already real against the deployed backend.
private const val DEMO_ROOM_ID = "demo-room"
private const val DEMO_OFFER_ID = "demo-offer"
private const val DEMO_PRODUCT = "Standing Desk + Chair Bundle"

@Composable
fun NegoNavGraph(navController: NavHostController = rememberNavController()) {
    NavHost(navController = navController, startDestination = Routes.WELCOME) {
        composable(Routes.WELCOME) {
            WelcomeScreen(onContinue = { navController.navigate(Routes.NEGOTIATION) })
        }
        composable(Routes.NEGOTIATION) {
            NegotiationScreen(
                onOpenRoutingInspector = { navController.navigate(Routes.ROUTING_INSPECTOR) },
                onProceedToCheckout = { navController.navigate(Routes.CHECKOUT) },
            )
        }
        composable(Routes.ROUTING_INSPECTOR) {
            RoutingInspectorScreen(onBack = { navController.popBackStack() })
        }
        composable(Routes.CHECKOUT) {
            CheckoutScreen(
                roomId = DEMO_ROOM_ID,
                offerId = DEMO_OFFER_ID,
                onCaptured = { paymentId, captureId ->
                    navController.navigate("${Routes.RECEIPT}/$paymentId/${captureId ?: "none"}")
                },
            )
        }
        composable("${Routes.RECEIPT}/{paymentId}/{captureId}") { backStackEntry ->
            val paymentId = backStackEntry.arguments?.getString("paymentId") ?: ""
            val captureId = backStackEntry.arguments?.getString("captureId")?.takeIf { it != "none" }
            ReceiptScreen(
                productName = DEMO_PRODUCT,
                paymentId = paymentId,
                captureId = captureId,
                savedCents = 4_000,
            )
        }
    }
}
