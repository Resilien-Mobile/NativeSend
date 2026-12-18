package com.baidaidai.nativesend.data.transfer.network

import android.net.Uri
import java.io.OutputStream

/**
 * 已创建的接收目标；写入并校验成功后提交，失败时删除未完成文件。
 *
 * @property destinationUri 提交成功后可供通知和文件打开操作使用的地址。
 * @property outputStream 由接收流程关闭的文件输出流。
 * @property commitReceivedFile 将完整文件发布到目标目录，MediaStore 目标会解除 pending 标记。
 * @property deleteIncompleteFile 删除未完成目标，供接收失败或校验失败时回滚。
 */
internal class ReceivedFileDestination(
    val destinationUri: Uri,
    val outputStream: OutputStream,
    val commitReceivedFile: () -> Unit,
    val deleteIncompleteFile: () -> Unit,
)
