package com.deepakalfa.trader.data

import com.deepakalfa.trader.model.MarketUiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object SignalBus {
    private val _state = MutableStateFlow(MarketUiState())
    val state: StateFlow<MarketUiState> = _state.asStateFlow()

    fun update(newState: MarketUiState) {
        _state.value = newState
    }
}
