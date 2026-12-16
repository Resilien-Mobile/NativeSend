package com.baidaidai.nativesend.application.file

import com.baidaidai.nativesend.domain.file.error.FileError
import com.baidaidai.nativesend.domain.file.gateway.FileGateway
import com.baidaidai.nativesend.domain.transfer.model.FileSelectionResult
import com.github.michaelbull.result.Result
import javax.inject.Inject

class PrepareSharedFilesUseCase @Inject constructor(
    private val gateway: FileGateway,
) {
    suspend operator fun invoke(uris: List<String>): Result<FileSelectionResult, FileError> =
        gateway.prepareSharedFiles(uris = uris)
}
