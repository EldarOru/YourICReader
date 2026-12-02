package com.example.youricreader

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.youricreader.nfc.NfcReaderController
import com.example.youricreader.nfc.NfcReaderEvent
import com.example.youricreader.nfc.NfcReaderListener
import com.example.youricreader.ui.reader.ReaderEvent
import com.example.youricreader.ui.reader.ReaderScreen
import com.example.youricreader.ui.reader.ReaderViewModel
import com.example.youricreader.ui.theme.YourICReaderTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val viewModel: ReaderViewModel by viewModels()

    @Inject
    internal lateinit var nfcReaderFactory: NfcReaderController.Factory

    private val nfcReader by lazy {
        nfcReaderFactory.create(activity = this, listener = NfcReaderListener(::onNfcEvent))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lifecycle.addObserver(nfcReader)
        enableEdgeToEdge()
        setContent {
            YourICReaderTheme {
                val state by viewModel.uiStateFlow.collectAsStateWithLifecycle()
                ReaderScreen(state = state, onEvent = ::onReaderEvent)
            }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        nfcReader.onWindowFocusChanged(hasFocus)
    }

    private fun onNfcEvent(event: NfcReaderEvent): Unit = when (event) {
        is NfcReaderEvent.AvailabilityChanged -> viewModel.onNfcAvailabilityChanged(event.availability)
        is NfcReaderEvent.CardDiscovered -> viewModel.onCardDiscovered(event.reader)
        NfcReaderEvent.SessionStopped -> viewModel.cancelScan()
    }

    private fun onReaderEvent(event: ReaderEvent) {
        if (event == ReaderEvent.OpenNfcSettingsClick) {
            startActivity(Intent(Settings.ACTION_NFC_SETTINGS))
        } else {
            viewModel.onEvent(event)
        }
    }
}
