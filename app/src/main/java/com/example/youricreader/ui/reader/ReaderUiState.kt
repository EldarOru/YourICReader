package com.example.youricreader.ui.reader

import androidx.compose.runtime.Immutable
import com.example.youricreader.data.ScanRecord

data class ReaderUiState(
    val scanState: ScanState = ScanState.Default,
    val history: List<ScanRecord> = emptyList(),
    val isHistoryLoading: Boolean = true,
    val historyUnavailable: Boolean = false,
    val historyClearState: HistoryClearState = HistoryClearState.Hidden,
)

@Immutable
sealed interface ScanState {
    data object Default : ScanState
    data object Processing : ScanState
    data class Success(val scan: ScanRecord, val savedToHistory: Boolean = true) : ScanState
    data class Failure(val reason: FailureReason) : ScanState
}

enum class FailureReason {
    NfcUnavailable,
    NfcDisabled,
    UnsupportedCard,
    CardRemoved,
    ReadFailed,
}

enum class HistoryClearState { Hidden, Confirming, Clearing, Failed }
