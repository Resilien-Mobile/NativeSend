package com.baidaidai.nativesend.application.file

import com.baidaidai.nativesend.domain.file.gateway.FileGateway
import javax.inject.Inject

class PrepareSharedFilesUseCase @Inject constructor(
    private val gateway: FileGateway,
) {
    suspend operator fun invoke(uris: List<String>) = gateway.prepareSharedFiles(uris = uris)
}
