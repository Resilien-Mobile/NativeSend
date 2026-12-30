package com.baidaidai.nativesend.ui.uistate

import com.baidaidai.nativesend.domain.peer.model.Peer
import com.baidaidai.nativesend.domain.transfer.model.Direction
import com.baidaidai.nativesend.domain.transfer.model.IncomingRequest
import com.baidaidai.nativesend.domain.transfer.model.SharedFile
import kotlin.time.TimeMark

/**
 * 收发面板只保留本次确认的清单和批次生命周期，逐文件进度由传输记录提供。
 *
 * @property direction 本次传输相对于本机的方向。
 * @property peer 接收方或发起本次申请的发送方。
 * @property sharedFiles 本次会话的清单快照，后续变更不影响当前批次。
 * @property isTransferring 用户确认后至本批次结束期间为 true，防止误关闭和重复提交。
 * @property sessionId 引擎登记的本地批次标识，登记前为空。
 * @property completedAt 仅在整批成功后记录的单调时刻，供界面重建后继续计算收起时间。
 */
data class TransferSheetState(
    val direction: Direction,
    val peer: Peer,
    val sharedFiles: List<SharedFile>,
    val isTransferring: Boolean = false,
    val sessionId: String? = null,
    val completedAt: TimeMark? = null,
) {

    /**
     * 让待审批和已接受的面板使用同一来件标识，避免将其他批次的进度计入当前清单。
     *
     * @param incomingRequest 接收引擎发布的申请。
     * @param isTransferring 本机用户是否已在面板上接受该批次。
     */
    constructor(
        incomingRequest: IncomingRequest,
        isTransferring: Boolean,
    ) : this(
        direction = Direction.Receive,
        peer = incomingRequest.peer,
        sharedFiles = incomingRequest.files,
        isTransferring = isTransferring,
        sessionId = incomingRequest.id,
    )

    val canDismiss: Boolean
        get() = completedAt != null || (direction == Direction.Send && !isTransferring)

    val totalBytes = sharedFiles.sumOf { sharedFile -> sharedFile.size }

}
