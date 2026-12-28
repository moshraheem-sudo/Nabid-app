package com.nabd.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.BookmarkRemove
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GroupRemove
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PersonRemove
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.SpeakerNotesOff
import androidx.compose.material.icons.rounded.SupportAgent
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.VideoLibrary
import com.nabd.app.BuildConfig
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private enum class ClearDataAction(
    val title: String,
    val message: String,
    val confirmLabel: String,
    val testTag: String,
) {
    LIKES(
        title = "حذف جميع الإعجابات",
        message = "سيتم إزالة جميع الإعجابات التي وضعتها على الفيديوهات والصور بشكل نهائي.",
        confirmLabel = "حذف الإعجابات",
        testTag = "confirm_clear_likes",
    ),
    SAVED(
        title = "مسح المحفوظات",
        message = "سيتم إزالة جميع المنشورات المحفوظة من قائمة المحفوظات في ملفك الشخصي.",
        confirmLabel = "مسح المحفوظات",
        testTag = "confirm_clear_saved",
    ),
    REPOSTS(
        title = "حذف إعادات النشر",
        message = "سيتم إلغاء جميع إعادات النشر الخاصة بك من ملفك الشخصي.",
        confirmLabel = "حذف إعادات النشر",
        testTag = "confirm_clear_reposts",
    ),
    COMMENTS(
        title = "حذف جميع تعليقاتي",
        message = "سيتم البحث عن تعليقاتك وردودك على منشورات المنصة وحذفها نهائياً.",
        confirmLabel = "حذف التعليقات",
        testTag = "confirm_clear_comments",
    ),
    FOLLOWERS(
        title = "إزالة جميع المتابعين",
        message = "سيتم إزالة كل الحسابات التي تتابعك حالياً من قائمة المتابعين.",
        confirmLabel = "إزالة المتابعين",
        testTag = "confirm_clear_followers",
    ),
    FOLLOWING(
        title = "إلغاء متابعة الجميع",
        message = "سيتم إلغاء متابعة جميع الحسابات التي تتابعها حالياً.",
        confirmLabel = "إلغاء متابعة الكل",
        testTag = "confirm_clear_following",
    ),
    POSTS(
        title = "حذف جميع منشوراتي",
        message = "سيتم حذف كل الفيديوهات والصور التي نشرتها من المنصة وجهازك نهائياً ولا يمكن التراجع.",
        confirmLabel = "حذف المنشورات",
        testTag = "confirm_clear_posts",
    ),
}

