package com.nego.ai.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nego.ai.ai.HybridAgent
import com.nego.ai.ai.OnDeviceReadiness
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * Thin wrapper around [HybridAgent.onDeviceReadiness] for the UI. Firebase
 * requires the download to start from a user gesture (a button tap) — never
 * automatically at app launch — so this exists purely to give that tap
 * somewhere to live.
 */
class OnDeviceViewModel : ViewModel() {
    val state: StateFlow<OnDeviceReadiness.State> = HybridAgent.onDeviceReadiness.state

    init {
        viewModelScope.launch { HybridAgent.onDeviceReadiness.refresh() }
    }

    fun startDownload() {
        viewModelScope.launch { HybridAgent.onDeviceReadiness.startDownload() }
    }
}
