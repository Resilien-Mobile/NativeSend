package com.baidaidai.nativesend.ui.uistate

import com.baidaidai.nativesend.domain.peer.model.Peer

/** 中控页面和公共收发组件可调用的用户动作，平台请求交由根布局执行。 */
interface HomeScreenActions {

    // 内容选择与发送
    /** 请求根布局打开系统文件选择器，选择结果再交回中控解析。 */
    fun pickFiles()

    /** 请求根布局打开照片与视频选择器，沿用系统的临时读取授权。 */
    fun pickMedia()

    /**
     * 把整段文字转换为待发送内容，成功后关闭文字输入弹窗。
     *
     * @param characters 整段待分享文字，按 UTF-8 创建文本文件；必须包含非空白字符，原文内容保留。
     */
    fun addCharacters(
        characters: String
    )

    /**
     * 按 sharedFileId 从待发送列表移除一项，保留其他已选内容。
     *
     * @param sharedFileId 待发送项目的稳定标识；未找到时保留现有列表。
     */
    fun removeSelectedFile(
        sharedFileId: String
    )

    /** 清空本次待发送内容，供用户重新选择分享项目。 */
    fun clearSelectedFiles()

    /**
     * 读取当前已选内容并检查网络授权，关闭发送确认后启动发送用例，失败交给错误流。
     *
     * @param peer 本次接收设备，发送开始时使用当前已选文件的快照。
     * @param pin 接收端要求的 PIN；未启用 PIN 时传 null，页面只允许输入至多 12 位数字。
     */
    fun sendSelectedFiles(
        peer: Peer,
        pin: String? = null,
    )

    /**
     * 检查是否已有分享内容，再保存发送目标以显示发送确认弹窗。
     *
     * @param peer 用户点选的附近设备；已有分享内容时保存为确认弹窗的目标，否则发布缺少内容的错误。
     */
    fun selectSendPeer(
        peer: Peer
    )

    /** 清空本次发送目标，使发送确认弹窗退出。 */
    fun clearSelectedSendPeer()
    // 设备发现与收发控制
    /** 检查本地网络授权并刷新附近设备，短暂展示刷新中的交互状态。 */
    fun refreshNearbyPeers()

    /**
     * 使用用户输入的设备地址发起注册，成功发布连接提示，失败发布领域错误。
     *
     * @param peerAddress 用户输入的 IP 或 IP:端口，提交前去除首尾空白；格式与连接失败由注册用例校验并报告。
     */
    fun connectPeerByAddress(
        peerAddress: String
    )

    /**
     * 按 incomingRequestId 同意或拒绝当前接收申请，将用户选择交给接收用例。
     *
     * @param incomingRequestId 待审批接收申请的标识，用于将选择送回对应会话。
     * @param isAccepted 用户确认接收时传 true；拒绝或关闭接收弹窗时传 false。
     */
    fun respondToRequest(
        incomingRequestId: String,
        isAccepted: Boolean,
    )

    /**
     * 按 transferRecordId 请求中止对应传输，会话资源由传输层释放。
     *
     * @param transferRecordId 要中止的文件传输记录标识，由传输层定位并取消其所属会话。
     */
    fun cancelTransfer(
        transferRecordId: String
    )

    // 前台接收文字与链接
    /**
     * 复制待审批请求中已证明完整的文字，不替用户接受或拒绝该请求。
     *
     * @param incomingRequestId 当前待审批请求标识；过期请求不执行复制。
     * @param sharedFileId 请求中包含完整正文的文件标识，不复制本机文件 URI 或截断预览。
     */
    fun copyIncomingCharacters(
        incomingRequestId: String,
        sharedFileId: String,
    )

    /**
     * 复制当前接收完成弹窗中的完整文本，保持原文空白并保留弹窗。
     *
     * @param transferRecordId 当前弹窗所对应的已完成接收记录标识，避免旧回调复制下一条内容。
     */
    fun copyReceivedCharacters(
        transferRecordId: String,
    )

    /**
     * 请求根布局用系统查看入口打开已保存文本中的合法链接，不发起电话呼叫或自动跳转。
     *
     * @param transferRecordId 当前接收完成弹窗的记录标识；仅正文为单个受支持 URI 时执行。
     */
    fun openReceivedUri(
        transferRecordId: String,
    )

    /**
     * 清除当前接收完成文本并继续展示等待中的下一条，不删除已经保存的文件。
     *
     * @param transferRecordId 用户关闭的当前接收记录标识；过期关闭回调不会清除新文本。
     */
    fun clearReceivedCharacters(
        transferRecordId: String,
    )



    /** 发布一次本地网络授权请求，由根布局选择系统授权弹窗或应用设置入口。 */
    fun requestLocalNetworkPermission()
    // 页面交互与反馈
    /**
     * 仅切换当前页面对应的弹窗标记，保持互斥显示。
     *
     * @param dialog 用户请求打开的页面输入弹窗类型；对应标记设为 true，其余输入弹窗标记清空。
     */
    fun showDialog(
        dialog: HomeScreenDialog
    )

    /** 清除当前页面的输入弹窗标记，不影响独立的全局错误确认。 */
    fun dismissDialog()

    /** 在用户确认后向页面错误流发送 null，清除根布局持有的错误。 */
    fun clearError()

    /** 清空已展示的中控操作提示，避免重新进入组合时重复弹出 Snackbar。 */
    fun clearMessage()

}
