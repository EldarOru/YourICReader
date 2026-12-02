package com.example.youricreader.data

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** Retains valid records from older or partially damaged history, preserving their order. */
internal object ScanHistoryCodec {
    const val MAX_RECORDS = 100

    fun decode(raw: String?): List<ScanRecord> {
        if (raw == null) return emptyList()
        val array = try {
            JSONArray(raw)
        } catch (_: JSONException) {
            return emptyList()
        }
        return (0 until array.length())
            .mapNotNull { index ->
                try {
                    val item = array.getJSONObject(index)
                    ScanRecord(
                        id = item.getString("id"),
                        scannedAtMillis = item.getLong("scannedAtMillis"),
                        balanceYen = item.getInt("balanceYen"),
                    ).takeIf {
                        it.id.isNotBlank() && it.balanceYen in 0..65_535 && it.scannedAtMillis >= 0
                    }
                } catch (_: JSONException) {
                    null
                }
            }
            .distinctBy { it.id }
            .take(MAX_RECORDS)
    }

    fun encode(records: List<ScanRecord>): String = JSONArray().apply {
        records.forEach { scan ->
            put(JSONObject().apply {
                put("id", scan.id)
                put("scannedAtMillis", scan.scannedAtMillis)
                put("balanceYen", scan.balanceYen)
            })
        }
    }.toString()
}
