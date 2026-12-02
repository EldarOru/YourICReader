package com.example.youricreader.time

/** Separates elapsed-time cooldowns from wall-clock timestamps saved in history. */
interface ReaderClock {
    fun monotonicTimeMillis(): Long
    fun currentTimeMillis(): Long
}
