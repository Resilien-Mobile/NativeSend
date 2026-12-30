package com.baidaidai.nativesend.data.transfer.network

import android.content.Context
import android.net.DnsResolver
import android.os.Build
import android.os.CancellationSignal
import androidx.annotation.RequiresApi
import com.baidaidai.nativesend.core.result.catchingResult
import com.github.michaelbull.result.onErr
import java.net.Inet4Address
import java.net.InetAddress
import kotlin.coroutines.resume
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

private const val FAKE_IP_PROBE_DOMAIN = "www.baidu.com"
private const val DNS_QUERY_TIMEOUT_MILLIS = 2_500L

/**
 * 通过默认网络的系统 DNS 检测 Fake-IP，不绑定 Wi-Fi，也不向探测域名发起网页请求。
 *
 * @param context 用于 Android 17 及以上版本创建解析器的应用上下文。
 */
internal class FakeIpDnsDetector(
    private val context: Context,
) {

    private val dnsExecutor = Dispatchers.IO.asExecutor()

    /**
     * 仅在用户开启直连后由调用方按需触发。超时或解析失败时沿用默认路由。
     *
     * @return 仅当至少一个 IPv4 地址属于 198.18.0.0/15 时返回 true。
     * @throws kotlinx.coroutines.CancellationException 调用方取消检测时正常传播。
     */
    suspend fun isFakeIpDetected(): Boolean = withTimeoutOrNull(timeMillis = DNS_QUERY_TIMEOUT_MILLIS) {

        suspendCancellableCoroutine<Boolean> { continuation ->

            dnsExecutor.execute {

                if (!continuation.isActive) return@execute
                catchingResult(mapError = { it }) {

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {

                        queryIpv4Addresses(continuation = continuation)

                    } else {

                        // Android 9 的系统解析不可取消。超时后调用方立即返回，忽略迟到的结果。
                        val addresses = InetAddress.getAllByName(FAKE_IP_PROBE_DOMAIN)
                        continuation.resume(addresses.any(::isFakeIpAddress))

                    }

                }
                    .onErr { continuation.resume(false) }

            }

        }

    } ?: false

    /** Android 17 起使用应用上下文构造解析器，旧版本仅提供静态入口。 */
    @RequiresApi(Build.VERSION_CODES.Q)
    @Suppress("DEPRECATION")
    private fun getSystemDnsResolver(): DnsResolver =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.CINNAMON_BUN) {

            DnsResolver(context, null)

        } else {

            DnsResolver.getInstance()

        }

    /**
     * 从当前默认网络查询 A 记录，避免沿用切换网络前的缓存结果。
     *
     * @param continuation 接收本次判定，超时或取消时同步取消系统查询。
     */
    @RequiresApi(Build.VERSION_CODES.Q)
    private fun queryIpv4Addresses(
        continuation: CancellableContinuation<Boolean>,
    ) {

        val cancellationSignal = CancellationSignal()
        continuation.invokeOnCancellation { cancellationSignal.cancel() }
        getSystemDnsResolver()
            .query(
                null,
                FAKE_IP_PROBE_DOMAIN,
                DnsResolver.TYPE_A,
                DnsResolver.FLAG_NO_CACHE_LOOKUP or DnsResolver.FLAG_NO_CACHE_STORE,
                dnsExecutor,
                cancellationSignal,
                object : DnsResolver.Callback<List<InetAddress>> {

                    /** 只采信成功响应中的 IPv4 地址。 */
                    override fun onAnswer(
                        answer: List<InetAddress>,
                        rcode: Int,
                    ) {

                        continuation.resume(rcode == 0 && answer.any(::isFakeIpAddress))

                    }

                    /** 系统无可用网络或解析失败时不启用直连。 */
                    override fun onError(
                        error: DnsResolver.DnsException,
                    ) {

                        continuation.resume(false)

                    }

                },
            )

    }

    /** 按原始字节匹配 198.18.*.* 和 198.19.*.*，排除所有 IPv6 地址。 */
    private fun isFakeIpAddress(
        address: InetAddress,
    ): Boolean {

        if (address !is Inet4Address) return false
        val octets = address.address
        return octets[0] == 198.toByte() && octets[1].toInt() in 18..19

    }

}
