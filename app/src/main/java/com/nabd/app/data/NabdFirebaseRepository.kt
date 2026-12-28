package com.nabd.app.data

import android.content.Context
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import com.nabd.app.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import android.util.Base64
import kotlinx.coroutines.tasks.await
import java.io.File
import java.util.UUID

sealed interface AccountDeletionResult {
    data object Success : AccountDeletionResult
    data object RequiresReauth : AccountDeletionResult
    data class Error(val message: String) : AccountDeletionResult
}

class NabdFirebaseRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id),
        ),
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    // ---------- Auth & Profile Sync ----------

    suspend fun ensureUserProfile(user: FirebaseUser): Result<Account> {
        val uid = user.uid
        val privateRef = db.collection(COL_USERS).document(uid)
        val publicRef = db.collection(COL_PUBLIC_PROFILES).document(uid)
        return try {
            val existingPrivate = privateRef.get().await()
            if (existingPrivate.exists()) {
                val doc = existingPrivate.toObject(
                    UserPrivateDoc::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                )
                val account = Account(
                    id = uid,
                    username = doc?.username?.ifBlank { defaultUsernameFor(user) } ?: defaultUsernameFor(user),
                    displayName = doc?.displayName?.ifBlank { defaultDisplayNameFor(user) } ?: defaultDisplayNameFor(user),
                    bio = doc?.bio.orEmpty(),
                    email = doc?.email.orEmpty(),
                    photoUrl = doc?.photoUrl?.ifBlank { user.photoUrl?.toString().orEmpty() }
                        ?: user.photoUrl?.toString().orEmpty(),
                    autoScrollEnabled = doc?.autoScrollEnabled ?: false,
                    notificationsEnabled = doc?.notificationsEnabled ?: true,
                    createdAt = doc?.createdAt?.toDate()?.time
                        ?: user.metadata?.creationTimestamp?.takeIf { it > 0L }
                        ?: System.currentTimeMillis(),
                )
                // Ensure public profile exists and keeps photoUrl synced for comments/notifications
                val pubSnap = publicRef.get().await()
                if (!pubSnap.exists()) {
                    writeNewPublicProfile(uid, account.username, account.displayName, account.bio, account.photoUrl)
                } else {
                    val pubPhoto = pubSnap.getString("photoUrl").orEmpty()
                    if (pubPhoto.isBlank() && account.photoUrl.isNotBlank()) {
                        runCatching {
                            publicRef.update("photoUrl", account.photoUrl.take(40_000)).await()
                        }
                    }
                }
                return Result.success(account)
            }

            val displayName = defaultDisplayNameFor(user)
            val username = defaultUsernameFor(user)
            val photoUrl = user.photoUrl?.toString().orEmpty()
            val email = user.email.orEmpty()

            val privatePayload = mutableMapOf<String, Any?>(
                "userId" to uid,
                "displayName" to displayName,
                "username" to username,
                "bio" to "",
                "autoScrollEnabled" to false,
                "notificationsEnabled" to true,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).apply {
                if (email.isNotBlank()) put("email", email.take(320))
                if (photoUrl.isNotBlank()) put("photoUrl", photoUrl.take(40_000))
            }.filterValues { it != null } as Map<String, Any>

            privateRef.set(privatePayload).await()
            writeNewPublicProfile(uid, username, displayName, "", photoUrl)

            Result.success(
                Account(
                    id = uid,
                    username = username,
                    displayName = displayName,
                    bio = "",
                    email = email,
                    photoUrl = photoUrl,
                    autoScrollEnabled = false,
                    notificationsEnabled = true,
                    createdAt = System.currentTimeMillis(),
                ),
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, privateRef.path)
            Result.failure(e)
        }
    }

    private suspend fun writeNewPublicProfile(
        uid: String,
        username: String,
        displayName: String,
        bio: String,
        photoUrl: String,
    ) {
        val cleanUser = normalizeUsername(username).ifBlank { "user_${uid.take(6).lowercase()}" }
        val cleanName = displayName.trim().take(40).ifBlank { "عضو نبض" }
        val payload = mutableMapOf<String, Any?>(
            "userId" to uid,
            "username" to cleanUser,
            "usernameLower" to cleanUser,
            "displayName" to cleanName,
            "displayNameLower" to cleanName.lowercase(),
            "bio" to bio.trim().take(120),
            "official" to false,
            "searchTokens" to NabdCrypto.buildSearchTokens(cleanUser, cleanName),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
        ).apply {
            if (photoUrl.isNotBlank()) put("photoUrl", photoUrl.take(40_000))
        }.filterValues { it != null } as Map<String, Any>
        db.collection(COL_PUBLIC_PROFILES).document(uid).set(payload).await()
    }

    fun observePrivateAccount(uid: String): Flow<Account?> = flow {
        if (uid.isBlank()) {
            emit(null)
            return@flow
        }
        val path = "$COL_USERS/$uid"
        emitAll(
            db.collection(COL_USERS).document(uid)
                .snapshots()
                .map { snap ->
                    if (!snap.exists()) return@map null
                    val doc = snap.toObject(
                        UserPrivateDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    ) ?: return@map null
                    val googlePhoto = auth.currentUser?.photoUrl?.toString().orEmpty()
                    Account(
                        id = uid,
                        username = doc.username,
                        displayName = doc.displayName.ifBlank { "عضو نبض" },
                        bio = doc.bio,
                        email = doc.email,
                        photoUrl = doc.photoUrl.ifBlank { googlePhoto },
                        autoScrollEnabled = doc.autoScrollEnabled,
                        notificationsEnabled = doc.notificationsEnabled,
                        createdAt = doc.createdAt?.toDate()?.time
                            ?: auth.currentUser?.metadata?.creationTimestamp?.takeIf { it > 0L }
                            ?: System.currentTimeMillis(),
                    )
                }
                .catch { error ->
                    handleFlowError(error, OperationType.GET, path, uid)
                    throw error
                },
        )
    }

    suspend fun updateProfile(
        displayNameInput: String,
        usernameInput: String,
        bioInput: String,
        photoUrlInput: String? = null,
    ): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val cleanName = displayNameInput.trim().replace(Regex("\\s+"), " ")
        val cleanUser = normalizeUsername(usernameInput)
        val cleanBio = bioInput.trim().replace(Regex("\\s+"), " ")
        if (cleanName.length !in 2..30) {
            return Result.failure(IllegalArgumentException("الاسم الظاهر يجب أن يكون بين حرفين و30 حرفاً."))
        }
        if (!USERNAME_REGEX.matches(cleanUser)) {
            return Result.failure(
                IllegalArgumentException("اسم المستخدم من 3 إلى 20 حرفاً إنجليزياً أو رقماً أو . _ فقط."),
            )
        }
        if (cleanUser == NabdRepository.OFFICIAL_USERNAME) {
            return Result.failure(IllegalArgumentException("اسم المستخدم هذا محجوز."))
        }
        if (cleanBio.length > 120) {
            return Result.failure(IllegalArgumentException("النبذة يجب أن تكون 120 حرفاً أو أقل."))
        }
        if (photoUrlInput != null && photoUrlInput.length > 40_000) {
            return Result.failure(IllegalArgumentException("حجم الصورة الشخصية كبير جداً، اختر صورة أصغر."))
        }
        val safety = ContentSafetyFilter.checkText(cleanName, cleanUser, cleanBio)
        if (!safety.allowed) return Result.failure(IllegalArgumentException(safety.reason))

        val privateRef = db.collection(COL_USERS).document(uid)
        val publicRef = db.collection(COL_PUBLIC_PROFILES).document(uid)
        return try {
            // Check username availability
            val existing = db.collection(COL_PUBLIC_PROFILES)
                .whereEqualTo("usernameLower", cleanUser)
                .limit(2)
                .get()
                .await()
            val takenByOther = existing.documents.any { it.id != uid }
            if (takenByOther) {
                return Result.failure(IllegalArgumentException("اسم المستخدم مستخدم مسبقاً. اختر غيره."))
            }

            val privateUpdates = mutableMapOf<String, Any>(
                "displayName" to cleanName,
                "username" to cleanUser,
                "bio" to cleanBio,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            val publicUpdates = mutableMapOf<String, Any>(
                "displayName" to cleanName,
                "displayNameLower" to cleanName.lowercase(),
                "username" to cleanUser,
                "usernameLower" to cleanUser,
                "bio" to cleanBio,
                "searchTokens" to NabdCrypto.buildSearchTokens(cleanUser, cleanName),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (photoUrlInput != null) {
                privateUpdates["photoUrl"] = photoUrlInput
                publicUpdates["photoUrl"] = photoUrlInput
            }

            privateRef.update(privateUpdates).await()
            publicRef.update(publicUpdates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, privateRef.path)
            Result.failure(e)
        }
    }

    suspend fun updatePreferences(
        autoScrollEnabled: Boolean,
        notificationsEnabled: Boolean,
    ): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val ref = db.collection(COL_USERS).document(uid)
        return try {
            ref.update(
                mapOf(
                    "autoScrollEnabled" to autoScrollEnabled,
                    "notificationsEnabled" to notificationsEnabled,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, ref.path)
            Result.failure(e)
        }
    }

    // ---------- Public Profiles & Search ----------

    fun observePublicProfiles(): Flow<Map<String, AuthorProfile>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection(COL_PUBLIC_PROFILES)
                .limit(100)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        PublicProfileDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    ).associate { doc -> doc.userId.ifBlank { doc.id } to doc.toAuthorProfile() }
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, COL_PUBLIC_PROFILES, uid)
                    throw error
                },
        )
    }

    suspend fun refreshPublicProfiles(): Result<Map<String, AuthorProfile>> {
        return try {
            requireUserId()
            val snap = db.collection(COL_PUBLIC_PROFILES)
                .limit(100)
                .get()
                .await()
            val map = snap.toObjects(
                PublicProfileDoc::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
            ).associate { doc -> doc.userId.ifBlank { doc.id } to doc.toAuthorProfile() }
            Result.success(map)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, COL_PUBLIC_PROFILES)
            Result.failure(e)
        }
    }

    suspend fun searchAccounts(queryInput: String): Result<List<AuthorProfile>> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val query = queryInput.trim().removePrefix("@").lowercase()
        return try {
            val results = LinkedHashMap<String, AuthorProfile>()
            // Always match official Nabd profile (pinned first in search UI)
            val official = NabdRepository.OFFICIAL_PROFILE
            if (query.isBlank() ||
                official.username.contains(query, ignoreCase = true) ||
                official.displayName.contains(query, ignoreCase = true) ||
                "نەبز".contains(query, ignoreCase = true) ||
                "رسمي".contains(query, ignoreCase = true) ||
                "official".contains(query, ignoreCase = true)
            ) {
                results[official.id] = official
            }

            if (query.isBlank()) {
                val snap = db.collection(COL_PUBLIC_PROFILES).limit(30).get().await()
                snap.toObjects(
                    PublicProfileDoc::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                ).forEach { doc ->
                    val profile = doc.toAuthorProfile()
                    results[profile.id] = profile
                }
            } else {
                val token = query.take(10)
                val tokenSnap = db.collection(COL_PUBLIC_PROFILES)
                    .whereArrayContains("searchTokens", token)
                    .limit(30)
                    .get()
                    .await()
                tokenSnap.toObjects(
                    PublicProfileDoc::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                ).forEach { doc ->
                    val profile = doc.toAuthorProfile()
                    if (profile.username.contains(query, ignoreCase = true) ||
                        profile.displayName.contains(query, ignoreCase = true)
                    ) {
                        results[profile.id] = profile
                    }
                }
                // Secondary username prefix fallback for longer handles
                if (query.length > 10 || results.size <= 1) {
                    val prefixSnap = db.collection(COL_PUBLIC_PROFILES)
                        .orderBy("usernameLower")
                        .startAt(query)
                        .endAt("$query\uf8ff")
                        .limit(20)
                        .get()
                        .await()
                    prefixSnap.toObjects(
                        PublicProfileDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    ).forEach { doc ->
                        val profile = doc.toAuthorProfile()
                        results[profile.id] = profile
                    }
                }
            }
            // Move current user to the end so others appear first
            val sorted = results.values.sortedWith(
                compareBy<AuthorProfile> { it.id == uid }
                    .thenByDescending { it.isOfficial }
                    .thenBy { it.displayName },
            )
            Result.success(sorted)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, COL_PUBLIC_PROFILES)
            Result.failure(e)
        }
    }

    // ---------- Interactions (Owner-Only Subcollection) ----------

    fun observeInteractions(uid: String): Flow<Map<String, InteractionDoc>> = flow {
        if (uid.isBlank()) {
            emit(emptyMap())
            return@flow
        }
        val path = "$COL_USERS/$uid/$COL_INTERACTIONS"
        emitAll(
            db.collection(COL_USERS).document(uid).collection(COL_INTERACTIONS)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        InteractionDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    ).associateBy { it.id }
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, uid)
                    throw error
                },
        )
    }

    suspend fun setInteraction(
        videoId: String,
        liked: Boolean,
        saved: Boolean,
        reposted: Boolean,
    ): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val ref = db.collection(COL_USERS).document(uid)
            .collection(COL_INTERACTIONS).document(videoId)
        return try {
            val payload = mapOf(
                "liked" to liked,
                "saved" to saved,
                "reposted" to reposted,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, ref.path)
            Result.failure(e)
        }
    }

    // ---------- Videos (Cloud Metadata + Server Delete) ----------

    fun observeCloudVideos(videosDir: File): Flow<List<VideoItem>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection(COL_VIDEOS)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(100)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        VideoDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    ).mapNotNull { doc -> mapVideoDoc(doc, videosDir) }
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, COL_VIDEOS, uid)
                    throw error
                },
        )
    }

    suspend fun refreshCloudVideos(videosDir: File): Result<List<VideoItem>> {
        return try {
            requireUserId()
            val snap = db.collection(COL_VIDEOS)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(100)
                .get()
                .await()
            val list = snap.toObjects(
                VideoDoc::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
            ).mapNotNull { doc -> mapVideoDoc(doc, videosDir) }
            Result.success(list)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, COL_VIDEOS)
            Result.failure(e)
        }
    }

    suspend fun getVideoById(videoId: String, videosDir: File): VideoItem? {
        if (videoId.isBlank()) return null
        return runCatching {
            requireUserId()
            val snap = db.collection(COL_VIDEOS).document(videoId).get().await()
            val doc = snap.toObject(
                VideoDoc::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
            ) ?: return null
            mapVideoDoc(doc, videosDir)
        }.getOrNull()
    }

    private fun mapVideoDoc(doc: VideoDoc, videosDir: File): VideoItem? {
        if (doc.ownerId == NabdRepository.OFFICIAL_ID || doc.id.startsWith("demo_")) return null
        val localFile = if (doc.localFileName.isNotBlank()) File(videosDir, doc.localFileName) else null
        val localAudioFile = if (doc.audioFileName.isNotBlank()) File(videosDir, doc.audioFileName) else null
        val hasRemote = doc.sourceUrl.startsWith("https://") || doc.sourceUrl.startsWith("http://")
        val hasLocal = localFile != null && localFile.isFile && localFile.length() > 0L
        val resolvedAudioSource = when {
            doc.audioSourceUrl.startsWith("https://") || doc.audioSourceUrl.startsWith("http://") -> doc.audioSourceUrl
            localAudioFile != null && localAudioFile.isFile && localAudioFile.length() > 0L -> localAudioFile.absolutePath
            else -> ""
        }
        val resolvedAudioType = when {
            doc.audioSourceUrl.startsWith("https://") || doc.audioSourceUrl.startsWith("http://") -> "REMOTE"
            resolvedAudioSource.isNotBlank() -> "FILE"
            else -> ""
        }
        val partIdx = doc.partIndex.toInt().coerceAtLeast(1)
        val total = doc.totalParts.toInt().coerceAtLeast(1)
        return when {
            hasRemote -> VideoItem(
                id = doc.id,
                title = doc.title.ifBlank { "منشور" },
                description = doc.description,
                hashtags = doc.hashtags,
                mentions = doc.mentions,
                author = doc.authorName.ifBlank { "عضو نبض" },
                authorUsername = doc.authorUsername.ifBlank { "member" },
                authorId = doc.ownerId,
                mediaType = doc.mediaType.ifBlank { "VIDEO" },
                sourceType = SourceType.REMOTE,
                source = doc.sourceUrl,
                storagePath = doc.storagePath,
                localFileName = doc.localFileName,
                audioSourceType = resolvedAudioType,
                audioSource = resolvedAudioSource,
                audioFileName = doc.audioFileName,
                audioTitle = doc.audioTitle,
                audioMimeType = doc.audioMimeType,
                baseLikes = doc.likeCount.toInt(),
                mimeType = doc.mimeType.ifBlank { if (doc.mediaType == "PHOTO") "image/jpeg" else "video/mp4" },
                createdAt = doc.createdAt?.toDate()?.time ?: 0L,
                seriesId = doc.seriesId,
                seriesTitle = doc.seriesTitle,
                partIndex = partIdx,
                totalParts = total,
                isSeriesHead = if (doc.seriesId.isNotBlank()) doc.isSeriesHead && partIdx == 1 else true,
                durationMs = doc.durationMs.coerceAtLeast(0L),
            )
            hasLocal && localFile != null -> VideoItem(
                id = doc.id,
                title = doc.title.ifBlank { "منشوري" },
                description = doc.description,
                hashtags = doc.hashtags,
                mentions = doc.mentions,
                author = doc.authorName.ifBlank { "عضو نبض" },
                authorUsername = doc.authorUsername.ifBlank { "member" },
                authorId = doc.ownerId,
                mediaType = doc.mediaType.ifBlank { "VIDEO" },
                sourceType = SourceType.FILE,
                source = localFile.absolutePath,
                storagePath = doc.storagePath,
                localFileName = doc.localFileName,
                audioSourceType = resolvedAudioType,
                audioSource = resolvedAudioSource,
                audioFileName = doc.audioFileName,
                audioTitle = doc.audioTitle,
                audioMimeType = doc.audioMimeType,
                baseLikes = doc.likeCount.toInt(),
                mimeType = doc.mimeType.ifBlank { if (doc.mediaType == "PHOTO") "image/jpeg" else "video/mp4" },
                createdAt = doc.createdAt?.toDate()?.time ?: 0L,
                seriesId = doc.seriesId,
                seriesTitle = doc.seriesTitle,
                partIndex = partIdx,
                totalParts = total,
                isSeriesHead = if (doc.seriesId.isNotBlank()) doc.isSeriesHead && partIdx == 1 else true,
                durationMs = doc.durationMs.coerceAtLeast(0L),
            )
            else -> null
        }
    }

    suspend fun publishVideoMetadata(video: VideoItem, account: Account): Result<Unit> {
        if (!video.isPhoto && video.description.trim().isEmpty()) {
            return Result.failure(IllegalArgumentException("يرجى إضافة وصف للفيديو قبل النشر."))
        }
        val safety = ContentSafetyFilter.checkText(
            video.title,
            video.description,
            video.hashtags.joinToString(" "),
        )
        if (!safety.allowed) return Result.failure(IllegalArgumentException(safety.reason))
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val ref = db.collection(COL_VIDEOS).document(video.id)
        return try {
            val fileName = if (video.sourceType == SourceType.FILE) File(video.source).name else video.localFileName
            val payload = mutableMapOf<String, Any?>(
                "ownerId" to uid,
                "title" to video.title.trim().take(80).ifBlank { "منشوري" },
                "description" to video.description.trim().take(400),
                "hashtags" to video.hashtags.take(15),
                "mentions" to video.mentions.take(10),
                "authorName" to account.displayName.trim().take(40).ifBlank { "عضو نبض" },
                "authorUsername" to normalizeUsername(account.username).ifBlank { "member" },
                "mediaType" to if (video.isPhoto) "PHOTO" else "VIDEO",
                "sourceType" to if (video.sourceType == SourceType.REMOTE) "REMOTE" else "FILE",
                "mimeType" to video.mimeType.ifBlank { if (video.isPhoto) "image/jpeg" else "video/mp4" }.take(60),
                "likeCount" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).apply {
                if (video.sourceType == SourceType.REMOTE) put("sourceUrl", video.source.take(1000))
                if (video.storagePath.isNotBlank()) put("storagePath", video.storagePath.take(400))
                if (fileName.isNotBlank()) put("localFileName", fileName.take(160))
                if (video.audioSourceType.isNotBlank()) put("audioSourceType", video.audioSourceType)
                if (video.audioSourceType == "REMOTE" && video.audioSource.isNotBlank()) {
                    put("audioSourceUrl", video.audioSource.take(1000))
                }
                if (video.audioFileName.isNotBlank()) put("audioFileName", video.audioFileName.take(160))
                if (video.audioTitle.isNotBlank()) put("audioTitle", video.audioTitle.take(80))
                if (video.audioMimeType.isNotBlank()) put("audioMimeType", video.audioMimeType.take(60))
                if (video.seriesId.isNotBlank()) put("seriesId", video.seriesId.take(128))
                if (video.seriesTitle.isNotBlank()) put("seriesTitle", video.seriesTitle.take(80))
                put("partIndex", video.partIndex.coerceIn(1, 200).toLong())
                put("totalParts", video.totalParts.coerceIn(1, 200).toLong())
                put("isSeriesHead", video.isSeriesHead)
                if (video.durationMs > 0L) put("durationMs", video.durationMs)
            }.filterValues { it != null } as Map<String, Any>

            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, ref.path)
            Result.failure(e)
        }
    }

    suspend fun updatePostMetadata(
        videoId: String,
        titleInput: String,
        descriptionInput: String,
        hashtags: List<String>,
        mentions: List<String>,
        requireDescription: Boolean = false,
    ): Result<Unit> {
        val cleanTitle = titleInput.trim().take(80)
        if (cleanTitle.isEmpty()) return Result.failure(IllegalArgumentException("العنوان مطلوب."))
        if (requireDescription && descriptionInput.trim().isEmpty()) {
            return Result.failure(IllegalArgumentException("يرجى إضافة وصف للفيديو."))
        }
        val safety = ContentSafetyFilter.checkText(
            cleanTitle,
            descriptionInput,
            hashtags.joinToString(" "),
        )
        if (!safety.allowed) return Result.failure(IllegalArgumentException(safety.reason))
        val ref = db.collection(COL_VIDEOS).document(videoId)
        return try {
            requireUserId()
            ref.update(
                mapOf(
                    "title" to cleanTitle,
                    "description" to descriptionInput.trim().take(400),
                    "hashtags" to hashtags.take(15),
                    "mentions" to mentions.take(10),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, ref.path)
            Result.failure(e)
        }
    }

    suspend fun updateSeriesInfo(
        videoId: String,
        seriesId: String,
        seriesTitle: String,
        partIndex: Int,
        totalParts: Int,
        isSeriesHead: Boolean,
    ): Result<Unit> {
        val ref = db.collection(COL_VIDEOS).document(videoId)
        return try {
            requireUserId()
            ref.update(
                mapOf(
                    "seriesId" to seriesId.take(128),
                    "seriesTitle" to seriesTitle.trim().take(80),
                    "partIndex" to partIndex.coerceIn(1, 200).toLong(),
                    "totalParts" to totalParts.coerceIn(1, 200).toLong(),
                    "isSeriesHead" to isSeriesHead,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, ref.path)
            Result.failure(e)
        }
    }

    suspend fun deleteVideoFromServer(video: VideoItem, videosDir: File): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (video.authorId != uid) {
            return Result.failure(IllegalAccessException("يمكنك حذف منشوراتك فقط."))
        }
        val ref = db.collection(COL_VIDEOS).document(video.id)
        return try {
            ref.delete().await()
            val idToken = runCatching { auth.currentUser?.getIdToken(false)?.await()?.token }.getOrNull()
            CloudMediaStorage.deleteVideoMedia(video, videosDir, idToken)
            if (video.audioFileName.isNotBlank()) {
                runCatching { File(videosDir, video.audioFileName).delete() }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, ref.path)
            Result.failure(e)
        }
    }

    // ---------- Blocking & Reporting ----------

    fun observeBlockedUsers(uid: String): Flow<Map<String, BlockedAccount>> = flow {
        if (uid.isBlank()) {
            emit(emptyMap())
            return@flow
        }
        val path = "$COL_USERS/$uid/$COL_BLOCKED"
        emitAll(
            db.collection(COL_USERS).document(uid).collection(COL_BLOCKED)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        BlockedUserDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    ).associate { doc ->
                        val id = doc.blockedUserId.ifBlank { doc.id }
                        id to BlockedAccount(
                            id = id,
                            username = doc.username,
                            displayName = doc.displayName.ifBlank { doc.username },
                            createdAt = doc.createdAt?.toDate()?.time ?: 0L,
                        )
                    }
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, uid)
                    throw error
                },
        )
    }

    suspend fun blockUser(target: AuthorProfile): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (target.id == uid || target.id == NabdRepository.OFFICIAL_ID) {
            return Result.failure(IllegalArgumentException("لا يمكن حظر هذا الحساب."))
        }
        val ref = db.collection(COL_USERS).document(uid).collection(COL_BLOCKED).document(target.id)
        return try {
            ref.set(
                mapOf(
                    "blockedUserId" to target.id,
                    "username" to normalizeUsername(target.username).take(20),
                    "displayName" to target.displayName.trim().take(40).ifBlank { "مستخدم" },
                    "createdAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, ref.path)
            Result.failure(e)
        }
    }

    fun observeBlockedChats(uid: String): Flow<Map<String, BlockedAccount>> = flow {
        if (uid.isBlank()) {
            emit(emptyMap())
            return@flow
        }
        val path = "$COL_USERS/$uid/$COL_BLOCKED_CHATS"
        emitAll(
            db.collection(COL_USERS).document(uid).collection(COL_BLOCKED_CHATS)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        BlockedUserDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    ).associate { doc ->
                        val id = doc.blockedUserId.ifBlank { doc.id }
                        id to BlockedAccount(
                            id = id,
                            username = doc.username,
                            displayName = doc.displayName.ifBlank { doc.username },
                            createdAt = doc.createdAt?.toDate()?.time ?: 0L,
                        )
                    }
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, uid)
                    throw error
                },
        )
    }

    suspend fun blockChatOnly(target: AuthorProfile): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (target.id.isBlank() || target.id == uid || target.id == NabdRepository.OFFICIAL_ID) {
            return Result.failure(IllegalArgumentException("لا يمكن حظر هذا الحساب."))
        }
        val ref = db.collection(COL_USERS).document(uid).collection(COL_BLOCKED_CHATS).document(target.id)
        return try {
            ref.set(
                mapOf(
                    "blockedUserId" to target.id,
                    "username" to normalizeUsername(target.username).take(20),
                    "displayName" to target.displayName.trim().take(40).ifBlank { "مستخدم" },
                    "createdAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, ref.path)
            Result.failure(e)
        }
    }

    suspend fun unblockChatOnly(targetUid: String): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val ref = db.collection(COL_USERS).document(uid).collection(COL_BLOCKED_CHATS).document(targetUid)
        return try {
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, ref.path)
            Result.failure(e)
        }
    }

    suspend fun unblockUser(targetUid: String): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val ref = db.collection(COL_USERS).document(uid).collection(COL_BLOCKED).document(targetUid)
        return try {
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, ref.path)
            Result.failure(e)
        }
    }

    // ---------- Following, Follower Counts & Activity Notifications ----------

    fun observeFollowerCount(targetId: String): Flow<Int> = flow {
        if (targetId.isBlank() || auth.currentUser == null) {
            emit(0)
            return@flow
        }
        val path = "$COL_ACCOUNT_STATS/$targetId/$COL_FOLLOWERS"
        emitAll(
            db.collection(COL_ACCOUNT_STATS).document(targetId).collection(COL_FOLLOWERS)
                .snapshots()
                .map { snap -> snap.size() }
                .catch { error ->
                    val uid = auth.currentUser?.uid.orEmpty()
                    if (uid.isNotBlank()) handleFlowError(error, OperationType.LIST, path, uid)
                    emit(0)
                },
        )
    }

    fun observeFollowerIds(targetId: String): Flow<List<String>> = flow {
        if (targetId.isBlank() || auth.currentUser == null) {
            emit(emptyList())
            return@flow
        }
        val path = "$COL_ACCOUNT_STATS/$targetId/$COL_FOLLOWERS"
        emitAll(
            db.collection(COL_ACCOUNT_STATS).document(targetId).collection(COL_FOLLOWERS)
                .snapshots()
                .map { snap ->
                    snap.documents
                        .map { doc -> doc.getString("followerId")?.takeIf { it.isNotBlank() } ?: doc.id }
                        .filter { it.isNotBlank() }
                        .distinct()
                }
                .catch { error ->
                    val uid = auth.currentUser?.uid.orEmpty()
                    if (uid.isNotBlank()) handleFlowError(error, OperationType.LIST, path, uid)
                    emit(emptyList())
                },
        )
    }

    fun observeFollowingIdsPublic(targetId: String): Flow<List<String>> = flow {
        if (targetId.isBlank() || auth.currentUser == null) {
            emit(emptyList())
            return@flow
        }
        val path = "$COL_ACCOUNT_STATS/$targetId/$COL_FOLLOWING"
        emitAll(
            db.collection(COL_ACCOUNT_STATS).document(targetId).collection(COL_FOLLOWING)
                .snapshots()
                .map { snap ->
                    snap.documents
                        .map { doc -> doc.getString("targetUserId")?.takeIf { it.isNotBlank() } ?: doc.id }
                        .filter { it.isNotBlank() }
                        .distinct()
                }
                .catch { error ->
                    val uid = auth.currentUser?.uid.orEmpty()
                    if (uid.isNotBlank()) handleFlowError(error, OperationType.LIST, path, uid)
                    emit(emptyList())
                },
        )
    }

    suspend fun syncFollowersMirror(followingIds: Set<String>) {
        val uid = auth.currentUser?.uid ?: return
        followingIds.forEach { targetId ->
            if (targetId.isNotBlank() && targetId != uid) {
                runCatching {
                    val followerRef = db.collection(COL_ACCOUNT_STATS)
                        .document(targetId)
                        .collection(COL_FOLLOWERS)
                        .document(uid)
                    if (!followerRef.get().await().exists()) {
                        followerRef.set(
                            mapOf(
                                "followerId" to uid,
                                "createdAt" to FieldValue.serverTimestamp(),
                            ),
                        ).await()
                    }
                    val followingMirrorRef = db.collection(COL_ACCOUNT_STATS)
                        .document(uid)
                        .collection(COL_FOLLOWING)
                        .document(targetId)
                    if (!followingMirrorRef.get().await().exists()) {
                        followingMirrorRef.set(
                            mapOf(
                                "targetUserId" to targetId,
                                "createdAt" to FieldValue.serverTimestamp(),
                            ),
                        ).await()
                    }
                }
            }
        }
    }

    fun observeFollowing(uid: String): Flow<Set<String>> = flow {
        if (uid.isBlank()) {
            emit(emptySet())
            return@flow
        }
        val path = "$COL_USERS/$uid/$COL_FOLLOWING"
        emitAll(
            db.collection(COL_USERS).document(uid).collection(COL_FOLLOWING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        FollowingDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    ).map { it.targetUserId.ifBlank { it.id } }.filter { it.isNotBlank() }.toSet()
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, uid)
                    throw error
                },
        )
    }

    suspend fun followUser(target: AuthorProfile, actor: Account? = null): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (target.id.isBlank() || target.id == uid) {
            return Result.failure(IllegalArgumentException("لا يمكنك متابعة نفسك."))
        }
        val ref = db.collection(COL_USERS).document(uid).collection(COL_FOLLOWING).document(target.id)
        val followerRef = db.collection(COL_ACCOUNT_STATS).document(target.id).collection(COL_FOLLOWERS).document(uid)
        val followingMirrorRef = db.collection(COL_ACCOUNT_STATS).document(uid).collection(COL_FOLLOWING).document(target.id)
        return try {
            if (!ref.get().await().exists()) {
                ref.set(
                    mapOf(
                        "targetUserId" to target.id,
                        "username" to normalizeUsername(target.username).take(20),
                        "displayName" to target.displayName.trim().take(40).ifBlank { "عضو نبض" },
                        "createdAt" to FieldValue.serverTimestamp(),
                    ),
                ).await()
            }
            if (!followerRef.get().await().exists()) {
                followerRef.set(
                    mapOf(
                        "followerId" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                    ),
                ).await()
            }
            if (!followingMirrorRef.get().await().exists()) {
                runCatching {
                    followingMirrorRef.set(
                        mapOf(
                            "targetUserId" to target.id,
                            "createdAt" to FieldValue.serverTimestamp(),
                        ),
                    ).await()
                }
            }
            if (actor != null && target.id != NabdRepository.OFFICIAL_ID) {
                runCatching {
                    sendActivityNotification(
                        recipientId = target.id,
                        actor = actor,
                        type = "FOLLOW",
                    )
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, ref.path)
            Result.failure(e)
        }
    }

    suspend fun unfollowUser(targetUid: String): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val ref = db.collection(COL_USERS).document(uid).collection(COL_FOLLOWING).document(targetUid)
        val followerRef = db.collection(COL_ACCOUNT_STATS).document(targetUid).collection(COL_FOLLOWERS).document(uid)
        val followingMirrorRef = db.collection(COL_ACCOUNT_STATS).document(uid).collection(COL_FOLLOWING).document(targetUid)
        return try {
            ref.delete().await()
            runCatching { followerRef.delete().await() }
            runCatching { followingMirrorRef.delete().await() }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, ref.path)
            Result.failure(e)
        }
    }

    suspend fun removeFollower(followerUid: String): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (followerUid.isBlank() || followerUid == uid) {
            return Result.failure(IllegalArgumentException("Invalid follower"))
        }
        val followerRef = db.collection(COL_ACCOUNT_STATS).document(uid).collection(COL_FOLLOWERS).document(followerUid)
        val otherFollowingMirrorRef = db.collection(COL_ACCOUNT_STATS).document(followerUid).collection(COL_FOLLOWING).document(uid)
        val otherPrivateFollowingRef = db.collection(COL_USERS).document(followerUid).collection(COL_FOLLOWING).document(uid)
        return try {
            followerRef.delete().await()
            runCatching { otherFollowingMirrorRef.delete().await() }
            runCatching { otherPrivateFollowingRef.delete().await() }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, followerRef.path)
            Result.failure(e)
        }
    }

    fun observeNotifications(uid: String): Flow<List<NotificationItem>> = flow {
        if (uid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "$COL_USERS/$uid/$COL_NOTIFICATIONS"
        emitAll(
            db.collection(COL_USERS).document(uid).collection(COL_NOTIFICATIONS)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(50)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        NotificationDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    ).map { it.toNotificationItem() }
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, uid)
                    throw error
                },
        )
    }

    suspend fun sendActivityNotification(
        recipientId: String,
        actor: Account,
        type: String,
        videoId: String = "",
        videoTitle: String = "",
        preview: String = "",
    ): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (recipientId.isBlank() || recipientId == uid || recipientId == NabdRepository.OFFICIAL_ID) {
            return Result.success(Unit)
        }
        val notifId = "n_${UUID.randomUUID()}"
        val ref = db.collection(COL_USERS).document(recipientId).collection(COL_NOTIFICATIONS).document(notifId)
        return try {
            val payload = mutableMapOf<String, Any>(
                "recipientId" to recipientId,
                "actorId" to uid,
                "actorName" to actor.displayName.trim().take(40).ifBlank { "عضو نبض" },
                "actorUsername" to normalizeUsername(actor.username).take(20),
                "type" to type,
                "read" to false,
                "createdAt" to FieldValue.serverTimestamp(),
            ).apply {
                if (videoId.isNotBlank()) put("videoId", videoId.take(128))
                if (videoTitle.isNotBlank()) put("videoTitle", videoTitle.trim().take(80))
                if (preview.isNotBlank()) put("preview", preview.trim().take(200))
            }
            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Non-fatal notification write skipped: ${e.message}")
            Result.failure(e)
        }
    }

    suspend fun markNotificationRead(notifId: String): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val ref = db.collection(COL_USERS).document(uid).collection(COL_NOTIFICATIONS).document(notifId)
        return try {
            ref.update("read", true).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun markAllNotificationsRead(unreadIds: List<String>): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (unreadIds.isEmpty()) return Result.success(Unit)
        return try {
            val batch = db.batch()
            unreadIds.take(50).forEach { id ->
                val ref = db.collection(COL_USERS).document(uid).collection(COL_NOTIFICATIONS).document(id)
                batch.update(ref, "read", true)
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteNotification(notifId: String): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val ref = db.collection(COL_USERS).document(uid).collection(COL_NOTIFICATIONS).document(notifId)
        return try {
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun submitReport(
        targetType: String,
        targetId: String,
        targetUserId: String,
        reason: String,
        note: String = "",
    ): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val cleanReason = reason.trim().take(80)
        if (cleanReason.length < 2) return Result.failure(IllegalArgumentException("اختر سبب الإبلاغ."))
        val reportId = "rep_${UUID.randomUUID()}"
        val ref = db.collection(COL_REPORTS).document(reportId)
        return try {
            val payload = mutableMapOf<String, Any?>(
                "reporterId" to uid,
                "targetType" to if (targetType == "USER") "USER" else "VIDEO",
                "targetId" to targetId.take(128),
                "reason" to cleanReason,
                "createdAt" to FieldValue.serverTimestamp(),
            ).apply {
                if (targetUserId.isNotBlank()) put("targetUserId", targetUserId.take(128))
                if (note.isNotBlank()) put("note", note.trim().take(300))
            }.filterValues { it != null } as Map<String, Any>
            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, ref.path)
            Result.failure(e)
        }
    }

    suspend fun submitSupportTicket(
        account: Account?,
        category: String,
        message: String,
    ): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val cleanCategory = category.trim().take(40)
        val cleanMessage = message.trim().take(500)
        if (cleanMessage.length < 5) {
            return Result.failure(IllegalArgumentException("اكتب تفاصيل أكثر (5 أحرف على الأقل)."))
        }
        val ticketId = "sup_${UUID.randomUUID()}"
        val ref = db.collection(COL_SUPPORT_TICKETS).document(ticketId)
        return try {
            val payload = mutableMapOf<String, Any>(
                "userId" to uid,
                "category" to cleanCategory.ifBlank { "دعم عام" },
                "message" to cleanMessage,
                "status" to "OPEN",
                "createdAt" to FieldValue.serverTimestamp(),
            ).apply {
                account?.displayName?.trim()?.take(40)?.takeIf { it.isNotBlank() }?.let { put("displayName", it) }
                account?.email?.trim()?.take(320)?.takeIf { it.isNotBlank() }?.let { put("userEmail", it) }
            }
            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, ref.path)
            Result.failure(e)
        }
    }

    // ---------- Comments ----------

    fun observeComments(videoId: String): Flow<List<Comment>> = flow {
        val uid = requireUserId()
        val path = "$COL_VIDEOS/$videoId/$COL_COMMENTS"
        emitAll(
            db.collection(COL_VIDEOS).document(videoId).collection(COL_COMMENTS)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(100)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        CommentDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    ).map { it.toComment() }
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, uid)
                    throw error
                },
        )
    }

    suspend fun addComment(
        videoId: String,
        account: Account,
        textInput: String,
        parentCommentId: String = "",
        replyToName: String = "",
        replyToUsername: String = "",
    ): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val text = textInput.trim()
        if (text.isEmpty()) return Result.failure(IllegalArgumentException("اكتب تعليقاً أولاً."))
        val isReply = parentCommentId.isNotBlank()
        if (isReply && countWords(text) > MAX_REPLY_WORDS) {
            return Result.failure(IllegalArgumentException("الرد يجب ألا يتجاوز $MAX_REPLY_WORDS كلمة."))
        }
        if (text.length > NabdRepository.MAX_COMMENT_LENGTH) {
            return Result.failure(IllegalArgumentException("التعليق طويل جداً. الحد ${NabdRepository.MAX_COMMENT_LENGTH} حرفاً."))
        }
        val safety = ContentSafetyFilter.checkText(text)
        if (!safety.allowed) return Result.failure(IllegalArgumentException(safety.reason))
        val commentId = "c_${UUID.randomUUID()}"
        val ref = db.collection(COL_VIDEOS).document(videoId).collection(COL_COMMENTS).document(commentId)
        return try {
            val payload = mutableMapOf<String, Any?>(
                "videoId" to videoId,
                "authorId" to uid,
                "authorName" to account.displayName.trim().take(40).ifBlank { "عضو نبض" },
                "authorUsername" to normalizeUsername(account.username).take(20),
                "text" to text,
                "createdAt" to FieldValue.serverTimestamp(),
            ).apply {
                if (isReply) {
                    put("parentCommentId", parentCommentId.take(128))
                    if (replyToName.isNotBlank()) put("replyToName", replyToName.trim().take(40))
                    if (replyToUsername.isNotBlank()) put("replyToUsername", normalizeUsername(replyToUsername).take(20))
                }
            }.filterValues { it != null } as Map<String, Any>
            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, ref.path)
            Result.failure(e)
        }
    }

    suspend fun deleteComment(videoId: String, commentId: String): Result<Unit> {
        val ref = db.collection(COL_VIDEOS).document(videoId).collection(COL_COMMENTS).document(commentId)
        return try {
            requireUserId()
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, ref.path)
            Result.failure(e)
        }
    }

    // ---------- Private Encrypted Chats ----------

    fun observeChats(uid: String): Flow<List<ChatSummary>> = flow {
        if (uid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        emitAll(
            db.collection(COL_CHATS)
                .whereArrayContains("participantIds", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        ChatDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    ).mapNotNull { doc ->
                        if (doc.participantIds.size != 2) return@mapNotNull null
                        val otherId = doc.participantIds.firstOrNull { it != uid } ?: return@mapNotNull null
                        val preview = if (doc.lastMessageCiphertext.isNotBlank() && doc.lastMessageIv.isNotBlank()) {
                            NabdCrypto.decryptForChat(
                                chatId = doc.id,
                                participantIds = doc.participantIds,
                                ciphertext = doc.lastMessageCiphertext,
                                iv = doc.lastMessageIv,
                            )
                        } else {
                            "ابدأ محادثة مشفّرة"
                        }
                        ChatSummary(
                            id = doc.id,
                            participantIds = doc.participantIds,
                            otherUserId = otherId,
                            otherDisplayName = doc.participantNames[otherId]?.takeIf { it.isNotBlank() } ?: "عضو نبض",
                            otherUsername = doc.participantUsernames[otherId]?.takeIf { it.isNotBlank() } ?: "member",
                            lastMessagePreview = preview,
                            lastSenderId = doc.lastSenderId,
                            unread = uid in doc.unreadBy,
                            updatedAt = doc.updatedAt?.toDate()?.time ?: doc.createdAt?.toDate()?.time ?: 0L,
                            acceptedBy = doc.acceptedBy,
                            activeCallId = doc.activeCallId,
                            activeCallType = CallType.fromWire(doc.activeCallType),
                            activeCallerId = doc.activeCallerId,
                            activeCallerName = doc.activeCallerName,
                            activeCallStatus = CallStatus.fromWire(doc.activeCallStatus),
                        )
                    }.sortedByDescending { it.updatedAt }
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, COL_CHATS, uid)
                    throw error
                },
        )
    }

    suspend fun getOrCreateChat(myAccount: Account, otherProfile: AuthorProfile): Result<ChatSummary> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (otherProfile.id.isBlank() || otherProfile.id == uid) {
            return Result.failure(IllegalArgumentException("لا يمكنك بدء محادثة مع نفسك."))
        }
        val participants = listOf(uid, otherProfile.id).sorted()
        val chatId = NabdCrypto.buildChatId(uid, otherProfile.id)
        val ref = db.collection(COL_CHATS).document(chatId)
        return try {
            // Query via participantIds so Firestore rules never evaluate resource == null on a missing doc
            val existingListSnap = db.collection(COL_CHATS)
                .whereArrayContains("participantIds", uid)
                .get()
                .await()
            val existingSnap = existingListSnap.documents.firstOrNull { doc ->
                val pIds = doc.get("participantIds") as? List<*> ?: emptyList<Any>()
                doc.id == chatId || (pIds.size == 2 && pIds.contains(uid) && pIds.contains(otherProfile.id))
            }
            if (existingSnap != null) {
                val doc = existingSnap.toObject(
                    ChatDoc::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                )
                val resolvedId = existingSnap.id
                val resolvedParticipants = doc?.participantIds?.takeIf { it.size == 2 } ?: participants
                val preview = if (doc != null && doc.lastMessageCiphertext.isNotBlank() && doc.lastMessageIv.isNotBlank()) {
                    NabdCrypto.decryptForChat(
                        chatId = resolvedId,
                        participantIds = resolvedParticipants,
                        ciphertext = doc.lastMessageCiphertext,
                        iv = doc.lastMessageIv,
                    )
                } else ""
                return Result.success(
                    ChatSummary(
                        id = resolvedId,
                        participantIds = resolvedParticipants,
                        otherUserId = otherProfile.id,
                        otherDisplayName = doc?.participantNames?.get(otherProfile.id)?.takeIf { it.isNotBlank() }
                            ?: otherProfile.displayName,
                        otherUsername = doc?.participantUsernames?.get(otherProfile.id)?.takeIf { it.isNotBlank() }
                            ?: otherProfile.username,
                        lastMessagePreview = preview,
                        lastSenderId = doc?.lastSenderId.orEmpty(),
                        unread = doc?.unreadBy?.contains(uid) == true,
                        updatedAt = doc?.updatedAt?.toDate()?.time
                            ?: doc?.createdAt?.toDate()?.time
                            ?: System.currentTimeMillis(),
                        acceptedBy = doc?.acceptedBy.orEmpty(),
                        activeCallId = doc?.activeCallId.orEmpty(),
                        activeCallType = CallType.fromWire(doc?.activeCallType),
                        activeCallerId = doc?.activeCallerId.orEmpty(),
                        activeCallerName = doc?.activeCallerName.orEmpty(),
                        activeCallStatus = CallStatus.fromWire(doc?.activeCallStatus),
                    ),
                )
            }

            val payload = mapOf(
                "participantIds" to participants,
                "participantNames" to mapOf(
                    uid to myAccount.displayName.trim().take(40).ifBlank { "عضو نبض" },
                    otherProfile.id to otherProfile.displayName.trim().take(40).ifBlank { "عضو نبض" },
                ),
                "participantUsernames" to mapOf(
                    uid to normalizeUsername(myAccount.username).take(20).ifBlank { "member" },
                    otherProfile.id to normalizeUsername(otherProfile.username).take(20).ifBlank { "member" },
                ),
                "unreadBy" to emptyList<String>(),
                "acceptedBy" to listOf(uid),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            ref.set(payload).await()
            Result.success(
                ChatSummary(
                    id = chatId,
                    participantIds = participants,
                    otherUserId = otherProfile.id,
                    otherDisplayName = otherProfile.displayName,
                    otherUsername = otherProfile.username,
                    lastMessagePreview = "",
                    lastSenderId = "",
                    unread = false,
                    updatedAt = System.currentTimeMillis(),
                    acceptedBy = listOf(uid),
                ),
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, ref.path)
            Result.failure(e)
        }
    }

    fun observeMessages(chat: ChatSummary, uid: String): Flow<List<ChatMessageItem>> = flow {
        val path = "$COL_CHATS/${chat.id}/$COL_MESSAGES"
        emitAll(
            db.collection(COL_CHATS).document(chat.id).collection(COL_MESSAGES)
                .whereArrayContains("participantIds", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        ChatMessageDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    ).map { doc ->
                        val text = when {
                            doc.expired || doc.ciphertext == "EXPIRED" -> ""
                            doc.encrypted -> NabdCrypto.decryptForChat(
                                chatId = chat.id,
                                participantIds = doc.participantIds.ifEmpty { chat.participantIds },
                                ciphertext = doc.ciphertext,
                                iv = doc.iv,
                            )
                            else -> doc.ciphertext
                        }
                        ChatMessageItem(
                            id = doc.id,
                            chatId = chat.id,
                            senderId = doc.senderId,
                            text = text,
                            messageType = doc.messageType,
                            encrypted = doc.encrypted,
                            createdAt = doc.createdAt?.toDate()?.time ?: System.currentTimeMillis(),
                            durationMs = doc.durationMs,
                            expiresAfterSec = doc.expiresAfterSec.toInt(),
                            openedAtMs = doc.openedAtMs,
                            openedBy = doc.openedBy,
                            expired = doc.expired || doc.ciphertext == "EXPIRED",
                        )
                    }.sortedBy { it.createdAt }
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, uid)
                    throw error
                },
        )
    }

    suspend fun sendEncryptedMessage(
        chat: ChatSummary,
        plaintext: String,
        messageType: String = "TEXT",
    ): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val clean = plaintext.trim()
        if (clean.isEmpty()) return Result.failure(IllegalArgumentException("اكتب رسالة أولاً."))
        if (clean.length > 1000) return Result.failure(IllegalArgumentException("الرسالة طويلة جداً (الحد 1000 حرف)."))

        val msgId = "m_${UUID.randomUUID()}"
        val chatRef = db.collection(COL_CHATS).document(chat.id)
        val msgRef = chatRef.collection(COL_MESSAGES).document(msgId)
        return try {
            val encrypted = NabdCrypto.encryptForChat(chat.id, chat.participantIds, clean)
            val batch = db.batch()
            batch.set(
                msgRef,
                mapOf(
                    "chatId" to chat.id,
                    "participantIds" to chat.participantIds,
                    "senderId" to uid,
                    "ciphertext" to encrypted.ciphertext,
                    "iv" to encrypted.iv,
                    "messageType" to messageType,
                    "encrypted" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                ),
            )
            batch.update(
                chatRef,
                mapOf(
                    "lastMessageCiphertext" to encrypted.ciphertext.take(2000),
                    "lastMessageIv" to encrypted.iv,
                    "lastSenderId" to uid,
                    "unreadBy" to listOf(chat.otherUserId),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, msgRef.path)
            Result.failure(e)
        }
    }

    suspend fun sendEncryptedImageMessage(
        chat: ChatSummary,
        jpegBytes: ByteArray,
        previewLabel: String = "📷 صورة",
    ): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (jpegBytes.isEmpty()) return Result.failure(IllegalArgumentException("تعذر قراءة الصورة."))
        val base64Image = Base64.encodeToString(jpegBytes, Base64.NO_WRAP)
        val msgId = "m_${UUID.randomUUID()}"
        val chatRef = db.collection(COL_CHATS).document(chat.id)
        val msgRef = chatRef.collection(COL_MESSAGES).document(msgId)
        return try {
            val encryptedImage = NabdCrypto.encryptForChat(chat.id, chat.participantIds, base64Image)
            if (encryptedImage.ciphertext.length > 550_000) {
                return Result.failure(IllegalArgumentException("حجم الصورة كبير جداً حتى بعد الضغط، اختر صورة أصغر."))
            }
            val encryptedPreview = NabdCrypto.encryptForChat(chat.id, chat.participantIds, previewLabel)
            val batch = db.batch()
            batch.set(
                msgRef,
                mapOf(
                    "chatId" to chat.id,
                    "participantIds" to chat.participantIds,
                    "senderId" to uid,
                    "ciphertext" to encryptedImage.ciphertext,
                    "iv" to encryptedImage.iv,
                    "messageType" to "IMAGE",
                    "encrypted" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                ),
            )
            batch.update(
                chatRef,
                mapOf(
                    "lastMessageCiphertext" to encryptedPreview.ciphertext.take(2000),
                    "lastMessageIv" to encryptedPreview.iv,
                    "lastSenderId" to uid,
                    "unreadBy" to listOf(chat.otherUserId),
                    "acceptedBy" to (chat.acceptedBy + uid).distinct().take(2),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, msgRef.path)
            Result.failure(e)
        }
    }

    suspend fun sendTimedPhotoMessage(
        chat: ChatSummary,
        jpegBytes: ByteArray,
        expiresAfterSec: Int,
        previewLabel: String = "⏱ صورة مؤقتة",
    ): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (jpegBytes.isEmpty()) return Result.failure(IllegalArgumentException("تعذر قراءة الصورة."))
        val safeTimer = expiresAfterSec.coerceIn(5, 60)
        val base64Image = Base64.encodeToString(jpegBytes, Base64.NO_WRAP)
        val msgId = "m_${UUID.randomUUID()}"
        val chatRef = db.collection(COL_CHATS).document(chat.id)
        val msgRef = chatRef.collection(COL_MESSAGES).document(msgId)
        return try {
            val encryptedImage = NabdCrypto.encryptForChat(chat.id, chat.participantIds, base64Image)
            if (encryptedImage.ciphertext.length > 550_000) {
                return Result.failure(IllegalArgumentException("حجم الصورة كبير جداً حتى بعد الضغط، اختر صورة أصغر."))
            }
            val encryptedPreview = NabdCrypto.encryptForChat(chat.id, chat.participantIds, previewLabel)
            val batch = db.batch()
            batch.set(
                msgRef,
                mapOf(
                    "chatId" to chat.id,
                    "participantIds" to chat.participantIds,
                    "senderId" to uid,
                    "ciphertext" to encryptedImage.ciphertext,
                    "iv" to encryptedImage.iv,
                    "messageType" to "TIMED_IMAGE",
                    "encrypted" to true,
                    "expiresAfterSec" to safeTimer.toLong(),
                    "openedAtMs" to 0L,
                    "openedBy" to "",
                    "expired" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                ),
            )
            batch.update(
                chatRef,
                mapOf(
                    "lastMessageCiphertext" to encryptedPreview.ciphertext.take(2000),
                    "lastMessageIv" to encryptedPreview.iv,
                    "lastSenderId" to uid,
                    "unreadBy" to listOf(chat.otherUserId),
                    "acceptedBy" to (chat.acceptedBy + uid).distinct().take(2),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, msgRef.path)
            Result.failure(e)
        }
    }

    suspend fun markTimedPhotoOpened(chat: ChatSummary, messageId: String): Result<Long> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val openedAt = System.currentTimeMillis()
        val msgRef = db.collection(COL_CHATS).document(chat.id).collection(COL_MESSAGES).document(messageId)
        return try {
            msgRef.update(
                mapOf(
                    "openedAtMs" to openedAt,
                    "openedBy" to uid,
                ),
            ).await()
            Result.success(openedAt)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun expireAndDeleteTimedPhoto(chat: ChatSummary, messageId: String): Result<Unit> {
        val msgRef = db.collection(COL_CHATS).document(chat.id).collection(COL_MESSAGES).document(messageId)
        return try {
            requireUserId()
            // Wipe ciphertext on server immediately before deleting so neither side can read cached payload
            runCatching {
                msgRef.update(
                    mapOf(
                        "expired" to true,
                        "ciphertext" to "EXPIRED",
                        "iv" to "EXPIRED",
                    ),
                ).await()
            }
            msgRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun sendEncryptedVoiceMessage(
        chat: ChatSummary,
        audioBytes: ByteArray,
        durationMs: Long,
        previewLabel: String = "🎤 رسالة صوتية",
    ): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (audioBytes.isEmpty()) return Result.failure(IllegalArgumentException("التسجيل الصوتي فارغ."))
        val base64Audio = Base64.encodeToString(audioBytes, Base64.NO_WRAP)
        val msgId = "m_${UUID.randomUUID()}"
        val chatRef = db.collection(COL_CHATS).document(chat.id)
        val msgRef = chatRef.collection(COL_MESSAGES).document(msgId)
        return try {
            val encryptedAudio = NabdCrypto.encryptForChat(chat.id, chat.participantIds, base64Audio)
            if (encryptedAudio.ciphertext.length > 550_000) {
                return Result.failure(IllegalArgumentException("الرسالة الصوتية طويلة جداً. سجّل مقطعاً أقصر."))
            }
            val encryptedPreview = NabdCrypto.encryptForChat(chat.id, chat.participantIds, previewLabel)
            val batch = db.batch()
            batch.set(
                msgRef,
                mapOf(
                    "chatId" to chat.id,
                    "participantIds" to chat.participantIds,
                    "senderId" to uid,
                    "ciphertext" to encryptedAudio.ciphertext,
                    "iv" to encryptedAudio.iv,
                    "messageType" to "VOICE",
                    "encrypted" to true,
                    "durationMs" to durationMs.coerceIn(0L, 600_000L),
                    "createdAt" to FieldValue.serverTimestamp(),
                ),
            )
            batch.update(
                chatRef,
                mapOf(
                    "lastMessageCiphertext" to encryptedPreview.ciphertext.take(2000),
                    "lastMessageIv" to encryptedPreview.iv,
                    "lastSenderId" to uid,
                    "unreadBy" to listOf(chat.otherUserId),
                    "acceptedBy" to (chat.acceptedBy + uid).distinct().take(2),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, msgRef.path)
            Result.failure(e)
        }
    }

    suspend fun acceptChatRequest(chat: ChatSummary): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val ref = db.collection(COL_CHATS).document(chat.id)
        return try {
            ref.update(
                mapOf(
                    "acceptedBy" to (chat.acceptedBy + uid).distinct().take(2),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, ref.path)
            Result.failure(e)
        }
    }

    suspend fun deleteChatCompletely(chat: ChatSummary): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val chatRef = db.collection(COL_CHATS).document(chat.id)
        return try {
            // Delete calls + nested WebRTC signals first
            val callsSnap = runCatching {
                chatRef.collection(COL_CALLS).whereArrayContains("participantIds", uid).get().await()
            }.getOrNull()
            callsSnap?.documents?.forEach { callDoc ->
                val sigSnap = runCatching {
                    callDoc.reference.collection(COL_SIGNALS).whereArrayContains("participantIds", uid).get().await()
                }.getOrNull()
                sigSnap?.documents?.forEach { sigDoc -> runCatching { sigDoc.reference.delete().await() } }
                runCatching { callDoc.reference.delete().await() }
            }
            // Delete parent chat doc so rules also authorize cleaning up all peer messages
            runCatching { chatRef.delete().await() }
            val msgsSnap = runCatching {
                chatRef.collection(COL_MESSAGES).whereArrayContains("participantIds", uid).get().await()
            }.getOrNull()
            msgsSnap?.documents?.forEach { msgDoc -> runCatching { msgDoc.reference.delete().await() } }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, chatRef.path)
            Result.failure(e)
        }
    }

    suspend fun markChatRead(chat: ChatSummary): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (!chat.unread) return Result.success(Unit)
        val ref = db.collection(COL_CHATS).document(chat.id)
        return try {
            ref.update(
                mapOf(
                    "unreadBy" to emptyList<String>(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, ref.path)
            Result.failure(e)
        }
    }

    suspend fun deleteMessage(chatId: String, messageId: String): Result<Unit> {
        val ref = db.collection(COL_CHATS).document(chatId).collection(COL_MESSAGES).document(messageId)
        return try {
            requireUserId()
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, ref.path)
            Result.failure(e)
        }
    }

    // ---------- In-Chat Voice/Video Call Signaling ----------

    suspend fun startCall(
        chat: ChatSummary,
        callerAccount: Account,
        callType: CallType,
    ): Result<ActiveCallState> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val callId = "call_${UUID.randomUUID()}"
        val chatRef = db.collection(COL_CHATS).document(chat.id)
        val callRef = chatRef.collection(COL_CALLS).document(callId)
        return try {
            val batch = db.batch()
            batch.set(
                callRef,
                mapOf(
                    "chatId" to chat.id,
                    "participantIds" to chat.participantIds,
                    "callerId" to uid,
                    "calleeId" to chat.otherUserId,
                    "callerName" to callerAccount.displayName.take(40).ifBlank { "عضو نبض" },
                    "callType" to callType.wire,
                    "status" to CallStatus.RINGING.wire,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            )
            batch.update(
                chatRef,
                mapOf(
                    "activeCallId" to callId,
                    "activeCallType" to callType.wire,
                    "activeCallerId" to uid,
                    "activeCallerName" to callerAccount.displayName.take(40).ifBlank { "عضو نبض" },
                    "activeCallStatus" to CallStatus.RINGING.wire,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            )
            batch.commit().await()
            Result.success(
                ActiveCallState(
                    chatId = chat.id,
                    callId = callId,
                    participantIds = chat.participantIds,
                    callerId = uid,
                    calleeId = chat.otherUserId,
                    peerName = chat.otherDisplayName,
                    callType = callType,
                    status = CallStatus.RINGING,
                    isIncoming = false,
                ),
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, callRef.path)
            Result.failure(e)
        }
    }

    fun observeCall(chatId: String, callId: String): Flow<CallStatus> = flow {
        val uid = requireUserId()
        val path = "$COL_CHATS/$chatId/$COL_CALLS/$callId"
        emitAll(
            db.collection(COL_CHATS).document(chatId).collection(COL_CALLS).document(callId)
                .snapshots()
                .map { snap ->
                    val doc = snap.toObject(
                        CallSessionDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    )
                    CallStatus.fromWire(doc?.status)
                }
                .catch { error ->
                    handleFlowError(error, OperationType.GET, path, uid)
                    throw error
                },
        )
    }

    suspend fun updateCallStatus(
        call: ActiveCallState,
        newStatus: CallStatus,
    ): Result<Unit> {
        val chatRef = db.collection(COL_CHATS).document(call.chatId)
        val callRef = chatRef.collection(COL_CALLS).document(call.callId)
        return try {
            requireUserId()
            val batch = db.batch()
            batch.update(
                callRef,
                mapOf(
                    "status" to newStatus.wire,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            )
            batch.update(
                chatRef,
                mapOf(
                    "activeCallStatus" to newStatus.wire,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, callRef.path)
            Result.failure(e)
        }
    }

    suspend fun sendCallSignal(
        call: ActiveCallState,
        signalType: String,
        payload: String,
        sdpMid: String = "",
        sdpMLineIndex: Int = 0,
    ): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val sigId = "sig_${UUID.randomUUID()}"
        val ref = db.collection(COL_CHATS)
            .document(call.chatId)
            .collection(COL_CALLS)
            .document(call.callId)
            .collection(COL_SIGNALS)
            .document(sigId)
        return try {
            val map = mutableMapOf<String, Any>(
                "chatId" to call.chatId,
                "callId" to call.callId,
                "participantIds" to call.participantIds,
                "senderId" to uid,
                "signalType" to signalType,
                "payload" to payload.take(24_000),
                "createdAt" to FieldValue.serverTimestamp(),
            ).apply {
                if (sdpMid.isNotBlank()) put("sdpMid", sdpMid.take(64))
                if (signalType == "ICE") put("sdpMLineIndex", sdpMLineIndex.coerceIn(0, 32).toLong())
            }
            ref.set(map).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun observeCallSignals(chatId: String, callId: String, uid: String): Flow<List<CallSignalDoc>> = flow {
        if (chatId.isBlank() || callId.isBlank() || uid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "$COL_CHATS/$chatId/$COL_CALLS/$callId/$COL_SIGNALS"
        emitAll(
            db.collection(COL_CHATS).document(chatId)
                .collection(COL_CALLS).document(callId)
                .collection(COL_SIGNALS)
                .whereArrayContains("participantIds", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        CallSignalDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    ).sortedBy { it.createdAt?.toDate()?.time ?: 0L }
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, uid)
                    emit(emptyList())
                },
        )
    }

    // ---------- Stories (24h Ephemeral Stories) ----------

    fun observeStories(videosDir: File): Flow<List<StoryItem>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection(COL_STORIES)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(100)
                .snapshots()
                .map { snap ->
                    val now = System.currentTimeMillis()
                    snap.toObjects(
                        StoryDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    ).mapNotNull { doc -> mapStoryDoc(doc, videosDir, now) }
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, COL_STORIES, uid)
                    emit(emptyList())
                },
        )
    }

    private fun mapStoryDoc(doc: StoryDoc, videosDir: File, nowMs: Long): StoryItem? {
        if (doc.expiresAtMs in 1L..nowMs) return null
        val localFile = if (doc.localFileName.isNotBlank()) File(videosDir, doc.localFileName) else null
        val localAudioFile = if (doc.audioFileName.isNotBlank()) File(videosDir, doc.audioFileName) else null
        val hasRemote = doc.sourceUrl.startsWith("https://") || doc.sourceUrl.startsWith("http://")
        val hasLocal = localFile != null && localFile.isFile && localFile.length() > 0L
        val hasInline = doc.inlineDataUri.startsWith("data:image/")
        if (!hasRemote && !hasLocal && !hasInline) return null

        val resolvedAudioSource = when {
            doc.audioSourceUrl.startsWith("https://") || doc.audioSourceUrl.startsWith("http://") -> doc.audioSourceUrl
            localAudioFile != null && localAudioFile.isFile && localAudioFile.length() > 0L -> localAudioFile.absolutePath
            else -> ""
        }
        val resolvedAudioType = when {
            doc.audioSourceUrl.startsWith("https://") || doc.audioSourceUrl.startsWith("http://") -> "REMOTE"
            resolvedAudioSource.isNotBlank() -> "FILE"
            else -> ""
        }
        return StoryItem(
            id = doc.id,
            ownerId = doc.ownerId,
            authorName = doc.authorName.ifBlank { "عضو نبض" },
            authorUsername = doc.authorUsername.ifBlank { "member" },
            authorPhotoUrl = doc.authorPhotoUrl,
            mediaType = doc.mediaType.ifBlank { "PHOTO" },
            sourceType = if (hasRemote) SourceType.REMOTE else SourceType.FILE,
            source = when {
                hasRemote -> doc.sourceUrl
                hasLocal && localFile != null -> localFile.absolutePath
                else -> ""
            },
            storagePath = doc.storagePath,
            localFileName = doc.localFileName,
            inlineDataUri = doc.inlineDataUri,
            audioSourceType = resolvedAudioType,
            audioSource = resolvedAudioSource,
            audioFileName = doc.audioFileName,
            audioTitle = doc.audioTitle,
            audioMimeType = doc.audioMimeType,
            mimeType = doc.mimeType.ifBlank { if (doc.mediaType == "VIDEO") "video/mp4" else "image/jpeg" },
            caption = doc.caption,
            createdAt = doc.createdAt?.toDate()?.time ?: System.currentTimeMillis(),
            expiresAtMs = doc.expiresAtMs,
        )
    }

    suspend fun publishStoryMetadata(story: StoryItem, account: Account): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val ref = db.collection(COL_STORIES).document(story.id)
        return try {
            val safePhotoUrl = account.photoUrl.take(40_000).takeIf {
                it.startsWith("https://") || it.startsWith("http://") || it.startsWith("data:image/")
            }.orEmpty()
            val payload = mutableMapOf<String, Any?>(
                "ownerId" to uid,
                "authorName" to account.displayName.trim().take(40).ifBlank { "عضو نبض" },
                "authorUsername" to normalizeUsername(account.username).ifBlank { "member" },
                "mediaType" to if (story.isPhoto) "PHOTO" else "VIDEO",
                "sourceType" to if (story.sourceType == SourceType.REMOTE) "REMOTE" else "FILE",
                "mimeType" to story.mimeType.ifBlank { if (story.isPhoto) "image/jpeg" else "video/mp4" }.take(60),
                "expiresAtMs" to story.expiresAtMs,
                "createdAt" to FieldValue.serverTimestamp(),
            ).apply {
                if (safePhotoUrl.isNotBlank()) put("authorPhotoUrl", safePhotoUrl)
                if (story.sourceType == SourceType.REMOTE && story.source.isNotBlank()) put("sourceUrl", story.source.take(1000))
                if (story.storagePath.isNotBlank()) put("storagePath", story.storagePath.take(400))
                if (story.localFileName.isNotBlank()) put("localFileName", story.localFileName.take(160))
                if (story.inlineDataUri.startsWith("data:image/") && story.inlineDataUri.length <= 350_000) {
                    put("inlineDataUri", story.inlineDataUri)
                }
                if (story.audioSourceType.isNotBlank()) put("audioSourceType", story.audioSourceType)
                if (story.audioSourceType == "REMOTE" && story.audioSource.isNotBlank()) {
                    put("audioSourceUrl", story.audioSource.take(1000))
                }
                if (story.audioFileName.isNotBlank()) put("audioFileName", story.audioFileName.take(160))
                if (story.audioTitle.isNotBlank()) put("audioTitle", story.audioTitle.take(80))
                if (story.audioMimeType.isNotBlank()) put("audioMimeType", story.audioMimeType.take(60))
                if (story.caption.isNotBlank()) put("caption", story.caption.trim().take(200))
            }.filterValues { it != null } as Map<String, Any>
            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, ref.path)
            Result.failure(e)
        }
    }

    suspend fun deleteStory(story: StoryItem, videosDir: File): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (story.ownerId != uid) {
            return Result.failure(IllegalAccessException("يمكنك حذف قصصك فقط."))
        }
        val ref = db.collection(COL_STORIES).document(story.id)
        return try {
            ref.delete().await()
            if (story.localFileName.isNotBlank()) runCatching { File(videosDir, story.localFileName).delete() }
            if (story.audioFileName.isNotBlank()) runCatching { File(videosDir, story.audioFileName).delete() }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, ref.path)
            Result.failure(e)
        }
    }

    // ---------- Cloud Sounds Library (TikTok/Instagram Style) ----------

    fun observeSounds(): Flow<List<SoundItem>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection(COL_SOUNDS)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(100)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        SoundDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    ).map { it.toSoundItem() }
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, COL_SOUNDS, uid)
                    emit(emptyList())
                },
        )
    }

    suspend fun saveSoundToCloud(
        title: String,
        sourceVideoId: String,
        sourceVideoTitle: String,
        creatorName: String,
        creatorUsername: String,
        audioDataUri: String,
        mimeType: String,
        durationMs: Long,
    ): Result<SoundItem> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val cleanTitle = title.trim().take(80).ifBlank { "الصوت الأصلي" }
        val safety = ContentSafetyFilter.checkText(cleanTitle)
        if (!safety.allowed) return Result.failure(IllegalArgumentException(safety.reason))
        if (!audioDataUri.startsWith("data:audio/") || audioDataUri.length > 680_000) {
            return Result.failure(IllegalArgumentException("حجم أو صيغة الصوت غير صالحة للحفظ السحابي."))
        }
        val soundId = "snd_${UUID.randomUUID()}"
        val ref = db.collection(COL_SOUNDS).document(soundId)
        val safeCreatorName = creatorName.trim().take(40).ifBlank { "عضو نبض" }
        val safeCreatorUsername = normalizeUsername(creatorUsername).take(20).ifBlank { "member" }
        val safeMime = mimeType.trim().take(60).ifBlank { "audio/mp4" }
        return try {
            val payload = mutableMapOf<String, Any>(
                "title" to cleanTitle,
                "ownerId" to uid,
                "creatorName" to safeCreatorName,
                "creatorUsername" to safeCreatorUsername,
                "audioDataUri" to audioDataUri,
                "mimeType" to safeMime,
                "durationMs" to durationMs.coerceAtLeast(0L),
                "useCount" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
            ).apply {
                if (sourceVideoId.isNotBlank()) put("sourceVideoId", sourceVideoId.take(128))
                if (sourceVideoTitle.isNotBlank()) put("sourceVideoTitle", sourceVideoTitle.trim().take(80))
            }
            ref.set(payload).await()
            Result.success(
                SoundItem(
                    id = soundId,
                    title = cleanTitle,
                    ownerId = uid,
                    creatorName = safeCreatorName,
                    creatorUsername = safeCreatorUsername,
                    sourceVideoId = sourceVideoId,
                    sourceVideoTitle = sourceVideoTitle,
                    audioDataUri = audioDataUri,
                    mimeType = safeMime,
                    durationMs = durationMs.coerceAtLeast(0L),
                    useCount = 0,
                    createdAt = System.currentTimeMillis(),
                ),
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, ref.path)
            Result.failure(e)
        }
    }

    suspend fun incrementSoundUseCount(soundId: String): Result<Unit> {
        if (soundId.isBlank()) return Result.success(Unit)
        val ref = db.collection(COL_SOUNDS).document(soundId)
        return try {
            requireUserId()
            ref.update("useCount", FieldValue.increment(1L)).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteSound(soundId: String): Result<Unit> {
        val ref = db.collection(COL_SOUNDS).document(soundId)
        return try {
            requireUserId()
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, ref.path)
            Result.failure(e)
        }
    }

    // ---------- Settings: Manage & Clear User Data ----------

    suspend fun clearAllMyInteractionsByType(type: String): Result<Int> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        return try {
            val snap = db.collection(COL_USERS).document(uid).collection(COL_INTERACTIONS).get().await()
            var cleared = 0
            snap.documents.forEach { doc ->
                val cur = doc.toObject(InteractionDoc::class.java) ?: return@forEach
                val nextLiked = if (type == "LIKE") false else cur.liked
                val nextSaved = if (type == "SAVE") false else cur.saved
                val nextReposted = if (type == "REPOST") false else cur.reposted
                val changed = nextLiked != cur.liked || nextSaved != cur.saved || nextReposted != cur.reposted
                if (changed) {
                    if (!nextLiked && !nextSaved && !nextReposted) {
                        doc.reference.delete().await()
                    } else {
                        doc.reference.update(
                            mapOf(
                                "liked" to nextLiked,
                                "saved" to nextSaved,
                                "reposted" to nextReposted,
                                "updatedAt" to FieldValue.serverTimestamp(),
                            ),
                        ).await()
                    }
                    cleared++
                }
            }
            Result.success(cleared)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "$COL_USERS/$uid/$COL_INTERACTIONS")
            Result.failure(e)
        }
    }

    suspend fun deleteAllMyComments(videoIds: List<String>): Result<Int> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        return try {
            val allVideoIds = videoIds.toMutableSet()
            runCatching {
                val vidsSnap = db.collection(COL_VIDEOS).get().await()
                vidsSnap.documents.forEach { allVideoIds.add(it.id) }
            }
            var deleted = 0
            allVideoIds.forEach { vid ->
                runCatching {
                    val commentsSnap = db.collection(COL_VIDEOS).document(vid)
                        .collection(COL_COMMENTS)
                        .whereEqualTo("authorId", uid)
                        .get()
                        .await()
                    commentsSnap.documents.forEach { cDoc ->
                        runCatching {
                            cDoc.reference.delete().await()
                            deleted++
                        }
                    }
                }
            }
            Result.success(deleted)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, COL_COMMENTS)
            Result.failure(e)
        }
    }

    suspend fun clearAllMyFollowers(): Result<Int> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        return try {
            val snap = db.collection(COL_ACCOUNT_STATS).document(uid).collection(COL_FOLLOWERS).get().await()
            var removed = 0
            snap.documents.forEach { doc ->
                val followerId = doc.getString("followerId")?.takeIf { it.isNotBlank() } ?: doc.id
                runCatching {
                    doc.reference.delete().await()
                    removed++
                }
                if (followerId.isNotBlank() && followerId != uid) {
                    runCatching {
                        db.collection(COL_ACCOUNT_STATS).document(followerId)
                            .collection(COL_FOLLOWING).document(uid).delete().await()
                    }
                    runCatching {
                        db.collection(COL_USERS).document(followerId)
                            .collection(COL_FOLLOWING).document(uid).delete().await()
                    }
                }
            }
            Result.success(removed)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "$COL_ACCOUNT_STATS/$uid/$COL_FOLLOWERS")
            Result.failure(e)
        }
    }

    suspend fun unfollowAll(): Result<Int> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        return try {
            val snap = db.collection(COL_USERS).document(uid).collection(COL_FOLLOWING).get().await()
            var removed = 0
            snap.documents.forEach { doc ->
                val targetId = doc.getString("targetUserId")?.takeIf { it.isNotBlank() } ?: doc.id
                runCatching {
                    doc.reference.delete().await()
                    removed++
                }
                if (targetId.isNotBlank() && targetId != uid) {
                    runCatching {
                        db.collection(COL_ACCOUNT_STATS).document(uid)
                            .collection(COL_FOLLOWING).document(targetId).delete().await()
                    }
                    runCatching {
                        db.collection(COL_ACCOUNT_STATS).document(targetId)
                            .collection(COL_FOLLOWERS).document(uid).delete().await()
                    }
                }
            }
            Result.success(removed)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "$COL_USERS/$uid/$COL_FOLLOWING")
            Result.failure(e)
        }
    }

    suspend fun deleteAllMyPosts(videosDir: File): Result<Int> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        return try {
            val snap = db.collection(COL_VIDEOS).whereEqualTo("ownerId", uid).get().await()
            var deleted = 0
            snap.documents.forEach { doc ->
                val vDoc = doc.toObject(VideoDoc::class.java)
                runCatching {
                    doc.reference.delete().await()
                    deleted++
                }
                if (vDoc != null) {
                    if (vDoc.localFileName.isNotBlank()) runCatching { File(videosDir, vDoc.localFileName).delete() }
                    if (vDoc.audioFileName.isNotBlank()) runCatching { File(videosDir, vDoc.audioFileName).delete() }
                }
            }
            Result.success(deleted)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, COL_VIDEOS)
            Result.failure(e)
        }
    }

    // ---------- Full Account Deletion ----------

    suspend fun deleteAccountCompletely(
        videosDir: File,
        clearLocalState: () -> Unit,
    ): AccountDeletionResult {
        val user = auth.currentUser ?: return AccountDeletionResult.Error("لا يوجد حساب مسجّل حالياً.")
        val uid = user.uid
        return try {
            // 1. Delete user-owned videos/photos/audio from Firestore & local disk
            val videosSnap = db.collection(COL_VIDEOS).whereEqualTo("ownerId", uid).get().await()
            videosSnap.documents.forEach { doc ->
                val vDoc = doc.toObject(VideoDoc::class.java)
                if (vDoc != null) {
                    if (vDoc.localFileName.isNotBlank()) runCatching { File(videosDir, vDoc.localFileName).delete() }
                    if (vDoc.audioFileName.isNotBlank()) runCatching { File(videosDir, vDoc.audioFileName).delete() }
                }
                runCatching { doc.reference.delete().await() }
            }
            val storiesSnap = db.collection(COL_STORIES).whereEqualTo("ownerId", uid).get().await()
            storiesSnap.documents.forEach { doc ->
                val sDoc = doc.toObject(StoryDoc::class.java)
                if (sDoc != null) {
                    if (sDoc.localFileName.isNotBlank()) runCatching { File(videosDir, sDoc.localFileName).delete() }
                    if (sDoc.audioFileName.isNotBlank()) runCatching { File(videosDir, sDoc.audioFileName).delete() }
                }
                runCatching { doc.reference.delete().await() }
            }

            // 2. Delete owner-only interactions, blocked, following & notifications subcollections
            val interSnap = db.collection(COL_USERS).document(uid).collection(COL_INTERACTIONS).get().await()
            interSnap.documents.forEach { doc -> runCatching { doc.reference.delete().await() } }
            val blockedSnap = db.collection(COL_USERS).document(uid).collection(COL_BLOCKED).get().await()
            blockedSnap.documents.forEach { doc -> runCatching { doc.reference.delete().await() } }
            val blockedChatsSnap = db.collection(COL_USERS).document(uid).collection(COL_BLOCKED_CHATS).get().await()
            blockedChatsSnap.documents.forEach { doc -> runCatching { doc.reference.delete().await() } }
            val followingSnap = db.collection(COL_USERS).document(uid).collection(COL_FOLLOWING).get().await()
            followingSnap.documents.forEach { doc ->
                val targetId = doc.getString("targetUserId")?.takeIf { it.isNotBlank() } ?: doc.id
                runCatching { doc.reference.delete().await() }
                runCatching {
                    db.collection(COL_ACCOUNT_STATS).document(uid).collection(COL_FOLLOWING).document(targetId).delete().await()
                }
                runCatching {
                    db.collection(COL_ACCOUNT_STATS).document(targetId).collection(COL_FOLLOWERS).document(uid).delete().await()
                }
            }
            val notifSnap = db.collection(COL_USERS).document(uid).collection(COL_NOTIFICATIONS).get().await()
            notifSnap.documents.forEach { doc -> runCatching { doc.reference.delete().await() } }

            // 3. Delete public profile and private user document
            runCatching { db.collection(COL_PUBLIC_PROFILES).document(uid).delete().await() }
            runCatching { db.collection(COL_USERS).document(uid).delete().await() }

            // 4. Clear local device caches
            clearLocalState()

            // 5. Delete Firebase Auth account
            user.delete().await()
            AccountDeletionResult.Success
        } catch (e: FirebaseAuthRecentLoginRequiredException) {
            Log.w(TAG, "Account delete requires recent login", e)
            AccountDeletionResult.RequiresReauth
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "$COL_USERS/$uid")
            AccountDeletionResult.Error("تعذر إتمام حذف الحساب. تأكد من الاتصال وحاول مجدداً.")
        }
    }

    // ---------- Helpers ----------

    private fun handleFlowError(error: Throwable, op: OperationType, path: String, uid: String) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, op, path)
        }
    }

    private fun defaultDisplayNameFor(user: FirebaseUser): String =
        user.displayName?.trim()?.take(30)?.takeIf { it.isNotBlank() }
            ?: user.email?.substringBefore('@')?.take(30)?.takeIf { it.isNotBlank() }
            ?: "عضو نبض"

    private fun defaultUsernameFor(user: FirebaseUser): String {
        val base = user.email?.substringBefore('@')?.lowercase().orEmpty()
            .replace(Regex("[^a-z0-9._]"), "")
            .take(12)
        val suffix = user.uid.lowercase().filter { it.isLetterOrDigit() }.take(4)
        val combined = if (base.length >= 3) "${base}_$suffix" else "nabd_$suffix"
        return combined.take(20).let { if (it.length < 3) "${it}123" else it }
    }

    private fun normalizeUsername(raw: String): String =
        raw.trim().removePrefix("@").lowercase()

    companion object {
        private const val TAG = "NabdFirebaseRepo"
        const val COL_USERS = "users"
        const val COL_PUBLIC_PROFILES = "publicProfiles"
        const val COL_INTERACTIONS = "interactions"
        const val COL_BLOCKED = "blocked"
        const val COL_BLOCKED_CHATS = "blockedChats"
        const val COL_FOLLOWING = "following"
        const val COL_NOTIFICATIONS = "notifications"
        const val COL_ACCOUNT_STATS = "accountStats"
        const val COL_FOLLOWERS = "followers"
        const val COL_VIDEOS = "videos"
        const val COL_STORIES = "stories"
        const val COL_SOUNDS = "sounds"
        const val COL_COMMENTS = "comments"
        const val COL_CHATS = "chats"
        const val COL_MESSAGES = "messages"
        const val COL_CALLS = "calls"
        const val COL_SIGNALS = "signals"
        const val COL_REPORTS = "reports"
        const val COL_SUPPORT_TICKETS = "supportTickets"
        private val USERNAME_REGEX = Regex("^[a-z0-9._]{3,20}$")
    }
}
