package com.baidaidai.nativesend.data.notification.gateway

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.LruCache
import androidx.annotation.DrawableRes
import com.baidaidai.nativesend.core.R
import com.baidaidai.nativesend.domain.peer.model.DevicePlatform
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

private const val DEVICE_AVATAR_SIZE_DP = 64
private const val DEVICE_AVATAR_CACHE_ENTRIES = 16

/**
 * 为接收审批与完成通知提供同一套平台图标，头像从本地矢量绘制并按资源和尺寸缓存。
 *
 * 平台资源读取与绘制失败由通知发布方的领域结果边界接管，不降级成错误的系统标识。
 *
 * @property context 应用级 Context，提供本地矢量资源及当前显示密度，不读取远端头像。
 */
@Singleton
class DeviceNotificationIcons @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    // 有限头像缓存，资源和尺寸共同标识一张位图
    private val deviceAvatarBitmaps = LruCache<String, Bitmap>(DEVICE_AVATAR_CACHE_ENTRIES)

    // 系统平台与未知设备的资源选择

    /**
     * 根据已识别系统选择品牌图标；无法确定系统时仅按协议设备类别选择通用轮廓。
     *
     * @param devicePlatform 从标准设备信息识别的系统，不根据用户昵称推断。
     * @param deviceType LocalSend 的手机、电脑、服务端或网页类别，仅用于未知平台兜底。
     * @return 可同时用于通知小图标及头像绘制的本地矢量资源标识。
     */
    @DrawableRes
    fun resolveDeviceIconResource(
        devicePlatform: DevicePlatform,
        deviceType: String,
    ): Int = when (devicePlatform) {

        DevicePlatform.Apple -> {

            R.drawable.ic_device_apple

        }
        DevicePlatform.Android -> {

            R.drawable.ic_device_android

        }
        DevicePlatform.Windows -> {

            R.drawable.ic_device_windows

        }
        DevicePlatform.Linux -> {

            R.drawable.ic_device_linux

        }
        DevicePlatform.Unknown -> {

            when (deviceType
                .trim()
                .lowercase(Locale.ROOT)) {

                "mobile", "tablet" -> {

                    R.drawable.ic_device_phone

                }
                "desktop", "server", "headless" -> {

                    R.drawable.ic_device_desktop

                }
                else -> {

                    R.drawable.ic_device_unknown

                }

            }

        }

    }

    // CallStyle 发送方头像与接收完成大图标

    /**
     * 把同一平台矢量绘制到浅色圆形底上，让黑色苹果、企鹅及彩色平台标识在亮暗通知中可见。
     *
     * @param devicePlatform 当前通知对应的发送平台；完成通知使用记录中保留的原平台。
     * @param deviceType 原协议设备类别，仅用于无法确定系统时选择手机或电脑等通用图标。
     * @return 按显示密度绘制并复用的头像位图；调用方不得修改或回收缓存位图。
     */
    fun createDeviceAvatar(
        devicePlatform: DevicePlatform,
        deviceType: String,
    ): Bitmap {

        val deviceIconResource = resolveDeviceIconResource(
            devicePlatform = devicePlatform,
            deviceType = deviceType,
        )
        val avatarSizePixels = (DEVICE_AVATAR_SIZE_DP * context.resources.displayMetrics.density)
            .roundToInt()
            .coerceIn(minimumValue = 64, maximumValue = 256)
        val avatarCacheKey = "$deviceIconResource:$avatarSizePixels"
        return synchronized(deviceAvatarBitmaps) {

            deviceAvatarBitmaps.get(avatarCacheKey)
                ?: drawDeviceAvatar(
                    deviceIconResource = deviceIconResource,
                    avatarSizePixels = avatarSizePixels,
                )
                    .also { deviceAvatar ->

                        deviceAvatarBitmaps.put(avatarCacheKey, deviceAvatar)

                    }

        }

    }

    /**
     * 通过 Android 原生矢量渲染器绘制一个头像，保留品牌路径与颜色，不依赖字体或 Emoji。
     *
     * @param deviceIconResource 已选择的平台或兜底矢量资源，必须存在于本地应用资源中。
     * @param avatarSizePixels 正方形位图边长，已经按显示密度约束在 64 至 256 像素。
     * @return 透明四角、浅色圆底及居中品牌图形的 ARGB 位图。
     */
    private fun drawDeviceAvatar(
        @DrawableRes deviceIconResource: Int,
        avatarSizePixels: Int,
    ): Bitmap {

        val deviceAvatar = Bitmap.createBitmap(avatarSizePixels, avatarSizePixels, Bitmap.Config.ARGB_8888)
        val avatarCanvas = Canvas(deviceAvatar)
        val backgroundPaint = Paint(Paint.ANTI_ALIAS_FLAG)
            .apply {

                color = Color.rgb(240, 242, 245)

            }
        val avatarCenter = avatarSizePixels / 2f
        avatarCanvas.drawCircle(avatarCenter, avatarCenter, avatarCenter, backgroundPaint)
        val deviceDrawable = requireNotNull(value = context.getDrawable(deviceIconResource)) {

            "无法读取设备通知图标"

        }
            .mutate()
        val iconPaddingPixels = (avatarSizePixels * 0.18f).roundToInt()
        deviceDrawable.setBounds(
            iconPaddingPixels,
            iconPaddingPixels,
            avatarSizePixels - iconPaddingPixels,
            avatarSizePixels - iconPaddingPixels,
        )
        deviceDrawable.draw(avatarCanvas)
        return deviceAvatar

    }

}
