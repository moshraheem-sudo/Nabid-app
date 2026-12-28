package com.nabd.app.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max

enum class ChatWallpaperPreset(
    val id: String,
    val labelAr: String,
    val topColor: Color,
    val bottomColor: Color,
    val glowColor: Color,
) {
    DEFAULT(
        id = "default",
        labelAr = "الافتراضي",
        topColor = Color.Transparent,
        bottomColor = Color.Transparent,
        glowColor = Color.Transparent,
    ),
    MIDNIGHT_AURORA(
        id = "midnight_aurora",
        labelAr = "شفق الليل",
        topColor = Color(0xFF09142B),
        bottomColor = Color(0xFF14284F),
        glowColor = Color(0xFF38BDF8),
    ),
    EMERALD_NIGHT(
        id = "emerald_night",
        labelAr = "ليل زمردي",
        topColor = Color(0xFF061B16),
        bottomColor = Color(0xFF0E352B),
        glowColor = Color(0xFF34D399),
    ),
    CRIMSON_VELVET(
        id = "crimson_velvet",
        labelAr = "عنابي داكن",
        topColor = Color(0xFF1D0913),
        bottomColor = Color(0xFF381023),
        glowColor = Color(0xFFFF3B5C),
    ),
    COSMIC_VIOLET(
        id = "cosmic_violet",
        labelAr = "بنفسجي كوني",
        topColor = Color(0xFF130B27),
        bottomColor = Color(0xFF28164F),
        glowColor = Color(0xFFA78BFA),
    ),
    OCEAN_DEEP(
        id = "ocean_deep",
        labelAr = "أعماق البحر",
        topColor = Color(0xFF071B29),
        bottomColor = Color(0xFF103752),
        glowColor = Color(0xFF22D3EE),
    ),
    WARM_DUSK(
        id = "warm_dusk",
        labelAr = "غسق دافئ",
        topColor = Color(0xFF1D140C),
        bottomColor = Color(0xFF342214),
        glowColor = Color(0xFFF59E0B),
    ),
    PURE_AMOLED(
        id = "pure_amoled",
        labelAr = "أسود نقي",
        topColor = Color(0xFF000000),
        bottomColor = Color(0xFF07070B),
        glowColor = Color(0xFF64748B),
    );

    companion object {
        fun fromId(id: String?): ChatWallpaperPreset =
            entries.firstOrNull { it.id == id } ?: DEFAULT
    }
}

data class ChatWallpaperConfig(
    val presetId: String = ChatWallpaperPreset.DEFAULT.id,
    val customPhotoPath: String = "",
) {
    val preset: ChatWallpaperPreset get() = ChatWallpaperPreset.fromId(presetId)
    val hasCustomPhoto: Boolean
        get() = customPhotoPath.isNotBlank() && File(customPhotoPath).let { it.isFile && it.length() > 0L }
    val isCustomized: Boolean
        get() = hasCustomPhoto || preset != ChatWallpaperPreset.DEFAULT
}

object ChatWallpaperStorage {
    private const val PREFS = "nabd_chat_wallpapers"
    private const val KEY_GLOBAL_PRESET = "global_preset"
    private const val KEY_GLOBAL_PHOTO = "global_photo"
    private const val DIR_NAME = "chat_wallpapers"

