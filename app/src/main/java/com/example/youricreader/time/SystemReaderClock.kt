package com.example.youricreader.time

import javax.inject.Inject

class SystemReaderClock @Inject constructor() : ReaderClock {
    override fun monotonicTimeMillis(): Long = System.nanoTime() / 1_000_000
    override fun currentTimeMillis(): Long = System.currentTimeMillis()
}
