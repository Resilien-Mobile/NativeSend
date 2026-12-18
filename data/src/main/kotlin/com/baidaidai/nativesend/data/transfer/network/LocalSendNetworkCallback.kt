package com.baidaidai.nativesend.data.transfer.network

import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network

/**
 * 把系统网络变化交给发现组件合并重建，不在系统回调线程执行套接字读写。
 *
 * @param onNetworkChanged 通知发现组件合并重建的轻量回调，不在平台回调线程直接执行地址解析或阻塞组播 I/O。
 */
internal class LocalSendNetworkCallback(
    private val onNetworkChanged: () -> Unit,
) : ConnectivityManager.NetworkCallback() {

    /**
     * 新网络可用时请求重新解析地址并重建组播接口。
     *
     * @param network 新可用的系统网络，仅用作变化信号；实际地址和当前网络由发现组件延迟重新查询。
     */
    override fun onAvailable(
        network: Network
    ) {

        onNetworkChanged()

    }

    /**
     * 当前网络丢失时请求清除旧网段设备并重新建立发现连接。
     *
     * @param network 已丢失的系统网络，仅触发重新计算当前网络，不在此处直接释放或重建 Socket。
     */
    override fun onLost(
        network: Network
    ) {

        onNetworkChanged()

    }

    /**
     * 地址或路由属性变化时请求重新发现，具体合并延迟由发现组件控制。
     *
     * @param network 属性发生变化的网络，作为重新发现信号，不在此处切换连接。
     * @param linkProperties 平台提供的新链路属性，此处不缓存；发现组件合并事件后读取最新活动网络，避免使用过期属性。
     */
    override fun onLinkPropertiesChanged(
        network: Network,
        linkProperties: LinkProperties,
    ) {

        onNetworkChanged()

    }

}
