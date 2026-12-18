package com.baidaidai.nativesend.domain.transfer.model

/** 单个文件从等待、传输到完成或终止的生命周期状态。 */
enum class TransferStatus {

    Waiting,
    Transferring,
    Completed,
    Rejected,
    Cancelled,
    Failed,

}
