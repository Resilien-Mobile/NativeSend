package com.baidaidai.nativesend.ui.uistate

import com.baidaidai.nativesend.domain.peer.model.Peer

interface HomeScreenActions {
    // 内容选择与发送
    fun pickFiles()
    fun pickMedia()
    fun addText(text: String)
    fun removeFile(id: String)
    fun clearSelection()
    fun send(
        peer: Peer,
        pin: String? = null,
    )
    fun selectPeer(peer: Peer)
    fun dismissSendPeer()
    // 设备发现与收发控制
    fun refresh()
    fun connect(address: String)
    fun respondToRequest(
        id: String,
        accept: Boolean,
    )
    fun cancelTransfer(id: String)
    fun requestNetworkPermission()
    // 页面交互与反馈
    fun showDialog(dialog: HomeScreenDialog)
    fun dismissDialog()
    fun dismissError()
    fun dismissMessage()
}
