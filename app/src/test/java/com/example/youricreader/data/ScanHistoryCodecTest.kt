package com.example.youricreader.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScanHistoryCodecTest {
    @Test
    fun `existing history format remains readable`() {
        val raw = """[{"id":"old","scannedAtMillis":1234,"balanceYen":2380}]"""
        val records = listOf(ScanRecord("old", 1234, 2380))
        assertEquals(records, ScanHistoryCodec.decode(raw))
        assertEquals(records, ScanHistoryCodec.decode(ScanHistoryCodec.encode(records)))
    }

    @Test
    fun `damaged record does not discard valid records or expose duplicate list keys`() {
        val raw = """[
            {"id":"a","scannedAtMillis":1,"balanceYen":100},
            {"id":"broken"},
            {"id":"a","scannedAtMillis":2,"balanceYen":200},
            {"id":"negative","scannedAtMillis":3,"balanceYen":-1},
            {"id":"b","scannedAtMillis":4,"balanceYen":0}
        ]"""
        assertEquals(listOf(ScanRecord("a", 1, 100), ScanRecord("b", 4, 0)), ScanHistoryCodec.decode(raw))
    }

    @Test
    fun `malformed history permits the next scan to start fresh`() {
        val recovered = ScanHistoryCodec.decode("[damaged")
        assertTrue(recovered.isEmpty())
        val scan = ScanRecord("new", 1, 200)
        assertEquals(listOf(scan), ScanHistoryCodec.decode(ScanHistoryCodec.encode(listOf(scan) + recovered)))
    }
}
