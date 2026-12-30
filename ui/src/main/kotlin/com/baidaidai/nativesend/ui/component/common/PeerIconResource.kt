package com.baidaidai.nativesend.ui.component.common

import androidx.annotation.DrawableRes
import com.baidaidai.nativesend.domain.peer.model.Peer
import com.baidaidai.nativesend.ui.R

/**
 * 统一附近设备列表与收发确认面板的设备图标，不通过昵称猜测设备类型。
 *
 * `painterResource(id = resolvePeerIconResource(peer = peer))`
 *
 * @param peer 对端公告的设备信息。
 * @return 桌面和服务器使用电脑图标，其他设备沿用手机图标。
 */
@DrawableRes
fun resolvePeerIconResource(
    peer: Peer,
): Int = when (peer.deviceType) {

    "desktop", "server" -> {

        R.drawable.material_symbols_computer

    }
    else -> {

        R.drawable.material_symbols_smartphone

    }

}
