package com.baidaidai.nativesend.domain.transfer.model

/** 单个文件从等待、传输到完成或终止的生命周期状态。 */
enum class TransferStatus {

    Waiting,
    Transferring,
    Completed,
    Rejected,
    Cancelled,
    Failed;

    /**
     * 等待审批或正在传输的记录仍可取消，也会阻止监听端口变更。
     *
     * @return 记录尚未进入完成、拒绝、取消或失败状态时为 true。
     */
    fun isTransferActive(): Boolean = this == Waiting || this == Transferring

}
