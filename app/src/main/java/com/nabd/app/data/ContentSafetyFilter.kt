package com.nabd.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.media.MediaMetadataRetriever
import android.net.Uri
import kotlin.math.max
import kotlin.math.min

data class SafetyCheckResult(
    val allowed: Boolean,
    val reason: String = "",
)

/**
 * Automatic zero-tolerance on-device content safety filter for text, photos, and videos.
 * Blocks explicit/NSFW keywords (Arabic, Kurdish, English, Arabizi) with obfuscation normalization
 * and flags high-exposure explicit imagery using YCbCr + HSV skin-clustering heuristics.
 */
object ContentSafetyFilter {

    private val DIACRITICS_REGEX = Regex("[\\u064B-\\u065F\\u0670\\u0640\\u200B-\\u200F\\uFEFF]")
    private val NON_ALNUM_SPACE_REGEX = Regex("[^\\p{L}\\p{N}\\s]")
    private val MULTI_SPACE_REGEX = Regex("\\s+")
    private val REPEAT_CHAR_REGEX = Regex("(.)\\1{2,}")

    // Normalized exact-word / phrase tokens (all normalized via normalizeText).
    private val BLOCKED_SINGLE_TOKENS: Set<String> = setOf(
        // Arabic explicit / adult / severe profanity
        "سكس", "سكسي", "اباحي", "اباحيه", "جنس", "جنسي", "جنسيه", "نيك", "ينيك", "منيك",
        "شرموط", "شرموطه", "شرمطه", "قحبه", "قحب", "كسمك", "كسم", "كس", "زب", "زبي", "طيز",
        "طيزي", "عرص", "ديوث", "لواط", "سحاق", "سحاقيه", "بورن", "بونو", "بورنو", "ممحون", "ممحونه",
        "عاري", "عاريه", "عري", "تعري", "تعريت", "دعاره", "فاجره", "منيوك", "منيوكه", "منيوكين",
        "انيك", "تناكي", "مؤخره", "نهود", "بزاز", "جماع", "اغتصاب", "قضيب", "مهبل", "فرج", "بظر",
        "لحس", "يلحس", "تلحس", "مص", "يمص", "تمص", "حلمه", "حلمات", "ثدي", "عوره", "قذف", "مني",
        "هايج", "هايجة", "مشتهي", "مشتهيه", "سفاله", "حيوان", "يلعن", "خول", "متناك", "متناكه",
        "خنيث", "مخنث", "لوطي", "فرخ", "بغاء", "زنا", "عاهره", "عاهر", "عاهرات", "شراميط", "قحاب",
        "كسمكم", "زبر", "عير", "كحبه", "كحاب", "مضاجعه", "نكاح", "افلاماباحيه", "مقاطعاباحيه",
        "كندم",
        // Kurdish explicit / severe profanity
        "قوز", "قووز", "كير", "كێر", "گاندان", "گاندن", "قەحبە", "قهحبه", "قاحبە", "حيز", "گەواد",
        "گهواد", "سێکس", "سێکسی", "سیکس", "ڕوت", "روت", "ڕوتی", "فەساد", "حەرام", "مەمک", "مهمک",
        "قون", "تورە", "مژین", "لیستن", "گێ",
        // English explicit / NSFW / severe slurs
        "porn", "porno", "pornography", "nsfw", "xxx", "nude", "nudes", "nudity", "naked",
        "sex", "sexy", "hentai", "boobs", "tits", "titties", "pussy", "dick", "cock", "penis",
        "vagina", "boob", "blowjob", "handjob", "boobjob", "footjob", "cum", "fuck", "fucking",
        "fucker", "motherfucker", "bitch", "slut", "whore", "anal", "assfuck", "dildo", "orgasm",
        "rape", "incest", "onlyfans", "escort", "camgirl", "stripper", "erotic", "erotica",
        "fetish", "bdsm", "xnxx", "xvideos", "pornhub", "brazzers", "redtube", "asshole", "bastard",
        "cunt", "milf", "gangbang", "threesome", "creampie", "deepthroat", "masturbate",
        "masturbation", "prostitute", "nipple", "nipples", "breast", "breasts", "genital",
        "genitals", "clit", "clitoris", "licking", "explicit", "hardcore",
        // Arabizi
        "seks", "seksy", "sharmouta", "sharmota", "kahba", "ga7ba", "7ez", "nik", "nayek",
        "kosomak", "kusmk", "kusomak", "kossom", "zebi", "zbi", "tiz", "teez", "dayouth",
        "3ars", "qahba", "gande", "gandan",
    )

