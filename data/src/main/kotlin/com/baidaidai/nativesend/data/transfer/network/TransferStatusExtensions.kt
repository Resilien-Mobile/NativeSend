package com.baidaidai.nativesend.data.transfer.network

import com.baidaidai.nativesend.domain.transfer.model.TransferStatus

/**
 * 判断记录是否仍可被批次失败、取消或引擎停止更新为最终状态。
 *
 * @receiver 要判断是否仍在处理的单文件状态，不修改原记录。
 * @return Waiting 或 Transferring 时为 true，已完成、拒绝、取消和失败等结束状态为 false。
 */
fun TransferStatus.isTransferActive(): Boolean = this == TransferStatus.Waiting || this == TransferStatus.Transferring
