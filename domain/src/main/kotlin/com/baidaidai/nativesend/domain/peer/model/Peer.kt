package com.baidaidai.nativesend.domain.peer.model

import com.baidaidai.nativesend.domain.setting.model.DEFAULT_LISTEN_PORT

/**
 * 附近设备的协议标识、可连接地址与发现信息。
 *
 * @property fingerprint 对端在 HTTP 公告中提供的随机标识，仅用于去重，不作为身份凭证。
 * @property alias 对端公布的用户可见设备名称。
 * @property ip 对端当前可连接的局域网地址，不包含协议和端口。
 * @property port 对端 LocalSend 服务端口，未明确提供时使用协议默认端口。
 * @property deviceModel 对端公告的设备型号，可为空；用于界面型号展示及平台图标识别，不参与身份校验。
 * @property deviceType 对端公告的设备类别，供选择设备图标使用。
 * @property lastSeen 最近一次发现该设备时的 Unix 毫秒时间，用于清理过期设备。
 */
data class Peer(
    val fingerprint: String,
    val alias: String,
    val ip: String,
    val port: Int = DEFAULT_LISTEN_PORT,
    val deviceModel: String = "",
    val deviceType: String = "mobile",
    val lastSeen: Long = System.currentTimeMillis(),
) {

    // 稳定连接标识
    /** 优先使用公告标识区分设备，未完成身份交换时按地址和端口识别。 */
    val id: String get() = fingerprint.ifBlank {

        "$ip:$port"

    }

    // 平台图标分类
    /** 依据公告型号及形态提供平台图标；未知型号保持 Unknown，不按用户别名猜测操作系统。 */
    val devicePlatform: DevicePlatform
        get() = resolveDevicePlatform(
            deviceModel = deviceModel,
            deviceType = deviceType,
        )

}