    fun loadForChat(context: Context, chatId: String?): ChatWallpaperConfig {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!chatId.isNullOrBlank()) {
            val chatPreset = prefs.getString("chat_preset_$chatId", null)
            val chatPhoto = prefs.getString("chat_photo_$chatId", null).orEmpty()
            if (chatPreset != null || (chatPhoto.isNotBlank() && File(chatPhoto).isFile)) {
                return ChatWallpaperConfig(
                    presetId = chatPreset ?: ChatWallpaperPreset.DEFAULT.id,
                    customPhotoPath = chatPhoto,
                )
            }
        }
        return loadGlobal(context)
    }

    fun loadGlobal(context: Context): ChatWallpaperConfig {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val preset = prefs.getString(KEY_GLOBAL_PRESET, ChatWallpaperPreset.DEFAULT.id)
            ?: ChatWallpaperPreset.DEFAULT.id
        val photo = prefs.getString(KEY_GLOBAL_PHOTO, "").orEmpty()
        return ChatWallpaperConfig(
            presetId = preset,
            customPhotoPath = if (photo.isNotBlank() && File(photo).isFile) photo else "",
        )
    }

    fun savePreset(context: Context, chatId: String?, applyToAll: Boolean, preset: ChatWallpaperPreset) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val editor = prefs.edit()
        if (applyToAll || chatId.isNullOrBlank()) {
            deleteOldPhoto(prefs.getString(KEY_GLOBAL_PHOTO, null))
            editor.putString(KEY_GLOBAL_PRESET, preset.id)
            editor.remove(KEY_GLOBAL_PHOTO)
            if (!chatId.isNullOrBlank()) {
                deleteOldPhoto(prefs.getString("chat_photo_$chatId", null))
                editor.remove("chat_preset_$chatId")
                editor.remove("chat_photo_$chatId")
            }
        } else {
            deleteOldPhoto(prefs.getString("chat_photo_$chatId", null))
            editor.putString("chat_preset_$chatId", preset.id)
            editor.remove("chat_photo_$chatId")
        }
        editor.apply()
    }

    suspend fun saveCustomPhotoFromUri(
        context: Context,
        chatId: String?,
        applyToAll: Boolean,
        uri: Uri,
    ): ChatWallpaperConfig? = withContext(Dispatchers.IO) {
        val dir = File(context.filesDir, DIR_NAME).apply { mkdirs() }
        val scopeKey = if (applyToAll || chatId.isNullOrBlank()) "global" else safeFileToken(chatId)
        val target = File(dir, "wp_${scopeKey}_${System.currentTimeMillis()}.jpg")

        val written = runCatching {
            val raw = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream)
            } ?: return@runCatching false

            val rotation = runCatching {
                context.contentResolver.openInputStream(uri)?.use { exStream ->
                    when (ExifInterface(exStream).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL,
                    )) {
                        ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                        ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                        ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                        else -> 0f
                    }
                } ?: 0f
            }.getOrDefault(0f)

            val rotated = if (rotation != 0f) {
                val matrix = Matrix().apply { postRotate(rotation) }
                Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true).also {
                    if (it !== raw) raw.recycle()
                }
            } else raw

            val maxDim = max(rotated.width, rotated.height)
            val scaled = if (maxDim > 1440) {
                val factor = 1440f / maxDim.toFloat()
                Bitmap.createScaledBitmap(
                    rotated,
                    (rotated.width * factor).toInt().coerceAtLeast(1),
                    (rotated.height * factor).toInt().coerceAtLeast(1),
                    true,
                ).also {
                    if (it !== rotated) rotated.recycle()
                }
            } else rotated

            FileOutputStream(target).use { out ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 90, out)
                out.flush()
            }
            scaled.recycle()
            target.isFile && target.length() > 0L
        }.getOrDefault(false)

        if (!written) {
            runCatching { target.delete() }
            return@withContext null
        }

        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val editor = prefs.edit()
        if (applyToAll || chatId.isNullOrBlank()) {
            deleteOldPhoto(prefs.getString(KEY_GLOBAL_PHOTO, null))
            editor.putString(KEY_GLOBAL_PHOTO, target.absolutePath)
            editor.putString(KEY_GLOBAL_PRESET, ChatWallpaperPreset.DEFAULT.id)
            if (!chatId.isNullOrBlank()) {
                deleteOldPhoto(prefs.getString("chat_photo_$chatId", null))
                editor.remove("chat_photo_$chatId")
                editor.remove("chat_preset_$chatId")
            }
        } else {
            deleteOldPhoto(prefs.getString("chat_photo_$chatId", null))
            editor.putString("chat_photo_$chatId", target.absolutePath)
            editor.putString("chat_preset_$chatId", ChatWallpaperPreset.DEFAULT.id)
        }
        editor.apply()
        loadForChat(context, chatId)
    }

    fun reset(context: Context, chatId: String?, applyToAll: Boolean) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val editor = prefs.edit()
        if (applyToAll || chatId.isNullOrBlank()) {
            deleteOldPhoto(prefs.getString(KEY_GLOBAL_PHOTO, null))
            editor.remove(KEY_GLOBAL_PHOTO)
            editor.putString(KEY_GLOBAL_PRESET, ChatWallpaperPreset.DEFAULT.id)
        }
        if (!chatId.isNullOrBlank()) {
            deleteOldPhoto(prefs.getString("chat_photo_$chatId", null))
            editor.remove("chat_photo_$chatId")
            editor.remove("chat_preset_$chatId")
        }
        editor.apply()
    }

    private fun deleteOldPhoto(path: String?) {
        if (!path.isNullOrBlank()) {
            runCatching { File(path).delete() }
        }
    }

    private fun safeFileToken(raw: String): String =
        raw.replace(Regex("[^A-Za-z0-9._-]"), "_").take(36).ifBlank { "chat" }
}

