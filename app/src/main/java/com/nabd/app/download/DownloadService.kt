package com.nabd.app.download

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.IBinder
import android.os.StatFs
import android.os.SystemClock
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import androidx.annotation.RequiresApi
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.nabd.app.MainActivity
import com.nabd.app.NabdApp
import com.nabd.app.R
import com.nabd.app.data.NabdRepository
import com.nabd.app.data.SourceType
import com.nabd.app.data.VideoItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.net.ssl.SSLException
import kotlin.math.roundToInt

class DownloadService : Service() {

    private lateinit var repository: NabdRepository
    private lateinit var notificationManager: NotificationManager

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val stateLock = Any()
    private val queue = ArrayDeque<DownloadSpec>()
    private val knownIds = HashSet<String>()
    private var workerJob: Job? = null
    private var currentSpec: DownloadSpec? = null
    private var activeTitle: String? = null
    private var activeProgress: Float = -1f
    private var latestStartId: Int = -1

    override fun onCreate() {
        super.onCreate()
        repository = (application as NabdApp).repository
        notificationManager = getSystemService(NotificationManager::class.java)
        createChannels()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action != ACTION_START) {
            if (isIdle()) stopSelf(startId)
            return START_NOT_STICKY
        }
        val spec = parseSpec(intent)
        if (spec == null) {
            if (isIdle()) stopSelf(startId)
            return START_NOT_STICKY
        }
        synchronized(stateLock) {
            latestStartId = startId
            if (knownIds.add(spec.id)) {
                queue.addLast(spec)
                repository.markDownloadStarted(spec.id)
            }
            startForegroundCompat(PROGRESS_NOTIF_ID, buildCurrentProgressNotification())
            if (workerJob?.isActive != true) {
                workerJob = serviceScope.launch { runQueue() }
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        val unfinished = synchronized(stateLock) {
            val ids = knownIds.toList()
            queue.clear()
            knownIds.clear()
            currentSpec = null
            activeTitle = null
            activeProgress = -1f
            workerJob = null
            ids
        }
        serviceScope.cancel()
        unfinished.forEach { id ->
            repository.markDownloadFailed(id, "توقف التنزيل. حاول مرة أخرى.")
        }
        super.onDestroy()
    }

    private fun isIdle(): Boolean = synchronized(stateLock) {
        queue.isEmpty() && currentSpec == null
    }

    private suspend fun runQueue() {
        while (true) {
            val next: DownloadSpec?
            synchronized(stateLock) {
                next = queue.removeFirstOrNull()
                if (next == null) {
                    currentSpec = null
                    activeTitle = null
                    activeProgress = -1f
                    workerJob = null
                } else {
                    currentSpec = next
                    activeTitle = next.title
                    activeProgress = -1f
                }
            }
            if (next == null) {
                finishIfIdle()
                return
            }

            val resultNotifId = resultNotificationId(next.id)
            var resultNotification: Notification? = null
            try {
                startForegroundCompat(
                    PROGRESS_NOTIF_ID,
                    buildProgressNotification(next.title, -1f),
                )
                val isImage = next.mimeType.startsWith("image/")
                val saved = performDownload(next)
                repository.markDownloadDone(next.id, saved.displayName, saved.uriString)
                resultNotification = buildResultNotification(
                    notifId = resultNotifId,
                    title = if (isImage) "تم حفظ الصورة" else "تم حفظ الفيديو",
                    message = if (isImage) {
                        "تم الحفظ باسم: ${saved.displayName} في الاستديو ← Pictures/Nabd"
                    } else {
                        "تم الحفظ باسم: ${saved.displayName} في الاستديو ← Movies/Nabd"
                    },
                    failed = false,
                )
            } catch (c: CancellationException) {
                repository.markDownloadFailed(next.id, "توقف التنزيل. حاول مرة أخرى.")
                throw c
            } catch (t: Throwable) {
                val message = friendlyMessage(t)
                repository.markDownloadFailed(next.id, message)
                resultNotification = buildResultNotification(
                    notifId = resultNotifId,
                    title = "تعذر حفظ الفيديو",
                    message = message,
                    failed = true,
                )
            } finally {
                synchronized(stateLock) {
                    knownIds.remove(next.id)
                    if (currentSpec?.id == next.id) {
                        currentSpec = null
                        activeTitle = null
                        activeProgress = -1f
                    }
                }
                if (resultNotification != null) {
                    postResultNotification(resultNotifId, resultNotification)
                }
            }
        }
    }

    private fun finishIfIdle() {
        var idToStop = -1
        synchronized(stateLock) {
            if (queue.isNotEmpty() || currentSpec != null) return
            workerJob = null
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            idToStop = latestStartId
        }
        if (idToStop >= 0) stopSelf(idToStop)
    }

    private fun buildCurrentProgressNotification(): Notification {
        val spec = currentSpec ?: queue.firstOrNull()
        val title = spec?.title ?: "فيديو"
        val progress = if (currentSpec != null) activeProgress else -1f
        return buildProgressNotification(title, progress)
    }

    private data class SavedGalleryFile(
        val displayName: String,
        val uriString: String,
    )

    private suspend fun performDownload(spec: DownloadSpec): SavedGalleryFile {
        val baseName = sanitizeBaseName(spec.title)
        val isImage = spec.mimeType.startsWith("image/")
        val workDir = File(cacheDir, "downloads").apply {
            if (!exists() && !mkdirs()) throw IOException("تعذر تجهيز مجلد التنزيل.")
        }
        val token = safeToken(spec.id)
        var tempSourceFile: File? = null
        val brandedFile = File(workDir, if (isImage) "${token}_stamped.jpg" else "${token}_branded.mp4")

        try {
            val sourceMime: String
            val localInput: File

            when (spec.sourceType) {
                SourceType.REMOTE -> {
                    val partFile = File(workDir, "$token.part")
                    tempSourceFile = partFile
                    val downloadReporter = ProgressReporter(spec.id, spec.title, 0f, 0.55f)
                    downloadReporter.report(0L, 1L, force = true)
                    val remote = downloadRemote(spec.source, partFile, spec.mimeType) { downloaded, total ->
                        downloadReporter.report(downloaded, total)
                    }
                    sourceMime = remote.mimeType
                    localInput = partFile
                }

                SourceType.FILE -> {
                    val file = File(spec.source)
                    if (!file.isFile || file.length() <= 0L) {
                        throw DownloadFailure("ملف الفيديو لم يعد موجوداً على الجهاز.")
                    }
                    ensureOutputSpace(file.length())
                    sourceMime = spec.mimeType
                    localInput = file
                }

                SourceType.ASSET -> {
                    val size = runCatching { assets.openFd(spec.source).use { it.length } }.getOrDefault(-1L)
                    if (size > 0L) ensureOutputSpace(size)
                    val ext = extensionForMime(spec.mimeType)
                    val assetCopy = File(workDir, "${token}_asset.$ext")
                    tempSourceFile = assetCopy
                    val prepReporter = ProgressReporter(spec.id, spec.title, 0f, 0.2f)
                    prepReporter.report(0L, size.coerceAtLeast(1L), force = true)
                    assets.open(spec.source).use { input ->
                        FileOutputStream(assetCopy).use { out ->
                            copyStream(input, out, size) { copied, expected ->
                                prepReporter.report(copied, expected)
                            }
                        }
                    }
                    sourceMime = spec.mimeType
                    localInput = assetCopy
                }
            }

            val brandStart = if (spec.sourceType == SourceType.REMOTE) 0.55f else 0.15f
            val brandReporter = ProgressReporter(spec.id, spec.title, brandStart, 0.92f)
            brandReporter.report(0L, 100L, force = true)

            var finalFile = localInput
            var finalMime = sourceMime

            if (!isImage) {
                val brandedOk = VideoWatermarkProcessor.exportBrandedVideo(
                    context = applicationContext,
                    inputFile = localInput,
                    outputFile = brandedFile,
                    authorUsername = spec.authorUsername,
                    authorDisplayName = spec.authorDisplayName,
                ) { fraction ->
                    brandReporter.report((fraction.coerceIn(0f, 1f) * 100f).toLong(), 100L)
                }
                if (brandedOk && brandedFile.isFile && brandedFile.length() > 0L) {
                    finalFile = brandedFile
                    finalMime = "video/mp4"
                }
            } else {
                val stampedOk = VideoWatermarkProcessor.stampPhotoWatermark(
                    context = applicationContext,
                    inputFile = localInput,
                    outputFile = brandedFile,
                    authorUsername = spec.authorUsername,
                    authorDisplayName = spec.authorDisplayName,
                )
                if (stampedOk && brandedFile.isFile && brandedFile.length() > 0L) {
                    finalFile = brandedFile
                    finalMime = "image/jpeg"
                }
            }

            val finalBytes = finalFile.length()
            ensureOutputSpace(finalBytes)
            val copyReporter = ProgressReporter(spec.id, spec.title, 0.92f, 0.99f)
            copyReporter.report(0L, finalBytes, force = true)
            val displayName = buildDisplayName(baseName, finalMime)
            return saveToGallery(
                displayName = displayName,
                mimeType = finalMime,
                expectedBytes = finalBytes,
                openInput = { finalFile.inputStream() },
            ) { copied, expected ->
                copyReporter.report(copied, expected)
            }
        } finally {
            runCatching { brandedFile.delete() }
            runCatching { tempSourceFile?.delete() }
        }
    }

    private suspend fun downloadRemote(
        urlString: String,
        partFile: File,
        fallbackMime: String,
        onProgress: (Long, Long) -> Unit,
    ): RemoteDownloadResult {
        val startUrl = try {
            URL(urlString)
        } catch (e: Exception) {
            throw DownloadFailure("رابط الفيديو غير صالح.")
        }
        if (startUrl.protocol != "https" && startUrl.protocol != "http") {
            throw DownloadFailure("رابط الفيديو غير صالح.")
        }
        val dir = partFile.parentFile ?: throw IOException("تعذر تجهيز مجلد التنزيل.")
        if (!dir.exists() && !dir.mkdirs()) {
            throw IOException("تعذر تجهيز مجلد التنزيل.")
        }

        var expectedTotal = -1L
        for (attempt in 1..MAX_ATTEMPTS) {
            val existing = if (partFile.exists()) partFile.length() else 0L
            if (expectedTotal > 0L && existing > expectedTotal) {
                partFile.delete()
                expectedTotal = -1L
                continue
            }
            val conn = openFollowingRedirects(startUrl, existing)
            val outcome = try {
                transferOnce(conn, existing, partFile, dir, fallbackMime, onProgress)
            } finally {
                runCatching { conn.disconnect() }
            }
            when (outcome) {
                is StepOutcome.Complete -> return outcome.result
                is StepOutcome.NeedMore -> {
                    expectedTotal = outcome.total
                    delay(150L)
                }
                StepOutcome.Restart -> {
                    partFile.delete()
                    expectedTotal = -1L
                    delay(150L)
                }
            }
        }
        throw DownloadFailure("انقطع الاتصال قبل اكتمال التنزيل. حاول مرة أخرى.")
    }

    private fun transferOnce(
        conn: HttpURLConnection,
        existing: Long,
        partFile: File,
        dir: File,
        fallbackMime: String,
        onProgress: (Long, Long) -> Unit,
    ): StepOutcome {
        val code = conn.responseCode
        if (code == 416) {
            return if (existing > 0L) {
                StepOutcome.Restart
            } else {
                throw DownloadFailure("الفيديو غير متاح للتنزيل.")
            }
        }
        if (code != 200 && code != 206) throw httpFailure(code)

        val encoding = conn.getHeaderField("Content-Encoding")?.trim()?.lowercase()
        if (!encoding.isNullOrEmpty() && encoding != "identity") {
            throw DownloadFailure("الخادم يرسل ترميزاً غير مدعوماً.")
        }
        val rawType = conn.contentType?.substringBefore(';')?.trim()?.lowercase().orEmpty()
        if (rawType.startsWith("text/") || rawType.contains("mpegurl")) {
            throw DownloadFailure("الرابط لا يحتوي على فيديو قابلاً للتنزيل.")
        }
        val mime = if (rawType.startsWith("video/")) rawType else fallbackMime

        val startOffset: Long
        val total: Long
        if (code == 206) {
            val range = parseContentRange(conn.getHeaderField("Content-Range"))
                ?: return StepOutcome.Restart
            if (range.start != existing) return StepOutcome.Restart
            startOffset = range.start
            total = if (range.total > 0L) range.total else range.end + 1L
        } else {
            startOffset = 0L
            total = conn.contentLengthLong.takeIf { it > 0L } ?: -1L
        }

        ensureRemoteSpace(dir, total, startOffset)
        onProgress(startOffset, total)

        val input = conn.inputStream
        var downloaded = startOffset
        val buffer = ByteArray(IO_BUFFER_SIZE)
        input.use { source ->
            FileOutputStream(partFile, startOffset > 0L).use { output ->
                while (true) {
                    val read = source.read(buffer)
                    if (read < 0) break
                    if (read == 0) continue
                    output.write(buffer, 0, read)
                    downloaded += read
                    if (total > 0L && downloaded > total) {
                        throw DownloadFailure("حجم الفيديو أكبر من المتوقع.")
                    }
                    onProgress(downloaded, total)
                }
                output.flush()
            }
        }

        val length = partFile.length()
        if (total > 0L) {
            if (length == total) return StepOutcome.Complete(RemoteDownloadResult(mime, total))
            if (length > total) {
                partFile.delete()
                throw DownloadFailure("ملف الفيديو غير مكتمل أو تالف.")
            }
            onProgress(length, total)
            return StepOutcome.NeedMore(total)
        }
        if (length > 0L) return StepOutcome.Complete(RemoteDownloadResult(mime, length))
        throw DownloadFailure("الملف الذي تم تنزيله فارغ.")
    }

    private fun openFollowingRedirects(startUrl: URL, rangeStart: Long): HttpURLConnection {
        var current = startUrl
        var redirects = 0
        while (true) {
            val conn = current.openConnection() as? HttpURLConnection
                ?: throw DownloadFailure("رابط الفيديو غير صالح.")
            var redirectLocation: String? = null
            try {
                conn.instanceFollowRedirects = false
                conn.connectTimeout = CONNECT_TIMEOUT_MS
                conn.readTimeout = READ_TIMEOUT_MS
                conn.requestMethod = "GET"
                conn.setRequestProperty("User-Agent", USER_AGENT)
                conn.setRequestProperty("Accept", "video/*,*/*;q=0.8")
                conn.setRequestProperty("Accept-Encoding", "identity")
                if (rangeStart > 0L) conn.setRequestProperty("Range", "bytes=$rangeStart-")

                val code = conn.responseCode
                if (code in REDIRECT_CODES) {
                    redirectLocation = conn.getHeaderField("Location")
                    if (redirectLocation.isNullOrBlank()) {
                        throw DownloadFailure("تعذر الاتصال برابط الفيديو.")
                    }
                } else {
                    return conn
                }
            } catch (t: Throwable) {
                runCatching { conn.disconnect() }
                throw t
            }
            runCatching { conn.disconnect() }
            if (redirects >= MAX_REDIRECTS) {
                throw DownloadFailure("تعذر الاتصال برابط الفيديو.")
            }
            val location = redirectLocation ?: throw DownloadFailure("تعذر الاتصال برابط الفيديو.")
            val next = try {
                URL(current, location)
            } catch (e: Exception) {
                throw DownloadFailure("رابط الفيديو غير صالح.")
            }
            if (next.protocol != "https" && next.protocol != "http") {
                throw DownloadFailure("رابط الفيديو غير صالح.")
            }
            current = next
            redirects++
        }
    }

    private fun ensureRemoteSpace(dir: File, total: Long, startOffset: Long) {
        val free = runCatching { StatFs(dir.absolutePath).availableBytes }
            .getOrDefault(Long.MAX_VALUE)
        val remaining = if (total > 0L) (total - startOffset).coerceAtLeast(0L) else 0L
        val finalCopy = if (total > 0L) total else 0L
        if (free < remaining + finalCopy + MIN_FREE_BYTES) {
            throw DownloadFailure("لا توجد مساحة كافية لتنزيل الفيديو.")
        }
    }

    private fun ensureOutputSpace(bytes: Long) {
        if (bytes <= 0L) return
        @Suppress("DEPRECATION")
        val storageRoot = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            cacheDir
        } else {
            Environment.getExternalStorageDirectory()
        }
        val free = runCatching { StatFs(storageRoot.absolutePath).availableBytes }
            .getOrDefault(Long.MAX_VALUE)
        if (free < bytes + MIN_FREE_BYTES) {
            throw DownloadFailure("لا توجد مساحة كافية لحفظ الفيديو.")
        }
    }