    private val NORMALIZED_SINGLE_TOKENS: Set<String> by lazy {
        BLOCKED_SINGLE_TOKENS.map { normalizeText(it).replace(" ", "") }.toSet()
    }

    private val BLOCKED_PHRASES: List<String> = listOf(
        "افلام سكس", "مقاطع سكس", "صور عاريه", "صور اباحيه", "فيديو اباحي",
        "محتوي اباحي", "بنات عاريه", "بث مباشر سكس", "مقاطع +18", "للكبار فقط",
        "جنس فموي", "مص القضيب", "لحس الكس", "نيك طيز", "ممارسه الجنس", "علاقه جنسيه",
        "ليله حمراء", "دیمەنی ڕوت", "ملابس داخليه",
        "hot girls", "sex video", "sex tape", "nude pics", "nude video", "naked girl",
        "naked woman", "only fans", "adult video", "watch porn", "oral sex", "lick pussy",
        "suck dick", "free nudes", "send nudes", "18 plus", "plus 18", "sugar daddy",
    )

    // Allow harmless words that might appear close to blocked substrings via strict token matching.
    fun normalizeText(raw: String): String {
        val stripped = raw
            .lowercase()
            .replace(DIACRITICS_REGEX, "")
            .replace('أ', 'ا')
            .replace('إ', 'ا')
            .replace('آ', 'ا')
            .replace('ٱ', 'ا')
            .replace('ة', 'ه')
            .replace('ى', 'ي')
            .replace('ئ', 'ي')
            .replace('ؤ', 'و')
            .replace('ك', 'ك')
            .replace('ک', 'ك')
            .replace('ی', 'ي')
            .replace('ێ', 'ي')
            .replace('ۆ', 'و')
            .replace('ە', 'ه')
            .replace('پ', 'ب')
            .replace('چ', 'ج')
            .replace('گ', 'ك')
            .replace('0', 'o')
            .replace('@', 'a')
            .replace('$', 's')
            .replace('!', 'i')
        val spaced = stripped.replace(NON_ALNUM_SPACE_REGEX, " ")
        return spaced.replace(MULTI_SPACE_REGEX, " ").trim()
    }

