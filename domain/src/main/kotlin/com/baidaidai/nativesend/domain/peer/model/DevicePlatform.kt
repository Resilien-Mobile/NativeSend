package com.baidaidai.nativesend.domain.peer.model

/** 根据对端公告型号识别的界面平台标识；只用于设备图标，不参与连接身份或授权校验。 */
enum class DevicePlatform {

    Apple,
    Android,
    Windows,
    Linux,
    Unknown,

}
