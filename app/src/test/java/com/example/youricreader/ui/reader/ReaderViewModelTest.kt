package com.example.youricreader.ui.reader

import androidx.lifecycle.ViewModelStore
import com.example.youricreader.data.ScanHistoryRepository
import com.example.youricreader.data.ScanRecord
import com.example.youricreader.nfc.BalanceReader
import com.example.youricreader.nfc.CardReadError
import com.example.youricreader.nfc.CardReadException
import com.example.youricreader.nfc.NfcAvailability
import com.example.youricreader.time.ReaderClock
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ReaderViewModelTest {
    private val store = ViewModelStore()
    private val repository = FakeHistoryRepository()
    private var monotonicTimeMillis = 0L
    private val clock = object : ReaderClock {
        override fun monotonicTimeMillis(): Long = monotonicTimeMillis
        override fun currentTimeMillis(): Long = 1234L
    }
    private lateinit var viewModel: ReaderViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(StandardTestDispatcher())
        viewModel = ReaderViewModel(
            historyRepository = repository,
            clock = clock,
        )
        store.put("reader", viewModel)
    }

    @After
    fun tearDown() {
        store.clear()
        Dispatchers.resetMain()
    }

    @Test
    fun `scan moves through processing to success and saves amount and time`() = runTest {
        val result = CompletableDeferred<Int>()
        viewModel.onCardDiscovered { result.await() }
        assertEquals(ScanState.Processing, viewModel.uiStateFlow.value.scanState)
        runCurrent()
        result.complete(2380)
        advanceUntilIdle()
        val state = viewModel.uiStateFlow.value
        val success = state.scanState as ScanState.Success
        assertEquals(2380, success.scan.balanceYen)
        assertEquals(1234L, success.scan.scannedAtMillis)
        assertEquals(listOf(success.scan), state.history)
        assertTrue(success.savedToHistory)
    }

    @Test
    fun `failed read never enters history`() = runTest {
        viewModel.onCardDiscovered { throw CardReadException(CardReadError.CardRemoved) }
        advanceUntilIdle()
        assertEquals(ScanState.Failure(FailureReason.CardRemoved), viewModel.uiStateFlow.value.scanState)
        assertTrue(repository.records.value.isEmpty())
    }

    @Test
    fun `unsupported card has a specific error`() = runTest {
        viewModel.onCardDiscovered { throw CardReadException(CardReadError.UnsupportedCard) }
        advanceUntilIdle()
        assertEquals(ScanState.Failure(FailureReason.UnsupportedCard), viewModel.uiStateFlow.value.scanState)
    }

    @Test
    fun `only one scan runs at a time`() = runTest {
        val result = CompletableDeferred<Int>()
        var calls = 0
        val reader = BalanceReader { calls++; result.await() }
        viewModel.onCardDiscovered(reader)
        viewModel.onCardDiscovered(reader)
        runCurrent()
        assertEquals(1, calls)
        result.complete(100)
        advanceUntilIdle()
        assertEquals(1, repository.records.value.size)
    }

    @Test
    fun `rediscovery is ignored for three seconds without extending the cooldown`() = runTest {
        var calls = 0
        val reader = BalanceReader { calls++; 100 }
        viewModel.onCardDiscovered(reader)
        advanceUntilIdle()
        val success = viewModel.uiStateFlow.value.scanState

        for (time in listOf(0L, 100L, 1000L, 2999L)) {
            monotonicTimeMillis = time
            viewModel.onCardDiscovered(reader)
            advanceUntilIdle()
            assertEquals(success, viewModel.uiStateFlow.value.scanState)
        }
        assertEquals(1, calls)
        assertEquals(1, repository.records.value.size)

        monotonicTimeMillis = 3000L
        viewModel.onCardDiscovered(reader)
        advanceUntilIdle()
        assertEquals(2, calls)
        assertEquals(2, repository.records.value.size)
    }

    @Test
    fun `cooldown starts after a slow read completes`() = runTest {
        val result = CompletableDeferred<Int>()
        viewModel.onCardDiscovered { result.await() }
        runCurrent()
        monotonicTimeMillis = 5000L
        result.complete(100)
        advanceUntilIdle()

        var calls = 0
        monotonicTimeMillis = 7999L
        viewModel.onCardDiscovered { calls++; 200 }
        advanceUntilIdle()
        assertEquals(0, calls)

        monotonicTimeMillis = 8000L
        viewModel.onCardDiscovered { calls++; 200 }
        advanceUntilIdle()
        assertEquals(1, calls)
    }

    @Test
    fun `failed attempts have the same cooldown`() = runTest {
        var calls = 0
        val reader = BalanceReader {
            calls++
            throw CardReadException(CardReadError.CardRemoved)
        }
        viewModel.onCardDiscovered(reader)
        advanceUntilIdle()
        monotonicTimeMillis = 2999L
        viewModel.onCardDiscovered(reader)
        advanceUntilIdle()
        assertEquals(1, calls)
        assertEquals(ScanState.Failure(FailureReason.CardRemoved), viewModel.uiStateFlow.value.scanState)

        monotonicTimeMillis = 3000L
        viewModel.onCardDiscovered(reader)
        advanceUntilIdle()
        assertEquals(2, calls)
        assertTrue(repository.records.value.isEmpty())
    }

    @Test
    fun `reset and lifecycle cancellation do not bypass cooldown`() = runTest {
        viewModel.onCardDiscovered { 100 }
        advanceUntilIdle()
        viewModel.cancelScan()
        viewModel.onEvent(ReaderEvent.ResetClick)
        viewModel.onNfcAvailabilityChanged(NfcAvailability.Ready)

        var calls = 0
        viewModel.onCardDiscovered { calls++; 200 }
        advanceUntilIdle()
        assertEquals(0, calls)
        assertEquals(1, repository.records.value.size)
        assertEquals(ScanState.Default, viewModel.uiStateFlow.value.scanState)
    }

    @Test
    fun `cancelling a scan restores default without an error or history record`() = runTest {
        viewModel.onCardDiscovered { awaitCancellation() }
        runCurrent()
        viewModel.cancelScan()
        advanceUntilIdle()
        assertEquals(ScanState.Default, viewModel.uiStateFlow.value.scanState)
        assertTrue(repository.records.value.isEmpty())
    }

    @Test
    fun `disabled NFC blocks scans and enabling NFC restores default`() = runTest {
        viewModel.onNfcAvailabilityChanged(NfcAvailability.Disabled)
        var calls = 0
        viewModel.onCardDiscovered { calls++; 100 }
        advanceUntilIdle()
        assertEquals(0, calls)
        assertEquals(ScanState.Failure(FailureReason.NfcDisabled), viewModel.uiStateFlow.value.scanState)
        viewModel.onEvent(ReaderEvent.ResetClick)
        assertEquals(ScanState.Failure(FailureReason.NfcDisabled), viewModel.uiStateFlow.value.scanState)
        viewModel.onNfcAvailabilityChanged(NfcAvailability.Ready)
        assertEquals(ScanState.Default, viewModel.uiStateFlow.value.scanState)
    }

    @Test
    fun `turning NFC off during a scan cancels it`() = runTest {
        viewModel.onCardDiscovered { awaitCancellation() }
        runCurrent()
        viewModel.onNfcAvailabilityChanged(NfcAvailability.Disabled)
        advanceUntilIdle()
        assertEquals(ScanState.Failure(FailureReason.NfcDisabled), viewModel.uiStateFlow.value.scanState)
        assertTrue(repository.records.value.isEmpty())
    }

    @Test
    fun `storage failure preserves the successfully read balance with a warning`() = runTest {
        repository.failWrites = true
        viewModel.onCardDiscovered { 0 }
        advanceUntilIdle()
        val success = viewModel.uiStateFlow.value.scanState as ScanState.Success
        assertEquals(0, success.scan.balanceYen)
        assertFalse(success.savedToHistory)
    }

    @Test
    fun `history is loaded at startup and survives scan reset`() = runTest {
        val previous = ScanRecord("old", 1000L, 500)
        repository.records.value = listOf(previous)
        advanceUntilIdle()
        viewModel.onEvent(ReaderEvent.ResetClick)
        assertEquals(listOf(previous), viewModel.uiStateFlow.value.history)
        assertFalse(viewModel.uiStateFlow.value.isHistoryLoading)
    }

    @Test
    fun `history load failure does not prevent reading cards`() = runTest {
        val failingRepository = object : ScanHistoryRepository {
            override val historyFlow: Flow<List<ScanRecord>> = flow { throw IOException() }
            override suspend fun add(record: ScanRecord) { throw IOException() }
            override suspend fun clear() { throw IOException() }
        }
        val model = ReaderViewModel(failingRepository, clock)
        store.put("failing", model)
        advanceUntilIdle()
        assertTrue(model.uiStateFlow.value.historyUnavailable)
        model.onCardDiscovered { 100 }
        advanceUntilIdle()
        assertEquals(100, (model.uiStateFlow.value.scanState as ScanState.Success).scan.balanceYen)
    }

    @Test
    fun `requesting and dismissing clear does not delete history`() = runTest {
        val previous = ScanRecord("old", 1000L, 500)
        repository.records.value = listOf(previous)
        advanceUntilIdle()

        viewModel.onEvent(ReaderEvent.ClearHistoryClick)
        assertEquals(HistoryClearState.Confirming, viewModel.uiStateFlow.value.historyClearState)
        assertEquals(listOf(previous), repository.records.value)
        assertEquals(0, repository.clearCalls)

        viewModel.onEvent(ReaderEvent.DismissClearHistoryClick)
        viewModel.onEvent(ReaderEvent.ConfirmClearHistoryClick)
        advanceUntilIdle()
        assertEquals(HistoryClearState.Hidden, viewModel.uiStateFlow.value.historyClearState)
        assertEquals(listOf(previous), viewModel.uiStateFlow.value.history)
        assertEquals(0, repository.clearCalls)
    }

    @Test
    fun `confirmed clear removes history while retaining the current scan result`() = runTest {
        viewModel.onCardDiscovered { 500 }
        advanceUntilIdle()
        val result = viewModel.uiStateFlow.value.scanState

        viewModel.onEvent(ReaderEvent.ClearHistoryClick)
        viewModel.onEvent(ReaderEvent.ConfirmClearHistoryClick)
        advanceUntilIdle()
        assertTrue(repository.records.value.isEmpty())
        assertTrue(viewModel.uiStateFlow.value.history.isEmpty())
        assertEquals(HistoryClearState.Hidden, viewModel.uiStateFlow.value.historyClearState)
        assertEquals(result, viewModel.uiStateFlow.value.scanState)
        assertEquals(1, repository.clearCalls)
    }

    @Test
    fun `clear requires confirmation and cannot start for empty history or while scanning`() = runTest {
        advanceUntilIdle()
        viewModel.onEvent(ReaderEvent.ClearHistoryClick)
        assertEquals(HistoryClearState.Hidden, viewModel.uiStateFlow.value.historyClearState)

        repository.records.value = listOf(ScanRecord("old", 1000L, 500))
        advanceUntilIdle()
        viewModel.onEvent(ReaderEvent.ConfirmClearHistoryClick)
        advanceUntilIdle()
        assertEquals(0, repository.clearCalls)

        viewModel.onCardDiscovered { awaitCancellation() }
        runCurrent()
        viewModel.onEvent(ReaderEvent.ClearHistoryClick)
        assertEquals(HistoryClearState.Hidden, viewModel.uiStateFlow.value.historyClearState)
        assertEquals(0, repository.clearCalls)
    }

    @Test
    fun `dialog and pending clear block scans and repeated confirmation`() = runTest {
        repository.records.value = listOf(ScanRecord("old", 1000L, 500))
        repository.clearResult = CompletableDeferred()
        advanceUntilIdle()
        var reads = 0

        viewModel.onEvent(ReaderEvent.ClearHistoryClick)
        viewModel.onCardDiscovered { reads++; 200 }
        viewModel.onEvent(ReaderEvent.ConfirmClearHistoryClick)
        viewModel.onEvent(ReaderEvent.ConfirmClearHistoryClick)
        viewModel.onEvent(ReaderEvent.DismissClearHistoryClick)
        viewModel.onCardDiscovered { reads++; 200 }
        runCurrent()
        assertEquals(0, reads)
        assertEquals(1, repository.clearCalls)
        assertEquals(HistoryClearState.Clearing, viewModel.uiStateFlow.value.historyClearState)

        repository.clearResult!!.complete(Unit)
        advanceUntilIdle()
        viewModel.onCardDiscovered { reads++; 200 }
        advanceUntilIdle()
        assertEquals(1, reads)
        assertEquals(1, repository.records.value.size)
        assertEquals(200, repository.records.value.single().balanceYen)
    }

    @Test
    fun `failed clear keeps history and allows retry`() = runTest {
        val previous = ScanRecord("old", 1000L, 500)
        repository.records.value = listOf(previous)
        repository.failClears = true
        advanceUntilIdle()
        viewModel.onEvent(ReaderEvent.ClearHistoryClick)
        viewModel.onEvent(ReaderEvent.ConfirmClearHistoryClick)
        advanceUntilIdle()

        assertEquals(HistoryClearState.Failed, viewModel.uiStateFlow.value.historyClearState)
        assertEquals(listOf(previous), viewModel.uiStateFlow.value.history)
        repository.failClears = false
        viewModel.onEvent(ReaderEvent.ConfirmClearHistoryClick)
        advanceUntilIdle()
        assertEquals(HistoryClearState.Hidden, viewModel.uiStateFlow.value.historyClearState)
        assertTrue(repository.records.value.isEmpty())
        assertEquals(2, repository.clearCalls)
    }

    @Test
    fun `transient history read failure resubscribes and delivers later changes`() = runTest {
        var subscriptions = 0
        val records = MutableStateFlow(listOf(ScanRecord("old", 1, 100)))
        val recoveringRepository = object : ScanHistoryRepository {
            override val historyFlow: Flow<List<ScanRecord>> = flow {
                if (++subscriptions == 1) throw IOException()
                records.collect { emit(it) }
            }
            override suspend fun add(record: ScanRecord) = Unit
            override suspend fun clear() = Unit
        }
        val model = ReaderViewModel(recoveringRepository, clock)
        store.put("recovering", model)
        advanceUntilIdle()
        assertEquals(2, subscriptions)
        assertEquals(records.value, model.uiStateFlow.value.history)
        records.value = listOf(ScanRecord("new", 2, 200))
        runCurrent()
        assertEquals(records.value, model.uiStateFlow.value.history)
        assertFalse(model.uiStateFlow.value.historyUnavailable)
    }

    @Test
    fun `history can be retried after automatic retries are exhausted`() = runTest {
        var isFailing = true
        val previous = ScanRecord("old", 1, 100)
        val recoveringRepository = object : ScanHistoryRepository {
            override val historyFlow: Flow<List<ScanRecord>> = flow {
                if (isFailing) throw IOException()
                emit(listOf(previous))
            }
            override suspend fun add(record: ScanRecord) = Unit
            override suspend fun clear() = Unit
        }
        val model = ReaderViewModel(recoveringRepository, clock)
        store.put("manual-retry", model)
        advanceUntilIdle()
        assertTrue(model.uiStateFlow.value.historyUnavailable)
        isFailing = false
        model.onEvent(ReaderEvent.RetryHistoryClick)
        advanceUntilIdle()
        assertEquals(listOf(previous), model.uiStateFlow.value.history)
        assertFalse(model.uiStateFlow.value.historyUnavailable)
    }

    @Test
    fun `late completion of a cancelled scan cannot extend the current cooldown`() = runTest {
        val release = CompletableDeferred<Unit>()
        viewModel.onCardDiscovered {
            withContext(NonCancellable) { release.await() }
            999
        }
        runCurrent()
        viewModel.cancelScan()
        monotonicTimeMillis = 5000L
        viewModel.onCardDiscovered { 100 }
        runCurrent()
        monotonicTimeMillis = 7000L
        release.complete(Unit)
        runCurrent()
        monotonicTimeMillis = 8000L
        viewModel.onCardDiscovered { 200 }
        advanceUntilIdle()
        assertEquals(listOf(200, 100), repository.records.value.map { it.balanceYen })
    }

    private class FakeHistoryRepository : ScanHistoryRepository {
        val records = MutableStateFlow<List<ScanRecord>>(emptyList())
        override val historyFlow = records
        var failWrites = false
        var failClears = false
        var clearCalls = 0
        var clearResult: CompletableDeferred<Unit>? = null
        override suspend fun add(record: ScanRecord) {
            if (failWrites) throw IOException()
            records.value = listOf(record) + records.value
        }
        override suspend fun clear() {
            clearCalls++
            clearResult?.await()
            if (failClears) throw IOException()
            records.value = emptyList()
        }
    }
}
