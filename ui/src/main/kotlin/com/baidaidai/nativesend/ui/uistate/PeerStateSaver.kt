package com.baidaidai.nativesend.ui.uistate

import androidx.compose.runtime.saveable.listSaver
import com.baidaidai.nativesend.domain.peer.model.Peer

/** Keeps a pending confirmation intact even if its peer leaves discovery during recreation. */
internal val PeerStateSaver = listSaver<Peer?, Any>(
    save = { peer ->
        if (peer == null) {
            emptyList()
        } else {
            listOf(
                peer.fingerprint,
                peer.alias,
                peer.ip,
                peer.port,
                peer.protocol,
                peer.deviceModel,
                peer.deviceType,
                peer.lastSeen,
            )
        }
    },
    restore = { values ->
        if (values.size != 8) {
            null
        } else {
            Peer(
                fingerprint = values[0] as String,
                alias = values[1] as String,
                ip = values[2] as String,
                port = (values[3] as Number).toInt(),
                protocol = values[4] as String,
                deviceModel = values[5] as String,
                deviceType = values[6] as String,
                lastSeen = (values[7] as Number).toLong(),
            )
        }
    },
)
