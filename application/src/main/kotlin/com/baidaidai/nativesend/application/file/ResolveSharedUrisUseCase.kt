package com.baidaidai.nativesend.application.file

import com.baidaidai.nativesend.domain.file.error.FileError
import com.baidaidai.nativesend.domain.file.gateway.FileGateway
import com.baidaidai.nativesend.domain.transfer.model.FileSelectionResult
import com.github.michaelbull.result.Result
import javax.inject.Inject

class ResolveSharedUrisUseCase @Inject constructor(
    private val fileGateway: FileGateway,
) {
    suspend operator fun invoke(sharedUris: List<String>): Result<FileSelectionResult, FileError> =
        fileGateway.resolveSharedUris(sharedUris = sharedUris)
}
