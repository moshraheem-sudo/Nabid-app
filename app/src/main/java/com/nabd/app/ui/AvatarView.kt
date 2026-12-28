package com.nabd.app.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import androidx.exifinterface.media.ExifInterface
import android.net.Uri
import android.util.Base64
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import com.nabd.app.R
import java.io.ByteArrayOutputStream
import kotlin.math.min

object AvatarDataUri {
    private const val PREFIX_MARKER = ";base64,"
    private const val MAX_BASE64_LENGTH = 38_000
    private val cache = LruCache<Int, ImageBitmap>(128)

    fun isDataUri(url: String): Boolean =
        url.startsWith("data:image/") && url.contains(PREFIX_MARKER)

    fun decode(url: String): ImageBitmap? {
        if (!isDataUri(url)) return null
        val key = url.hashCode()
        cache.get(key)?.let { return it }
        return runCatching {
            val base64Part = url.substringAfter(PREFIX_MARKER)
            val bytes = Base64.decode(base64Part, Base64.DEFAULT)
            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
            bmp.asImageBitmap().also { cache.put(key, it) }
        }.getOrNull()
    }

    /**
     * Reads a picked image URI, applies EXIF orientation, center-crops to a square 192×192 JPEG,
     * and returns a compact base64 data URI synced safely inside Firestore photoUrl.
     */
    fun encodeFromUri(context: Context, uri: Uri): String? = runCatching {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sample = 1
        while (min(bounds.outWidth / sample, bounds.outHeight / sample) > 512) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val decoded = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
            ?: return null

        val oriented = applyExifRotation(context, uri, decoded)
        val side = min(oriented.width, oriented.height)
        val x = (oriented.width - side) / 2
        val y = (oriented.height - side) / 2
        val square = Bitmap.createBitmap(oriented, x, y, side, side)
        val targetSize = 192
        val scaled = if (square.width > targetSize) {
            Bitmap.createScaledBitmap(square, targetSize, targetSize, true)
        } else square

        var quality = 78
        var dataUri = ""
        while (quality >= 35) {
            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
            val encoded = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
            dataUri = "data:image/jpeg;base64,$encoded"
            if (dataUri.length <= MAX_BASE64_LENGTH) break
            quality -= 10
        }
        if (scaled !== square) scaled.recycle()
        if (square !== oriented) square.recycle()
        if (oriented !== decoded) oriented.recycle()
        decoded.recycle()

        dataUri.takeIf { it.length <= MAX_BASE64_LENGTH }
    }.getOrNull()

    private fun applyExifRotation(context: Context, uri: Uri, bitmap: Bitmap): Bitmap {
        val orientation = runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                ExifInterface(input).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL,
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val degrees = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        if (degrees == 0f) return bitmap
        val matrix = Matrix().apply { postRotate(degrees) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }
}

@Composable
fun NabdAvatar(
    displayName: String,
    photoUrl: String,
    size: Dp,
    fontSize: TextUnit = (size.value * 0.42f).sp,
    showRing: Boolean = false,
    hasStoryRing: Boolean = false,
    isOfficial: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val ringModifier = when {
        hasStoryRing -> modifier
            .size(size)
            .border(
                width = if (size >= 56.dp) 3.dp else 2.2.dp,
                brush = Brush.sweepGradient(
                    listOf(
                        NabdCoral,
                        Color(0xFFFF8A5B),
                        Color(0xFFFF3D8B),
                        NabdCoral,
                    ),
                ),
                shape = CircleShape,
            )
            .padding(if (size >= 56.dp) 4.dp else 2.5.dp)
            .clip(CircleShape)
        showRing -> modifier
            .size(size)
            .border(2.dp, NabdCoral.copy(alpha = 0.85f), CircleShape)
            .padding(3.dp)
            .clip(CircleShape)
        else -> modifier
            .size(size)
            .clip(CircleShape)
    }

    val decodedDataBitmap = remember(photoUrl) {
        if (!isOfficial && AvatarDataUri.isDataUri(photoUrl)) AvatarDataUri.decode(photoUrl) else null
    }

    Box(
        modifier = ringModifier.background(
            if (isOfficial) Brush.linearGradient(listOf(Color.Black, Color.Black))
            else Brush.linearGradient(listOf(NabdCoral, Color(0xFFFF8A5B))),
        ),
        contentAlignment = Alignment.Center,
    ) {
        val fallback: @Composable () -> Unit = {
            Text(
                text = displayName.trim().take(1).ifBlank { "ن" },
                color = Color.White,
                fontSize = fontSize,
                fontWeight = FontWeight.ExtraBold,
            )
        }
        when {
            isOfficial -> {
                Image(
                    painter = painterResource(id = R.drawable.nabd_audio_logo),
                    contentDescription = displayName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            decodedDataBitmap != null -> {
                Image(
                    bitmap = decodedDataBitmap,
                    contentDescription = displayName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            photoUrl.isNotBlank() -> {
                SubcomposeAsyncImage(
                    model = photoUrl,
                    contentDescription = displayName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                    loading = { fallback() },
                    error = { fallback() },
                )
            }
            else -> fallback()
        }
    }
}
