package com.baidaidai.nativesend.ui.uistate

import com.baidaidai.nativesend.domain.peer.model.Peer

interface HomeScreenActions {
    // 内容选择与发送
    fun pickFiles()
    fun pickMedia()
    fun addCharacters(characters: String)
    fun removeSelectedFile(id: String)
    fun clearSelectedFiles()
    fun send(
        peer: Peer,
        pin: String? = null,
    )
    fun selectPeer(peer: Peer)
    fun clearSelectedSendPeer()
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
    fun clearError()
    fun clearMessage()
}
