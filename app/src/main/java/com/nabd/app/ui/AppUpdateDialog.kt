package com.nabd.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nabd.app.data.AppUpdateInfo
import com.nabd.app.data.AppUpdater
import com.nabd.app.data.InstallLaunchResult
import com.nabd.app.data.UpdateCheckResult
import com.nabd.app.data.UpdateDownloadResult
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.File

private sealed interface UpdateUiState {
    data object Checking : UpdateUiState
    data class UpToDate(val version: String) : UpdateUiState
    data class Available(val info: AppUpdateInfo) : UpdateUiState
    data class Downloading(val info: AppUpdateInfo) : UpdateUiState
    data class ReadyToInstall(
        val info: AppUpdateInfo,
        val apkFile: File,
        val permissionHint: Boolean = false,
        val installError: String? = null,
    ) : UpdateUiState
    data class Error(val message: String, val retryInfo: AppUpdateInfo? = null) : UpdateUiState
}

@Composable
fun AppUpdateDialog(
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val currentVersion = remember { AppUpdater.currentVersionName() }
    var state by remember { mutableStateOf<UpdateUiState>(UpdateUiState.Checking) }
    var downloadedBytes by remember { mutableLongStateOf(0L) }
    var totalBytes by remember { mutableLongStateOf(-1L) }
    var activeJob by remember { mutableStateOf<Job?>(null) }

    fun startCheck() {
        activeJob?.cancel()
        state = UpdateUiState.Checking
        activeJob = scope.launch {
            state = when (val res = AppUpdater.checkForUpdate(currentVersion)) {
                is UpdateCheckResult.UpdateAvailable -> UpdateUiState.Available(res.info)
                is UpdateCheckResult.UpToDate -> UpdateUiState.UpToDate(res.currentVersion)
                is UpdateCheckResult.Error -> UpdateUiState.Error(res.message)
            }
        }
    }

    fun startDownload(info: AppUpdateInfo) {
        activeJob?.cancel()
        downloadedBytes = 0L
        totalBytes = if (info.expectedSizeBytes > 0L) info.expectedSizeBytes else -1L
        state = UpdateUiState.Downloading(info)
        activeJob = scope.launch {
            val res = AppUpdater.downloadUpdate(
                context = context,
                info = info,
                onProgress = { dl, total ->
                    downloadedBytes = dl
                    totalBytes = total
                },
            )
            state = when (res) {
                is UpdateDownloadResult.Success -> UpdateUiState.ReadyToInstall(info, res.apkFile)
                is UpdateDownloadResult.Error -> UpdateUiState.Error(res.message, retryInfo = info)
            }
        }
    }

    LaunchedEffect(Unit) {
        startCheck()
    }

    DisposableEffect(Unit) {
        onDispose {
            activeJob?.cancel()
        }
    }

    val isBusyDownloading = state is UpdateUiState.Downloading

    AlertDialog(
        onDismissRequest = {
            if (!isBusyDownloading) onDismiss()
        },
        containerColor = NabdSurface,
        titleContentColor = NabdText,
        textContentColor = NabdMuted,
        icon = {
            val (icon, tint) = when (state) {
                is UpdateUiState.UpToDate,
                is UpdateUiState.ReadyToInstall,
                -> Icons.Rounded.CheckCircle to NabdSuccess
                is UpdateUiState.Error -> Icons.Rounded.ErrorOutline to NabdCoral
                is UpdateUiState.Downloading -> Icons.Rounded.Download to NabdCoral
                else -> Icons.Rounded.SystemUpdate to NabdCoral
            }
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(tint.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(26.dp))
            }
        },
        title = {
            val titleText = when (val st = state) {
                is UpdateUiState.Checking -> "التحقق من التحديثات"
                is UpdateUiState.UpToDate -> "التطبيق محدث"
                is UpdateUiState.Available -> "تحديث جديد متوفر"
                is UpdateUiState.Downloading -> "جارٍ تنزيل التحديث"
                is UpdateUiState.ReadyToInstall -> "جاهز للتثبيت"
                is UpdateUiState.Error -> if (st.retryInfo != null) "تعذر تنزيل التحديث" else "تعذر التحقق"
            }
            Text(
                text = titleText,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        text = {
            when (val st = state) {
                is UpdateUiState.Checking -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CircularProgressIndicator(
                            color = NabdCoral,
                            strokeWidth = 3.dp,
                            modifier = Modifier.size(32.dp),
                        )
                        Text(
                            text = "جارٍ البحث عن أحدث إصدار من نبض…",
                            color = NabdMuted,
                            fontSize = 13.5.sp,
                            textAlign = TextAlign.Center,
                        )
                    }
                }

                is UpdateUiState.UpToDate -> {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "أنت تستخدم أحدث إصدار حالياً.",
                            color = NabdText,
                            fontSize = 14.sp,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            text = "الإصدار الحالي: ${st.version}",
                            color = NabdMuted,
                            fontSize = 12.5.sp,
                            textAlign = TextAlign.Center,
                        )
                    }
                }

                is UpdateUiState.Available -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 260.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(NabdSurfaceHigh)
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column {
                                Text(
                                    text = "الإصدار الجديد ${st.info.versionName}",
                                    color = NabdText,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = "المثبت حالياً: $currentVersion",
                                    color = NabdMuted,
                                    fontSize = 11.5.sp,
                                )
                            }
                            if (st.info.expectedSizeBytes > 0L) {
                                Text(
                                    text = "${AppUpdater.formatBytesMb(st.info.expectedSizeBytes)} MB",
                                    color = NabdCoral,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                        if (st.info.notes.isNotBlank()) {
                            Text(
                                text = "ما الجديد:",
                                color = NabdText,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = st.info.notes,
                                color = NabdMuted,
                                fontSize = 12.5.sp,
                                lineHeight = 18.sp,
                            )
                        }
                    }
                }

                is UpdateUiState.Downloading -> {
                    val progress = if (totalBytes > 0L) {
                        (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                    } else null
                    val pct = progress?.let { (it * 100).toInt() }
                    val sizeLine = if (totalBytes > 0L) {
                        "${AppUpdater.formatBytesMb(downloadedBytes)} / ${AppUpdater.formatBytesMb(totalBytes)} ميجابايت"
                    } else {
                        "${AppUpdater.formatBytesMb(downloadedBytes)} ميجابايت"
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "الإصدار ${st.info.versionName}",
                            color = NabdText,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.fillMaxWidth(),
                            textAlign = TextAlign.Center,
                        )
                        if (progress != null) {
                            LinearProgressIndicator(
                                progress = { progress },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .testTag("update_progress_bar"),
                                color = NabdCoral,
                                trackColor = NabdSurfaceHigh,
                            )
                        } else {
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .testTag("update_progress_bar"),
                                color = NabdCoral,
                                trackColor = NabdSurfaceHigh,
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = sizeLine,
                                color = NabdMuted,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                            )
                            if (pct != null) {
                                Text(
                                    text = "$pct%",
                                    color = NabdCoral,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                }

                is UpdateUiState.ReadyToInstall -> {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "اكتمل تنزيل الإصدار ${st.info.versionName} (${AppUpdater.formatBytesMb(st.apkFile.length())} ميجابايت).",
                            color = NabdText,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                        )
                        if (st.permissionHint) {
                            Text(
                                text = "يرجى السماح بالتثبيت من هذا المصدر من الإعدادات، ثم اضغط «تثبيت التحديث» مرة أخرى.",
                                color = NabdCoral,
                                fontSize = 12.sp,
                                textAlign = TextAlign.Center,
                            )
                        } else if (!st.installError.isNullOrBlank()) {
                            Text(
                                text = st.installError,
                                color = NabdCoral,
                                fontSize = 12.sp,
                                textAlign = TextAlign.Center,
                            )
                        } else {
                            Text(
                                text = "اضغط «تثبيت التحديث» للبدء مباشرة دون فقدان بياناتك.",
                                color = NabdMuted,
                                fontSize = 12.5.sp,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }

                is UpdateUiState.Error -> {
                    Text(
                        text = st.message,
                        color = NabdText,
                        fontSize = 13.5.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        confirmButton = {
            when (val st = state) {
                is UpdateUiState.Available -> {
                    Button(
                        onClick = { startDownload(st.info) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = NabdCoral,
                            contentColor = Color.White,
                        ),
                        modifier = Modifier.testTag("update_download_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("تنزيل التحديث", fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }

                is UpdateUiState.ReadyToInstall -> {
                    Button(
                        onClick = {
                            when (val launch = AppUpdater.installApk(context, st.apkFile)) {
                                InstallLaunchResult.Launched -> Unit
                                InstallLaunchResult.PermissionRequired -> {
                                    state = st.copy(permissionHint = true, installError = null)
                                }
                                is InstallLaunchResult.Error -> {
                                    state = st.copy(permissionHint = false, installError = launch.message)
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = NabdSuccess,
                            contentColor = Color.Black,
                        ),
                        modifier = Modifier.testTag("update_install_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.InstallMobile,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("تثبيت التحديث", fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }

                is UpdateUiState.Error -> {
                    Button(
                        onClick = {
                            if (st.retryInfo != null) startDownload(st.retryInfo) else startCheck()
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = NabdCoral,
                            contentColor = Color.White,
                        ),
                        modifier = Modifier.testTag("update_retry_button"),
                    ) {
                        Text("إعادة المحاولة", fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }

                is UpdateUiState.UpToDate -> {
                    Button(
                        onClick = onDismiss,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = NabdCoral,
                            contentColor = Color.White,
                        ),
                        modifier = Modifier.testTag("update_ok_button"),
                    ) {
                        Text("حسناً", fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }

                else -> Unit
            }
        },
        dismissButton = {
            when (state) {
                is UpdateUiState.Downloading -> {
                    TextButton(
                        onClick = {
                            activeJob?.cancel()
                            onDismiss()
                        },
                        modifier = Modifier.testTag("update_cancel_download_button"),
                    ) {
                        Text("إلغاء التنزيل", color = NabdCoral, fontWeight = FontWeight.SemiBold)
                    }
                }
                is UpdateUiState.UpToDate -> Unit
                else -> {
                    TextButton(
                        onClick = {
                            activeJob?.cancel()
                            onDismiss()
                        },
                        modifier = Modifier.testTag("update_close_button"),
                    ) {
                        Text("إغلاق", color = NabdMuted)
                    }
                }
            }
        },
    )
}
