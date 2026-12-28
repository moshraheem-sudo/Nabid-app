package com.nabd.app.data

import android.net.Uri
import androidx.annotation.Keep
import androidx.media3.common.MediaItem
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.io.File

enum class SourceType { ASSET, FILE, REMOTE }

enum class CallType(val wire: String) {
    AUDIO("AUDIO"),
    VIDEO("VIDEO");

    companion object {
        fun fromWire(raw: String?): CallType =
            entries.firstOrNull { it.wire == raw } ?: AUDIO
    }
}

enum class CallStatus(val wire: String) {
    RINGING("RINGING"),
    ACCEPTED("ACCEPTED"),
    DECLINED("DECLINED"),
    ENDED("ENDED"),
    MISSED("MISSED");

    val isTerminal: Boolean get() = this == DECLINED || this == ENDED || this == MISSED

    companion object {
        fun fromWire(raw: String?): CallStatus =
            entries.firstOrNull { it.wire == raw } ?: ENDED
    }
}

data class Account(
    val id: String,
    val username: String,
    val displayName: String,
    val bio: String,
    val email: String = "",
    val photoUrl: String = "",
    val autoScrollEnabled: Boolean = false,
    val notificationsEnabled: Boolean = true,
    val createdAt: Long = 0L,
)

data class AuthorProfile(
    val id: String,
    val displayName: String,
    val username: String,
    val bio: String,
    val createdAt: Long,
    val photoUrl: String = "",
    val isOfficial: Boolean = false,
)

const val MAX_REPLY_WORDS = 40

fun countWords(text: String): Int =
    text.trim().split(Regex("\\s+")).count { it.isNotEmpty() }

data class Comment(
    val id: String,
    val videoId: String,
    val userId: String,
    val authorName: String,
    val authorUsername: String = "",
    val text: String,
    val createdAt: Long,
    val parentCommentId: String = "",
    val replyToName: String = "",
    val replyToUsername: String = "",
) {
    val isReply: Boolean get() = parentCommentId.isNotBlank()
}

data class VideoItem(
    val id: String,
    val title: String,
    val description: String = "",
    val hashtags: List<String> = emptyList(),
    val mentions: List<String> = emptyList(),
    val author: String,
    val authorUsername: String = "member",
    val authorId: String = "",
    val mediaType: String = "VIDEO",
    val sourceType: SourceType,
    val source: String,
    val storagePath: String = "",
    val localFileName: String = "",
    val audioSourceType: String = "",
    val audioSource: String = "",
    val audioFileName: String = "",
    val audioTitle: String = "",
    val audioMimeType: String = "",
    val baseLikes: Int = 0,
    val mimeType: String = "video/mp4",
    val createdAt: Long = 0L,
    val seriesId: String = "",
    val seriesTitle: String = "",
    val partIndex: Int = 1,
    val totalParts: Int = 1,
    val isSeriesHead: Boolean = true,
    val durationMs: Long = 0L,
) {
    val isPhoto: Boolean get() = mediaType == "PHOTO" || mimeType.startsWith("image/")
    val hasMusic: Boolean get() = audioSource.isNotBlank()
    val isInSeries: Boolean get() = seriesId.isNotBlank() && totalParts > 1

    fun playbackUri(): Uri = when (sourceType) {
        SourceType.ASSET -> Uri.parse("asset:///$source")
        SourceType.FILE -> Uri.fromFile(File(source))
        SourceType.REMOTE -> Uri.parse(source)
    }

    fun audioPlaybackUri(): Uri? {
        if (audioSource.isBlank()) return null
        return when (audioSourceType) {
            "REMOTE" -> Uri.parse(audioSource)
            "ASSET" -> Uri.parse("asset:///$audioSource")
            else -> File(audioSource).takeIf { it.isFile && it.length() > 0L }?.let { Uri.fromFile(it) }
        }
    }

    fun toMediaItem(): MediaItem = MediaItem.Builder()
        .setUri(playbackUri())
        .setMediaId(id)
        .build()

    fun toAudioMediaItem(): MediaItem? = audioPlaybackUri()?.let { uri ->
        MediaItem.Builder().setUri(uri).setMediaId("${id}_audio").build()
    }
}

data class BlockedAccount(
    val id: String,
    val username: String,
    val displayName: String,
    val createdAt: Long = 0L,
)

