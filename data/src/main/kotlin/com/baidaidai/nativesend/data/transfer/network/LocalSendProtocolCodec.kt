package com.baidaidai.nativesend.data.transfer.network

import android.os.Build
import com.baidaidai.nativesend.domain.peer.model.Peer
import com.baidaidai.nativesend.domain.setting.model.AppSettings
import com.baidaidai.nativesend.domain.setting.model.DEFAULT_LISTEN_PORT
import com.baidaidai.nativesend.domain.transfer.model.SharedFile
import io.ktor.http.URLBuilder
import io.ktor.http.URLProtocol
import io.ktor.http.Url
import io.ktor.http.encodedPath
import org.json.JSONObject

/**
 * 编解码 LocalSend 的设备信息、文件清单和响应，不持有网络连接或传输会话。
 *
 * @param loadAppSettings 每次编码本机设备信息时读取最新别名与监听端口，避免持有过期配置。
 * @param loadLocalDeviceFingerprint 读取当前安装的随机设备标识，供公告、注册及发送协商共用。
 */
internal class LocalSendProtocolCodec(
    private val loadAppSettings: () -> AppSettings,
    private val loadLocalDeviceFingerprint: () -> String,
) {

    // 设备身份编解码与路由
    /**
     * 根据最新偏好生成本机公告及协商请求使用的设备信息。
     *
     * @return 含当前别名、带 Android 标记的设备型号、本机标识、监听端口及 HTTP 声明的标准 LocalSend 2.2 设备 JSON。
     */
    fun createLocalDeviceInfo(): JSONObject {

        val appSettings = loadAppSettings()
        return JSONObject()
            .put(
                "alias",
                appSettings.alias,
            )
            .put(
                "version",
                "2.2",
            )
            .put(
                "deviceModel",
                "Android ${Build.MODEL}",
            )
            .put(
                "deviceType",
                "mobile",
            )
            .put(
                "fingerprint",
                loadLocalDeviceFingerprint(),
            )
            .put(
                "port",
                appSettings.port,
            )
            .put(
                "protocol",
                URLProtocol.HTTP.name,
            )
            .put(
                "download",
                false,
            )

    }

    /**
     * 对尚未通过组播或注册确认的设备执行严格校验，防止同端口其他服务被列为发送目标。
     * LocalSend 的 info 响应可以省略端口和协议。
     *
     * @param deviceInfo 由候选设备返回的设备信息。
     * @return 是否包含 LocalSend v2 的版本号、非空昵称和设备标识。
     */
    fun isLocalSendDeviceInfo(
        deviceInfo: JSONObject,
    ): Boolean {

        val version = deviceInfo.opt("version") as? String ?: return false
        val alias = deviceInfo.opt("alias") as? String ?: return false
        val fingerprint = deviceInfo.opt("fingerprint") as? String ?: return false
        return version.startsWith(prefix = "2.") &&
            alias.isNotBlank() && alias.length <= 120 &&
            fingerprint.isNotBlank() && fingerprint.length <= 256

    }

    /**
     * 检查公告或响应能否用于本版的 HTTP 请求。缺省协议沿用 HTTP，不改写显式声明的其他协议。
     *
     * @param deviceInfo 待解析的 LocalSend 设备元数据。
     * @return 可以在明文模式访问该设备时为 true。
     */
    fun supportsHttp(
        deviceInfo: JSONObject,
    ): Boolean = deviceInfo
        .optString("protocol", URLProtocol.HTTP.name)
        .equals(other = URLProtocol.HTTP.name, ignoreCase = true)

    /**
     * 解析远端设备字段，并以实际连接地址覆盖报文中的网络来源。
     *
     * @param deviceInfo 对端公告、info 或 register 返回的 JSON，字段缺失时采用协议默认值并限制文本长度。
     * @param remoteIpAddress UDP 或 HTTP 连接的实际来源地址，覆盖远端 JSON 中不可信的地址。
     * @param defaultPort JSON 未声明端口时的回退端口，最终端口须在 1 至 65535 范围内。
     * @return 解析后的设备信息。作为回传目标前还需检查 [supportsHttp]，端口无效时由调用边界处理。
     */
    fun decodePeerInfo(
        deviceInfo: JSONObject,
        remoteIpAddress: String,
        defaultPort: Int = DEFAULT_LISTEN_PORT,
    ): Peer {

        val port = deviceInfo.optInt(
            "port",
            defaultPort,
        )
        require(port in 1..65535) {

            "端口无效"

        }
        return Peer(
            fingerprint = deviceInfo
                .optString("fingerprint")
                .take(n = 256),
            alias = deviceInfo
                .optString(
                    "alias",
                    remoteIpAddress,
                )
                .take(n = 120),
            ip = remoteIpAddress,
            port = port,
            deviceModel = deviceInfo
                .optString("deviceModel")
                .take(n = 120),
            deviceType = deviceInfo
                .optString(
                    "deviceType",
                    "mobile",
                )
                .take(n = 32),
        )

    }

    /**
     * 为指定设备构造协议路由，使用 URLBuilder 保留 IPv6 与参数编码规则。
     *
     * @param targetPeer 目标主机和 HTTP 监听端口，支持由 URLBuilder 编码的 IPv6 地址。
     * @param routeName LocalSend v2 下的受控路由名称，例如 register、prepare-upload 或 upload，不含查询参数。
     * @return 指向目标设备 /api/localsend/v2/ 对应接口的 URL，尚不发起连接。
     */
    fun createPeerRouteUrl(
        targetPeer: Peer,
        routeName: String,
    ): Url = URLBuilder()
        .apply {

            protocol = URLProtocol.HTTP
            host = targetPeer.ip
            port = targetPeer.port
            encodedPath = "/api/localsend/v2/$routeName"

        }
        .build()

    // 发送文件元数据
    /**
     * 只编码文件元数据；较短文字作为预览附带，正文仍由上传请求发送。
     *
     * @param sharedFiles 已解析好大小和类型的发送清单，以文件 ID 为 JSON 键；16 KiB 以内文字会附带 preview。
     * @return 仅含名称、ID、大小、类型及可选文字预览的 files 对象，文件字节仍须通过上传接口发送。
     */
    fun createSharedFileMetadata(
        sharedFiles: List<SharedFile>
    ): JSONObject {

        val fileMetadata = JSONObject()
        sharedFiles.forEach { sharedFile ->

            val fileEntry = JSONObject()
                .put(
                    "id",
                    sharedFile.id,
                )
                .put(
                    "fileName",
                    sharedFile.name,
                )
                .put(
                    "size",
                    sharedFile.size,
                )
                .put(
                    "fileType",
                    sharedFile.mimeType,
                )
            sharedFile.text
                ?.takeIf {

                    it
                        .toByteArray(charset = Charsets.UTF_8)
                        .size <= LOCAL_SEND_INLINE_CHARACTERS_MAX_BYTES

                }
                ?.let { previewText ->

                    fileEntry.put(
                        "preview",
                        previewText,
                    )

                }
            fileMetadata.put(
                sharedFile.id,
                fileEntry,
            )

        }
        return fileMetadata

    }

    // 请求正文与查询参数读取
    /**
     * 读取已由 Ktor 解块的有限 JSON 正文，拒绝缺失长度、超限及不完整数据。
     *
     * @param httpRequest 尚未读取的元数据请求；须声明有效长度或使用无 Content-Length 的 chunked，累计正文最多 1 MiB。
     * @return 消费正文后得到的 UTF-8 JSON 对象；缺长度、短读、超限或非法 JSON 由路由边界转为错误响应。
     */
    fun readRequestJson(
        httpRequest: LocalSendHttpRequest
    ): JSONObject {

        val transferEncoding = httpRequest.headers["transfer-encoding"]
        val contentLengthHeader = httpRequest.headers["content-length"]
        val isChunked = transferEncoding.equals(
            other = "chunked",
            ignoreCase = true,
        ) && contentLengthHeader == null
        if (isChunked) {

            val outputBuffer = java.io.ByteArrayOutputStream()
            val readBuffer = ByteArray(size = 8192)
            while (true) {

                val readBytes = httpRequest.inputStream.read(readBuffer)
                if (readBytes < 0) break
                require(outputBuffer.size() + readBytes <= LOCAL_SEND_METADATA_MAX_BYTES) {

                    "请求过大或格式无效"

                }
                outputBuffer.write(
                    readBuffer,
                    0,
                    readBytes,
                )

            }
            return JSONObject(outputBuffer.toString("UTF-8"))

        }
        val contentLength = contentLengthHeader?.toLongOrNull() ?: throw IllegalArgumentException("缺少请求长度")
        require(contentLength in 1..LOCAL_SEND_METADATA_MAX_BYTES && transferEncoding == null) {

            "请求过大或格式无效"

        }
        val requestBytes = ByteArray(size = contentLength.toInt())
        var totalReadBytes = 0
        while (totalReadBytes < requestBytes.size) {

            val readBytes = httpRequest.inputStream.read(
                requestBytes,
                totalReadBytes,
                requestBytes.size - totalReadBytes,
            )
            require(readBytes > 0) {

                "请求内容不完整"

            }
            totalReadBytes += readBytes

        }
        return JSONObject(
            String(
                bytes = requestBytes,
                charset = Charsets.UTF_8,
            ),
        )

    }

    /**
     * 提取必须存在的查询参数，缺失时交由请求路由边界转换为 HTTP 400。
     *
     * @param httpRequest 已解析查询字符串的请求，读取参数首个值而不消费正文。
     * @param parameterName 协议要求存在且非空白的查询字段名。
     * @return 该字段首个非空白值；缺失或空白时由路由边界转换为 HTTP 400。
     */
    fun requireQueryParameter(
        httpRequest: LocalSendHttpRequest,
        parameterName: String,
    ): String = httpRequest.parameters[parameterName]
        ?.firstOrNull()
        ?.takeIf {

            it.isNotBlank()

        }
        ?: throw IllegalArgumentException("缺少参数 $parameterName")

    // 协议响应编码
    /**
     * 将协议对象编码为 JSON 响应，错误正文同样保留给对方读取。
     *
     * @param statusCode 对端应收到的 HTTP 状态码，由具体路由决定成功或拒绝语义。
     * @param responseBody 要序列化的 JSON 对象，缺省为空对象；不在此处消费文件或网络流。
     * @return 带 JSON MIME 类型和序列化正文的 HTTP 适配响应。
     */
    fun createJsonResponse(
        statusCode: Int,
        responseBody: JSONObject = JSONObject(),
    ): LocalSendHttpResponse = LocalSendHttpResponse(
        statusCode = statusCode,
        body = responseBody.toString(),
    )

    /**
     * 为预期拒绝或领域失败生成带说明的 JSON 响应。
     *
     * @param statusCode 拒绝或处理失败对应的 HTTP 状态码。
     * @param errorMessage 写入 message 字段并交给对端读取的具体原因。
     * @return 含 message 字段的 JSON 错误响应，状态码保持调用方指定值。
     */
    fun createErrorResponse(
        statusCode: Int,
        errorMessage: String,
    ): LocalSendHttpResponse = createJsonResponse(
        statusCode = statusCode,
        responseBody = JSONObject()
            .put(
                "message",
                errorMessage,
            ),
    )

}
