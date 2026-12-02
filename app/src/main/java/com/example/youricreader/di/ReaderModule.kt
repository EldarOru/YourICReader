package com.example.youricreader.di

import com.example.youricreader.data.LocalScanHistoryRepository
import com.example.youricreader.data.ScanHistoryRepository
import com.example.youricreader.time.ReaderClock
import com.example.youricreader.time.SystemReaderClock
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
internal abstract class ReaderModule {
    @Binds
    @Singleton
    abstract fun bindScanHistoryRepository(implementation: LocalScanHistoryRepository): ScanHistoryRepository

    @Binds
    @Singleton
    abstract fun bindReaderClock(implementation: SystemReaderClock): ReaderClock
}
