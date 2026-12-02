package com.example.youricreader.ui.reader

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.youricreader.coroutine.runSuspendCatching
import com.example.youricreader.data.ScanHistoryRepository
import com.example.youricreader.data.ScanRecord
import com.example.youricreader.nfc.BalanceReader
import com.example.youricreader.nfc.CardReadError
import com.example.youricreader.nfc.CardReadException
import com.example.youricreader.nfc.NfcAvailability
import com.example.youricreader.time.ReaderClock
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.IOException
import java.util.UUID
import javax.inject.Inject
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ReaderViewModel @Inject constructor(
    private val historyRepository: ScanHistoryRepository,
    private val clock: ReaderClock,
) : ViewModel() {
    private val mutableUiStateFlow = MutableStateFlow(ReaderUiState())
    val uiStateFlow: StateFlow<ReaderUiState> = mutableUiStateFlow.asStateFlow()
    private var scanJob: Job? = null
    private var availability = NfcAvailability.Ready
    private var nextScanAllowedAtMillis: Long? = null
    private val historyRetryFlow = MutableSharedFlow<Unit>()

    init {
        observeHistory()
    }

    fun onEvent(event: ReaderEvent): Unit = when (event) {
        ReaderEvent.ResetClick -> reset()
        ReaderEvent.ClearHistoryClick -> requestClearHistory()
        ReaderEvent.DismissClearHistoryClick -> dismissClearHistory()
        ReaderEvent.ConfirmClearHistoryClick -> confirmClearHistory()
        ReaderEvent.RetryHistoryClick -> retryHistory()
        ReaderEvent.OpenNfcSettingsClick -> Unit
    }

    fun onNfcAvailabilityChanged(value: NfcAvailability) {
        availability = value
        if (value != NfcAvailability.Ready) {
            cancelScan()
            reset()
        } else {
            val failure = mutableUiStateFlow.value.scanState as? ScanState.Failure
            if (failure?.reason == FailureReason.NfcDisabled ||
                failure?.reason == FailureReason.NfcUnavailable
            ) reset()
        }
    }

    fun onCardDiscovered(reader: BalanceReader) {
        if (availability != NfcAvailability.Ready || scanJob?.isActive == true) return
        if (mutableUiStateFlow.value.historyClearState != HistoryClearState.Hidden) return
        val now = clock.monotonicTimeMillis()
        if (nextScanAllowedAtMillis?.let { now < it } == true) return
        // Also protect against immediate rediscovery if this attempt is cancelled.
        nextScanAllowedAtMillis = now + SCAN_COOLDOWN.inWholeMilliseconds
        mutableUiStateFlow.update { it.copy(scanState = ScanState.Processing) }
        val job = viewModelScope.launch(start = CoroutineStart.LAZY) {
            try {
                runSuspendCatching { readScan(reader) }
                    .onSuccess { result ->
                        mutableUiStateFlow.update { it.copy(scanState = result) }
                    }
                    .onFailure { error ->
                        mutableUiStateFlow.update {
                            it.copy(scanState = ScanState.Failure(error.toFailureReason()))
                        }
                    }
            } finally {
                // A previous cancelled read must not modify the new scan's cooldown.
                if (scanJob === currentCoroutineContext()[Job]) {
                    nextScanAllowedAtMillis = clock.monotonicTimeMillis() + SCAN_COOLDOWN.inWholeMilliseconds
                    scanJob = null
                }
            }
        }
        scanJob = job
        job.start()
    }

    private suspend fun readScan(reader: BalanceReader): ScanState.Success {
        val balance = reader.readBalanceYen()
        currentCoroutineContext().ensureActive()
        val scan = ScanRecord(
            id = UUID.randomUUID().toString(),
            scannedAtMillis = clock.currentTimeMillis(),
            balanceYen = balance,
        )
        val isSaved = runSuspendCatching { historyRepository.add(scan) }.isSuccess
        return ScanState.Success(scan = scan, savedToHistory = isSaved)
    }

    private fun Throwable.toFailureReason(): FailureReason = when ((this as? CardReadException)?.error) {
        CardReadError.UnsupportedCard -> FailureReason.UnsupportedCard
        CardReadError.CardRemoved -> FailureReason.CardRemoved
        CardReadError.InvalidResponse, CardReadError.ConnectionFailed, null -> FailureReason.ReadFailed
    }

    private fun requestClearHistory() {
        val state = mutableUiStateFlow.value
        if (state.history.isEmpty() || state.isHistoryLoading || scanJob?.isActive == true ||
            state.historyClearState != HistoryClearState.Hidden
        ) return
        mutableUiStateFlow.update { it.copy(historyClearState = HistoryClearState.Confirming) }
    }

    private fun dismissClearHistory() {
        if (mutableUiStateFlow.value.historyClearState == HistoryClearState.Clearing) return
        mutableUiStateFlow.update { it.copy(historyClearState = HistoryClearState.Hidden) }
    }

    private fun confirmClearHistory() {
        val state = mutableUiStateFlow.value.historyClearState
        if (state != HistoryClearState.Confirming && state != HistoryClearState.Failed) return
        mutableUiStateFlow.update { it.copy(historyClearState = HistoryClearState.Clearing) }
        viewModelScope.launch {
            runSuspendCatching { historyRepository.clear() }
                .onSuccess {
                    mutableUiStateFlow.update {
                        it.copy(history = emptyList(), historyClearState = HistoryClearState.Hidden)
                    }
                }
                .onFailure {
                    mutableUiStateFlow.update { it.copy(historyClearState = HistoryClearState.Failed) }
                }
        }
    }

    fun cancelScan() {
        if (scanJob?.isActive == true) {
            nextScanAllowedAtMillis = clock.monotonicTimeMillis() + SCAN_COOLDOWN.inWholeMilliseconds
        }
        val job = scanJob
        scanJob = null
        job?.cancel()
        if (mutableUiStateFlow.value.scanState == ScanState.Processing) reset()
    }

    private fun reset() {
        if (scanJob?.isActive == true) return
        val state = when (availability) {
            NfcAvailability.Ready -> ScanState.Default
            NfcAvailability.Disabled -> ScanState.Failure(FailureReason.NfcDisabled)
            NfcAvailability.Unavailable -> ScanState.Failure(FailureReason.NfcUnavailable)
        }
        mutableUiStateFlow.update { it.copy(scanState = state) }
    }

    private fun retryHistory() {
        if (!mutableUiStateFlow.value.historyUnavailable) return
        mutableUiStateFlow.update { it.copy(isHistoryLoading = true, historyUnavailable = false) }
        viewModelScope.launch { historyRetryFlow.emit(Unit) }
    }

    private fun observeHistory() {
        historyRetryFlow
            .onStart { emit(Unit) }
            .flatMapLatest {
                historyRepository.historyFlow
                    .onStart {
                        mutableUiStateFlow.update { it.copy(isHistoryLoading = true, historyUnavailable = false) }
                    }
                    .retryWhen { cause, attempt ->
                        if (cause is IOException && attempt < 3) {
                            delay((attempt + 1).seconds)
                            true
                        } else {
                            false
                        }
                    }
                    .catch {
                        currentCoroutineContext().ensureActive()
                        mutableUiStateFlow.update {
                            it.copy(isHistoryLoading = false, historyUnavailable = true)
                        }
                    }
            }
            .onEach { history ->
                mutableUiStateFlow.update {
                    it.copy(history = history, isHistoryLoading = false, historyUnavailable = false)
                }
            }
            .launchIn(viewModelScope)
    }

    private companion object {
        val SCAN_COOLDOWN = 3.seconds
    }
}
