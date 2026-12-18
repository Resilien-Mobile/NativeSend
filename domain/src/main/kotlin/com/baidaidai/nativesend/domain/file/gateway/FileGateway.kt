package com.baidaidai.nativesend.domain.file.gateway

import com.baidaidai.nativesend.domain.file.error.FileError
import com.baidaidai.nativesend.domain.transfer.model.FileSelectionResult
import com.github.michaelbull.result.Result

interface FileGateway {
    suspend fun resolveSharedUris(sharedUris: List<String>): Result<FileSelectionResult, FileError>

    suspend fun cleanupExpiredSharedFiles(): Result<Unit, FileError>
}
