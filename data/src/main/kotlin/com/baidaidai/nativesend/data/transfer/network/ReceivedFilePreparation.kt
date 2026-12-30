package com.baidaidai.nativesend.data.transfer.network

import com.baidaidai.nativesend.core.result.catchingResult
import com.github.michaelbull.result.onErr
import java.io.OutputStream

/** 跟踪一次接收目标创建中已获得的资源，创建失败时统一关闭并回滚。 */
internal class ReceivedFilePreparation {

    // 创建阶段已取得的资源
    private var preparedOutputStream: OutputStream? = null
    private var deletePreparedFile: (() -> Unit)? = null

    // 创建中资源登记
    /**
     * 登记已打开的输出流；之后若创建流程失败，该流会被关闭。
     *
     * @param outputStream 目标创建过程中刚打开的输出流，登记后若后续创建失败会尝试关闭；成功后的关闭由写入器负责。
     */
    fun registerOutputStream(
        outputStream: OutputStream
    ) {

        preparedOutputStream = outputStream

    }

    /**
     * 登记已创建文件的回滚操作，覆盖文档树、MediaStore 和应用目录三类目标。
     *
     * @param deleteIncompleteFile 删除已分配目标的回滚动作，需覆盖已创建但尚未写完的文件；动作失败由清理边界附加原始原因。
     */
    fun registerIncompleteFileDeletion(
        deleteIncompleteFile: () -> Unit
    ) {

        deletePreparedFile = deleteIncompleteFile

    }

    // 创建失败资源回滚
    /**
     * 关闭输出流并删除未完成文件；清理失败附加到原始失败而不会覆盖其原因。
     *
     * @param failureCause 创建目标最初的失败，关闭输出和删除文件时发生的不同异常将作为 suppressed 保留在此原因上。
     */
    fun cleanupAfterFailure(
        failureCause: Throwable
    ) {

        preserveCleanupFailure(failureCause = failureCause) {

            preparedOutputStream?.close()

        }
        preserveCleanupFailure(failureCause = failureCause) {

            deletePreparedFile?.invoke()

        }

    }

    /**
     * 执行一项清理并将次要异常记录为 suppressed，使调用方仍能得到原始领域错误。
     *
     * @param failureCause 需要保留的主要异常，清理失败不能替代它。
     * @param cleanupResource 单项关闭或删除动作，无论失败与否均在 Result 边界结束，失败作为 suppressed 附加。
     */
    private fun preserveCleanupFailure(
        failureCause: Throwable,
        cleanupResource: () -> Unit,
    ) {

        catchingResult(mapError = { cleanupError ->

            cleanupError

        }) {

            cleanupResource()

        }
            .onErr { cleanupError ->

                if (cleanupError !== failureCause) failureCause.addSuppressed(cleanupError)

            }

    }

}