@Composable
fun ChatWallpaperBackdrop(
    config: ChatWallpaperConfig,
    modifier: Modifier = Modifier,
) {
    val customBitmap = remember(config.customPhotoPath) {
        if (!config.hasCustomPhoto) null
        else runCatching { BitmapFactory.decodeFile(config.customPhotoPath)?.asImageBitmap() }.getOrNull()
    }

    if (customBitmap != null) {
        Box(modifier = modifier.fillMaxSize()) {
            Image(
                bitmap = customBitmap,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            // Protective dark veil keeps message text & bubbles crisp against bright photos
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.42f)),
            )
        }
    } else {
        val preset = config.preset
        if (preset == ChatWallpaperPreset.DEFAULT) {
            Box(modifier = modifier.fillMaxSize().background(NabdBackground))
        } else {
            Box(
                modifier = modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(listOf(preset.topColor, preset.bottomColor))),
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(preset.glowColor.copy(alpha = 0.16f), Color.Transparent),
                            center = Offset(size.width * 0.82f, size.height * 0.18f),
                            radius = size.width * 0.72f,
                        ),
                        center = Offset(size.width * 0.82f, size.height * 0.18f),
                        radius = size.width * 0.72f,
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(preset.glowColor.copy(alpha = 0.11f), Color.Transparent),
                            center = Offset(size.width * 0.18f, size.height * 0.78f),
                            radius = size.width * 0.65f,
                        ),
                        center = Offset(size.width * 0.18f, size.height * 0.78f),
                        radius = size.width * 0.65f,
                    )
                    // Subtle geometric dot pattern
                    val step = 52f
                    var y = step / 2f
                    while (y < size.height) {
                        var x = step / 2f
                        while (x < size.width) {
                            drawCircle(
                                color = Color.White.copy(alpha = 0.035f),
                                radius = 2.2f,
                                center = Offset(x, y),
                            )
                            x += step
                        }
                        y += step
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatWallpaperSheet(
    chatId: String?,
    currentConfig: ChatWallpaperConfig,
    onConfigUpdated: (ChatWallpaperConfig) -> Unit,
    onShowMessage: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var applyToAll by remember(chatId) { mutableStateOf(chatId.isNullOrBlank()) }
    var isSavingPhoto by remember { mutableStateOf(false) }

    val pickPhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null && !isSavingPhoto) {
            isSavingPhoto = true
            scope.launch {
                val updated = ChatWallpaperStorage.saveCustomPhotoFromUri(
                    context = context,
                    chatId = chatId,
                    applyToAll = applyToAll,
                    uri = uri,
                )
                isSavingPhoto = false
                if (updated != null) {
                    onConfigUpdated(updated)
                    onShowMessage("تم تحديث خلفية المحادثة")
                    onDismiss()
                } else {
                    onShowMessage("تعذر حفظ الصورة كخلفية.")
                }
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = NabdSurface,
        contentColor = NabdText,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Palette,
                    contentDescription = null,
                    tint = NabdCoral,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "خلفية المحادثة",
                    color = NabdText,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
            }

            if (!chatId.isNullOrBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(NabdSurfaceHigh)
                        .border(1.dp, NabdOutline, RoundedCornerShape(14.dp))
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    WallpaperScopeChip(
                        label = "هذه المحادثة فقط",
                        selected = !applyToAll,
                        tag = "wallpaper_scope_this_chat",
                        modifier = Modifier.weight(1f),
                        onClick = { applyToAll = false },
                    )
                    WallpaperScopeChip(
                        label = "جميع المحادثات",
                        selected = applyToAll,
                        tag = "wallpaper_scope_all_chats",
                        modifier = Modifier.weight(1f),
                        onClick = { applyToAll = true },
                    )
                }
            }

            // 4x2 preset swatch grid
            val rows = ChatWallpaperPreset.entries.chunked(4)
            rows.forEach { rowPresets ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    rowPresets.forEach { preset ->
                        val isSelected = !currentConfig.hasCustomPhoto && currentConfig.preset == preset
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    ChatWallpaperStorage.savePreset(
                                        context = context,
                                        chatId = chatId,
                                        applyToAll = applyToAll,
                                        preset = preset,
                                    )
                                    val updated = ChatWallpaperStorage.loadForChat(context, chatId)
                                    onConfigUpdated(updated)
                                    onShowMessage("تم تغيير خلفية المحادثة")
                                }
                                .padding(4.dp)
                                .testTag("wallpaper_preset_${preset.id}"),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(0.85f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .then(
                                        if (preset == ChatWallpaperPreset.DEFAULT) {
                                            Modifier.background(NabdBackground)
                                        } else {
                                            Modifier.background(
                                                Brush.verticalGradient(listOf(preset.topColor, preset.bottomColor)),
                                            )
                                        },
                                    )
                                    .border(
                                        width = if (isSelected) 2.5.dp else 1.dp,
                                        color = if (isSelected) NabdCoral else NabdOutline,
                                        shape = RoundedCornerShape(12.dp),
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (preset != ChatWallpaperPreset.DEFAULT) {
                                    Box(
                                        modifier = Modifier
                                            .size(22.dp)
                                            .clip(CircleShape)
                                            .background(preset.glowColor.copy(alpha = 0.35f)),
                                    )
                                }
                                if (isSelected) {
                                    Box(
                                        modifier = Modifier
                                            .size(24.dp)
                                            .clip(CircleShape)
                                            .background(NabdCoral),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(15.dp),
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = preset.labelAr,
                                color = if (isSelected) NabdText else NabdMuted,
                                fontSize = 11.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            // Pick custom photo from gallery
            Button(
                onClick = {
                    runCatching {
                        pickPhotoLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                        )
                    }.onFailure { onShowMessage("تعذر فتح معرض الصور.") }
                },
                enabled = !isSavingPhoto,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = NabdCoral, contentColor = Color.White),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("wallpaper_pick_photo_button"),
            ) {
                Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (isSavingPhoto) "جارٍ تجهيز الصورة…" else "اختر صورة من الاستديو",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                )
            }

            if (currentConfig.isCustomized) {
                OutlinedButton(
                    onClick = {
                        ChatWallpaperStorage.reset(context, chatId, applyToAll)
                        val updated = ChatWallpaperStorage.loadForChat(context, chatId)
                        onConfigUpdated(updated)
                        onShowMessage("تمت استعادة الخلفية الافتراضية")
                    },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("wallpaper_reset_button"),
                ) {
                    Icon(Icons.Rounded.RestartAlt, contentDescription = null, tint = NabdMuted, modifier = Modifier.size(19.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("إعادة للخلفية الافتراضية", color = NabdText, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
private fun WallpaperScopeChip(
    label: String,
    selected: Boolean,
    tag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(if (selected) NabdCoral else Color.Transparent)
            .clickable(onClick = onClick)
            .testTag(tag),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = if (selected) Color.White else NabdMuted,
            fontSize = 12.5.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