    fun checkText(vararg texts: String): SafetyCheckResult {
        for (raw in texts) {
            if (raw.isBlank()) continue
            val normalized = normalizeText(raw)
            if (normalized.isBlank()) continue

            val collapsed = REPEAT_CHAR_REGEX.replace(normalized, "$1$1")
            val singleCollapsed = REPEAT_CHAR_REGEX.replace(normalized, "$1")
            val compactNoSpaces = normalized.replace(" ", "")

            for (phrase in BLOCKED_PHRASES) {
                val normPhrase = normalizeText(phrase)
                if (normalized.contains(normPhrase) || collapsed.contains(normPhrase)) {
                    return SafetyCheckResult(
                        allowed = false,
                        reason = "تم رفض النص لاحتوائه على محتوى مخالف لسياسة الأمان.",
                    )
                }
            }

            val tokens = normalized.split(' ').filter { it.isNotBlank() }
            for (token in tokens) {
                val c2 = REPEAT_CHAR_REGEX.replace(token, "$1$1")
                val c1 = REPEAT_CHAR_REGEX.replace(token, "$1")
                if (token in NORMALIZED_SINGLE_TOKENS || c2 in NORMALIZED_SINGLE_TOKENS || c1 in NORMALIZED_SINGLE_TOKENS) {
                    return SafetyCheckResult(
                        allowed = false,
                        reason = "تم رفض النص لاحتوائه على ألفاظ أو محتوى غير لائق.",
                    )
                }
            }

            // Detect spaced-out obfuscation like "p o r n" or "س ك س" or "k u s m k"
            val shortRunCount = tokens.count { it.length == 1 }
            if (shortRunCount >= 3) {
                val joinedShorts = tokens.filter { it.length == 1 }.joinToString("")
                if (joinedShorts in NORMALIZED_SINGLE_TOKENS) {
                    return SafetyCheckResult(
                        allowed = false,
                        reason = "تم رفض النص لاحتوائه على محتوى مخالف لسياسة الأمان.",
                    )
                }
            }

            // Explicit high-risk domain strings concatenated without spaces
            val highRiskCompact = listOf("pornhub", "xnxx", "xvideos", "brazzers", "onlyfans", "redtube", "اباحي", "شرموط")
            if (highRiskCompact.any { compactNoSpaces.contains(it) || singleCollapsed.replace(" ", "").contains(it) }) {
                return SafetyCheckResult(
                    allowed = false,
                    reason = "تم رفض النص لاحتوائه على روابط أو عبارات غير لائقة.",
                )
            }
        }
        return SafetyCheckResult(allowed = true)
    }

    /**
     * Checks a Bitmap for excessive exposed-skin clustering typical of explicit/NSFW imagery.
     * Calibrated with torso/center clustering + saturation safeguards so normal portraits,
     * warm sunsets, beige rooms, and faces pass cleanly.
     */
    fun checkBitmap(bitmap: Bitmap): SafetyCheckResult {
        val targetDim = 128
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 0 || h <= 0) return SafetyCheckResult(allowed = true)

        val scale = targetDim.toFloat() / max(w, h).toFloat()
        val sw = max(16, (w * scale).toInt())
        val sh = max(16, (h * scale).toInt())
        val sample = if (w > targetDim || h > targetDim) {
            Bitmap.createScaledBitmap(bitmap, sw, sh, true)
        } else {
            bitmap
        }

