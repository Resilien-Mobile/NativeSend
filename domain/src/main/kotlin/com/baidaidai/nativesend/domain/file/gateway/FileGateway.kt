package com.baidaidai.nativesend.domain.file.gateway

import com.baidaidai.nativesend.domain.transfer.model.FileSelectionResult

interface FileGateway {
    suspend fun prepareSharedFiles(uris: List<String>): FileSelectionResult

    suspend fun cleanupExpiredSharedFiles()
}
