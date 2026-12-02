package com.example.youricreader.data

import androidx.compose.runtime.Immutable

@Immutable
data class ScanRecord(
    val id: String,
    val scannedAtMillis: Long,
    val balanceYen: Int,
)
