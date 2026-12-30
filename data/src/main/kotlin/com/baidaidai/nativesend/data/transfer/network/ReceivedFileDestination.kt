package com.baidaidai.nativesend.data.transfer.network

import android.net.Uri
import java.io.Closeable
import java.io.OutputStream

/**
 * 单次接收事务。创建后立即交给 use，输出流关闭、校验通过后调用 [commit]。
 * 未提交就退出作用域时自动删除该次分配的文件，包括请求协程取消和打开输出流失败。
 *
 * @property destinationUri 提交成功后可供通知和文件打开操作使用的地址。
 * @property openOutputStream 仅在事务内打开一次，调用者负责在提交前关闭输出流。
 * @param deleteIncompleteFile 删除未完成目标的操作，提交成功后不再调用。
 * @param publishReceivedFile 仅 MediaStore 目标需要在提交时解除 pending 标记。
 */
internal class ReceivedFileDestination(
    val destinationUri: Uri,
    val openOutputStream: () -> OutputStream,
    deleteIncompleteFile: () -> Unit,
    private val publishReceivedFile: () -> Unit = {},
) : Closeable {

    // 独占的回滚操作在提交或关闭后释放。
    private var rollback: (() -> Unit)? = deleteIncompleteFile

    /** 发布文件。平台提交失败时保留回滚操作，交给 use 关闭目标时执行。 */
    fun commit() {

        publishReceivedFile()
        rollback = null

    }

    /** 只删除尚未提交的目标，删除失败由 use 附加到原始异常。 */
    override fun close() {

        val deleteIncompleteFile = rollback ?: return
        rollback = null
        deleteIncompleteFile()

    }

}
