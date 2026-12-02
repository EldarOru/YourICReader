package com.example.youricreader.nfc

fun interface BalanceReader {
    suspend fun readBalanceYen(): Int
}

enum class CardReadError {
    UnsupportedCard,
    CardRemoved,
    InvalidResponse,
    ConnectionFailed,
}

class CardReadException(val error: CardReadError, cause: Throwable? = null) :
    Exception(error.name, cause)
