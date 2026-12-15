package com.baidaidai.nativesend.data.notification.gateway

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.baidaidai.nativesend.domain.notification.gateway.NotificationGateway
import com.baidaidai.nativesend.domain.transfer.model.Direction
import com.baidaidai.nativesend.domain.transfer.model.TransferRecord
import com.baidaidai.nativesend.domain.transfer.model.TransferStatus
import java.util.UUID
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NativeSendReceiveNotificationTest {
    private val context: Context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val manager: NotificationManager get() = context.getSystemService(NotificationManager::class.java)
    private lateinit var notifier: NotificationGatewayImpl
    private val ownTags = mutableSetOf<String>()

    @Before
    fun setUp() {
        if (Build.VERSION.SDK_INT >= 33) {
            InstrumentationRegistry.getInstrumentation().uiAutomation.grantRuntimePermission(
                context.packageName,
                Manifest.permission.POST_NOTIFICATIONS,
            )
        }
        notifier = NotificationGatewayImpl(context = context)
        assertTrue(
            "Enable notifications for the test app before running notification tests",
            notifier.canPostReceiveNotifications(),
        )
    }

    @After
    fun clearOnlyTheseTestNotifications() {
        ownTags.forEach {
            manager.cancel(
                it,
                1001,
            )
        }
    }

    @Test
    fun completedImageTextAndFileHaveSeparateAudibleNotifications() {
        listOf(
            "IMAGE/JPEG" to "收到图片",
            "text/plain; charset=UTF-8" to "收到文本",
            "application/pdf" to "收到文件",
        ).forEach {
                (
                    mime,
                    title,
                ),
            ->
            val record = incoming(mime = mime)
            assertTrue(notifier.postReceivedFileNotification(record = record))
            val notification = notificationFor(tag = record.id)
            assertEquals(
                NotificationGateway.RECEIVE_CHANNEL_ID,
                notification.channelId,
            )
            assertEquals(
                title,
                notification.extras.getCharSequence(Notification.EXTRA_TITLE).toString(),
            )
            assertEquals(
                "${record.fileName} · 来自 ${record.peerName}",
                notification.extras.getCharSequence(Notification.EXTRA_TEXT).toString(),
            )
            assertEquals(
                Notification.CATEGORY_STATUS,
                notification.category,
            )
            assertEquals(
                Notification.VISIBILITY_PRIVATE,
                notification.visibility,
            )
            assertTrue(notification.flags and Notification.FLAG_AUTO_CANCEL != 0)
            assertNotNull(notification.contentIntent)
        }
        val channel = manager.getNotificationChannel(NotificationGateway.RECEIVE_CHANNEL_ID)
        assertEquals(
            NotificationManager.IMPORTANCE_DEFAULT,
            channel.importance,
        )
        assertNotNull(channel.sound)
        assertTrue(channel.shouldVibrate())
    }

    @Test
    fun structuredTextMimeTypesAreRecognizedWithoutRelyingOnFileNames() {
        for (
        mime in listOf(
            "application/json",
            "APPLICATION/PROBLEM+JSON; charset=utf-8",
            "application/xml",
            "application/soap+xml",
            "text/csv",
        )
        ) {
            assertEquals(
                "收到文本",
                notifier.titleForMime(mimeType = mime),
            )
        }
        assertEquals(
            "收到图片",
            notifier.titleForMime(mimeType = "image/webp"),
        )
        assertEquals(
            "收到文件",
            notifier.titleForMime(mimeType = "application/octet-stream"),
        )
    }

    @Test
    fun separateFilesHaveDistinctTagsAndImmutableIdOnlyOpenIntents() {
        val first = incoming(mime = "text/plain")
        val second = incoming(mime = "text/plain")
        assertTrue(notifier.postReceivedFileNotification(record = first))
        assertTrue(notifier.postReceivedFileNotification(record = second))
        val firstNotification = notificationFor(tag = first.id)
        val secondNotification = notificationFor(tag = second.id)
        assertNotEquals(
            firstNotification.contentIntent,
            secondNotification.contentIntent,
        )
        if (Build.VERSION.SDK_INT >= 31) {
            assertTrue(firstNotification.contentIntent.isImmutable)
            assertTrue(secondNotification.contentIntent.isImmutable)
        }
        val firstIntent = notifier.openIntent(record = first)
        val secondIntent = notifier.openIntent(record = second)
        assertEquals(
            "com.baidaidai.nativesend.MainActivity",
            firstIntent.component?.className,
        )
        assertEquals(
            context.packageName,
            firstIntent.component?.packageName,
        )
        assertEquals(
            first.id,
            firstIntent.getStringExtra(NotificationGateway.RECEIVED_TRANSFER_ID),
        )
        assertEquals(
            setOf(NotificationGateway.RECEIVED_TRANSFER_ID),
            firstIntent.extras!!.keySet(),
        )
        assertNotEquals(
            firstIntent.data,
            secondIntent.data,
        )
        assertEquals(
            first.id,
            firstIntent.data?.lastPathSegment,
        )
    }

    @Test
    fun outgoingFailuresAndUnpublishedFilesNeverCreateNotifications() {
        val base = incoming(mime = "image/png")
        val invalid =
            listOf(
                base.copy(
                    id = UUID.randomUUID().toString(),
                    direction = Direction.Send,
                ),
                base.copy(
                    id = UUID.randomUUID().toString(),
                    status = TransferStatus.Failed,
                ),
                base.copy(
                    id = UUID.randomUUID().toString(),
                    status = TransferStatus.Rejected,
                ),
                base.copy(
                    id = UUID.randomUUID().toString(),
                    status = TransferStatus.Cancelled,
                ),
                base.copy(
                    id = UUID.randomUUID().toString(),
                    status = TransferStatus.Transferring,
                ),
                base.copy(
                    id = UUID.randomUUID().toString(),
                    uri = null,
                ),
                base.copy(
                    id = UUID.randomUUID().toString(),
                    uri = "",
                ),
            )
        invalid.forEach { record ->
            ownTags += record.id
            assertFalse(notifier.postReceivedFileNotification(record = record))
            assertFalse(
                manager.activeNotifications.any {
                    it.tag == record.id
                },
            )
        }
    }

    private fun incoming(mime: String): TransferRecord =
        TransferRecord(
            id = "notification-test-${UUID.randomUUID()}",
            fileName = "接收测试.dat",
            peerName = "测试设备",
            direction = Direction.Receive,
            totalBytes = 123,
            transferredBytes = 123,
            status = TransferStatus.Completed,
            uri = "content://com.example.test/received",
            mimeType = mime,
        ).also {
            ownTags += it.id
        }

    private fun notificationFor(tag: String): Notification {
        val deadline = android.os.SystemClock.elapsedRealtime() + 3_000
        while (android.os.SystemClock.elapsedRealtime() < deadline) {
            manager.activeNotifications
                .firstOrNull {
                    it.tag == tag
                }?.let {
                    return it.notification
                }
            Thread.sleep(30)
        }
        error("Notification was not posted for $tag")
    }
}
