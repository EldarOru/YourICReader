package com.example.youricreader.nfc

/** Reader notifications delivered on the main thread for the current foreground session. */
sealed interface NfcReaderEvent {
    data class AvailabilityChanged(val availability: NfcAvailability) : NfcReaderEvent
    data class CardDiscovered(val reader: BalanceReader) : NfcReaderEvent
    data object SessionStopped : NfcReaderEvent
}