    private fun saveToGallery(
        displayName: String,
        mimeType: String,
        expectedBytes: Long,
        openInput: () -> InputStream,
        onProgress: (Long, Long) -> Unit,
    ): SavedGalleryFile {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            saveToGalleryModern(displayName, mimeType, expectedBytes, openInput, onProgress)
        } else {
            saveToGalleryLegacy(displayName, mimeType, expectedBytes, openInput, onProgress)
        }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun saveToGalleryModern(
        displayName: String,
        mimeType: String,
        expectedBytes: Long,
        openInput: () -> InputStream,
        onProgress: (Long, Long) -> Unit,
    ): SavedGalleryFile {
        val resolver = contentResolver
        val isImage = mimeType.startsWith("image/")
        val values = ContentValues().apply {
            if (isImage) {
                put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
                put(MediaStore.Images.Media.MIME_TYPE, mimeType)
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Nabd")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            } else {
                put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
                put(MediaStore.Video.Media.MIME_TYPE, mimeType)
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/Nabd")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
        }
        val collection = if (isImage) {
            MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        } else {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        }
        val uri = resolver.insert(collection, values)
            ?: throw IOException("تعذر إنشاء الملف في الاستديو.")
        var completed = false
        try {
            val output = resolver.openOutputStream(uri, "w")
                ?: throw IOException("تعذر فتح ملف الفيديو في الاستديو.")
            output.use { out ->
                openInput().use { input ->
                    copyStream(input, out, expectedBytes, onProgress)
                }
            }
            val actualSize = resolver.openFileDescriptor(uri, "r")?.use { it.statSize } ?: -1L
            if (expectedBytes > 0L && actualSize >= 0L && actualSize != expectedBytes) {
                throw IOException("حجم الملف المحفوظ لا يطابق المصدر.")
            }
            val publishValues = ContentValues().apply {
                put(MediaStore.Video.Media.IS_PENDING, 0)
            }
            resolver.update(uri, publishValues, null, null)
            completed = true
        } finally {
            if (!completed) {
                runCatching { resolver.delete(uri, null, null) }
            }
        }
        return SavedGalleryFile(
            displayName = queryDisplayName(uri) ?: displayName,
            uriString = uri.toString(),
        )
    }

    @Suppress("DEPRECATION")
    private fun saveToGalleryLegacy(
        displayName: String,
        mimeType: String,
        expectedBytes: Long,
        openInput: () -> InputStream,
        onProgress: (Long, Long) -> Unit,
    ): SavedGalleryFile {
        if (Environment.getExternalStorageState() != Environment.MEDIA_MOUNTED) {
            throw DownloadFailure("التخزين الخارجي غير متاح حالياً.")
        }
        val directory = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES),
            "Nabd",
        )
        if (!directory.exists() && !directory.mkdirs()) {
            throw IOException("تعذر إنشاء مجلد الحفظ.")
        }
        val target = uniqueFile(directory, displayName)
        val temp = File(directory, ".${target.name}.part")
        var saved = false
        try {
            FileOutputStream(temp).use { out ->
                openInput().use { input ->
                    copyStream(input, out, expectedBytes, onProgress)
                }
            }
            if (target.exists()) target.delete()
            if (!temp.renameTo(target)) {
                throw IOException("تعذر حفظ الفيديو في الاستديو.")
            }
            saved = true
        } finally {
            if (!saved) {
                runCatching { temp.delete() }
                runCatching { target.delete() }
            }
        }
        MediaScannerConnection.scanFile(
            applicationContext,
            arrayOf(target.absolutePath),
            arrayOf(mimeType),
            null,
        )
        return SavedGalleryFile(
            displayName = target.name,
            uriString = Uri.fromFile(target).toString(),
        )
    }

    private fun copyStream(
        input: InputStream,
        output: OutputStream,
        expectedBytes: Long,
        onProgress: (Long, Long) -> Unit,
    ) {
        val buffer = ByteArray(IO_BUFFER_SIZE)
        var copied = 0L
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            if (read == 0) continue
            output.write(buffer, 0, read)
            copied += read
            if (expectedBytes > 0L && copied > expectedBytes) {
                throw IOException("الملف أكبر من الحجم المتوقع.")
            }
            onProgress(copied, expectedBytes)
        }
        output.flush()
        if (expectedBytes > 0L && copied != expectedBytes) {
            throw IOException("لم يكتمل حفظ الفيديو.")
        }
        if (copied <= 0L) throw IOException("ملف الفيديو فارغ.")
    }

    private fun queryDisplayName(uri: Uri): String? = runCatching {
        contentResolver.query(
            uri,
            arrayOf(MediaStore.Video.Media.DISPLAY_NAME),
            null,
            null,
            null,
        )?.use { cursor ->
            if (!cursor.moveToFirst()) return@use null
            val index = cursor.getColumnIndex(MediaStore.Video.Media.DISPLAY_NAME)
            if (index >= 0 && !cursor.isNull(index)) cursor.getString(index) else null
        }
    }.getOrNull()

    private fun uniqueFile(dir: File, displayName: String): File {
        var candidate = File(dir, displayName)
        if (!candidate.exists()) return candidate
        val dot = displayName.lastIndexOf('.')
        val base = if (dot > 0) displayName.substring(0, dot) else displayName
        val extension = if (dot > 0) displayName.substring(dot) else ""
        var index = 2
        while (true) {
            candidate = File(dir, "${base}_$index$extension")
            if (!candidate.exists()) return candidate
            index++
        }
    }

    private inner class ProgressReporter(
        private val id: String,
        private val title: String,
        private val stageStart: Float,
        private val stageEnd: Float,
    ) {
        private var lastEmit = 0L
        private var lastPercent = Int.MIN_VALUE

        fun report(bytes: Long, total: Long, force: Boolean = false) {
            val overall: Float = if (total > 0L && bytes >= 0L) {
                val fraction = (bytes.toDouble() / total.toDouble()).coerceIn(0.0, 1.0).toFloat()
                stageStart + (stageEnd - stageStart) * fraction
            } else {
                if (!force) return
                -1f
            }
            val now = SystemClock.elapsedRealtime()
            val percent = if (overall >= 0f) (overall * 100f).roundToInt() else -1
            if (!force && (now - lastEmit < 180L || percent == lastPercent)) return
            lastEmit = now
            lastPercent = percent
            synchronized(stateLock) {
                if (currentSpec?.id != id) return
                activeTitle = title
                activeProgress = overall
                repository.markDownloadProgress(id, overall)
                if (canPostNotifications()) {
                    notificationManager.notify(
                        PROGRESS_NOTIF_ID,
                        buildProgressNotification(title, overall),
                    )
                }
            }
        }
    }

    private fun createChannels() {
        val progressChannel = NotificationChannel(
            CHANNEL_PROGRESS,
            "حفظ الفيديوهات",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "تقدم حفظ الفيديو في الجهاز"
            setShowBadge(false)
        }
        val resultsChannel = NotificationChannel(
            CHANNEL_RESULTS,
            "نتيجة الحفظ",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "إشعار عند اكتمال حفظ الفيديو أو تعذر ذلك"
        }
        notificationManager.createNotificationChannels(listOf(progressChannel, resultsChannel))
    }

    private fun startForegroundCompat(notifId: Int, notification: Notification) {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        } else {
            0
        }
        ServiceCompat.startForeground(this, notifId, notification, type)
    }

    private fun canPostNotifications(): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
    }

    private fun buildProgressNotification(title: String, progress: Float): Notification {
        val indeterminate = progress < 0f || progress > 1f
        val percent = if (indeterminate) 0 else (progress.coerceIn(0f, 1f) * 100f).roundToInt()
        val builder = NotificationCompat.Builder(this, CHANNEL_PROGRESS)
            .setSmallIcon(R.drawable.ic_stat_download)
            .setContentTitle(
                if (indeterminate) "جارٍ حفظ الفيديو" else "جارٍ حفظ الفيديو $percent%",
            )
            .setContentText(title)
            .setContentIntent(appPendingIntent(PROGRESS_NOTIF_ID))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        if (indeterminate) {
            builder.setProgress(0, 0, true)
        } else {
            builder.setProgress(100, percent, false)
        }
        return builder.build()
    }

    private fun buildResultNotification(
        notifId: Int,
        title: String,
        message: String,
        failed: Boolean,
    ): Notification {
        return NotificationCompat.Builder(this, CHANNEL_RESULTS)
            .setSmallIcon(if (failed) R.drawable.ic_stat_error else R.drawable.ic_stat_download)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setContentIntent(appPendingIntent(notifId))
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .build()
    }

    private fun postResultNotification(notifId: Int, notification: Notification) {
        if (!canPostNotifications()) return
        runCatching { notificationManager.notify(notifId, notification) }
    }

    private fun appPendingIntent(requestCode: Int): PendingIntent {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            this,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun parseSpec(intent: Intent): DownloadSpec? {
        val id = intent.getStringExtra(EXTRA_ID)?.takeIf { it.isNotBlank() } ?: return null
        val source = intent.getStringExtra(EXTRA_SOURCE)?.takeIf { it.isNotBlank() } ?: return null
        val type = runCatching {
            SourceType.valueOf(intent.getStringExtra(EXTRA_SOURCE_TYPE).orEmpty())
        }.getOrNull() ?: return null
        val mime = intent.getStringExtra(EXTRA_MIME_TYPE)
            ?.substringBefore(';')
            ?.trim()
            ?.lowercase()
            ?.takeIf { it.startsWith("video/") || it.startsWith("image/") }
            ?: "video/mp4"
        val title = intent.getStringExtra(EXTRA_TITLE).orEmpty().ifBlank { "منشور" }
        val authorUsername = intent.getStringExtra(EXTRA_AUTHOR_USERNAME).orEmpty()
        val authorDisplayName = intent.getStringExtra(EXTRA_AUTHOR_NAME).orEmpty()
        return DownloadSpec(
            id = id,
            title = title,
            sourceType = type,
            source = source,
            mimeType = mime,
            authorUsername = authorUsername,
            authorDisplayName = authorDisplayName,
        )
    }

    private fun friendlyMessage(t: Throwable): String = when (t) {
        is DownloadFailure -> t.message ?: "تعذر حفظ الفيديو."
        is UnknownHostException -> "تعذر الاتصال بالإنترنت. تحقق من الاتصال وحاول مرة أخرى."
        is SocketTimeoutException -> "انتهت مهلة الاتصال. حاول مرة أخرى."
        is ConnectException -> "تعذر الاتصال بالخادم. حاول مرة أخرى."
        is SSLException -> "تعذر إنشاء اتصال آمن."
        is SecurityException -> "لا يوجد إذن لحفظ الفيديو في الجهاز."
        is IOException -> {
            val raw = t.message?.lowercase().orEmpty()
            when {
                raw.contains("enospc") || raw.contains("no space") || raw.contains("disk full") ->
                    "لا توجد مساحة كافية لحفظ الفيديو."
                raw.contains("eacces") || raw.contains("permission denied") ->
                    "تعذر الوصول إلى مساحة التخزين. تحقق من إذن التخزين."
                else -> "تعذر حفظ الفيديو. تحقق من الاتصال والمساحة المتاحة."
            }
        }
        else -> "تعذر حفظ الفيديو."
    }

    private fun httpFailure(code: Int): DownloadFailure = when (code) {
        401, 403 -> DownloadFailure("لا يسمح الخادم بتنزيل هذا الفيديو.")
        404, 410 -> DownloadFailure("الفيديو غير متاح للتنزيل.")
        in 500..599 -> DownloadFailure("الخادم غير متاح حالياً. حاول مرة أخرى.")
        else -> DownloadFailure("تعذر تنزيل الفيديو (رمز $code).")
    }

    private fun parseContentRange(header: String?): ContentRange? {
        val value = header?.trim() ?: return null
        val match = CONTENT_RANGE_REGEX.matchEntire(value) ?: return null
        val start = match.groupValues[1].toLongOrNull() ?: return null
        val end = match.groupValues[2].toLongOrNull() ?: return null
        val total = match.groupValues[3].let { raw ->
            if (raw == "*") -1L else raw.toLongOrNull() ?: return null
        }
        if (end < start) return null
        if (total > 0L && end >= total) return null
        return ContentRange(start, end, total)
    }

    private fun buildDisplayName(baseName: String, mimeType: String): String {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date())
        return "${baseName}_$stamp.${extensionForMime(mimeType)}"
    }

    private fun extensionForMime(mimeType: String): String {
        val mime = mimeType.lowercase().substringBefore(';').trim()
        return when (mime) {
            "video/mp4" -> "mp4"
            "video/webm" -> "webm"
            "video/3gpp" -> "3gp"
            "video/quicktime" -> "mov"
            "video/x-matroska" -> "mkv"
            "video/x-msvideo" -> "avi"
            "image/jpeg", "image/jpg" -> "jpg"
            "image/png" -> "png"
            "image/webp" -> "webp"
            else -> MimeTypeMap.getSingleton().getExtensionFromMimeType(mime)?.lowercase() ?: "mp4"
        }
    }

    private fun sanitizeBaseName(title: String): String {
        val cleaned = title.trim()
            .replace(Regex("[\\\\/:*?\"<>|\\u0000-\\u001F\\u007F]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .trim('.')
            .take(48)
            .trim()
        return cleaned.ifBlank { "فيديو" }
    }

    private fun safeToken(id: String): String {
        return id.replace(Regex("[^A-Za-z0-9._-]"), "_").take(80).ifBlank { "video" }
    }

    private fun resultNotificationId(id: String): Int {
        return RESULT_NOTIF_BASE + ((id.hashCode() and 0x7FFFFFFF) % 50_000)
    }

    private data class DownloadSpec(
        val id: String,
        val title: String,
        val sourceType: SourceType,
        val source: String,
        val mimeType: String,
        val authorUsername: String,
        val authorDisplayName: String,
    )

    private data class RemoteDownloadResult(val mimeType: String, val totalBytes: Long)

    private data class ContentRange(val start: Long, val end: Long, val total: Long)

    private sealed interface StepOutcome {
        data class Complete(val result: RemoteDownloadResult) : StepOutcome
        data class NeedMore(val total: Long) : StepOutcome
        data object Restart : StepOutcome
    }

    private class DownloadFailure(message: String) : Exception(message)

    companion object {
        const val ACTION_START = "com.nabd.app.action.START_DOWNLOAD"
        private const val EXTRA_ID = "extra_id"
        private const val EXTRA_TITLE = "extra_title"
        private const val EXTRA_SOURCE_TYPE = "extra_source_type"
        private const val EXTRA_SOURCE = "extra_source"
        private const val EXTRA_MIME_TYPE = "extra_mime_type"
        private const val EXTRA_AUTHOR_USERNAME = "extra_author_username"
        private const val EXTRA_AUTHOR_NAME = "extra_author_name"

        private const val CHANNEL_PROGRESS = "nabd_download_progress"
        private const val CHANNEL_RESULTS = "nabd_download_results"
        private const val PROGRESS_NOTIF_ID = 1_000
        private const val RESULT_NOTIF_BASE = 2_000

        private const val CONNECT_TIMEOUT_MS = 20_000
        private const val READ_TIMEOUT_MS = 30_000
        private const val MAX_REDIRECTS = 5
        private const val MAX_ATTEMPTS = 4
        private const val IO_BUFFER_SIZE = 64 * 1024
        private const val MIN_FREE_BYTES = 32L * 1024 * 1024
        private const val USER_AGENT = "Nabd/1.0 (Android)"

        private val REDIRECT_CODES = setOf(301, 302, 303, 307, 308)
        private val CONTENT_RANGE_REGEX =
            Regex("^bytes\\s+(\\d+)-(\\d+)/(\\d+|\\*)$", RegexOption.IGNORE_CASE)

        fun start(
            context: Context,
            item: VideoItem,
            authorUsername: String = item.authorUsername,
            authorDisplayName: String = item.author,
        ) {
            val intent = Intent(context.applicationContext, DownloadService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_ID, item.id)
                putExtra(EXTRA_TITLE, item.title)
                putExtra(EXTRA_SOURCE_TYPE, item.sourceType.name)
                putExtra(EXTRA_SOURCE, item.source)
                putExtra(EXTRA_MIME_TYPE, item.mimeType)
                putExtra(EXTRA_AUTHOR_USERNAME, authorUsername.ifBlank { item.authorUsername })
                putExtra(EXTRA_AUTHOR_NAME, authorDisplayName.ifBlank { item.author })
            }
            ContextCompat.startForegroundService(context.applicationContext, intent)
        }
    }
}
