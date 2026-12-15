package com.baidaidai.nativesend.domain.peer.model

data class Peer(
    val fingerprint: String,
    val alias: String,
    val ip: String,
    val port: Int = 53317,
    val protocol: String = "https",
    val deviceModel: String = "",
    val deviceType: String = "mobile",
    val lastSeen: Long = System.currentTimeMillis(),
) {
    val id: String get() = fingerprint.ifBlank { "$ip:$port" }
}