data class ChatSummary(
    val id: String,
    val participantIds: List<String>,
    val otherUserId: String,
    val otherDisplayName: String,
    val otherUsername: String,
    val lastMessagePreview: String,
    val lastSenderId: String,
    val unread: Boolean,
    val updatedAt: Long,
    val acceptedBy: List<String> = emptyList(),
    val activeCallId: String = "",
    val activeCallType: CallType = CallType.AUDIO,
    val activeCallerId: String = "",
    val activeCallerName: String = "",
    val activeCallStatus: CallStatus = CallStatus.ENDED,
) {
    fun isRequestFor(uid: String, followingIds: Set<String>): Boolean {
        if (uid.isBlank()) return false
        if (uid in acceptedBy) return false
        if (lastSenderId.isBlank() || lastSenderId == uid) return false
        return otherUserId !in followingIds
    }
}

data class ChatMessageItem(
    val id: String,
    val chatId: String,
    val senderId: String,
    val text: String,
    val messageType: String = "TEXT",
    val encrypted: Boolean = true,
    val createdAt: Long = 0L,
    val durationMs: Long = 0L,
    val expiresAfterSec: Int = 0,
    val openedAtMs: Long = 0L,
    val openedBy: String = "",
    val expired: Boolean = false,
) {
    val isImage: Boolean get() = messageType == "IMAGE"
    val isTimedImage: Boolean get() = messageType == "TIMED_IMAGE"
    val isVoice: Boolean get() = messageType == "VOICE"
    val isCallLog: Boolean get() = messageType == "CALL_LOG"
}

data class ActiveCallState(
    val chatId: String,
    val callId: String,
    val participantIds: List<String>,
    val callerId: String,
    val calleeId: String,
    val peerName: String,
    val callType: CallType,
    val status: CallStatus,
    val isIncoming: Boolean,
)

sealed interface DownloadState {
    data object Idle : DownloadState
    data class InProgress(val progress: Float) : DownloadState
    data class Done(val displayName: String, val mediaUri: String = "") : DownloadState
    data class Failed(val message: String) : DownloadState
}

// ---------- Firestore DTOs (@Keep + @IgnoreExtraProperties + defaults + @DocumentId) ----------

@Keep
@IgnoreExtraProperties
data class UserPrivateDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val email: String = "",
    val displayName: String = "",
    val username: String = "",
    val bio: String = "",
    val photoUrl: String = "",
    val autoScrollEnabled: Boolean = false,
    val notificationsEnabled: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class PublicProfileDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val username: String = "",
    val usernameLower: String = "",
    val displayName: String = "",
    val displayNameLower: String = "",
    val bio: String = "",
    val photoUrl: String = "",
    val official: Boolean = false,
    val searchTokens: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toAuthorProfile(): AuthorProfile = AuthorProfile(
        id = userId.ifBlank { id },
        displayName = displayName.ifBlank { username.ifBlank { "عضو نبض" } },
        username = username.ifBlank { "member" },
        bio = bio,
        photoUrl = photoUrl,
        createdAt = createdAt?.toDate()?.time ?: 0L,
        isOfficial = official,
    )
}

