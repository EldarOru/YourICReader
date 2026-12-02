package com.example.youricreader.ui.reader

/** User actions emitted by the stateless reader screen. */
sealed interface ReaderEvent {
    data object ResetClick : ReaderEvent
    data object OpenNfcSettingsClick : ReaderEvent
    data object ClearHistoryClick : ReaderEvent
    data object DismissClearHistoryClick : ReaderEvent
    data object ConfirmClearHistoryClick : ReaderEvent
    data object RetryHistoryClick : ReaderEvent
}
