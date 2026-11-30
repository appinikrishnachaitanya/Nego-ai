package com.nego.ai

import android.app.Application
import com.google.firebase.Firebase
import com.google.firebase.appcheck.appCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory
import com.google.firebase.initialize
import com.nego.ai.BuildConfig
import com.nego.ai.data.Cart

class NegoApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        Cart.initialize(this)
        Firebase.initialize(context = this)

        // Required by the hackathon rules. Debug builds use the Debug provider so judges
        // can run the app without a Play Integrity-signed release build; swap to
        // PlayIntegrityAppCheckProviderFactory for production releases.
        if (BuildConfig.USE_APP_CHECK_DEBUG) {
            Firebase.appCheck.installAppCheckProviderFactory(
                DebugAppCheckProviderFactory.getInstance(),
            )
        } else {
            Firebase.appCheck.installAppCheckProviderFactory(
                PlayIntegrityAppCheckProviderFactory.getInstance(),
            )
        }
    }
}
