package com.example.youricreader.nfc

import android.nfc.Tag
import android.nfc.TagLostException
import android.nfc.tech.NfcF
import com.example.youricreader.coroutine.runSuspendCatching
import com.example.youricreader.di.IoDispatcher
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import java.io.IOException
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** Reads the public balance of a compatible Japanese transit card; does not authenticate its issuer. */
class TransitCardBalanceReader @AssistedInject constructor(
    @Assisted private val tag: Tag,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : BalanceReader {
    override suspend fun readBalanceYen(): Int {
        val technology = NfcF.get(tag)
            ?: throw CardReadException(CardReadError.UnsupportedCard)
        val context = currentCoroutineContext()
        return runSuspendCatching {
            readCancellable(resource = technology, dispatcher = ioDispatcher) {
                technology.connect()
                context.ensureActive()
                technology.timeout = READ_TIMEOUT.inWholeMilliseconds.toInt()
                val idm = TransitCardProtocol.parsePollingResponse(
                    technology.transceive(TransitCardProtocol.pollingCommand()),
                )
                context.ensureActive()
                TransitCardProtocol.parseBalanceResponse(
                    response = technology.transceive(TransitCardProtocol.balanceCommand(idm)),
                    idm = idm,
                )
            }
        }.getOrElse { error ->
            throw when (error) {
                is TagLostException, is SecurityException -> CardReadException(CardReadError.CardRemoved, error)
                is IOException -> CardReadException(CardReadError.ConnectionFailed, error)
                else -> error
            }
        }
    }

    @AssistedFactory
    interface Factory {
        fun create(tag: Tag): TransitCardBalanceReader
    }

    private companion object {
        val READ_TIMEOUT = 2.seconds
    }
}
