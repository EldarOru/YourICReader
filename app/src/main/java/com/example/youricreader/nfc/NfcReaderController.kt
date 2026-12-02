package com.example.youricreader.nfc

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.nfc.NfcAdapter
import android.nfc.Tag
import androidx.core.content.ContextCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.example.youricreader.coroutine.runSuspendCatching
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import kotlin.time.Duration.Companion.milliseconds

/** Owns reader-mode registration for one Activity and rejects callbacks from previous sessions. */
internal class NfcReaderController @AssistedInject constructor(
    @Assisted private val activity: Activity,
    @Assisted private val listener: NfcReaderListener,
    private val balanceReaderFactory: TransitCardBalanceReader.Factory,
    private val scanFeedback: NfcScanFeedback,
) : DefaultLifecycleObserver {
    private val nfcAdapter: NfcAdapter? by lazy { NfcAdapter.getDefaultAdapter(activity) }
    private var readerSession: ReaderSession? = null
    private val refreshReaderMode = Runnable { updateReaderMode() }
    private val adapterStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == NfcAdapter.ACTION_ADAPTER_STATE_CHANGED) scheduleReaderModeRefresh()
        }
    }

    override fun onResume(owner: LifecycleOwner) {
        if (readerSession != null) return
        readerSession = ReaderSession()
        ContextCompat.registerReceiver(
            activity,
            adapterStateReceiver,
            IntentFilter(NfcAdapter.ACTION_ADAPTER_STATE_CHANGED),
            // NFC broadcasts can originate from the privileged NFC service's own UID.
            ContextCompat.RECEIVER_EXPORTED,
        )
        updateReaderMode()
        // The posted refresh runs after the complete framework resume sequence, including postResume.
        scheduleReaderModeRefresh()
    }

    override fun onPause(owner: LifecycleOwner) {
        stopReader()
    }

    override fun onDestroy(owner: LifecycleOwner) {
        stopReader()
        owner.lifecycle.removeObserver(this)
    }

    fun onWindowFocusChanged(hasFocus: Boolean) {
        if (hasFocus) scheduleReaderModeRefresh()
    }

    private fun stopReader() {
        val session = readerSession ?: return
        readerSession = null
        session.isActive = false
        activity.window.decorView.removeCallbacks(refreshReaderMode)
        activity.unregisterReceiver(adapterStateReceiver)
        nfcAdapter?.disableReaderMode(activity)
        listener.onEvent(NfcReaderEvent.SessionStopped)
        scanFeedback.close()
    }

    private fun scheduleReaderModeRefresh() {
        if (readerSession == null) return
        activity.window.decorView.removeCallbacks(refreshReaderMode)
        // Run after the framework's resume callbacks and foreground/window transitions.
        activity.window.decorView.post(refreshReaderMode)
    }

    private fun updateReaderMode() {
        if (readerSession == null) return
        val adapter = nfcAdapter
        val availability = when {
            adapter == null -> NfcAvailability.Unavailable
            !adapter.isEnabled -> NfcAvailability.Disabled
            else -> NfcAvailability.Ready
        }
        listener.onEvent(NfcReaderEvent.AvailabilityChanged(availability))
        if (availability != NfcAvailability.Ready) {
            adapter?.disableReaderMode(activity)
            return
        }
        if (!activity.window.decorView.hasWindowFocus()) return
        // The service can drop reader mode independently of our local flag when backgrounded.
        // Re-register after regaining focus even if we previously requested reader mode.
        val session = readerSession ?: return
        adapter?.enableReaderMode(
            activity,
            { tag -> onTagDiscovered(tag, session) },
            NfcAdapter.FLAG_READER_NFC_F or NfcAdapter.FLAG_READER_NFC_A or
                    NfcAdapter.FLAG_READER_NFC_B or NfcAdapter.FLAG_READER_NFC_V or
                    NfcAdapter.FLAG_READER_SKIP_NDEF_CHECK or
                    NfcAdapter.FLAG_READER_NO_PLATFORM_SOUNDS,
            null,
        )
    }

    private fun onTagDiscovered(tag: Tag, session: ReaderSession) {
        activity.runOnUiThread {
            if (session !== readerSession) return@runOnUiThread
            val adapter = nfcAdapter
            val reader = balanceReaderFactory.create(tag)
            val feedback = scanFeedback
            // Only the adapter, tag and session are captured by the scan, never the Activity.
            val sessionReader = BalanceReader {
                try {
                    runSuspendCatching { reader.readBalanceYen() }
                        .onSuccess { if (session.isActive) feedback.playSuccess() }
                        .onFailure { if (session.isActive) feedback.playFailure() }
                        .getOrThrow()
                } finally {
                    if (session.isActive) {
                        runCatching { adapter?.ignore(tag, TAG_DEBOUNCE.inWholeMilliseconds.toInt(), null, null) }
                    }
                }
            }
            listener.onEvent(NfcReaderEvent.CardDiscovered(sessionReader))
        }
    }

    private class ReaderSession {
        @Volatile
        var isActive: Boolean = true
    }

    @AssistedFactory
    interface Factory {
        fun create(activity: Activity, listener: NfcReaderListener): NfcReaderController
    }

    private companion object {
        val TAG_DEBOUNCE = 750.milliseconds
    }
}
