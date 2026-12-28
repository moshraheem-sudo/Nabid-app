package com.nabd.app.download

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.nabd.app.MainActivity
import com.nabd.app.R

object NabdNotifier {
    const val CHANNEL_MESSAGES = "nabd_messages"
    const val CHANNEL_CALLS = "nabd_calls"
    const val CHANNEL_LIKES = "nabd_likes"
    const val CHANNEL_COMMENTS = "nabd_comments"
    const val CHANNEL_UPDATES = "nabd_updates"

    fun ensureChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val messagesChannel = NotificationChannel(
            CHANNEL_MESSAGES,
            "الرسائل الخاصة",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "إشعارات عند وصول رسالة مشفّرة جديدة"
        }
        val callsChannel = NotificationChannel(
            CHANNEL_CALLS,
            "المكالمات الواردة",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "تنبيه عند تلقي مكالمة صوتية أو مرئية"
        }
        val likesChannel = NotificationChannel(
            CHANNEL_LIKES,
            "الإعجابات",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "إشعارات عند إعجاب الآخرين بمنشوراتك"
        }
        val commentsChannel = NotificationChannel(
            CHANNEL_COMMENTS,
            "التعليقات",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "إشعارات عند وصول تعليق جديد على منشوراتك"
        }
        val updatesChannel = NotificationChannel(
            CHANNEL_UPDATES,
            "المتابعات والفيديوهات الجديدة",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "إشعارات المتابعين الجدد وتحديثات الفيديوهات"
        }
        manager.createNotificationChannels(
            listOf(messagesChannel, callsChannel, likesChannel, commentsChannel, updatesChannel),
        )
    }

    private fun canNotify(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

    private fun openAppIntent(
        context: Context,
        requestCode: Int,
        chatId: String? = null,
        profileId: String? = null,
        videoId: String? = null,
        openComments: Boolean = false,
    ): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (!chatId.isNullOrBlank()) putExtra(MainActivity.EXTRA_OPEN_CHAT_ID, chatId)
            if (!profileId.isNullOrBlank()) putExtra(MainActivity.EXTRA_OPEN_PROFILE_ID, profileId)
            if (!videoId.isNullOrBlank()) {
                putExtra(MainActivity.EXTRA_OPEN_VIDEO_ID, videoId)
                if (openComments) putExtra(MainActivity.EXTRA_OPEN_VIDEO_COMMENTS, true)
            }
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    fun showIncomingMessage(context: Context, chatId: String, senderName: String, preview: String) {
        if (!canNotify(context)) return
        ensureChannels(context)
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val notifId = 5_000 + ((chatId.hashCode() and 0x7FFFFFFF) % 1_000)
        val notification = NotificationCompat.Builder(context, CHANNEL_MESSAGES)
            .setSmallIcon(R.drawable.ic_stat_download)
            .setContentTitle(senderName.ifBlank { "رسالة جديدة" })
            .setContentText(preview.ifBlank { "رسالة مشفّرة جديدة" })
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setAutoCancel(true)
            .setContentIntent(openAppIntent(context, notifId, chatId = chatId))
            .build()
        runCatching { manager.notify(notifId, notification) }
    }

    fun showIncomingCall(context: Context, chatId: String, callerName: String, isVideo: Boolean) {
        if (!canNotify(context)) return
        ensureChannels(context)
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val notifId = 6_000 + ((chatId.hashCode() and 0x7FFFFFFF) % 1_000)
        val kind = if (isVideo) "مكالمة فيديو واردة" else "مكالمة صوتية واردة"
        val notification = NotificationCompat.Builder(context, CHANNEL_CALLS)
            .setSmallIcon(R.drawable.ic_stat_download)
            .setContentTitle(kind)
            .setContentText("من: ${callerName.ifBlank { "عضو نبض" }}")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setAutoCancel(true)
            .setContentIntent(openAppIntent(context, notifId, chatId = chatId))
            .build()
        runCatching { manager.notify(notifId, notification) }
    }

    fun showLikeNotification(
        context: Context,
        key: String,
        actorName: String,
        videoTitle: String,
        actorId: String,
        videoId: String = "",
    ) {
        if (!canNotify(context)) return
        ensureChannels(context)
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val notifId = 7_000 + ((key.hashCode() and 0x7FFFFFFF) % 1_000)
        val body = if (videoTitle.isNotBlank()) {
            "أُعجب ${actorName.ifBlank { "عضو نبض" }} بمنشورك: $videoTitle"
        } else {
            "أُعجب ${actorName.ifBlank { "عضو نبض" }} بمنشورك"
        }
        val intent = if (videoId.isNotBlank()) {
            openAppIntent(context, notifId, videoId = videoId)
        } else {
            openAppIntent(context, notifId, profileId = actorId)
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_LIKES)
            .setSmallIcon(R.drawable.ic_stat_download)
            .setContentTitle("إعجاب جديد")
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_SOCIAL)
            .setAutoCancel(true)
            .setContentIntent(intent)
            .build()
        runCatching { manager.notify(notifId, notification) }
    }

    fun showCommentNotification(
        context: Context,
        key: String,
        actorName: String,
        commentPreview: String,
        actorId: String,
        videoId: String,
    ) {
        if (!canNotify(context)) return
        ensureChannels(context)
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val notifId = 8_000 + ((key.hashCode() and 0x7FFFFFFF) % 1_000)
        val intent = if (videoId.isNotBlank()) {
            openAppIntent(context, notifId, videoId = videoId, openComments = true)
        } else {
            openAppIntent(context, notifId, profileId = actorId)
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_COMMENTS)
            .setSmallIcon(R.drawable.ic_stat_download)
            .setContentTitle("تعليق جديد من ${actorName.ifBlank { "عضو نبض" }}")
            .setContentText(commentPreview.ifBlank { "علّق على منشورك" })
            .setStyle(NotificationCompat.BigTextStyle().bigText(commentPreview.ifBlank { "علّق على منشورك" }))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_SOCIAL)
            .setAutoCancel(true)
            .setContentIntent(intent)
            .build()
        runCatching { manager.notify(notifId, notification) }
    }

    fun showFollowNotification(
        context: Context,
        key: String,
        actorName: String,
        actorId: String,
    ) {
        if (!canNotify(context)) return
        ensureChannels(context)
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val notifId = 9_000 + ((key.hashCode() and 0x7FFFFFFF) % 1_000)
        val notification = NotificationCompat.Builder(context, CHANNEL_UPDATES)
            .setSmallIcon(R.drawable.ic_stat_download)
            .setContentTitle("متابع جديد")
            .setContentText("بدأ ${actorName.ifBlank { "عضو نبض" }} بمتابعتك")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_SOCIAL)
            .setAutoCancel(true)
            .setContentIntent(openAppIntent(context, notifId, profileId = actorId))
            .build()
        runCatching { manager.notify(notifId, notification) }
    }

    fun showNewVideoNotification(
        context: Context,
        videoId: String,
        creatorName: String,
        videoTitle: String,
        authorId: String,
    ) {
        if (!canNotify(context)) return
        ensureChannels(context)
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val notifId = 10_000 + ((videoId.hashCode() and 0x7FFFFFFF) % 1_000)
        val intent = if (videoId.isNotBlank()) {
            openAppIntent(context, notifId, videoId = videoId)
        } else {
            openAppIntent(context, notifId, profileId = authorId)
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_UPDATES)
            .setSmallIcon(R.drawable.ic_stat_download)
            .setContentTitle("منشور جديد من ${creatorName.ifBlank { "عضو نبض" }}")
            .setContentText(videoTitle.ifBlank { "شاهد الفيديو الجديد الآن على نبض" })
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
            .setAutoCancel(true)
            .setContentIntent(intent)
            .build()
        runCatching { manager.notify(notifId, notification) }
    }
}
