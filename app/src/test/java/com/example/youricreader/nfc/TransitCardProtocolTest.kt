package com.example.youricreader.nfc

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class TransitCardProtocolTest {
    private val idm = byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8)

    @Test
    fun `requests public balance service block zero without encryption`() {
        assertArrayEquals(
            byteArrayOf(0x10, 0x06, 1, 2, 3, 4, 5, 6, 7, 8, 1, 0x8B.toByte(), 0, 1, 0x80.toByte(), 0),
            TransitCardProtocol.balanceCommand(idm),
        )
    }

    @Test
    fun `polls Suica system and uses the returned system-specific IDm`() {
        assertArrayEquals(byteArrayOf(6, 0, 0, 3, 0, 0), TransitCardProtocol.pollingCommand())
        assertArrayEquals(idm, TransitCardProtocol.parsePollingResponse(byteArrayOf(18, 1) + idm + ByteArray(8)))
    }

    @Test
    fun `reads unsigned little endian balance from attributes`() {
        assertEquals(2380, TransitCardProtocol.parseBalanceResponse(balanceResponse(2380), idm))
        assertEquals(20000, TransitCardProtocol.parseBalanceResponse(balanceResponse(20000), idm))
        assertEquals(255, TransitCardProtocol.parseBalanceResponse(balanceResponse(255), idm))
    }

    @Test
    fun `zero is a valid balance when the card reports success`() {
        assertEquals(0, TransitCardProtocol.parseBalanceResponse(balanceResponse(0), idm))
    }

    @Test
    fun `rejects refused service instead of displaying zero`() {
        val response = byteArrayOf(12, 7) + idm + byteArrayOf(1, 0xA1.toByte())
        assertError(CardReadError.UnsupportedCard) { TransitCardProtocol.parseBalanceResponse(response, idm) }
    }

    @Test
    fun `rejects truncated frames and inconsistent lengths`() {
        for (length in 0 until 29) {
            assertError(CardReadError.InvalidResponse) {
                TransitCardProtocol.parseBalanceResponse(balanceResponse(100).copyOf(length), idm)
            }
        }
        assertError(CardReadError.InvalidResponse) {
            TransitCardProtocol.parseBalanceResponse(balanceResponse(100).apply { this[0] = 28 }, idm)
        }
    }

    @Test
    fun `rejects wrong response command wrong card and wrong block count`() {
        for (index in listOf(1, 2, 12)) {
            assertError(CardReadError.InvalidResponse) {
                TransitCardProtocol.parseBalanceResponse(balanceResponse(100).apply { this[index] = 0 }, idm)
            }
        }
    }

    @Test
    fun `rejects malformed polling response`() {
        assertError(CardReadError.InvalidResponse) { TransitCardProtocol.parsePollingResponse(byteArrayOf()) }
        assertError(CardReadError.InvalidResponse) { TransitCardProtocol.parsePollingResponse(ByteArray(18)) }
    }

    private fun balanceResponse(balance: Int): ByteArray =
        (byteArrayOf(29, 7) + idm + byteArrayOf(0, 0, 1) + ByteArray(16)).apply {
            this[24] = balance.toByte()
            this[25] = (balance shr 8).toByte()
        }

    private fun assertError(expected: CardReadError, block: () -> Unit) {
        assertEquals(expected, assertThrows(CardReadException::class.java, block).error)
    }
}
