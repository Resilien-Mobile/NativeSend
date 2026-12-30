package com.baidaidai.nativesend.domain.peer.model

import java.util.Locale

// 公告型号中的平台标记
private val deviceModelWordSeparator = Regex(pattern = "[^a-z0-9]+")
private val appleDeviceModelPrefixes = listOf(
    "iphone",
    "ipad",
    "ipod",
    "macbook",
    "imac",
    "macmini",
    "macpro",
    "macstudio",
)
private val applePlatformModelWords = setOf(
    "apple",
    "ios",
    "ipados",
    "macos",
    "darwin",
    "mac",
    "osx",
)
private val linuxPlatformModelWords = setOf(
    "linux",
    "ubuntu",
    "debian",
    "fedora",
    "archlinux",
    "manjaro",
    "nixos",
    "opensuse",
    "linuxmint",
    "gentoo",
    "kali",
)

// 原版 LocalSend 的 Android 公告默认使用品牌，必须同时具备 mobile 类型才推断平台
private val androidMobileBrandModelWords = setOf(
    "acer",
    "alcatel",
    "amazon",
    "asus",
    "blackview",
    "doogee",
    "fairphone",
    "google",
    "honor",
    "huawei",
    "infinix",
    "itel",
    "lenovo",
    "lg",
    "meizu",
    "microsoft",
    "motorola",
    "nokia",
    "nothing",
    "nubia",
    "oneplus",
    "oppo",
    "pixel",
    "poco",
    "realme",
    "redmi",
    "samsung",
    "sharp",
    "sony",
    "tecno",
    "vivo",
    "xiaomi",
    "zte",
)

/**
 * 从标准设备型号和形态识别图标平台，不使用用户别名，也不将所有 mobile 设备一律视为 Android。
 *
 * 原版 LocalSend 的 Android 型号默认只有品牌，因此已知移动品牌需结合 mobile 类型判断；
 * 未提供足够平台信息时返回 Unknown，让表现层按手机、电脑等形态选择通用图标。
 *
 * @param deviceModel 对端标准 deviceModel 自由文本，支持 Apple 型号、明确系统标记和移动品牌。
 * @param deviceType 对端标准 deviceType 形态；mobile 仅为品牌推断提供上下文，本身不是操作系统。
 * @return 最匹配的平台图标分类；Apple 型号优先，无法辨别的平台为 Unknown，不影响传输授权。
 */
fun resolveDevicePlatform(
    deviceModel: String,
    deviceType: String,
): DevicePlatform {

    val normalizedDeviceModel = deviceModel
        .trim()
        .lowercase(Locale.ROOT)
    val deviceModelWords = normalizedDeviceModel
        .split(regex = deviceModelWordSeparator)
        .filter { modelWord ->

            modelWord.isNotEmpty()

        }
    return when {

        appleDeviceModelPrefixes.any { appleModelPrefix ->

            normalizedDeviceModel.startsWith(prefix = appleModelPrefix)

        } || deviceModelWords.any { modelWord ->

            modelWord in applePlatformModelWords

        } || normalizedDeviceModel == "os x" -> {

            DevicePlatform.Apple

        }
        normalizedDeviceModel.startsWith(prefix = "android") || "android" in deviceModelWords -> {

            DevicePlatform.Android

        }
        normalizedDeviceModel.startsWith(prefix = "windows") || "windows" in deviceModelWords -> {

            DevicePlatform.Windows

        }
        deviceModelWords.any { modelWord ->

            modelWord in linuxPlatformModelWords

        } -> {

            DevicePlatform.Linux

        }
        deviceType
            .trim()
            .equals(other = "mobile", ignoreCase = true) && deviceModelWords.any { modelWord ->

            modelWord in androidMobileBrandModelWords

        } -> {

            DevicePlatform.Android

        }
        else -> {

            DevicePlatform.Unknown

        }

    }

}
