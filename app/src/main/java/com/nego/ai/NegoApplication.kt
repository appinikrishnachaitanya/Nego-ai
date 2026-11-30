package com.nego.ai

import android.app.Application
import com.google.firebase.Firebase
import com.google.firebase.initialize
import com.nego.ai.data.Cart

class NegoApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        Cart.initialize(this)
        Firebase.initialize(context = this)

        installAppCheck()
    }
}
