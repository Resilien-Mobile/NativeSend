package com.baidaidai.nativesend.domain.transfer.repository

import com.baidaidai.nativesend.domain.transfer.model.TransferRecord
import kotlinx.coroutines.flow.Flow

interface TransferHistoryRepository {
    fun observeTransfers(): Flow<List<TransferRecord>>

    suspend fun syncTransfers(records: List<TransferRecord>)
}
