package com.baidaidai.nativesend.data.transfer.network

import io.ktor.http.ContentType

// 设备发现
const val LOCAL_SEND_DISCOVERY_PORT = 53317
const val LOCAL_SEND_MULTICAST_ADDRESS = "224.0.0.167"
const val LOCAL_SEND_DISCOVERY_INTERVAL_MILLIS = 30_000L
const val LOCAL_SEND_PEER_EXPIRATION_MILLIS = 180_000L

// 文件协商与接收
const val LOCAL_SEND_METADATA_MAX_BYTES = 1_048_576
const val LOCAL_SEND_INLINE_CHARACTERS_MAX_BYTES = 16_384
const val LOCAL_SEND_APPROVAL_TIMEOUT_MILLIS = 60_000L
const val LOCAL_SEND_RECEIVING_SESSION_EXPIRATION_MILLIS = 300_000L
val localSendJsonContentType = ContentType.parse(value = "application/json; charset=utf-8")
