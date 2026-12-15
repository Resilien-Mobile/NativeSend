package com.baidaidai.nativesend.data.transfer.repository

import com.baidaidai.nativesend.data.datastore.NativeSendPreferencesDataStore
import com.baidaidai.nativesend.domain.transfer.model.TransferRecord
import com.baidaidai.nativesend.domain.transfer.repository.TransferHistoryRepository
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TransferHistoryRepositoryImpl @Inject constructor(
    private val preferencesDataStore: NativeSendPreferencesDataStore,
) : TransferHistoryRepository {
    override fun observeTransfers() = preferencesDataStore.observeTransfers()

    override suspend fun syncTransfers(records: List<TransferRecord>) =
        preferencesDataStore.syncTransfers(records = records)
}