@Composable
fun SettingsScreen(
    currentTheme: AppThemeMode,
    currentLanguage: AppLanguagePreference,
    blockedCount: Int,
    username: String,
    isDeletingAccount: Boolean,
    likedCount: Int = 0,
    savedCount: Int = 0,
    repostCount: Int = 0,
    myPostsCount: Int = 0,
    followersCount: Int = 0,
    followingCount: Int = 0,
    isClearingData: Boolean = false,
    onBack: () -> Unit,
    onSelectTheme: (AppThemeMode) -> Unit,
    onOpenLanguagePicker: () -> Unit,
    onOpenBlockedList: () -> Unit,
    onOpenSupportCenter: () -> Unit,
    onLogout: () -> Unit,
    onDeleteAccountConfirmed: () -> Unit,
    onClearLikes: () -> Unit = {},
    onClearSaved: () -> Unit = {},
    onClearReposts: () -> Unit = {},
    onClearComments: () -> Unit = {},
    onClearFollowers: () -> Unit = {},
    onUnfollowAll: () -> Unit = {},
    onDeleteAllMyPosts: () -> Unit = {},
) {
    BackHandler(onBack = onBack)
    val s = LocalNabdStrings.current
    var showDeleteConfirm1 by remember { mutableStateOf(false) }
    var showDeleteConfirm2 by remember { mutableStateOf(false) }
    var showUpdateDialog by remember { mutableStateOf(false) }
    var pendingClearAction by remember { mutableStateOf<ClearDataAction?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NabdBackground)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(NabdSurfaceHigh)
                    .testTag("settings_back_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = s.back,
                    tint = NabdText,
                )
            }
            Spacer(Modifier.width(12.dp))
            Text(
                text = s.settingsTitle,
                color = NabdText,
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold,
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Preferences section: Theme + Language
            SettingsSection(title = s.preferencesSection) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(NabdCoral.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Palette,
                                contentDescription = null,
                                tint = NabdCoral,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = s.themeTitle,
                            color = NabdText,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ThemeSwatchCard(
                            label = s.themeObsidian,
                            bg = Color(0xFF000000),
                            accent = Color(0xFFFF3B5C),
                            selected = currentTheme == AppThemeMode.OBSIDIAN,
                            tag = "theme_obsidian",
                            modifier = Modifier.weight(1f),
                            onClick = { onSelectTheme(AppThemeMode.OBSIDIAN) },
                        )
                        ThemeSwatchCard(
                            label = s.themeMidnight,
                            bg = Color(0xFF0E162B),
                            accent = Color(0xFFFF4B6E),
                            selected = currentTheme == AppThemeMode.MIDNIGHT,
                            tag = "theme_midnight",
                            modifier = Modifier.weight(1f),
                            onClick = { onSelectTheme(AppThemeMode.MIDNIGHT) },
                        )
                        ThemeSwatchCard(
                            label = s.themeLight,
                            bg = Color(0xFFF5F6FA),
                            accent = Color(0xFFE62E52),
                            selected = currentTheme == AppThemeMode.LIGHT,
                            tag = "theme_light",
                            modifier = Modifier.weight(1f),
                            onClick = { onSelectTheme(AppThemeMode.LIGHT) },
                        )
                    }
                }

                SettingsDivider()

                val langSubtitle = when (currentLanguage) {
                    AppLanguagePreference.SYSTEM -> s.languageSystem
                    AppLanguagePreference.ARABIC -> "العربية"
                    AppLanguagePreference.KURDISH -> "کوردی"
                    AppLanguagePreference.ENGLISH -> "English"
                }
                SettingsRow(
                    icon = Icons.Rounded.Language,
                    title = s.languageTitle,
                    subtitle = langSubtitle,
                    tag = "settings_language_row",
                    onClick = onOpenLanguagePicker,
                )
            }

            // Account & Safety section: Blocked, Support, Logout, Delete Account
            SettingsSection(title = s.accountSection) {
                SettingsRow(
                    icon = Icons.Rounded.Block,
                    title = s.blockedAccountsTitle,
                    subtitle = if (blockedCount > 0) blockedCount.toString() else null,
                    iconTint = if (blockedCount > 0) NabdCoral else NabdText,
                    tag = "settings_blocked_row",
                    onClick = onOpenBlockedList,
                )
                SettingsDivider()
                SettingsRow(
                    icon = Icons.Rounded.SupportAgent,
                    title = s.supportCenterTitle,
                    subtitle = s.supportCenterSub,
                    iconTint = NabdCoral,
                    tag = "settings_support_row",
                    onClick = onOpenSupportCenter,
                )
                SettingsDivider()
                SettingsRow(
                    icon = Icons.Rounded.SystemUpdate,
                    title = "تحديث التطبيق",
                    subtitle = "الإصدار الحالي ${BuildConfig.VERSION_NAME}",
                    iconTint = NabdSuccess,
                    tag = "settings_check_update_row",
                    onClick = { showUpdateDialog = true },
                )
                SettingsDivider()
                SettingsRow(
                    icon = NabdIcons.Logout,
                    title = s.logoutShort,
                    titleColor = NabdCoral,
                    iconTint = NabdCoral,
                    showChevron = false,
                    tag = "settings_logout_row",
                    onClick = onLogout,
                )
            }

            // Data Management & Bulk Cleanup section
            SettingsSection(title = "إدارة وحذف البيانات") {
                if (isClearingData) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        CircularProgressIndicator(
                            color = NabdCoral,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "جارٍ تنفيذ حذف البيانات…",
                            color = NabdCoral,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    SettingsDivider()
                }
                SettingsRow(
                    icon = Icons.Rounded.FavoriteBorder,
                    title = "حذف جميع الإعجابات",
                    subtitle = if (likedCount > 0) "$likedCount منشور معجب به" else "لا توجد إعجابات حالياً",
                    tag = "settings_clear_likes_row",
                    onClick = { if (!isClearingData) pendingClearAction = ClearDataAction.LIKES },
                )
                SettingsDivider()
                SettingsRow(
                    icon = Icons.Rounded.BookmarkRemove,
                    title = "مسح المحفوظات",
                    subtitle = if (savedCount > 0) "$savedCount منشور محفوظ" else "لا توجد محفوظات حالياً",
                    tag = "settings_clear_saved_row",
                    onClick = { if (!isClearingData) pendingClearAction = ClearDataAction.SAVED },
                )
                SettingsDivider()
                SettingsRow(
                    icon = Icons.Rounded.Repeat,
                    title = "حذف إعادات النشر",
                    subtitle = if (repostCount > 0) "$repostCount إعادة نشر" else "لا توجد إعادات نشر",
                    tag = "settings_clear_reposts_row",
                    onClick = { if (!isClearingData) pendingClearAction = ClearDataAction.REPOSTS },
                )
                SettingsDivider()
                SettingsRow(
                    icon = Icons.Rounded.SpeakerNotesOff,
                    title = "حذف جميع تعليقاتي",
                    subtitle = "إزالة كل تعليقاتك وردودك على المنشورات",
                    tag = "settings_clear_comments_row",
                    onClick = { if (!isClearingData) pendingClearAction = ClearDataAction.COMMENTS },
                )
                SettingsDivider()
                SettingsRow(
                    icon = Icons.Rounded.GroupRemove,
                    title = "إزالة جميع المتابعين",
                    subtitle = if (followersCount > 0) "$followersCount متابع" else "لا يوجد متابعون حالياً",
                    tag = "settings_clear_followers_row",
                    onClick = { if (!isClearingData) pendingClearAction = ClearDataAction.FOLLOWERS },
                )
                SettingsDivider()
                SettingsRow(
                    icon = Icons.Rounded.PersonRemove,
                    title = "إلغاء متابعة الجميع",
                    subtitle = if (followingCount > 0) "تتابع $followingCount حساب" else "لا تتابع أي حساب حالياً",
                    tag = "settings_clear_following_row",
                    onClick = { if (!isClearingData) pendingClearAction = ClearDataAction.FOLLOWING },
                )
                SettingsDivider()
                SettingsRow(
                    icon = Icons.Rounded.VideoLibrary,
                    title = "حذف جميع منشوراتي",
                    subtitle = if (myPostsCount > 0) "$myPostsCount فيديو وصورة" else "لا توجد منشورات حالياً",
                    titleColor = NabdCoral,
                    iconTint = NabdCoral,
                    tag = "settings_clear_posts_row",
                    onClick = { if (!isClearingData) pendingClearAction = ClearDataAction.POSTS },
                )
            }

            // Delete account destructive button
            OutlinedButton(
                onClick = { showDeleteConfirm1 = true },
                enabled = !isDeletingAccount,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, NabdCoral.copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("settings_delete_account_button"),
            ) {
                if (isDeletingAccount) {
                    CircularProgressIndicator(color = NabdCoral, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(s.savingText, color = NabdCoral, fontWeight = FontWeight.SemiBold)
                } else {
                    Icon(Icons.Rounded.DeleteForever, contentDescription = null, tint = NabdCoral, modifier = Modifier.size(19.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(s.deleteAccountShort, color = NabdCoral, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                }
            }

            Spacer(Modifier.height(20.dp))
        }
    }

    if (showUpdateDialog) {
        AppUpdateDialog(onDismiss = { showUpdateDialog = false })
    }

    if (showDeleteConfirm1) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm1 = false },
            containerColor = NabdSurface,
            titleContentColor = NabdText,
            textContentColor = NabdMuted,
            title = { Text(s.deleteAccountTitle, fontWeight = FontWeight.Bold) },
            text = { Text(s.deleteAccountMsg) },
            confirmButton = {
                Button(
                    onClick = { showDeleteConfirm1 = false; showDeleteConfirm2 = true },
                    colors = ButtonDefaults.buttonColors(containerColor = NabdCoral, contentColor = Color.White),
                    modifier = Modifier.testTag("confirm_delete_account_step1"),
                ) { Text(s.deleteAccountContinue, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm1 = false }) { Text(s.cancel, color = NabdText) }
            },
        )
    }

    if (showDeleteConfirm2) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm2 = false },
            containerColor = NabdSurface,
            titleContentColor = NabdCoral,
            textContentColor = NabdText,
            title = { Text(s.deleteAccountFinalTitle, fontWeight = FontWeight.ExtraBold) },
            text = { Text(s.deleteAccountFinalMsg(username)) },
            confirmButton = {
                Button(
                    onClick = { showDeleteConfirm2 = false; onDeleteAccountConfirmed() },
                    colors = ButtonDefaults.buttonColors(containerColor = NabdCoral, contentColor = Color.White),
                    modifier = Modifier.testTag("confirm_delete_account_final"),
                ) { Text(s.deleteAccountYes, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm2 = false }) { Text(s.goBack, color = NabdText) }
            },
        )
    }

    val clearAction = pendingClearAction
    if (clearAction != null) {
        AlertDialog(
            onDismissRequest = { pendingClearAction = null },
            containerColor = NabdSurface,
            titleContentColor = NabdText,
            textContentColor = NabdMuted,
            icon = {
                Icon(
                    imageVector = Icons.Rounded.DeleteSweep,
                    contentDescription = null,
                    tint = NabdCoral,
                )
            },
            title = { Text(clearAction.title, fontWeight = FontWeight.ExtraBold) },
            text = { Text(clearAction.message) },
            confirmButton = {
                Button(
                    onClick = {
                        pendingClearAction = null
                        when (clearAction) {
                            ClearDataAction.LIKES -> onClearLikes()
                            ClearDataAction.SAVED -> onClearSaved()
                            ClearDataAction.REPOSTS -> onClearReposts()
                            ClearDataAction.COMMENTS -> onClearComments()
                            ClearDataAction.FOLLOWERS -> onClearFollowers()
                            ClearDataAction.FOLLOWING -> onUnfollowAll()
                            ClearDataAction.POSTS -> onDeleteAllMyPosts()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = NabdCoral, contentColor = Color.White),
                    modifier = Modifier.testTag(clearAction.testTag),
                ) { Text(clearAction.confirmLabel, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { pendingClearAction = null }) { Text(s.cancel, color = NabdText) }
            },
        )
    }
}

@Composable
private fun SettingsSection(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = title,
            color = NabdMuted,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(NabdSurface)
                .border(1.dp, NabdOutline, RoundedCornerShape(20.dp)),
        ) {
            content()
        }
    }
}

@Composable
private fun SettingsDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .height(1.dp)
            .background(NabdOutline),
    )
}

@Composable
private fun SettingsRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    titleColor: Color = NabdText,
    iconTint: Color = NabdText,
    showChevron: Boolean = true,
    tag: String = "",
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 14.dp)
            .let { if (tag.isNotBlank()) it.testTag(tag) else it },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(if (iconTint == NabdCoral) NabdCoral.copy(alpha = 0.14f) else NabdSurfaceHigh),
            contentAlignment = Alignment.Center,
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, color = titleColor, fontSize = 14.5.sp, fontWeight = FontWeight.Bold)
            if (!subtitle.isNullOrBlank()) {
                Text(text = subtitle, color = NabdMuted, fontSize = 11.5.sp, maxLines = 1)
            }
        }
        if (showChevron) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = NabdMuted,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun ThemeSwatchCard(
    label: String,
    bg: Color,
    accent: Color,
    selected: Boolean,
    tag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(NabdSurfaceHigh)
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) NabdCoral else NabdOutline,
                shape = RoundedCornerShape(14.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp)
            .testTag(tag),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(bg)
                .border(1.5.dp, accent, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(18.dp),
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(accent),
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = label,
            color = if (selected) NabdCoral else NabdText,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}
