package com.example.youricreader.nfc

/** Receives reader notifications without coupling the NFC controller to a screen implementation. */
fun interface NfcReaderListener {
    fun onEvent(event: NfcReaderEvent)
}