@Keep
@IgnoreExtraProperties
data class InteractionDoc(
    @DocumentId val id: String = "",
    val liked: Boolean = false,
    val saved: Boolean = false,
    val reposted: Boolean = false,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class VideoDoc(
    @DocumentId val id: String = "",
    val ownerId: String = "",
    val title: String = "",
    val description: String = "",
    val hashtags: List<String> = emptyList(),
    val mentions: List<String> = emptyList(),
    val authorName: String = "",
    val authorUsername: String = "",
    val mediaType: String = "VIDEO",
    val sourceType: String = "FILE",
    val sourceUrl: String = "",
    val storagePath: String = "",
    val localFileName: String = "",
    val audioSourceType: String = "",
    val audioSourceUrl: String = "",
    val audioFileName: String = "",
    val audioTitle: String = "",
    val audioMimeType: String = "",
    val mimeType: String = "video/mp4",
    val likeCount: Long = 0L,
    val seriesId: String = "",
    val seriesTitle: String = "",
    val partIndex: Long = 1L,
    val totalParts: Long = 1L,
    val isSeriesHead: Boolean = true,
    val durationMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class BlockedUserDoc(
    @DocumentId val id: String = "",
    val blockedUserId: String = "",
    val username: String = "",
    val displayName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class ReportDoc(
    @DocumentId val id: String = "",
    val reporterId: String = "",
    val targetType: String = "VIDEO",
    val targetId: String = "",
    val targetUserId: String = "",
    val reason: String = "",
    val note: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class CommentDoc(
    @DocumentId val id: String = "",
    val videoId: String = "",
    val authorId: String = "",
    val authorName: String = "",
    val authorUsername: String = "",
    val text: String = "",
    val parentCommentId: String = "",
    val replyToName: String = "",
    val replyToUsername: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
) {
    fun toComment(): Comment = Comment(
        id = id,
        videoId = videoId,
        userId = authorId,
        authorName = authorName.ifBlank { "عضو نبض" },
        authorUsername = authorUsername,
        text = text,
        createdAt = createdAt?.toDate()?.time ?: System.currentTimeMillis(),
        parentCommentId = parentCommentId,
        replyToName = replyToName,
        replyToUsername = replyToUsername,
    )
}

@Keep
@IgnoreExtraProperties
data class ChatDoc(
    @DocumentId val id: String = "",
    val participantIds: List<String> = emptyList(),
    val participantNames: Map<String, String> = emptyMap(),
    val participantUsernames: Map<String, String> = emptyMap(),
    val lastMessageCiphertext: String = "",
    val lastMessageIv: String = "",
    val lastSenderId: String = "",
    val unreadBy: List<String> = emptyList(),
    val acceptedBy: List<String> = emptyList(),
    val activeCallId: String = "",
    val activeCallType: String = "",
    val activeCallerId: String = "",
    val activeCallerName: String = "",
    val activeCallStatus: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class ChatMessageDoc(
    @DocumentId val id: String = "",
    val chatId: String = "",
    val participantIds: List<String> = emptyList(),
    val senderId: String = "",
    val ciphertext: String = "",
    val iv: String = "",
    val messageType: String = "TEXT",
    val encrypted: Boolean = true,
    val durationMs: Long = 0L,
    val expiresAfterSec: Long = 0L,
    val openedAtMs: Long = 0L,
    val openedBy: String = "",
    val expired: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class CallSessionDoc(
    @DocumentId val id: String = "",
    val chatId: String = "",
    val participantIds: List<String> = emptyList(),
    val callerId: String = "",
    val calleeId: String = "",
    val callerName: String = "",
    val callType: String = "AUDIO",
    val status: String = "RINGING",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class CallSignalDoc(
    @DocumentId val id: String = "",
    val chatId: String = "",
    val callId: String = "",
    val participantIds: List<String> = emptyList(),
    val senderId: String = "",
    val signalType: String = "ICE", // OFFER, ANSWER, ICE
    val payload: String = "",
    val sdpMid: String = "",
    val sdpMLineIndex: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
)

data class NotificationItem(
    val id: String,
    val recipientId: String,
    val actorId: String,
    val actorName: String,
    val actorUsername: String,
    val type: String, // LIKE, COMMENT, FOLLOW, NEW_VIDEO
    val videoId: String = "",
    val videoTitle: String = "",
    val preview: String = "",
    val read: Boolean = false,
    val createdAt: Long = 0L,
)

@Keep
@IgnoreExtraProperties
data class FollowingDoc(
    @DocumentId val id: String = "",
    val targetUserId: String = "",
    val username: String = "",
    val displayName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class NotificationDoc(
    @DocumentId val id: String = "",
    val recipientId: String = "",
    val actorId: String = "",
    val actorName: String = "",
    val actorUsername: String = "",
    val type: String = "LIKE",
    val videoId: String = "",
    val videoTitle: String = "",
    val preview: String = "",
    val read: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
) {
    fun toNotificationItem(): NotificationItem = NotificationItem(
        id = id,
        recipientId = recipientId,
        actorId = actorId,
        actorName = actorName.ifBlank { "عضو نبض" },
        actorUsername = actorUsername,
        type = type,
        videoId = videoId,
        videoTitle = videoTitle,
        preview = preview,
        read = read,
        createdAt = createdAt?.toDate()?.time ?: System.currentTimeMillis(),
    )
}

const val STORY_LIFETIME_MS = 24L * 60L * 60L * 1000L

data class StoryItem(
    val id: String,
    val ownerId: String,
    val authorName: String,
    val authorUsername: String,
    val authorPhotoUrl: String = "",
    val mediaType: String = "PHOTO", // "PHOTO" or "VIDEO"
    val sourceType: SourceType = SourceType.FILE,
    val source: String = "",
    val storagePath: String = "",
    val localFileName: String = "",
    val inlineDataUri: String = "",
    val audioSourceType: String = "",
    val audioSource: String = "",
    val audioFileName: String = "",
    val audioTitle: String = "",
    val audioMimeType: String = "",
    val mimeType: String = "image/jpeg",
    val caption: String = "",
    val createdAt: Long = 0L,
    val expiresAtMs: Long = 0L,
) {
    val isPhoto: Boolean get() = mediaType == "PHOTO" || mimeType.startsWith("image/")
    val hasMusic: Boolean get() = audioSource.isNotBlank()

    fun isExpired(nowMs: Long = System.currentTimeMillis()): Boolean =
        expiresAtMs in 1L..nowMs

    fun playbackUri(): Uri? = when {
        sourceType == SourceType.REMOTE && source.isNotBlank() -> Uri.parse(source)
        sourceType == SourceType.FILE && source.isNotBlank() ->
            File(source).takeIf { it.isFile && it.length() > 0L }?.let { Uri.fromFile(it) }
        sourceType == SourceType.ASSET && source.isNotBlank() -> Uri.parse("asset:///$source")
        else -> null
    }

    fun audioPlaybackUri(): Uri? {
        if (audioSource.isBlank()) return null
        return when (audioSourceType) {
            "REMOTE" -> Uri.parse(audioSource)
            "ASSET" -> Uri.parse("asset:///$audioSource")
            else -> File(audioSource).takeIf { it.isFile && it.length() > 0L }?.let { Uri.fromFile(it) }
        }
    }
}

@Keep
@IgnoreExtraProperties
data class StoryDoc(
    @DocumentId val id: String = "",
    val ownerId: String = "",
    val authorName: String = "",
    val authorUsername: String = "",
    val authorPhotoUrl: String = "",
    val mediaType: String = "PHOTO",
    val sourceType: String = "FILE",
    val sourceUrl: String = "",
    val storagePath: String = "",
    val localFileName: String = "",
    val inlineDataUri: String = "",
    val audioSourceType: String = "",
    val audioSourceUrl: String = "",
    val audioFileName: String = "",
    val audioTitle: String = "",
    val audioMimeType: String = "",
    val mimeType: String = "image/jpeg",
    val caption: String = "",
    val expiresAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
)

data class SoundItem(
    val id: String,
    val title: String,
    val ownerId: String,
    val creatorName: String,
    val creatorUsername: String,
    val sourceVideoId: String = "",
    val sourceVideoTitle: String = "",
    val audioDataUri: String = "",
    val mimeType: String = "audio/mp4",
    val durationMs: Long = 0L,
    val useCount: Int = 0,
    val createdAt: Long = 0L,
)

@Keep
@IgnoreExtraProperties
data class SoundDoc(
    @DocumentId val id: String = "",
    val title: String = "",
    val ownerId: String = "",
    val creatorName: String = "",
    val creatorUsername: String = "",
    val sourceVideoId: String = "",
    val sourceVideoTitle: String = "",
    val audioDataUri: String = "",
    val mimeType: String = "audio/mp4",
    val durationMs: Long = 0L,
    val useCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
) {
    fun toSoundItem(): SoundItem = SoundItem(
        id = id,
        title = title.ifBlank { "صوت نبض" },
        ownerId = ownerId,
        creatorName = creatorName.ifBlank { "عضو نبض" },
        creatorUsername = creatorUsername.ifBlank { "member" },
        sourceVideoId = sourceVideoId,
        sourceVideoTitle = sourceVideoTitle,
        audioDataUri = audioDataUri,
        mimeType = mimeType.ifBlank { "audio/mp4" },
        durationMs = durationMs.coerceAtLeast(0L),
        useCount = useCount.coerceAtLeast(0L).toInt(),
        createdAt = createdAt?.toDate()?.time ?: System.currentTimeMillis(),
    )
}