        return try {
            val pixels = IntArray(sample.width * sample.height)
            sample.getPixels(pixels, 0, sample.width, 0, 0, sample.width, sample.height)

            var totalSkin = 0
            var centerSkin = 0
            var centerPixels = 0
            var upperSkin = 0
            var upperPixels = 0
            var lowerSkin = 0
            var lowerPixels = 0

            val cxStart = (sample.width * 0.22f).toInt()
            val cxEnd = (sample.width * 0.78f).toInt()
            val cyStart = (sample.height * 0.22f).toInt()
            val cyEnd = (sample.height * 0.85f).toInt()
            val upperEnd = (sample.height * 0.35f).toInt()
            val lowerStart = (sample.height * 0.40f).toInt()

            val hsv = FloatArray(3)
            for (y in 0 until sample.height) {
                val inCenterY = y in cyStart until cyEnd
                val inUpper = y < upperEnd
                val inLower = y >= lowerStart
                val rowOffset = y * sample.width
                for (x in 0 until sample.width) {
                    val pixel = pixels[rowOffset + x]
                    val r = Color.red(pixel)
                    val g = Color.green(pixel)
                    val b = Color.blue(pixel)

                    val isSkin = isSkinPixel(r, g, b, hsv)
                    if (isSkin) totalSkin++
                    if (inCenterY && x in cxStart until cxEnd) {
                        centerPixels++
                        if (isSkin) centerSkin++
                    }
                    if (inUpper) {
                        upperPixels++
                        if (isSkin) upperSkin++
                    }
                    if (inLower) {
                        lowerPixels++
                        if (isSkin) lowerSkin++
                    }
                }
            }

            val totalPixels = max(1, pixels.size)
            val overallRatio = totalSkin.toFloat() / totalPixels
            val centerRatio = centerSkin.toFloat() / max(1, centerPixels)
            val upperRatio = upperSkin.toFloat() / max(1, upperPixels)
            val lowerRatio = lowerSkin.toFloat() / max(1, lowerPixels)

            // Explicit full/torso nudity shows very high skin concentration simultaneously across
            // the overall frame AND the center/lower body zone (unlike a head-and-shoulders selfie
            // where skin sits mostly in the upper/center face oval or warm walls).
            val isExplicitCluster =
                (overallRatio >= 0.46f && centerRatio >= 0.58f && lowerRatio >= 0.42f) ||
                    (overallRatio >= 0.56f && centerRatio >= 0.68f) ||
                    (lowerRatio >= 0.58f && centerRatio >= 0.62f && upperRatio >= 0.22f)

            if (isExplicitCluster) {
                SafetyCheckResult(
                    allowed = false,
                    reason = "تم حظر هذه الوسائط تلقائياً لمخالفتها سياسة الأمان والمحتوى.",
                )
            } else {
                SafetyCheckResult(allowed = true)
            }
        } finally {
            if (sample !== bitmap) {
                sample.recycle()
            }
        }
    }

    fun checkImageUri(context: Context, uri: Uri): SafetyCheckResult {
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, bounds)
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                return@runCatching SafetyCheckResult(allowed = true)
            }
            var inSampleSize = 1
            while (max(bounds.outWidth, bounds.outHeight) / inSampleSize > 256) {
                inSampleSize *= 2
            }
            val opts = BitmapFactory.Options().apply {
                this.inSampleSize = inSampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val bitmap = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, opts)
            } ?: return@runCatching SafetyCheckResult(allowed = true)
            try {
                checkBitmap(bitmap)
            } finally {
                bitmap.recycle()
            }
        }.getOrDefault(SafetyCheckResult(allowed = true))
    }

    fun checkVideoUri(context: Context, uri: Uri): SafetyCheckResult {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            val fractions = if (durationMs > 1000L) {
                listOf(0.10f, 0.30f, 0.50f, 0.70f, 0.90f)
            } else {
                listOf(0.25f, 0.75f)
            }
            var flaggedFrames = 0
            for (frac in fractions) {
                val timeUs = (durationMs * frac * 1000L).toLong().coerceAtLeast(0L)
                val frame = retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    ?: continue
                try {
                    val result = checkBitmap(frame)
                    if (!result.allowed) {
                        flaggedFrames++
                        if (flaggedFrames >= 2 || fractions.size <= 2) {
                            return SafetyCheckResult(
                                allowed = false,
                                reason = "تم حظر الفيديو تلقائياً لاحتوائه على مشاهد مخالفة لسياسة الأمان.",
                            )
                        }
                    }
                } finally {
                    frame.recycle()
                }
            }
            SafetyCheckResult(allowed = true)
        } catch (_: Throwable) {
            SafetyCheckResult(allowed = true)
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun isSkinPixel(r: Int, g: Int, b: Int, hsvOut: FloatArray): Boolean {
        if (r < 60 || g < 30 || b < 15) return false
        val maxC = max(r, max(g, b))
        val minC = min(r, min(g, b))
        if (maxC - minC < 15) return false
        if (!(r > g && r > b && (r - g) >= 12)) return false

        // YCbCr skin locus
        val cb = 128.0 - 0.168736 * r - 0.331264 * g + 0.5 * b
        val cr = 128.0 + 0.5 * r - 0.418688 * g - 0.081312 * b
        val ycbcrMatch = cb in 77.0..127.0 && cr in 133.0..173.0
        if (!ycbcrMatch) return false

        // HSV check to reject overly desaturated beige/gray and neon reds
        Color.RGBToHSV(r, g, b, hsvOut)
        val hue = hsvOut[0]
        val sat = hsvOut[1]
        val value = hsvOut[2]
        return (hue <= 50f || hue >= 340f) && sat in 0.16f..0.78f && value >= 0.25f
    }
}
