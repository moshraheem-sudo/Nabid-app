package com.nabd.app.ui

import android.content.Context
import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

/** Wrap Latin/numbers tokens inside RTL Arabic/Kurdish strings so BiDi never scrambles order. */
fun lri(value: String): String = "\u2066$value\u2069"

enum class AppLanguagePreference(val storageKey: String) {
    SYSTEM("system"),
    ARABIC("ar"),
    KURDISH("ckb"),
    ENGLISH("en");

    companion object {
        fun fromStorage(raw: String?): AppLanguagePreference =
            entries.firstOrNull { it.storageKey == raw } ?: SYSTEM
    }
}

enum class ResolvedLanguage(val code: String, val isRtl: Boolean) {
    ARABIC("ar", isRtl = true),
    KURDISH("ckb", isRtl = true),
    ENGLISH("en", isRtl = false);

    val javaLocale: Locale
        get() = when (this) {
            ARABIC -> Locale("ar")
            KURDISH -> Locale("ckb")
            ENGLISH -> Locale.ENGLISH
        }
}

fun resolveAppLanguage(
    preference: AppLanguagePreference,
    context: Context,
): ResolvedLanguage {
    return when (preference) {
        AppLanguagePreference.ARABIC -> ResolvedLanguage.ARABIC
        AppLanguagePreference.KURDISH -> ResolvedLanguage.KURDISH
        AppLanguagePreference.ENGLISH -> ResolvedLanguage.ENGLISH
        AppLanguagePreference.SYSTEM -> detectSystemLanguage(context.resources.configuration)
    }
}

fun detectSystemLanguage(config: Configuration): ResolvedLanguage {
    val locale = if (config.locales.size() > 0) config.locales[0] else Locale.getDefault()
    val lang = locale.language.lowercase(Locale.ROOT)
    return when {
        lang == "ar" -> ResolvedLanguage.ARABIC
        lang == "ckb" || lang == "ku" -> ResolvedLanguage.KURDISH
        lang == "en" -> ResolvedLanguage.ENGLISH
        else -> ResolvedLanguage.ENGLISH
    }
}

@Immutable
interface NabdStrings {
    val language: ResolvedLanguage
    // Brand
    val appName: String
    val close: String
    val cancel: String
    val back: String
    val confirm: String
    val save: String
    val delete: String
    val retry: String
    val done: String
    val loading: String
    // Language dialog
    val languageTitle: String
    val languageSystem: String
    val languageSystemHint: String
    val languageArabic: String
    val languageKurdish: String
    val languageEnglish: String
    // Auth
    val authTagline: String
    val authSignInGoogle: String
    val authSigningIn: String
    val authBrowseGuest: String
    val authFooterNote: String
    val authSuccessMsg: String
    val authLoginToViewProfile: String
    val authLoginToSearch: String
    val authLoginToChat: String
    val authLoginToPost: String
    val authLoginToInteract: String
    val authLoginToComment: String
    val authLoginToReport: String
    val authLoginToBlock: String
    val authLoginToOpenChat: String
    // Top bar & Feed
    val searchAccountsDesc: String
    val privateMessagesDesc: String
    val myAccountDesc: String
    val addPostDesc: String
    val like: String
    val unlike: String
    val comment: String
    val comments: String
    val repost: String
    val reposted: String
    val undoRepost: String
    val saveAction: String
    val savedAction: String
    val removeSaved: String
    val download: String
    val downloading: String
    val downloaded: String
    val officialAccount: String
    val openAuthorProfile: String
    val attachedMusic: String
    val videoPlayError: String
    val restoreControls: String
    val now: String
    val minutesAgo: (Long) -> String
    val hoursAgo: (Long) -> String
    val daysAgo: (Long) -> String
    val thousandSuffix: String
    val millionSuffix: String
    // Screen Options Sheet
    val viewOptions: String
    val cleanModeShow: String
    val cleanModeHide: String
    val cleanModeShowSub: String
    val cleanModeHideSub: String
    val autoScrollTitle: String
    val autoScrollSub: String
    val autoScrollOnMsg: String
    val autoScrollOffMsg: String
    val videoSpeedTitle: String
    val videoSpeedSub: String
    val postNotAvailable: String
    val savePhotoGallery: String
    val saveVideoGallery: String
    val editPostTitle: String
    val editPostSub: String
    val deletePostTitle: String
    val deletePostSub: String
    val reportPostTitle: String
    val blockUserTitle: (String) -> String
    val blockUserSub: String
    // Hashtag feed
    val hashtagCount: (Int) -> String
    val hashtagEmpty: (String) -> String
    // Profile
    val tabPosts: String
    val tabLiked: String
    val tabReposts: String
    val tabSaved: String
    val blockedAccountsDesc: (Int) -> String
    val editProfileDesc: String
    val logoutDesc: String
    val protectedByGoogle: String
    val messageAction: String
    val blockAction: String
    val unblockAction: String
    val reportAction: String
    val deleteAccountTitle: String
    val deleteAccountMsg: String
    val deleteAccountContinue: String
    val deleteAccountFinalTitle: String
    val deleteAccountFinalMsg: (String) -> String
    val deleteAccountYes: String
    val goBack: String
    val loggedOutMsg: String
    val accountDeletedMsg: String
    val reauthToDeleteMsg: String
    // Composer & Dialogs
    val createPostTitle: String
    val createVideoTitle: String
    val createVideoSub: String
    val createPhotoTitle: String
    val createPhotoSub: String
    val editComposerTitle: String
    val photoComposerTitle: String
    val videoComposerTitle: String
    val photoCompressTip: String
    val videoCompressTip: String
    val pickMusicOptional: String
    val removeMusicDesc: String
    val fieldTitle: String
    val fieldDescription: String
    val fieldHashtags: String
    val fieldMentions: String
    val saveChanges: String
    val publish: String
    val defaultPhotoTitle: String
    val defaultVideoTitle: String
    // Video duration & status
    val videoTooLongError: (String) -> String
    val preparingPost: String
    val preparingVideo: String
    val compressingPhoto: String
    val compressingVideo: (String) -> String
    val attachingMusic: String
    val syncingGoogle: String
    val photoPublished: String
    val videoPublished: String
    val syncedWithGoogle: String
    val savedLocallySyncFailed: String
    val postUpdatedMsg: String
    val postDeletedMsg: String
    val deletePhotoTitle: String
    val deleteVideoTitle: String
    val deleteMediaConfirm: (String) -> String
    val photoLabel: String
    val videoLabel: String
    val savedInGallery: String
    val alreadySavedInGallery: (String, String) -> String
    val savingInProgress: (String) -> String
    val storagePermissionNeeded: String
    // Report & Block
    val reportReasons: List<String>
    val reportDialogTitlePost: String
    val reportDialogTitleUser: (String) -> String
    val reportNoteHint: String
    val submitReport: String
    val reportSentMsg: String
    val blockedListTitle: (Int) -> String
    val blockedListEmpty: String
    val blockedMsg: (String) -> String
    val unblockedMsg: (String) -> String
    val userNotFoundMsg: (String) -> String
    val unblockBeforeChatMsg: String
    val languageUpdatedMsg: String
    val compressedVideoSummary: (String, String) -> String
    val compressedPhotoSummary: (String, String) -> String
    // Search & Chat basics
    val searchHint: String
    val chatsTitle: String
    val searchTabAccounts: String
    val searchTabExplore: String
    val exploreEmpty: String
    val exploreHeading: (Int) -> String
    // Refresh
    val refreshedMsg: String
    // Series / Multi-part Episodes
    val seriesNext: String
    val seriesPlayAll: String
    val seriesEpisodesTitle: (Int) -> String
    val seriesPartBadge: (Int, Int) -> String
    val seriesTotalPartsBadge: (Int) -> String
    val seriesAddPartTitle: String
    val seriesAddPartSub: String
    val splitVideoTitle: String
    val splitVideoDesc: (String) -> String
    val splitOptionByParts: (Int, String) -> String
    val splitOption3Min: String
    val splitOption5Min: String
    val splitConfirmButton: (Int) -> String
    val splitPartsCustomLabel: String
    val splitSeriesPublished: (Int) -> String
    val seriesPartAdded: (Int, Int) -> String
    val seriesComposerTitle: (Int) -> String
    // Follow system
    val followAction: String
    val unfollowAction: String
    val followedMsg: (String) -> String
    val unfollowedMsg: (String) -> String
    val authLoginToFollow: String
    // Pinned official, Related accounts & Support Center
    val pinnedLabel: String
    val relatedAccountsTitle: String
    val supportCenterTitle: String
    val supportCenterSub: String
    val supportFaqHeading: String
    val supportFaqs: List<Pair<String, String>>
    val supportFormHeading: String
    val supportCategories: List<String>
    val supportMessageHint: String
    val supportSendButton: String
    val supportSending: String
    val supportSentMsg: String
    val supportMinCharsError: String
    val supportEmailAction: String
    val authLoginToSupport: String
    // Settings, Themes & Full-screen Edit Profile
    val settingsTitle: String
    val preferencesSection: String
    val accountSection: String
    val themeTitle: String
    val themeObsidian: String
    val themeMidnight: String
    val themeLight: String
    val themeUpdatedMsg: String
    val blockedAccountsTitle: String
    val editProfileTitle: String
    val changePhoto: String
    val removePhoto: String
    val displayNameLabel: String
    val usernameLabel: String
    val usernameHelper: String
    val bioLabel: String
    val savingText: String
    val profileUpdatedMsg: String
    val photoProcessError: String
    val deleteAccountShort: String
    val logoutShort: String
    val postsStatLabel: String
    val followersStatLabel: String
    val followingStatLabel: String
    val likesStatLabel: String
    val joinedStatLabel: String
    val joinedPrefix: String
    val followersSheetTitle: String
    val followingSheetTitle: String
    val followBackAction: String
    val removeFollowerAction: String
    val removeFollowerTitle: String
    val removeFollowerConfirm: (String) -> String
    val followerRemovedMsg: (String) -> String
    val noFollowersEmpty: String
    val noFollowingEmpty: String
    val searchConnectionsHint: String
    val chatsSearchHint: String
    val chatsFollowingTitle: String
    val chatsQuickStartEmpty: String
    val chatsDirectEmptySearch: String
    val chatsEmptyPrimaryTitle: String
    val chatsEmptyPrimarySub: String
    // Notifications Center & Chat Photos
    val notificationsDesc: String
    val notificationsTitle: String
    val notificationsMarkAllRead: String
    val notificationsEmpty: String
    val notificationsEmptySub: String
    val notificationsUnreadMessages: (Int) -> String
    val notifLikedPost: String
    val notifCommentedPost: String
    val notifFollowedYou: String
    val notifNewVideo: String
    val chatPickPhotoDesc: String
    val chatSendingPhoto: String
    val chatPhotoPreviewLabel: String
    val chatPhotoCompressedMsg: (String, String) -> String
    val chatPhotoSendError: String
    val chatStartError: String
    val chatSendError: String
    val commentSendError: String
    // Empty Feed & Required Video Description
    val feedEmptyTitle: String
    val feedEmptySub: String
    val feedEmptyCta: String
    val fieldVideoDescriptionRequired: String
    val videoDescriptionError: String
    val videoDescriptionHelper: String
    // Turn 12: Clean chat banner, calls, timed photos, voice notes, requests, chat block, moderation, editor
    val chatEncryptionBanner: String
    val callIncomingVideo: String
    val callIncomingAudio: String
    val callConnecting: String
    val callDeclined: String
    val callEnded: String
    val callMissed: String
    val callBadgeVideo: String
    val callBadgeAudio: String
    val callMuteLabel: String
    val callMutedLabel: String
    val callSpeakerLabel: String
    val callCameraLabel: String
    val callCameraOffLabel: String
    val callSwitchCameraLabel: String
    val callDeclineLabel: String
    val callAcceptLabel: String
    val callEndLabel: String
    val callCancelLabel: String
    val callMicPermissionNeeded: String
    val callPermissionsNeeded: String
    val photoSendModeTitle: String
    val photoSendNormal: String
    val photoSendNormalSub: String
    val photoSendTimed: String
    val photoSendTimedSub: String
    val timedPhotoSeconds: (Int) -> String
    val timedPhotoTapToView: String
    val timedPhotoSentWaiting: String
    val timedPhotoExpiredLabel: String
    val timedPhotoRemainingSec: (Int) -> String
    val timedPhotoSecureBadge: String
    val timedPhotoPreviewLabel: String
    val voiceNoteRecordDesc: String
    val voiceNoteRecording: (String) -> String
    val voiceNoteSendDesc: String
    val voiceNoteCancelDesc: String
    val voiceNotePreviewLabel: String
    val voiceNoteSending: String
    val voiceNoteSendError: String
    val voiceNotePlayDesc: String
    val voiceNotePauseDesc: String
    val voiceNotePermissionNeeded: String
    val voiceNoteTooShort: String
    val chatsTabPrimary: String
    val chatsTabRequests: String
    val requestsEmptyTitle: String
    val requestsEmptySub: String
    val requestAccept: String
    val requestDelete: String
    val requestBlockChat: String
    val requestAcceptedMsg: String
    val chatMenuDesc: String
    val chatDeleteTitle: String
    val chatDeleteConfirmMsg: String
    val chatDeletedMsg: String
    val chatBlockOnlyAction: String
    val chatUnblockOnlyAction: String
    val chatBlockedOnlyMsg: (String) -> String
    val chatUnblockedOnlyMsg: (String) -> String
    val chatBlockedBanner: String
    val blockedChatsSectionTitle: (Int) -> String
    val blockedFullSectionTitle: (Int) -> String
    val blockedChatsEmpty: String
    val editorNext: String
    val editorYourStory: String
    val editorFilters: String
    val editorText: String
    val editorVoiceover: String
    val editorMusic: String
    val editorCover: String
    val editorFilterNormal: String
    val editorFilterVivid: String
    val editorFilterWarm: String
    val editorFilterCool: String
    val editorFilterBw: String
    val editorFilterCinema: String
    val editorAddTextHint: String
    val editorClearText: String
    val editorRecordStart: String
    val editorRecordStop: String
    val editorAudioOriginal: String
    val editorAudioMix: String
    val editorAudioReplace: String
    val editorRemoveAudio: String
    val previewTitle: String
    val previewDescriptionHint: String
    val previewEditCover: String
    val previewHashtagsPill: String
    val previewMentionPill: String
    val previewAudienceFollowers: String
    val previewAudienceEveryone: String
    val previewDraftsButton: String
    val previewDraftSavedMsg: String
    val previewExporting: String
    val previewCoverDialogTitle: String
    val previewHashtagDialogTitle: String
    val previewMentionDialogTitle: String
    val safetyBlockedGeneric: String
    val brandRefreshDesc: String
    val globalMuteOnLabel: String
    val globalMuteOffLabel: String
    val globalMuteOptionTitle: String
    val globalMuteOptionSub: String
    val createStoryTitle: String
    val createStorySub: String
    val storyAddAction: String
    val storyPublishedMsg: String
    val storyPublishingMsg: String
    val storyDeletedMsg: String
    val storyDeleteConfirmTitle: String
    val storyDeleteDesc: String
    val storyViewDesc: String
    val storyHoursLeft: (Int) -> String
    val storyMinutesLeft: (Int) -> String
    val storyJustNow: String
    val storyAudioBadge: String
    val editorVoiceoverHeading: String
    val editorOriginalVolumeLabel: String
    val editorAddedVolumeLabel: String
    val editorMuteTrackDesc: String
    val editorUnmuteTrackDesc: String
    val editorOriginalMutedBadge: String
    val editorVolumeHint: String
    val editorPickAudioTrack: String
    val editorStoryButtonLabel: String
    val editorVideoMutedToast: String
}

private object ArabicStrings : NabdStrings {
    override val language = ResolvedLanguage.ARABIC
    override val appName = "نبض"
    override val close = "إغلاق"
    override val cancel = "إلغاء"
    override val back = "رجوع"
    override val confirm = "تأكيد"
    override val save = "حفظ"
    override val delete = "حذف"
    override val retry = "إعادة المحاولة"
    override val done = "تم"
    override val loading = "جارٍ…"
    override val languageTitle = "لغة التطبيق"
    override val languageSystem = "تلقائي (لغة النظام)"
    override val languageSystemHint = "يتبع لغة جهازك تلقائياً"
    override val languageArabic = "العربية"
    override val languageKurdish = "کوردی (سۆرانی)"
    override val languageEnglish = "English"
    override val authTagline = "فيديوهات قصيرة، دردشة خاصة مشفّرة، ومكالمات فورية بأمان ${lri("Google")}."
    override val authSignInGoogle = "المتابعة باستخدام ${lri("Google")}"
    override val authSigningIn = "جارٍ تسجيل الدخول…"
    override val authBrowseGuest = "تصفح الفيديوهات كزائر"
    override val authFooterNote = "يمكنك إدارة ملفك أو حذف حسابك وجميع بياناتك بالكامل في أي وقت من صفحة حسابي."
    override val authSuccessMsg = "تم تسجيل الدخول بنجاح"
    override val authLoginToViewProfile = "سجّل الدخول عبر ${lri("Google")} لعرض حسابك."
    override val authLoginToSearch = "سجّل الدخول للبحث عن الحسابات."
    override val authLoginToChat = "سجّل الدخول لفتح الرسائل الخاصة."
    override val authLoginToPost = "سجّل الدخول عبر ${lri("Google")} لنشر فيديو أو صورة مع موسيقى."
    override val authLoginToInteract = "سجّل الدخول عبر ${lri("Google")} للتفاعل مع المنشورات."
    override val authLoginToComment = "سجّل الدخول عبر ${lri("Google")} للتعليق على المنشورات."
    override val authLoginToReport = "سجّل الدخول لإرسال بلاغ."
    override val authLoginToBlock = "سجّل الدخول لإدارة الحظر."
    override val authLoginToOpenChat = "سجّل الدخول لفتح المحادثة."
    override val searchAccountsDesc = "بحث عن حسابات"
    override val privateMessagesDesc = "الرسائل الخاصة"
    override val myAccountDesc = "حسابي"
    override val addPostDesc = "نشر فيديو أو صورة"
    override val like = "إعجاب"
    override val unlike = "إلغاء الإعجاب"
    override val comment = "تعليق"
    override val comments = "التعليقات"
    override val repost = "إعادة"
    override val reposted = "أعيد"
    override val undoRepost = "إلغاء إعادة النشر"
    override val saveAction = "حفظ"
    override val savedAction = "محفوظ"
    override val removeSaved = "إزالة من المحفوظات"
    override val download = "تنزيل"
    override val downloading = "جارٍ…"
    override val downloaded = "تم"
    override val officialAccount = "حساب رسمي"
    override val openAuthorProfile = "فتح حساب الناشر"
    override val attachedMusic = "موسيقى مرفقة"
    override val videoPlayError = "تعذر تشغيل الفيديو"
    override val restoreControls = "إظهار عناصر الشاشة"
    override val now = "الآن"
    override val minutesAgo: (Long) -> String = { "قبل $it د" }
    override val hoursAgo: (Long) -> String = { "قبل $it س" }
    override val daysAgo: (Long) -> String = { "قبل $it ي" }
    override val thousandSuffix = "ك"
    override val millionSuffix = "م"
    override val viewOptions = "خيارات العرض"
    override val cleanModeShow = "إظهار عناصر الشاشة"
    override val cleanModeHide = "شاشة خالية"
    override val cleanModeShowSub = "استعادة الأزرار والوصف"
    override val cleanModeHideSub = "إخفاء جميع الأزرار لمشاهدة بدون مشتتات"
    override val autoScrollTitle = "التصفح التلقائي"
    override val autoScrollSub = "الانتقال تلقائياً للمنشور التالي بعد الانتهاء"
    override val autoScrollOnMsg = "تم تفعيل التصفح التلقائي"
    override val autoScrollOffMsg = "تم إيقاف التصفح التلقائي"
    override val videoSpeedTitle = "سرعة الفيديو"
    override val videoSpeedSub = "التحكم في سرعة تشغيل الفيديو"
    override val postNotAvailable = "هذا المنشور لم يعد متوفراً"
    override val savePhotoGallery = "حفظ الصورة في الاستديو"
    override val saveVideoGallery = "تنزيل الفيديو في الاستديو"
    override val editPostTitle = "تعديل المنشور"
    override val editPostSub = "تغيير العنوان أو الوصف أو الهاشتاغات"
    override val deletePostTitle = "حذف المنشور"
    override val deletePostSub = "إزالة من الخادم والجهاز نهائياً"
    override val reportPostTitle = "إبلاغ عن المنشور"
    override val blockUserTitle: (String) -> String = { "حظر الحساب ${lri("@$it")}" }
    override val blockUserSub = "إخفاء منشورات هذا المستخدم من صفحتك"
    override val hashtagCount: (Int) -> String = { "$it منشور" }
    override val hashtagEmpty: (String) -> String = { "لا توجد منشورات مرتبطة بـ ${lri("#$it")} بعد" }
    override val tabPosts = "منشوراتي"
    override val tabLiked = "أعجبني"
    override val tabReposts = "إعاداتي"
    override val tabSaved = "المحفوظات"
    override val blockedAccountsDesc: (Int) -> String = { "الحسابات المحظورة ($it)" }
    override val editProfileDesc = "تعديل الملف"
    override val logoutDesc = "تسجيل الخروج"
    override val protectedByGoogle = "محمي بحساب ${lri("Google")}"
    override val messageAction = "إرسال رسالة"
    override val blockAction = "حظر الحساب"
    override val unblockAction = "إلغاء الحظر"
    override val reportAction = "إبلاغ"
    override val deleteAccountTitle = "حذف الحساب الشخصي؟"
    override val deleteAccountMsg = "سيتم حذف بياناتك الخاصة وملفك العام ومنشوراتك من خوادم ${lri("Google")} بشكل دائم."
    override val deleteAccountContinue = "متابعة الحذف"
    override val deleteAccountFinalTitle = "تأكيد نهائي"
    override val deleteAccountFinalMsg: (String) -> String = { "هذا الإجراء لا يمكن التراجع عنه. هل أنت متأكد من حذف حساب ${lri("@$it")} نهائياً؟" }
    override val deleteAccountYes = "نعم، احذف حسابي"
    override val goBack = "تراجع"
    override val loggedOutMsg = "تم تسجيل الخروج"
    override val accountDeletedMsg = "تم حذف حسابك وجميع بياناتك بنجاح"
    override val reauthToDeleteMsg = "لحماية حسابك، أعد تسجيل الدخول عبر ${lri("Google")} ثم كرر الحذف."
    override val createPostTitle = "إنشاء منشور جديد"
    override val createVideoTitle = "فيديو قصير"
    override val createVideoSub = "الحد الأقصى 5 دقائق • يُضغط تلقائياً لأقل من ${lri("10 MB")}"
    override val createPhotoTitle = "صورة مع موسيقى"
    override val createPhotoSub = "ضغط ذكي للصورة وإمكانية إرفاق مقطع موسيقي"
    override val editComposerTitle = "تعديل المنشور"
    override val photoComposerTitle = "نشر صورة مع موسيقى"
    override val videoComposerTitle = "نشر فيديو"
    override val photoCompressTip = "سيتم ضغط الصورة تلقائياً مع الحفاظ على دقتها."
    override val videoCompressTip = "الحد الأقصى 5 دقائق، ويُضغط الفيديو تلقائياً لأقل من ${lri("10 MB")}."
    override val pickMusicOptional = "إضافة موسيقى للصورة (اختياري)"
    override val removeMusicDesc = "إزالة الموسيقى"
    override val fieldTitle = "العنوان"
    override val fieldDescription = "الوصف (يدعم #هاشتاق و @إشارة)"
    override val fieldHashtags = "الهاشتاغات (مثال: #سفر #طبيعة)"
    override val fieldMentions = "إشارة لأشخاص (@)"
    override val saveChanges = "حفظ التعديل"
    override val publish = "نشر"
    override val defaultPhotoTitle = "صورتي"
    override val defaultVideoTitle = "فيديوي"
    override val videoTooLongError: (String) -> String = { "لا يمكن نشر فيديو أطول من 5 دقائق (مدة الفيديو المختار: ${lri(it)})." }
    override val preparingPost = "جارٍ تجهيز المنشور…"
    override val preparingVideo = "جارٍ تجهيز الفيديو…"
    override val compressingPhoto = "جارٍ ضغط الصورة مع الحفاظ على الجودة…"
    override val compressingVideo: (String) -> String = { "جارٍ ضغط الفيديو (${lri(it)} ← أقل من ${lri("10 MB")})…" }
    override val attachingMusic = "جارٍ إرفاق الموسيقى…"
    override val syncingGoogle = "جارٍ المزامنة مع خوادم ${lri("Google")}…"
    override val photoPublished = "تم نشر الصورة"
    override val videoPublished = "تم نشر الفيديو"
    override val syncedWithGoogle = "وحفظه في خوادم ${lri("Google")}"
    override val savedLocallySyncFailed = "تم الحفظ محلياً، لكن تعذرت المزامنة مع الخادم."
    override val postUpdatedMsg = "تم تحديث المنشور بنجاح"
    override val postDeletedMsg = "تم حذف المنشور نهائياً"
    override val deletePhotoTitle = "حذف الصورة؟"
    override val deleteVideoTitle = "حذف الفيديو؟"
    override val deleteMediaConfirm: (String) -> String = { "هل أنت متأكد من حذف «$it» نهائياً؟ لا يمكن التراجع عن هذا الإجراء." }
    override val photoLabel = "الصورة"
    override val videoLabel = "الفيديو"
    override val savedInGallery = "تم الحفظ في الاستديو"
    override val alreadySavedInGallery: (String, String) -> String = { label, folder -> "$label محفوظ في الاستديو › ${lri(folder)}" }
    override val savingInProgress: (String) -> String = { "جارٍ حفظ $it…" }
    override val storagePermissionNeeded = "نحتاج إذن التخزين لحفظ الملف في الجهاز."
    override val reportReasons = listOf(
        "محتوى مسيء أو كراهية",
        "انتحال شخصية",
        "معلومات مضللة",
        "محتوى غير لائق",
        "إزعاج أو احتيال",
        "سبب آخر",
    )
    override val reportDialogTitlePost = "الإبلاغ عن المنشور"
    override val reportDialogTitleUser: (String) -> String = { "الإبلاغ عن ${lri("@$it")}" }
    override val reportNoteHint = "تفاصيل إضافية (اختياري)"
    override val submitReport = "إرسال البلاغ"
    override val reportSentMsg = "شكراً لك، تم إرسال البلاغ بنجاح للمراجعة"
    override val blockedListTitle: (Int) -> String = { "الحسابات المحظورة ($it)" }
    override val blockedListEmpty = "لا توجد حسابات محظورة حالياً."
    override val blockedMsg: (String) -> String = { "تم حظر ${lri("@$it")} وإخفاء منشوراته" }
    override val unblockedMsg: (String) -> String = { "تم إلغاء حظر ${lri("@$it")}" }
    override val userNotFoundMsg: (String) -> String = { "لم يتم العثور على الحساب ${lri("@$it")}" }
    override val unblockBeforeChatMsg = "ألغِ حظر هذا الحساب أولاً لبدء المحادثة."
    override val languageUpdatedMsg = "تم تغيير اللغة بنجاح"
    override val compressedVideoSummary: (String, String) -> String = { a, b -> "تم ضغط الفيديو من ${lri(a)} إلى ${lri(b)}" }
    override val compressedPhotoSummary: (String, String) -> String = { a, b -> "تم ضغط الصورة من ${lri(a)} إلى ${lri(b)}" }
    override val searchHint = "ابحث بالاسم أو اسم المستخدم…"
    override val chatsTitle = "الرسائل الخاصة"
    override val searchTabAccounts = "الحسابات"
    override val searchTabExplore = "استكشاف"
    override val exploreEmpty = "لا توجد فيديوهات أو صور مطابقة للبحث"
    override val exploreHeading: (Int) -> String = { "استكشاف المنشورات ($it)" }
    override val refreshedMsg = "تم التحديث بنجاح"
    override val seriesNext = "التالي"
    override val seriesPlayAll = "تشغيل الكل"
    override val seriesEpisodesTitle: (Int) -> String = { "قائمة الحلقات والأجزاء ($it)" }
    override val seriesPartBadge: (Int, Int) -> String = { part, total -> "$part / $total" }
    override val seriesTotalPartsBadge: (Int) -> String = { "$it أجزاء" }
    override val seriesAddPartTitle = "إضافة جزء / حلقة جديدة"
    override val seriesAddPartSub = "إلحاق فيديو جديد بهذه السلسلة"
    override val splitVideoTitle = "فيديو أطول من 5 دقائق"
    override val splitVideoDesc: (String) -> String = { "مدة الفيديو ${lri(it)}. اختر تقسيمه تلقائياً إلى أجزاء متتابعة تُنشر كحلقة واحدة في الصفحة الرئيسية مع زر التالي وتشغيل الكل:" }
    override val splitOptionByParts: (Int, String) -> String = { count, each -> "$count أجزاء (≈ ${lri(each)} لكل جزء)" }
    override val splitOption3Min = "تقسيم كل 3 دقائق"
    override val splitOption5Min = "تقسيم كل 5 دقائق"
    override val splitConfirmButton: (Int) -> String = { "تقسيم ونشر ($it أجزاء)" }
    override val splitPartsCustomLabel = "عدد الأجزاء (من 2 إلى 50)"
    override val splitSeriesPublished: (Int) -> String = { "تم تقسيم الفيديو ونشر السلسلة ($it أجزاء) — يظهر الجزء الأول في الرئيسية" }
    override val seriesPartAdded: (Int, Int) -> String = { part, total -> "تمت إضافة الجزء $part من $total للسلسلة" }
    override val seriesComposerTitle: (Int) -> String = { "إضافة الجزء $it للسلسلة" }
    override val followAction = "متابعة"
    override val unfollowAction = "إلغاء المتابعة"
    override val followedMsg: (String) -> String = { "أصبحت تتابع ${lri("@$it")}" }
    override val unfollowedMsg: (String) -> String = { "تم إلغاء متابعة ${lri("@$it")}" }
    override val authLoginToFollow = "سجّل الدخول عبر ${lri("Google")} لمتابعة الحسابات."
    override val pinnedLabel = "مثبّت"
    override val relatedAccountsTitle = "حسابات ذات صلة"
    override val supportCenterTitle = "مركز دعم نبض"
    override val supportCenterSub = "المساعدة والإجابات السريعة والتواصل المباشر مع فريق التطبيق"
    override val supportFaqHeading = "الأسئلة الشائعة"
    override val supportFaqs = listOf(
        "كيف أنشر فيديو أطول من 5 دقائق؟" to "عند اختيار فيديو يتجاوز 5 دقائق يظهر خيار التقسيم التلقائي إلى أجزاء متتابعة تُنشر كسلسلة مع زر التالي وتشغيل الكل.",
        "هل الرسائل الخاصة والمكالمات آمنة؟" to "نعم، تُشفّر جميع الرسائل الخاصة بتشفير AES-256 ولا يمكن لغير طرفي المحادثة قراءتها.",
        "كيف أتحكم بالإشعارات واللغة؟" to "من أيقونة اللغة في حسابك يمكنك التبديل بين العربية والكردية والإنجليزية، وتُضبط الإشعارات تلقائياً من مركز إشعارات الجهاز.",
        "كيف ألغي متابعة حساب بعد متابعته؟" to "اضغط على اسم أو صورة الحساب للدخول إلى ملفه الشخصي ثم اضغط زر إلغاء المتابعة.",
    )
    override val supportFormHeading = "أرسل طلب دعم أو اقتراح"
    override val supportCategories = listOf("مشكلة تقنية", "حسابي", "اقتراح ميزة", "إبلاغ وأمان")
    override val supportMessageHint = "اكتب تفاصيل مشكلتك أو اقتراحك بوضوح…"
    override val supportSendButton = "إرسال إلى الدعم"
    override val supportSending = "جارٍ الإرسال…"
    override val supportSentMsg = "تم استلام رسالتك بنجاح، شكراً لتواصلك مع فريق نبض"
    override val supportMinCharsError = "يرجى كتابة 5 أحرف على الأقل."
    override val supportEmailAction = "مراسلة عبر البريد الإلكتروني"
    override val authLoginToSupport = "سجّل الدخول عبر ${lri("Google")} لإرسال طلب دعم."
    override val settingsTitle = "الإعدادات"
    override val preferencesSection = "التخصيص والمظهر"
    override val accountSection = "الحساب والأمان"
    override val themeTitle = "مظهر التطبيق (الثيم)"
    override val themeObsidian = "داكن كلاسيكي"
    override val themeMidnight = "أزرق ليلي"
    override val themeLight = "فاتح"
    override val themeUpdatedMsg = "تم تغيير الثيم بنجاح"
    override val blockedAccountsTitle = "الأشخاص المحظورين"
    override val editProfileTitle = "تعديل الملف الشخصي"
    override val changePhoto = "تغيير الصورة"
    override val removePhoto = "إزالة الصورة"
    override val displayNameLabel = "الاسم الظاهر"
    override val usernameLabel = "اسم المستخدم (@)"
    override val usernameHelper = "أحرف إنجليزية أو أرقام أو (._) من 3 إلى 20 خانة"
    override val bioLabel = "النبذة"
    override val savingText = "جارٍ الحفظ…"
    override val profileUpdatedMsg = "تم تحديث ملفك الشخصي بنجاح"
    override val photoProcessError = "تعذر معالجة الصورة المختارة. جرّب صورة أخرى."
    override val deleteAccountShort = "حذف حسابي وجميع بياناتي"
    override val logoutShort = "تسجيل الخروج"
    override val postsStatLabel = "منشور"
    override val followersStatLabel = "متابع"
    override val followingStatLabel = "يتابع"
    override val likesStatLabel = "إعجاب"
    override val joinedStatLabel = "الانضمام"
    override val joinedPrefix = "انضم في"
    override val followersSheetTitle = "المتابعون"
    override val followingSheetTitle = "يتابع"
    override val followBackAction = "رد المتابعة"
    override val removeFollowerAction = "إزالة"
    override val removeFollowerTitle = "إزالة متابع"
    override val removeFollowerConfirm: (String) -> String = { "هل تريد إزالة @$it من قائمة متابعيك؟ لن يتم إشعاره بذلك." }
    override val followerRemovedMsg: (String) -> String = { "تمت إزالة @$it من متابعيك" }
    override val noFollowersEmpty = "لا يوجد متابعون بعد"
    override val noFollowingEmpty = "لا يتابع أي حسابات بعد"
    override val searchConnectionsHint = "ابحث بالاسم أو اسم المستخدم…"
    override val chatsSearchHint = "ابحث عن محادثة أو حساب (@)…"
    override val chatsFollowingTitle = "الحسابات التي تتابعها"
    override val chatsQuickStartEmpty = "لا توجد حسابات متابعة بعد"
    override val chatsDirectEmptySearch = "لا توجد نتائج مطابقة للبحث"
    override val chatsEmptyPrimaryTitle = "لا توجد محادثات بعد"
    override val chatsEmptyPrimarySub = "ابحث عن أي حساب في نبض لبدء دردشة مشفّرة أو إجراء مكالمة صوتية ومرئية."
    override val notificationsDesc = "الإشعارات"
    override val notificationsTitle = "الإشعارات"
    override val notificationsMarkAllRead = "تحديد الكل كمقروء"
    override val notificationsEmpty = "لا توجد إشعارات بعد"
    override val notificationsEmptySub = "ستصل هنا إشعارات المتابعة والإعجابات والتعليقات والمنشورات الجديدة."
    override val notificationsUnreadMessages: (Int) -> String = { "لديك $it محادثة غير مقروءة" }
    override val notifLikedPost = "أُعجب بمنشورك"
    override val notifCommentedPost = "علّق على منشورك"
    override val notifFollowedYou = "بدأ بمتابعتك"
    override val notifNewVideo = "نشر منشوراً جديداً"
    override val chatPickPhotoDesc = "إرسال صورة"
    override val chatSendingPhoto = "جارٍ ضغط وإرسال الصورة…"
    override val chatPhotoPreviewLabel = "📷 صورة"
    override val chatPhotoCompressedMsg: (String, String) -> String = { from, to -> "تم ضغط الصورة وإرسالها (${lri(from)} ← ${lri(to)})" }
    override val chatPhotoSendError = "تعذر ضغط أو إرسال الصورة، جرّب صورة أخرى."
    override val chatStartError = "تعذر فتح المحادثة، حاول مجدداً."
    override val chatSendError = "تعذر إرسال الرسالة المشفّرة."
    override val commentSendError = "تعذر إرسال التعليق، حاول مجدداً."
    override val feedEmptyTitle = "لا توجد فيديوهات بعد"
    override val feedEmptySub = "تظهر هنا فيديوهات المبدعين الحقيقية فور نشرها."
    override val feedEmptyCta = "نشر أول فيديو"
    override val fieldVideoDescriptionRequired = "الوصف * (إجباري — يدعم #هاشتاق و @إشارة)"
    override val videoDescriptionError = "يرجى إضافة وصف للفيديو قبل النشر."
    override val videoDescriptionHelper = "اكتب وصفاً قصيراً للفيديو (${lri("#هاشتاق")} أو ${lri("@إشارة")})"
    override val chatEncryptionBanner = "الرسائل في هذه الدردشة مشفّرة بالكامل."
    override val callIncomingVideo = "مكالمة فيديو واردة…"
    override val callIncomingAudio = "مكالمة صوتية واردة…"
    override val callConnecting = "جارٍ الاتصال…"
    override val callDeclined = "تم رفض المكالمة"
    override val callEnded = "انتهت المكالمة"
    override val callMissed = "مكالمة فائتة"
    override val callBadgeVideo = "اتصال فيديو نبض"
    override val callBadgeAudio = "اتصال صوتي نبض"
    override val callMuteLabel = "الميكروفون"
    override val callMutedLabel = "كتم"
    override val callSpeakerLabel = "مكبر الصوت"
    override val callCameraLabel = "الكاميرا"
    override val callCameraOffLabel = "مغلقة"
    override val callSwitchCameraLabel = "تبديل الكاميرا"
    override val callDeclineLabel = "رفض"
    override val callAcceptLabel = "رد"
    override val callEndLabel = "إنهاء"
    override val callCancelLabel = "إلغاء"
    override val callMicPermissionNeeded = "يرجى السماح بصلاحية الميكروفون لإجراء المكالمة الصوتية."
    override val callPermissionsNeeded = "يرجى السماح بصلاحيتي الميكروفون والكاميرا لإجراء مكالمة الفيديو."
    override val photoSendModeTitle = "طريقة إرسال الصورة"
    override val photoSendNormal = "صورة عادية"
    override val photoSendNormalSub = "تبقى ظاهرة في المحادثة"
    override val photoSendTimed = "صورة مؤقتة (حذف تلقائي)"
    override val photoSendTimedSub = "تُحذف من الطرفين بعد انتهاء المؤقت • منع لقطة الشاشة"
    override val timedPhotoSeconds: (Int) -> String = { "$it ثوانٍ" }
    override val timedPhotoTapToView = "صورة مؤقتة • اضغط للعرض"
    override val timedPhotoSentWaiting = "تم إرسال صورة مؤقتة"
    override val timedPhotoExpiredLabel = "انتهت صلاحية الصورة وحُذفت"
    override val timedPhotoRemainingSec: (Int) -> String = { "تختفي خلال $it ث" }
    override val timedPhotoSecureBadge = "لقطة الشاشة محظورة"
    override val timedPhotoPreviewLabel = "⏱ صورة مؤقتة"
    override val voiceNoteRecordDesc = "تسجيل رسالة صوتية"
    override val voiceNoteRecording: (String) -> String = { "جارٍ التسجيل $it" }
    override val voiceNoteSendDesc = "إرسال التسجيل"
    override val voiceNoteCancelDesc = "إلغاء التسجيل"
    override val voiceNotePreviewLabel = "🎤 رسالة صوتية"
    override val voiceNoteSending = "جارٍ تشفير وإرسال الرسالة الصوتية…"
    override val voiceNoteSendError = "تعذر إرسال الرسالة الصوتية، حاول مجدداً."
    override val voiceNotePlayDesc = "تشغيل الرسالة الصوتية"
    override val voiceNotePauseDesc = "إيقاف مؤقت"
    override val voiceNotePermissionNeeded = "يرجى السماح بصلاحية الميكروفون لتسجيل رسالة صوتية."
    override val voiceNoteTooShort = "التسجيل قصير جداً."
    override val chatsTabPrimary = "المحادثات"
    override val chatsTabRequests = "طلبات الرسائل"
    override val requestsEmptyTitle = "لا توجد طلبات رسائل"
    override val requestsEmptySub = "تظهر هنا رسائل الحسابات الجديدة التي لا تتابعها."
    override val requestAccept = "قبول"
    override val requestDelete = "رفض وحذف"
    override val requestBlockChat = "حظر الدردشة"
    override val requestAcceptedMsg = "تم قبول المحادثة ونقلها إلى المحادثات"
    override val chatMenuDesc = "خيارات المحادثة"
    override val chatDeleteTitle = "حذف المحادثة بالكامل؟"
    override val chatDeleteConfirmMsg = "سيتم حذف جميع الرسائل والصور والمكالمات في هذه المحادثة نهائياً."
    override val chatDeletedMsg = "تم حذف المحادثة بالكامل"
    override val chatBlockOnlyAction = "حظر الدردشة فقط"
    override val chatUnblockOnlyAction = "إلغاء حظر الدردشة"
    override val chatBlockedOnlyMsg: (String) -> String = { "تم حظر الرسائل والمكالمات مع ${lri("@$it")} فقط" }
    override val chatUnblockedOnlyMsg: (String) -> String = { "تم إلغاء حظر الدردشة مع ${lri("@$it")}" }
    override val chatBlockedBanner = "هذه الدردشة محظورة. ألغِ الحظر لإرسال الرسائل أو الاتصال."
    override val blockedChatsSectionTitle: (Int) -> String = { "محظورون من الدردشة فقط ($it)" }
    override val blockedFullSectionTitle: (Int) -> String = { "محظورون بالكامل ($it)" }
    override val blockedChatsEmpty = "لا توجد حسابات محظورة من الدردشة فقط."
    override val editorNext = "التالي"
    override val editorYourStory = "قصتك"
    override val editorFilters = "فلاتر"
    override val editorText = "نص"
    override val editorVoiceover = "تسجيل صوت"
    override val editorMusic = "موسيقى"
    override val editorCover = "الغلاف"
    override val editorFilterNormal = "عادي"
    override val editorFilterVivid = "حيوي"
    override val editorFilterWarm = "دافئ"
    override val editorFilterCool = "بارد"
    override val editorFilterBw = "أبيض وأسود"
    override val editorFilterCinema = "سينمائي"
    override val editorAddTextHint = "اكتب نصاً يظهر على الوسائط…"
    override val editorClearText = "مسح النص"
    override val editorRecordStart = "بدء التسجيل"
    override val editorRecordStop = "إيقاف التسجيل"
    override val editorAudioOriginal = "الأصلي"
    override val editorAudioMix = "دمج"
    override val editorAudioReplace = "استبدال"
    override val editorRemoveAudio = "إزالة الصوت"
    override val previewTitle = "معاينة"
    override val previewDescriptionHint = "إضافة وصف..."
    override val previewEditCover = "تعديل الغلاف"
    override val previewHashtagsPill = "# هاشتاك"
    override val previewMentionPill = "@ ذكر"
    override val previewAudienceFollowers = "المتابعين يمكنهم مشاهدة هذا المنشور"
    override val previewAudienceEveryone = "الجميع يمكنهم مشاهدة هذا المنشور"
    override val previewDraftsButton = "مسودة"
    override val previewDraftSavedMsg = "تم حفظ المنشور في المسودات للعودة إليه لاحقاً"
    override val previewExporting = "جارٍ تجهيز التصميم والمؤثرات…"
    override val previewCoverDialogTitle = "اختر لقطة الغلاف"
    override val previewHashtagDialogTitle = "إضافة علامات الهاشتاج"
    override val previewMentionDialogTitle = "ذكر شخص (@)"
    override val safetyBlockedGeneric = "تم رفض المحتوى تلقائياً لمخالفته سياسة الأمان."
    override val brandRefreshDesc = "تحديث المنشورات"
    override val globalMuteOnLabel = "تم كتم صوت الفيديوهات"
    override val globalMuteOffLabel = "تم تشغيل صوت الفيديوهات"
    override val globalMuteOptionTitle = "كتم صوت الفيديوهات"
    override val globalMuteOptionSub = "تشغيل جميع المقاطع والقصص بدون صوت"
    override val createStoryTitle = "قصة (ستوري)"
    override val createStorySub = "صورة أو فيديو يظهر داخل صورتك لمدة 24 ساعة"
    override val storyAddAction = "إضافة قصة"
    override val storyPublishedMsg = "تم نشر قصتك"
    override val storyPublishingMsg = "جارٍ نشر القصة…"
    override val storyDeletedMsg = "تم حذف القصة"
    override val storyDeleteConfirmTitle = "حذف هذه القصة؟"
    override val storyDeleteDesc = "حذف القصة"
    override val storyViewDesc = "عرض القصة"
    override val storyHoursLeft: (Int) -> String = { "متبقي $it س" }
    override val storyMinutesLeft: (Int) -> String = { "متبقي $it د" }
    override val storyJustNow = "الآن"
    override val storyAudioBadge = "صوت مرفق"
    override val editorVoiceoverHeading = "التعليق الصوتي"
    override val editorOriginalVolumeLabel = "صوت الفيديو الأصلي"
    override val editorAddedVolumeLabel = "الصوت المضاف"
    override val editorMuteTrackDesc = "كتم المسار"
    override val editorUnmuteTrackDesc = "تشغيل المسار"
    override val editorOriginalMutedBadge = "مكتوم"
    override val editorVolumeHint = "تحكم بمستوى كل مسار أو اكتم الأصلي"
    override val editorPickAudioTrack = "اختيار مقطع صوتي"
    override val editorStoryButtonLabel = "قصتك"
    override val editorVideoMutedToast = "تم كتم صوت الفيديو الأصلي"
}

private object KurdishStrings : NabdStrings {
    override val language = ResolvedLanguage.KURDISH
    override val appName = "نەبز"
    override val close = "داخستن"
    override val cancel = "پاشگەزبوونەوە"
    override val back = "گەڕانەوە"
    override val confirm = "دڵنیاکردنەوە"
    override val save = "پاشەکەوتکردن"
    override val delete = "سڕینەوە"
    override val retry = "دووبارە هەوڵبدە"
    override val done = "تەواو"
    override val loading = "چاوەڕوان بە…"
    override val languageTitle = "زمانی ئەپ"
    override val languageSystem = "خۆکار (زمانی سیستەم)"
    override val languageSystemHint = "بە شێوەی خۆکار شوێنی زمانی ئامێرەکەت دەکەوێت"
    override val languageArabic = "العربية"
    override val languageKurdish = "کوردی (سۆرانی)"
    override val languageEnglish = "English"
    override val authTagline = "ڤیدیۆی کورت، چاتی تایبەتی نهێنیکراو و پەیوەندی دەستبەجێ بە ئاسایشی ${lri("Google")}."
    override val authSignInGoogle = "بەردەوامبوون لەگەڵ ${lri("Google")}"
    override val authSigningIn = "چوونەژوورەوە…"
    override val authBrowseGuest = "بینینی ڤیدیۆکان وەک میوان"
    override val authFooterNote = "دەتوانیت لە هەر کاتێکدا لە پەڕەی هەژمارەکەتەوە پڕۆفایلەکەت بەڕێوە ببەیت یان بیسڕیتەوە."
    override val authSuccessMsg = "بە سەرکەوتوویی چوویتە ژوورەوە"
    override val authLoginToViewProfile = "لە ڕێگەی ${lri("Google")} بچۆ ژوورەوە بۆ بینینی هەژمارەکەت."
    override val authLoginToSearch = "بچۆ ژوورەوە بۆ گەڕان بەدوای هەژمارەکان."
    override val authLoginToChat = "بچۆ ژوورەوە بۆ کردنەوەی نامە تایبەتەکان."
    override val authLoginToPost = "لە ڕێگەی ${lri("Google")} بچۆ ژوورەوە بۆ بڵاوکردنەوەی ڤیدیۆ یان وێنە."
    override val authLoginToInteract = "لە ڕێگەی ${lri("Google")} بچۆ ژوورەوە بۆ کارلێککردن."
    override val authLoginToComment = "لە ڕێگەی ${lri("Google")} بچۆ ژوورەوە بۆ نووسینی لێدوان."
    override val authLoginToReport = "بچۆ ژوورەوە بۆ ناردنی ڕاپۆرت."
    override val authLoginToBlock = "بچۆ ژوورەوە بۆ بەڕێوەبردنی بلۆککردن."
    override val authLoginToOpenChat = "بچۆ ژوورەوە بۆ کردنەوەی چاتەکە."
    override val searchAccountsDesc = "گەڕان بۆ هەژمار"
    override val privateMessagesDesc = "نامە تایبەتەکان"
    override val myAccountDesc = "هەژمارەکەم"
    override val addPostDesc = "بڵاوکردنەوەی ڤیدیۆ یان وێنە"
    override val like = "بەدڵبوون"
    override val unlike = "لابردنی بەدڵبوون"
    override val comment = "لێدوان"
    override val comments = "لێدوانەکان"
    override val repost = "دووبارە"
    override val reposted = "بڵاوکرایەوە"
    override val undoRepost = "لابردنی دووبارە بڵاوکردنەوە"
    override val saveAction = "پاشەکەوت"
    override val savedAction = "پاشەکەوتکراو"
    override val removeSaved = "لابردن لە پاشەکەوتەکان"
    override val download = "داگرتن"
    override val downloading = "داگرتن…"
    override val downloaded = "تەواو"
    override val officialAccount = "هەژماری فەرمی"
    override val openAuthorProfile = "کردنەوەی هەژماری بڵاوکەرەوە"
    override val attachedMusic = "مۆسیقای هاوپێچ"
    override val videoPlayError = "ڤیدیۆکە لێنەدرا"
    override val restoreControls = "پیشاندانی دوگمەکانی شاشە"
    override val now = "ئێستا"
    override val minutesAgo: (Long) -> String = { "پێش $it خ" }
    override val hoursAgo: (Long) -> String = { "پێش $it ک" }
    override val daysAgo: (Long) -> String = { "پێش $it ڕ" }
    override val thousandSuffix = "ه"
    override val millionSuffix = "م"
    override val viewOptions = "هەڵبژاردنەکانی پیشاندان"
    override val cleanModeShow = "پیشاندانی دوگمەکانی شاشە"
    override val cleanModeHide = "شاشەی بەتاڵ"
    override val cleanModeShowSub = "گەڕاندنەوەی دوگمە و دەقەکان"
    override val cleanModeHideSub = "شاردنەوەی هەموو دوگمەکان بۆ بینینێکی بێ سەرنجپەرتبوون"
    override val autoScrollTitle = "گواستنەوەی خۆکار"
    override val autoScrollSub = "چوون بۆ پۆستی دواتر بە خۆکار دوای تەواوبوون"
    override val autoScrollOnMsg = "گواستنەوەی خۆکار چالاککرا"
    override val autoScrollOffMsg = "گواستنەوەی خۆکار ڕاگیرا"
    override val videoSpeedTitle = "خێرایی ڤیدیۆ"
    override val videoSpeedSub = "کۆنترۆڵکردنی خێرایی لێدانی ڤیدیۆ"
    override val postNotAvailable = "ئەم پۆستە چیتر بەردەست نییە"
    override val savePhotoGallery = "پاشەکەوتکردنی وێنە لە گەلەری"
    override val saveVideoGallery = "داگرتنی ڤیدیۆ لە گەلەری"
    override val editPostTitle = "دەستکاریکردنی پۆست"
    override val editPostSub = "گۆڕینی ناونیشان یان وەسف یان هاشتاگەکان"
    override val deletePostTitle = "سڕینەوەی پۆست"
    override val deletePostSub = "سڕینەوەی یەکجاری لە سێرڤەر و ئامێرەکەت"
    override val reportPostTitle = "ڕاپۆرتکردنی پۆست"
    override val blockUserTitle: (String) -> String = { "بلۆککردنی هەژماری ${lri("@$it")}" }
    override val blockUserSub = "شاردنەوەی پۆستەکانی ئەم بەکارهێنەرە"
    override val hashtagCount: (Int) -> String = { "$it پۆست" }
    override val hashtagEmpty: (String) -> String = { "هیچ پۆستێک نییە بۆ ${lri("#$it")}" }
    override val tabPosts = "پۆستەکانم"
    override val tabLiked = "بەدڵم بووە"
    override val tabReposts = "دووبارە بڵاوکراو"
    override val tabSaved = "پاشەکەوتەکان"
    override val blockedAccountsDesc: (Int) -> String = { "هەژمارە بلۆککراوەکان ($it)" }
    override val editProfileDesc = "دەستکاریکردنی پڕۆفایل"
    override val logoutDesc = "چوونەدەرەوە"
    override val protectedByGoogle = "پارێزراوە بە هەژماری ${lri("Google")}"
    override val messageAction = "ناردنی نامە"
    override val blockAction = "بلۆککردن"
    override val unblockAction = "لادانی بلۆک"
    override val reportAction = "ڕاپۆرت"
    override val deleteAccountTitle = "سڕینەوەی هەژمارەکەت؟"
    override val deleteAccountMsg = "هەموو زانیاری و پڕۆفایل و پۆستەکانت بە یەکجاری لە سێرڤەرەکانی ${lri("Google")} دەسڕدرێنەوە."
    override val deleteAccountContinue = "بەردەوامبوون لە سڕینەوە"
    override val deleteAccountFinalTitle = "دڵنیاکردنەوەی کۆتایی"
    override val deleteAccountFinalMsg: (String) -> String = { "ئەم کارە ناگەڕێتەوە. دڵنیایت دەتەوێت هەژماری ${lri("@$it")} بە یەکجاری بسڕیتەوە؟" }
    override val deleteAccountYes = "بەڵێ، هەژمارەکەم بسڕەوە"
    override val goBack = "پاشگەزبوونەوە"
    override val loggedOutMsg = "چوویتە دەرەوە"
    override val accountDeletedMsg = "هەژمار و هەموو زانیارییەکانت بە سەرکەوتوویی سڕدرانەوە"
    override val reauthToDeleteMsg = "بۆ پاراستنی هەژمارەکەت، دووبارە بە ${lri("Google")} بچۆ ژوورەوە و هەوڵبدەرەوە."
    override val createPostTitle = "دروستکردنی پۆستی نوێ"
    override val createVideoTitle = "ڤیدیۆی کورت"
    override val createVideoSub = "زۆرترین ماوە ٥ خولەک • خۆکار بچووک دەکرێتەوە بۆ کەمتر لە ${lri("10 MB")}"
    override val createPhotoTitle = "وێنە لەگەڵ مۆسیقا"
    override val createPhotoSub = "پەستێنی زیرەک بۆ وێنە و دانانی مۆسیقا"
    override val editComposerTitle = "دەستکاریکردنی پۆست"
    override val photoComposerTitle = "بڵاوکردنەوەی وێنە لەگەڵ مۆسیقا"
    override val videoComposerTitle = "بڵاوکردنەوەی ڤیدیۆ"
    override val photoCompressTip = "وێنەکە بە شێوەی خۆکار بچووک دەکرێتەوە بە پاراستنی کوالێتی."
    override val videoCompressTip = "زۆرترین ماوە ٥ خولەکە، و خۆکار دەپەسترێت بۆ کەمتر لە ${lri("10 MB")}."
    override val pickMusicOptional = "زیادکردنی مۆسیقا بۆ وێنە (ئارەزوومەندانە)"
    override val removeMusicDesc = "لابردنی مۆسیقا"
    override val fieldTitle = "ناونیشان"
    override val fieldDescription = "وەسف (#هاشتاگ و @ئاماژە پشتگیری دەکات)"
    override val fieldHashtags = "هاشتاگەکان (نموونە: #گەشت #سروشت)"
    override val fieldMentions = "ئاماژەدان بە کەسەکان (@)"
    override val saveChanges = "پاشەکەوتکردنی گۆڕانکاری"
    override val publish = "بڵاوکردنەوە"
    override val defaultPhotoTitle = "وێنەکەم"
    override val defaultVideoTitle = "ڤیدیۆکەم"
    override val videoTooLongError: (String) -> String = { "ناتوانیت ڤیدیۆیەک بڵاوبکەیتەوە کە لە ٥ خولەک درێژتر بێت (ماوەی ڤیدیۆکە: ${lri(it)})." }
    override val preparingPost = "ئامادەکردنی پۆست…"
    override val preparingVideo = "ئامادەکردنی ڤیدیۆ…"
    override val compressingPhoto = "بچووککردنەوەی وێنە بە پاراستنی کوالێتی…"
    override val compressingVideo: (String) -> String = { "بچووککردنەوەی ڤیدیۆ (${lri(it)} ← کەمتر لە ${lri("10 MB")})…" }
    override val attachingMusic = "هاوپێچکردنی مۆسیقا…"
    override val syncingGoogle = "هاوکاتکردن لەگەڵ سێرڤەرەکانی ${lri("Google")}…"
    override val photoPublished = "وێنەکە بڵاوکرایەوە"
    override val videoPublished = "ڤیدیۆکە بڵاوکرایەوە"
    override val syncedWithGoogle = "و لە سێرڤەرەکانی ${lri("Google")} پاشەکەوت کرا"
    override val savedLocallySyncFailed = "لە ئامێرەکە پاشەکەوت کرا، بەڵام هاوکاتکردن لەگەڵ سێرڤەر سەرکەوتوو نەبوو."
    override val postUpdatedMsg = "پۆستەکە بە سەرکەوتوویی نوێکرایەوە"
    override val postDeletedMsg = "پۆستەکە بە یەکجاری سڕدرایەوە"
    override val deletePhotoTitle = "سڕینەوەی وێنە؟"
    override val deleteVideoTitle = "سڕینەوەی ڤیدیۆ؟"
    override val deleteMediaConfirm: (String) -> String = { "دڵنیایت دەتەوێت «$it» بە یەکجاری بسڕیتەوە؟ ئەم کارە ناگەڕێتەوە." }
    override val photoLabel = "وێنە"
    override val videoLabel = "ڤیدیۆ"
    override val savedInGallery = "لە گەلەری پاشەکەوت کرا"
    override val alreadySavedInGallery: (String, String) -> String = { label, folder -> "$label لە گەلەری هەیە › ${lri(folder)}" }
    override val savingInProgress: (String) -> String = { "پاشەکەوتکردنی $it…" }
    override val storagePermissionNeeded = "پێویستمان بە مۆڵەتی بیرگە هەیە بۆ پاشەکەوتکردن."
    override val reportReasons = listOf(
        "ناوەڕۆکی نەشیاو یان ڕق لێبوون",
        "خۆناساندن بە ناوی کەسێکی تر",
        "زانیاری هەڵە",
        "ناوەڕۆکی نەگونجاو",
        "بێزارکردن یان فێڵ",
        "هۆکاری تر",
    )
    override val reportDialogTitlePost = "ڕاپۆرتکردنی پۆست"
    override val reportDialogTitleUser: (String) -> String = { "ڕاپۆرتکردنی ${lri("@$it")}" }
    override val reportNoteHint = "وردەکاری زیاتر (ئارەزوومەندانە)"
    override val submitReport = "ناردنی ڕاپۆرت"
    override val reportSentMsg = "سوپاس، ڕاپۆرتەکەت بۆ پێداچوونەوە نێردرا"
    override val blockedListTitle: (Int) -> String = { "هەژمارە بلۆککراوەکان ($it)" }
    override val blockedListEmpty = "هیچ هەژمارێکی بلۆککراو نییە."
    override val blockedMsg: (String) -> String = { "${lri("@$it")} بلۆککرا و پۆستەکانی شاردرایەوە" }
    override val unblockedMsg: (String) -> String = { "بلۆکی ${lri("@$it")} لادرا" }
    override val userNotFoundMsg: (String) -> String = { "هەژماری ${lri("@$it")} نەدۆزرایەوە" }
    override val unblockBeforeChatMsg = "سەرەتا بلۆکی ئەم هەژمارە لابدە بۆ چاتکردن."
    override val languageUpdatedMsg = "زمان بە سەرکەوتوویی گۆڕدرا"
    override val compressedVideoSummary: (String, String) -> String = { a, b -> "ڤیدیۆکە بچووککرایەوە لە ${lri(a)} بۆ ${lri(b)}" }
    override val compressedPhotoSummary: (String, String) -> String = { a, b -> "وێنەکە بچووککرایەوە لە ${lri(a)} بۆ ${lri(b)}" }
    override val searchHint = "گەڕان بە ناو یان ناوی بەکارهێنەر…"
    override val chatsTitle = "نامە تایبەتەکان"
    override val searchTabAccounts = "هەژمارەکان"
    override val searchTabExplore = "دۆزینەوە"
    override val exploreEmpty = "هیچ ڤیدیۆ یان وێنەیەک نەدۆزرایەوە"
    override val exploreHeading: (Int) -> String = { "دۆزینەوەی پۆستەکان ($it)" }
    override val refreshedMsg = "بە سەرکەوتوویی نوێکرایەوە"
    override val seriesNext = "دواتر"
    override val seriesPlayAll = "لێدانی هەمووان"
    override val seriesEpisodesTitle: (Int) -> String = { "لیستی ئەڵقە و بەشەکان ($it)" }
    override val seriesPartBadge: (Int, Int) -> String = { part, total -> "$part / $total" }
    override val seriesTotalPartsBadge: (Int) -> String = { "$it بەش" }
    override val seriesAddPartTitle = "زیادکردنی بەش / ئەڵقەی نوێ"
    override val seriesAddPartSub = "زیادکردنی ڤیدیۆیەکی تر بۆ ئەم زنجیرەیە"
    override val splitVideoTitle = "ڤیدیۆکە لە ٥ خولەک درێژترە"
    override val splitVideoDesc: (String) -> String = { "ماوەی ڤیدیۆکە ${lri(it)}. دەتوانیت بە خۆکار دابەشی بکەیت بۆ چەند بەشێکی یەک لە دوای یەک:" }
    override val splitOptionByParts: (Int, String) -> String = { count, each -> "$count بەش (≈ ${lri(each)} بۆ هەر بەشێک)" }
    override val splitOption3Min = "دابەشکردن هەر ٣ خولەک"
    override val splitOption5Min = "دابەشکردن هەر ٥ خولەک"
    override val splitConfirmButton: (Int) -> String = { "دابەشکردن و بڵاوکردنەوە ($it بەش)" }
    override val splitPartsCustomLabel = "ژمارەی بەشەکان (٢ تا ٥٠)"
    override val splitSeriesPublished: (Int) -> String = { "ڤیدیۆکە دابەشکرا و بڵاوکرایەوە ($it بەش)" }
    override val seriesPartAdded: (Int, Int) -> String = { part, total -> "بەشی $part لە $total زیادکرا بۆ زنجیرەکە" }
    override val seriesComposerTitle: (Int) -> String = { "زیادکردنی بەشی $it بۆ زنجیرەکە" }
    override val followAction = "شوێنکەوتن"
    override val unfollowAction = "لابردنی شوێنکەوتن"
    override val followedMsg: (String) -> String = { "شوێنی ${lri("@$it")} کەوتیت" }
    override val unfollowedMsg: (String) -> String = { "شوێنکەوتنی ${lri("@$it")} لادرا" }
    override val authLoginToFollow = "بە ${lri("Google")} بچۆ ژوورەوە بۆ شوێنکەوتنی هەژمارەکان."
    override val pinnedLabel = "چەسپاو"
    override val relatedAccountsTitle = "هەژمارە پەیوەندیدارەکان"
    override val supportCenterTitle = "ناوەندی پاڵپشتی نەبز"
    override val supportCenterSub = "یارمەتی و وەڵامی خێرا و پەیوەندی ڕاستەوخۆ بە تیمی ئەپەوە"
    override val supportFaqHeading = "پرسیارە باوەکان"
    override val supportFaqs = listOf(
        "چۆن ڤیدیۆیەکی درێژتر لە ٥ خولەک بڵاوبکەمەوە؟" to "کاتی هەڵبژاردنی ڤیدیۆی درێژتر لە ٥ خولەک، ئەپەکە بە خۆکار دابەشی دەکات بۆ چەند بەشێک.",
        "ئایا نامە تایبەتەکان پارێزراون؟" to "بەڵێ، هەموو نامەکان بە AES-256 نهێنی دەکرێن و تەنها هەردوو لایەنی چات دەتوانن بیانخوێننەوە.",
        "چۆن زمان و ئاگادارکردنەوە بگۆڕم؟" to "لە پڕۆفایلەکەتەوە دەتوانیت زمان بگۆڕیت بۆ عەرەبی، کوردی یان ئینگلیزی.",
        "چۆن شوێنکەوتنی هەژمارێک لابدەم؟" to "بچۆ ناو پڕۆفایلی هەژمارەکە و دوگمەی لابردنی شوێنکەوتن دابگرە.",
    )
    override val supportFormHeading = "داواکاری یان پێشنیار بنێرە"
    override val supportCategories = listOf("کێشەی تەکنیکی", "هەژمارەکەم", "پێشنیار", "ئاسایش")
    override val supportMessageHint = "وردەکاری کێشەکە یان پێشنیارەکەت بنووسە…"
    override val supportSendButton = "ناردن بۆ پاڵپشتی"
    override val supportSending = "دەنێردرێت…"
    override val supportSentMsg = "نامەکەت بە سەرکەوتوویی گەیشت، سوپاس بۆ پەیوەندیت"
    override val supportMinCharsError = "تکایە لانیکەم ٥ پیت بنووسە."
    override val supportEmailAction = "پەیوەندی لە ڕێگەی ئیمەیڵەوە"
    override val authLoginToSupport = "بە ${lri("Google")} بچۆ ژوورەوە بۆ ناردنی داواکاری."
    override val settingsTitle = "ڕێکخستنەکان"
    override val preferencesSection = "شێواز و زمان"
    override val accountSection = "هەژمار و ئاسایش"
    override val themeTitle = "ڕووکاری ئەپ (تێم)"
    override val themeObsidian = "تاریکی کلاسیک"
    override val themeMidnight = "شینی شەوانە"
    override val themeLight = "ڕووناک"
    override val themeUpdatedMsg = "ڕووکار بە سەرکەوتوویی گۆڕدرا"
    override val blockedAccountsTitle = "کەسە بلۆککراوەکان"
    override val editProfileTitle = "دەستکاریکردنی پڕۆفایل"
    override val changePhoto = "گۆڕینی وێنە"
    override val removePhoto = "لابردنی وێنە"
    override val displayNameLabel = "ناوی پیشاندراو"
    override val usernameLabel = "ناوی بەکارهێنەر (@)"
    override val usernameHelper = "پیتی ئینگلیزی یان ژمارە یان (._) لە ٣ تا ٢٠ پیت"
    override val bioLabel = "پوختە"
    override val savingText = "پاشەکەوت دەکرێت…"
    override val profileUpdatedMsg = "پڕۆفایلەکەت بە سەرکەوتوویی نوێکرایەوە"
    override val photoProcessError = "نەتوانرا وێنەکە پرۆسێس بکرێت."
    override val deleteAccountShort = "سڕینەوەی هەژمار و هەموو داتاکانم"
    override val logoutShort = "چوونە دەرەوە"
    override val postsStatLabel = "پۆست"
    override val followersStatLabel = "شوێنکەوتوو"
    override val followingStatLabel = "شوێنکەوتن"
    override val likesStatLabel = "بەدڵبوون"
    override val joinedStatLabel = "بەشداربوون"
    override val joinedPrefix = "بەشداربوو لە"
    override val followersSheetTitle = "شوێنکەوتووان"
    override val followingSheetTitle = "شوێنیان کەوتووە"
    override val followBackAction = "شوێنکەوتنەوە"
    override val removeFollowerAction = "لابردن"
    override val removeFollowerTitle = "لابردنی شوێنکەوتوو"
    override val removeFollowerConfirm: (String) -> String = { "دەتەوێت @$it لە لیستی شوێنکەوتووانت لاببەیت؟" }
    override val followerRemovedMsg: (String) -> String = { "@$it لە شوێنکەوتووانت لابرا" }
    override val noFollowersEmpty = "هێشتا هیچ شوێنکەوتوویەک نییە"
    override val noFollowingEmpty = "هێشتا شوێنی هیچ هەژمارێک نەکەوتووە"
    override val searchConnectionsHint = "گەڕان بە ناو یان ناوی بەکارهێنەر…"
    override val chatsSearchHint = "گەڕان بۆ چات یان هەژمار (@)…"
    override val chatsFollowingTitle = "ئەوانەی شوێنیان کەوتوویت"
    override val chatsQuickStartEmpty = "هێشتا هیچ هەژمارێک نییە"
    override val chatsDirectEmptySearch = "هیچ ئەنجامێک نەدۆزرایەوە"
    override val chatsEmptyPrimaryTitle = "هێشتا هیچ چاتێک نییە"
    override val chatsEmptyPrimarySub = "بۆ دەستپێکردنی چاتی نهێنیکراو بۆ هەر هەژمارێک بگەڕێ."
    override val notificationsDesc = "ئاگادارکردنەوەکان"
    override val notificationsTitle = "ئاگادارکردنەوەکان"
    override val notificationsMarkAllRead = "هەمووی بخوێنرێتەوە"
    override val notificationsEmpty = "هێشتا هیچ ئاگادارکردنەوەیەک نییە"
    override val notificationsEmptySub = "ئاگادارکردنەوەی شوێنکەوتن و بەدڵبوون و لێدوانەکان لێرە دەردەکەون."
    override val notificationsUnreadMessages: (Int) -> String = { "$it چاتی نەخوێندراوەت هەیە" }
    override val notifLikedPost = "بەدڵی بوو پۆستەکەت"
    override val notifCommentedPost = "لێدوانی نووسی لەسەر پۆستەکەت"
    override val notifFollowedYou = "دەستی کرد بە شوێنکەوتنت"
    override val notifNewVideo = "پۆستێکی نوێی بڵاوکردەوە"
    override val chatPickPhotoDesc = "ناردنی وێنە"
    override val chatSendingPhoto = "پەستێن و ناردنی وێنە…"
    override val chatPhotoPreviewLabel = "📷 وێنە"
    override val chatPhotoCompressedMsg: (String, String) -> String = { from, to -> "وێنەکە بچووککرایەوە و نێردرا (${lri(from)} ← ${lri(to)})" }
    override val chatPhotoSendError = "نەتوانرا وێنەکە بنێردرێت، وێنەیەکی تر هەڵبژێرە."
    override val chatStartError = "نەتوانرا چاتەکە بکرێتەوە."
    override val chatSendError = "نەتوانرا نامەکە بنێردرێت."
    override val commentSendError = "نەتوانرا لێدوانەکە بنێردرێت."
    override val feedEmptyTitle = "هێشتا هیچ ڤیدیۆیەک نییە"
    override val feedEmptySub = "ڤیدیۆ ڕاستەقینەکانی بەکارهێنەران لێرە دەردەکەون کاتێک بڵاودەکرێنەوە."
    override val feedEmptyCta = "بڵاوکردنەوەی یەکەم ڤیدیۆ"
    override val fieldVideoDescriptionRequired = "وەسف * (پێویستە — #هاشتاگ و @ئاماژە)"
    override val videoDescriptionError = "تکایە وەسف بۆ ڤیدیۆکە بنووسە پێش بڵاوکردنەوە."
    override val videoDescriptionHelper = "وەسفێکی کورت بۆ ڤیدیۆکە بنووسە (${lri("#هاشتاگ")} یان ${lri("@ئاماژە")})"
    override val chatEncryptionBanner = "نامەکانی ئەم چاتە بە تەواوی نهێنیکراون."
    override val callIncomingVideo = "پەیوەندی ڤیدیۆیی هاتوو…"
    override val callIncomingAudio = "پەیوەندی دەنگی هاتوو…"
    override val callConnecting = "پەیوەندی دەبەسترێت…"
    override val callDeclined = "پەیوەندییەکە ڕەتکرایەوە"
    override val callEnded = "پەیوەندییەکە کۆتایی هات"
    override val callMissed = "پەیوەندی بێوەڵام"
    override val callBadgeVideo = "پەیوەندی ڤیدیۆیی نەبز"
    override val callBadgeAudio = "پەیوەندی دەنگی نەبز"
    override val callMuteLabel = "مایکڕۆفۆن"
    override val callMutedLabel = "بێدەنگ"
    override val callSpeakerLabel = "بڵندگۆ"
    override val callCameraLabel = "کامێرا"
    override val callCameraOffLabel = "داخراوە"
    override val callSwitchCameraLabel = "گۆڕینی کامێرا"
    override val callDeclineLabel = "ڕەتکردنەوە"
    override val callAcceptLabel = "وەڵامدانەوە"
    override val callEndLabel = "کۆتایی"
    override val callCancelLabel = "پاشگەزبوونەوە"
    override val callMicPermissionNeeded = "تکایە مۆڵەتی مایکڕۆفۆن بدە بۆ پەیوەندی دەنگی."
    override val callPermissionsNeeded = "تکایە مۆڵەتی مایکڕۆفۆن و کامێرا بدە بۆ پەیوەندی ڤیدیۆیی."
    override val photoSendModeTitle = "شێوازی ناردنی وێنە"
    override val photoSendNormal = "وێنەی ئاسایی"
    override val photoSendNormalSub = "لە چاتەکەدا دەمێنێتەوە"
    override val photoSendTimed = "وێنەی کاتی (سڕینەوەی خۆکار)"
    override val photoSendTimedSub = "لە هەردوولا دەسڕدرێتەوە دوای تەواوبوونی کات • سکرینشۆت قەدەغەیە"
    override val timedPhotoSeconds: (Int) -> String = { "$it چرکە" }
    override val timedPhotoTapToView = "وێنەی کاتی • دابگرە بۆ بینین"
    override val timedPhotoSentWaiting = "وێنەی کاتی نێردرا"
    override val timedPhotoExpiredLabel = "وێنە کاتییەکە سڕدرایەوە"
    override val timedPhotoRemainingSec: (Int) -> String = { "لە $it چرکەدا نامێنێت" }
    override val timedPhotoSecureBadge = "سکرینشۆت ڕێگری لێکراوە"
    override val timedPhotoPreviewLabel = "⏱ وێنەی کاتی"
    override val voiceNoteRecordDesc = "تۆمارکردنی نامەی دەنگی"
    override val voiceNoteRecording: (String) -> String = { "تۆمارکردن $it" }
    override val voiceNoteSendDesc = "ناردنی دەنگ"
    override val voiceNoteCancelDesc = "هەڵوەشاندنەوە"
    override val voiceNotePreviewLabel = "🎤 نامەی دەنگی"
    override val voiceNoteSending = "نهێنیکردن و ناردنی نامەی دەنگی…"
    override val voiceNoteSendError = "نەتوانرا نامە دەنگییەکە بنێردرێت."
    override val voiceNotePlayDesc = "لێدان"
    override val voiceNotePauseDesc = "وەستان"
    override val voiceNotePermissionNeeded = "تکایە مۆڵەتی مایکڕۆفۆن بدە بۆ تۆمارکردنی دەنگ."
    override val voiceNoteTooShort = "تۆمارەکە زۆر کورتە."
    override val chatsTabPrimary = "چاتەکان"
    override val chatsTabRequests = "داواکارییەکانی نامە"
    override val requestsEmptyTitle = "هیچ داواکارییەک نییە"
    override val requestsEmptySub = "نامەی هەژمارە نوێیەکانی کە شوێنیان نەکەوتوویت لێرە دەردەکەون."
    override val requestAccept = "قبوڵکردن"
    override val requestDelete = "ڕەتکردنەوە و سڕینەوە"
    override val requestBlockChat = "بلۆککردنی چات"
    override val requestAcceptedMsg = "چاتەکە قبوڵکرا"
    override val chatMenuDesc = "بژاردەکانی چات"
    override val chatDeleteTitle = "سڕینەوەی تەواوی چات؟"
    override val chatDeleteConfirmMsg = "هەموو نامە و وێنە و پەیوەندییەکانی ئەم چاتە بە یەکجاری دەسڕدرێنەوە."
    override val chatDeletedMsg = "چاتەکە بە تەواوی سڕدرایەوە"
    override val chatBlockOnlyAction = "بلۆککردنی چات تەنها"
    override val chatUnblockOnlyAction = "لادانی بلۆکی چات"
    override val chatBlockedOnlyMsg: (String) -> String = { "چات و پەیوەندی لەگەڵ ${lri("@$it")} بلۆککرا" }
    override val chatUnblockedOnlyMsg: (String) -> String = { "بلۆکی چات لەگەڵ ${lri("@$it")} لادرا" }
    override val chatBlockedBanner = "ئەم چاتە بلۆککراوە. بلۆکەکە لاببە بۆ ناردنی نامە."
    override val blockedChatsSectionTitle: (Int) -> String = { "بلۆککراوان لە چات تەنها ($it)" }
    override val blockedFullSectionTitle: (Int) -> String = { "بلۆککراوانی تەواو ($it)" }
    override val blockedChatsEmpty = "هیچ هەژمارێک لە چات بلۆک نەکراوە."
    override val editorNext = "دواتر"
    override val editorYourStory = "چیرۆکەکەت"
    override val editorFilters = "فلتەر"
    override val editorText = "دەق"
    override val editorVoiceover = "تۆمارکردنی دەنگ"
    override val editorMusic = "مۆسیقا"
    override val editorCover = "بەرگ"
    override val editorFilterNormal = "ئاسایی"
    override val editorFilterVivid = "زیندو"
    override val editorFilterWarm = "گەرم"
    override val editorFilterCool = "سارد"
    override val editorFilterBw = "ڕەش و سپی"
    override val editorFilterCinema = "سینەمایی"
    override val editorAddTextHint = "دەقێک بنووسە بۆ سەر وێنە یان ڤیدیۆ…"
    override val editorClearText = "سڕینەوەی دەق"
    override val editorRecordStart = "دەستپێکردنی تۆمار"
    override val editorRecordStop = "وەستاندنی تۆمار"
    override val editorAudioOriginal = "بنەڕەتی"
    override val editorAudioMix = "تێکەڵ"
    override val editorAudioReplace = "گۆڕین"
    override val editorRemoveAudio = "لابردنی دەنگ"
    override val previewTitle = "پێشبینین"
    override val previewDescriptionHint = "وەسفێک زیاد بکە..."
    override val previewEditCover = "دەستکاریکردنی بەرگ"
    override val previewHashtagsPill = "# هاشتاگەکان"
    override val previewMentionPill = "@ ئاماژەدان"
    override val previewAudienceFollowers = "شوێنکەوتووان دەتوانن ئەم پۆستە ببینن"
    override val previewAudienceEveryone = "هەمووان دەتوانن ئەم پۆستە ببینن"
    override val previewDraftsButton = "ڕەشنووس"
    override val previewDraftSavedMsg = "پۆستەکە لە ڕەشنووسەکان پاشەکەوت کرا"
    override val previewExporting = "ئامادەکردنی دیزاین و کاریگەرییەکان…"
    override val previewCoverDialogTitle = "هەڵبژاردنی بەرگ"
    override val previewHashtagDialogTitle = "زیادکردنی هاشتاگ"
    override val previewMentionDialogTitle = "ئاماژەدان بە کەسێک (@)"
    override val safetyBlockedGeneric = "ناوەڕۆکەکە بە خۆکار ڕەتکرایەوە بەهۆی سیاسەتی ئاسایشەوە."
    override val brandRefreshDesc = "نوێکردنەوەی پۆستەکان"
    override val globalMuteOnLabel = "دەنگی ڤیدیۆکان بێدەنگ کرا"
    override val globalMuteOffLabel = "دەنگی ڤیدیۆکان کارا کرا"
    override val globalMuteOptionTitle = "بێدەنگکردنی دەنگی ڤیدیۆکان"
    override val globalMuteOptionSub = "لێدانی هەموو ڤیدیۆ و ستۆرییەکان بێ دەنگ"
    override val createStoryTitle = "ستۆری (چیرۆک)"
    override val createStorySub = "وێنە یان ڤیدیۆ لە ناو وێنەکەتدا بۆ ٢٤ کاتژمێر"
    override val storyAddAction = "زیادکردنی ستۆری"
    override val storyPublishedMsg = "ستۆرییەکەت بڵاوکرایەوە"
    override val storyPublishingMsg = "ستۆری بڵاودەکرێتەوە…"
    override val storyDeletedMsg = "ستۆری سڕایەوە"
    override val storyDeleteConfirmTitle = "ئەم ستۆرییە بسڕیتەوە؟"
    override val storyDeleteDesc = "سڕینەوەی ستۆری"
    override val storyViewDesc = "بینینی ستۆری"
    override val storyHoursLeft: (Int) -> String = { "$it کاتژمێر ماوە" }
    override val storyMinutesLeft: (Int) -> String = { "$it خولەک ماوە" }
    override val storyJustNow = "ئێستا"
    override val storyAudioBadge = "دەنگی زیادکراو"
    override val editorVoiceoverHeading = "تۆمارکردنی دەنگ"
    override val editorOriginalVolumeLabel = "دەنگی بنەڕەتی ڤیدیۆ"
    override val editorAddedVolumeLabel = "دەنگی زیادکراو"
    override val editorMuteTrackDesc = "بێدەنگکردن"
    override val editorUnmuteTrackDesc = "کاراکردنی دەنگ"
    override val editorOriginalMutedBadge = "بێدەنگ"
    override val editorVolumeHint = "ئاستی هەر دەنگێک بگۆڕە یان دەنگی بنەڕەتی بێدەنگ بکە"
    override val editorPickAudioTrack = "هەڵبژاردنی دەنگ"
    override val editorStoryButtonLabel = "ستۆریت"
    override val editorVideoMutedToast = "دەنگی بنەڕەتی ڤیدیۆ بێدەنگ کرا"
}

private object EnglishStrings : NabdStrings {
    override val language = ResolvedLanguage.ENGLISH
    override val appName = "Nabd"
    override val close = "Close"
    override val cancel = "Cancel"
    override val back = "Back"
    override val confirm = "Confirm"
    override val save = "Save"
    override val delete = "Delete"
    override val retry = "Retry"
    override val done = "Done"
    override val loading = "Loading…"
    override val languageTitle = "App Language"
    override val languageSystem = "Automatic (System)"
    override val languageSystemHint = "Follows your device language automatically"
    override val languageArabic = "العربية"
    override val languageKurdish = "کوردی (سۆرانی)"
    override val languageEnglish = "English"
    override val authTagline = "Short videos, private encrypted chat, and instant calls secured by Google."
    override val authSignInGoogle = "Continue with Google"
    override val authSigningIn = "Signing in…"
    override val authBrowseGuest = "Browse videos as guest"
    override val authFooterNote = "Manage your profile or permanently delete your account and all data anytime from your profile."
    override val authSuccessMsg = "Signed in successfully"
    override val authLoginToViewProfile = "Sign in with Google to view your account."
    override val authLoginToSearch = "Sign in to search for accounts."
    override val authLoginToChat = "Sign in to open private messages."
    override val authLoginToPost = "Sign in with Google to post a video or photo with music."
    override val authLoginToInteract = "Sign in with Google to interact with posts."
    override val authLoginToComment = "Sign in with Google to comment on posts."
    override val authLoginToReport = "Sign in to submit a report."
    override val authLoginToBlock = "Sign in to manage blocked accounts."
    override val authLoginToOpenChat = "Sign in to open this chat."
    override val searchAccountsDesc = "Search accounts"
    override val privateMessagesDesc = "Private messages"
    override val myAccountDesc = "My account"
    override val addPostDesc = "Post video or photo"
    override val like = "Like"
    override val unlike = "Unlike"
    override val comment = "Comment"
    override val comments = "Comments"
    override val repost = "Repost"
    override val reposted = "Reposted"
    override val undoRepost = "Undo repost"
    override val saveAction = "Save"
    override val savedAction = "Saved"
    override val removeSaved = "Remove from saved"
    override val download = "Save"
    override val downloading = "Saving…"
    override val downloaded = "Saved"
    override val officialAccount = "Official account"
    override val openAuthorProfile = "Open creator profile"
    override val attachedMusic = "Attached music"
    override val videoPlayError = "Could not play video"
    override val restoreControls = "Show screen controls"
    override val now = "Now"
    override val minutesAgo: (Long) -> String = { "${it}m ago" }
    override val hoursAgo: (Long) -> String = { "${it}h ago" }
    override val daysAgo: (Long) -> String = { "${it}d ago" }
    override val thousandSuffix = "K"
    override val millionSuffix = "M"
    override val viewOptions = "Display Options"
    override val cleanModeShow = "Show screen controls"
    override val cleanModeHide = "Clear screen"
    override val cleanModeShowSub = "Restore buttons and caption"
    override val cleanModeHideSub = "Hide all overlays for distraction-free viewing"
    override val autoScrollTitle = "Auto-scroll"
    override val autoScrollSub = "Automatically advance to the next post when finished"
    override val autoScrollOnMsg = "Auto-scroll enabled"
    override val autoScrollOffMsg = "Auto-scroll disabled"
    override val videoSpeedTitle = "Video speed"
    override val videoSpeedSub = "Adjust video playback speed"
    override val postNotAvailable = "This post is no longer available"
    override val savePhotoGallery = "Save photo to gallery"
    override val saveVideoGallery = "Save video to gallery"
    override val editPostTitle = "Edit post"
    override val editPostSub = "Change title, description, or hashtags"
    override val deletePostTitle = "Delete post"
    override val deletePostSub = "Permanently remove from server and device"
    override val reportPostTitle = "Report post"
    override val blockUserTitle: (String) -> String = { "Block @$it" }
    override val blockUserSub = "Hide this user's posts from your feed"
    override val hashtagCount: (Int) -> String = { "$it posts" }
    override val hashtagEmpty: (String) -> String = { "No posts tagged #$it yet" }
    override val tabPosts = "My Posts"
    override val tabLiked = "Liked"
    override val tabReposts = "Reposts"
    override val tabSaved = "Saved"
    override val blockedAccountsDesc: (Int) -> String = { "Blocked accounts ($it)" }
    override val editProfileDesc = "Edit profile"
    override val logoutDesc = "Sign out"
    override val protectedByGoogle = "Secured by Google Account"
    override val messageAction = "Send message"
    override val blockAction = "Block"
    override val unblockAction = "Unblock"
    override val reportAction = "Report"
    override val deleteAccountTitle = "Delete your account?"
    override val deleteAccountMsg = "Your private data, public profile, and posts will be permanently deleted from Google servers."
    override val deleteAccountContinue = "Continue"
    override val deleteAccountFinalTitle = "Final confirmation"
    override val deleteAccountFinalMsg: (String) -> String = { "This action cannot be undone. Permanently delete @$it?" }
    override val deleteAccountYes = "Yes, delete my account"
    override val goBack = "Go back"
    override val loggedOutMsg = "Signed out"
    override val accountDeletedMsg = "Your account and all data have been deleted"
    override val reauthToDeleteMsg = "For your security, sign in again with Google and retry deletion."
    override val createPostTitle = "Create New Post"
    override val createVideoTitle = "Short Video"
    override val createVideoSub = "Max 5 minutes • auto-compressed under 10 MB"
    override val createPhotoTitle = "Photo with Music"
    override val createPhotoSub = "Smart photo compression with optional audio track"
    override val editComposerTitle = "Edit Post"
    override val photoComposerTitle = "Post Photo with Music"
    override val videoComposerTitle = "Post Video"
    override val photoCompressTip = "Photo will be auto-compressed while keeping crisp quality."
    override val videoCompressTip = "Max 5 minutes. Videos over 10 MB are auto-compressed under 10 MB."
    override val pickMusicOptional = "Add music to photo (optional)"
    override val removeMusicDesc = "Remove music"
    override val fieldTitle = "Title"
    override val fieldDescription = "Description (supports #hashtag & @mention)"
    override val fieldHashtags = "Hashtags (e.g. #travel #nature)"
    override val fieldMentions = "Mention people (@)"
    override val saveChanges = "Save changes"
    override val publish = "Publish"
    override val defaultPhotoTitle = "My photo"
    override val defaultVideoTitle = "My video"
    override val videoTooLongError: (String) -> String = { "Videos cannot exceed 5 minutes (selected duration: $it)." }
    override val preparingPost = "Preparing post…"
    override val preparingVideo = "Preparing video…"
    override val compressingPhoto = "Compressing photo while preserving quality…"
    override val compressingVideo: (String) -> String = { "Compressing video ($it → under 10 MB)…" }
    override val attachingMusic = "Attaching music…"
    override val syncingGoogle = "Syncing with Google servers…"
    override val photoPublished = "Photo published"
    override val videoPublished = "Video published"
    override val syncedWithGoogle = "and saved to Google servers"
    override val savedLocallySyncFailed = "Saved locally, but server sync failed."
    override val postUpdatedMsg = "Post updated successfully"
    override val postDeletedMsg = "Post deleted permanently"
    override val deletePhotoTitle = "Delete photo?"
    override val deleteVideoTitle = "Delete video?"
    override val deleteMediaConfirm: (String) -> String = { "Are you sure you want to permanently delete “$it”? This action cannot be undone." }
    override val photoLabel = "Photo"
    override val videoLabel = "Video"
    override val savedInGallery = "Saved to gallery"
    override val alreadySavedInGallery: (String, String) -> String = { label, folder -> "$label saved in Gallery › $folder" }
    override val savingInProgress: (String) -> String = { "Saving $it…" }
    override val storagePermissionNeeded = "Storage permission is needed to save files on this device."
    override val reportReasons = listOf(
        "Abusive or hateful content",
        "Impersonation",
        "Misleading information",
        "Inappropriate content",
        "Spam or scam",
        "Other reason",
    )
    override val reportDialogTitlePost = "Report Post"
    override val reportDialogTitleUser: (String) -> String = { "Report @$it" }
    override val reportNoteHint = "Additional details (optional)"
    override val submitReport = "Submit report"
    override val reportSentMsg = "Thanks, your report has been submitted for review"
    override val blockedListTitle: (Int) -> String = { "Blocked Accounts ($it)" }
    override val blockedListEmpty = "No blocked accounts yet."
    override val blockedMsg: (String) -> String = { "Blocked @$it and hid their posts" }
    override val unblockedMsg: (String) -> String = { "Unblocked @$it" }
    override val userNotFoundMsg: (String) -> String = { "Could not find @$it" }
    override val unblockBeforeChatMsg = "Unblock this account first to start a chat."
    override val languageUpdatedMsg = "Language updated"
    override val compressedVideoSummary: (String, String) -> String = { a, b -> "Compressed video from $a to $b" }
    override val compressedPhotoSummary: (String, String) -> String = { a, b -> "Compressed photo from $a to $b" }
    override val searchHint = "Search by name or username…"
    override val chatsTitle = "Private Messages"
    override val searchTabAccounts = "Accounts"
    override val searchTabExplore = "Explore"
    override val exploreEmpty = "No matching videos or photos found"
    override val exploreHeading: (Int) -> String = { "Explore Posts ($it)" }
    override val refreshedMsg = "Refreshed"
    override val seriesNext = "Next"
    override val seriesPlayAll = "Play All"
    override val seriesEpisodesTitle: (Int) -> String = { "Episodes & Parts ($it)" }
    override val seriesPartBadge: (Int, Int) -> String = { part, total -> "$part / $total" }
    override val seriesTotalPartsBadge: (Int) -> String = { "$it parts" }
    override val seriesAddPartTitle = "Add next part / episode"
    override val seriesAddPartSub = "Attach a follow-up video to this series"
    override val splitVideoTitle = "Video exceeds 5 minutes"
    override val splitVideoDesc: (String) -> String = { "Duration is $it. Auto-split it into sequential parts under 5 minutes. Only Part 1 shows in the main feed with Next & Play All controls:" }
    override val splitOptionByParts: (Int, String) -> String = { count, each -> "$count parts (≈ $each each)" }
    override val splitOption3Min = "Split every 3 min"
    override val splitOption5Min = "Split every 5 min"
    override val splitConfirmButton: (Int) -> String = { "Split & Continue ($it parts)" }
    override val splitPartsCustomLabel = "Custom parts (2–50)"
    override val splitSeriesPublished: (Int) -> String = { "Split & published $it-part series (Part 1 shown in feed)" }
    override val seriesPartAdded: (Int, Int) -> String = { part, total -> "Added part $part of $total to series" }
    override val seriesComposerTitle: (Int) -> String = { "Add part $it to series" }
    override val followAction = "Follow"
    override val unfollowAction = "Unfollow"
    override val followedMsg: (String) -> String = { "Now following @$it" }
    override val unfollowedMsg: (String) -> String = { "Unfollowed @$it" }
    override val authLoginToFollow = "Sign in with Google to follow accounts."
    override val pinnedLabel = "Pinned"
    override val relatedAccountsTitle = "Related Accounts"
    override val supportCenterTitle = "Nabd Support Center"
    override val supportCenterSub = "Help guides, FAQs, and direct contact with the Nabd team"
    override val supportFaqHeading = "Frequently Asked Questions"
    override val supportFaqs = listOf(
        "How do I post a video longer than 5 minutes?" to "When you select a video over 5 minutes, Nabd automatically lets you split it into sequential parts with Next and Play All controls.",
        "Are private messages and calls encrypted?" to "Yes, private messages are encrypted with AES-256 so only chat participants can read them.",
        "How do I change language or notifications?" to "Tap the language button inside your profile to switch between Arabic, Kurdish, and English. Notifications follow Android settings.",
        "How do I unfollow an account?" to "Open the account's profile page and tap the Unfollow button.",
    )
    override val supportFormHeading = "Send a support request"
    override val supportCategories = listOf("Technical issue", "My account", "Feature idea", "Safety & report")
    override val supportMessageHint = "Describe your issue or suggestion clearly…"
    override val supportSendButton = "Send to Support"
    override val supportSending = "Sending…"
    override val supportSentMsg = "Your message has been received. Thank you for contacting Nabd support!"
    override val supportMinCharsError = "Please enter at least 5 characters."
    override val supportEmailAction = "Contact via Email"
    override val authLoginToSupport = "Sign in with Google to send a support request."
    override val settingsTitle = "Settings"
    override val preferencesSection = "Appearance & Language"
    override val accountSection = "Account & Safety"
    override val themeTitle = "App Theme"
    override val themeObsidian = "Obsidian Dark"
    override val themeMidnight = "Midnight Blue"
    override val themeLight = "Light"
    override val themeUpdatedMsg = "Theme updated"
    override val blockedAccountsTitle = "Blocked Accounts"
    override val editProfileTitle = "Edit Profile"
    override val changePhoto = "Change photo"
    override val removePhoto = "Remove photo"
    override val displayNameLabel = "Display Name"
    override val usernameLabel = "Username (@)"
    override val usernameHelper = "3–20 lowercase letters, numbers, dots, or underscores"
    override val bioLabel = "Bio"
    override val savingText = "Saving…"
    override val profileUpdatedMsg = "Profile updated"
    override val photoProcessError = "Could not process selected photo. Try another image."
    override val deleteAccountShort = "Delete my account and data"
    override val logoutShort = "Sign out"
    override val postsStatLabel = "Posts"
    override val followersStatLabel = "Followers"
    override val followingStatLabel = "Following"
    override val likesStatLabel = "Likes"
    override val joinedStatLabel = "Joined"
    override val joinedPrefix = "Joined"
    override val followersSheetTitle = "Followers"
    override val followingSheetTitle = "Following"
    override val followBackAction = "Follow back"
    override val removeFollowerAction = "Remove"
    override val removeFollowerTitle = "Remove follower"
    override val removeFollowerConfirm: (String) -> String = { "Remove @$it from your followers? They won't be notified." }
    override val followerRemovedMsg: (String) -> String = { "Removed @$it from followers" }
    override val noFollowersEmpty = "No followers yet"
    override val noFollowingEmpty = "Not following anyone yet"
    override val searchConnectionsHint = "Search by name or username…"
    override val chatsSearchHint = "Search chats or accounts (@)…"
    override val chatsFollowingTitle = "Following"
    override val chatsQuickStartEmpty = "No followed accounts yet"
    override val chatsDirectEmptySearch = "No matching accounts or chats"
    override val chatsEmptyPrimaryTitle = "No conversations yet"
    override val chatsEmptyPrimarySub = "Search for any Nabd account to start an encrypted chat or call."
    override val notificationsDesc = "Notifications"
    override val notificationsTitle = "Notifications"
    override val notificationsMarkAllRead = "Mark all read"
    override val notificationsEmpty = "No notifications yet"
    override val notificationsEmptySub = "Follows, likes, comments, and new posts will appear here."
    override val notificationsUnreadMessages: (Int) -> String = { "$it unread conversations" }
    override val notifLikedPost = "liked your post"
    override val notifCommentedPost = "commented on your post"
    override val notifFollowedYou = "started following you"
    override val notifNewVideo = "published a new post"
    override val chatPickPhotoDesc = "Send photo"
    override val chatSendingPhoto = "Compressing and sending photo…"
    override val chatPhotoPreviewLabel = "📷 Photo"
    override val chatPhotoCompressedMsg: (String, String) -> String = { from, to -> "Compressed & sent photo ($from → $to)" }
    override val chatPhotoSendError = "Could not compress or send photo. Try another image."
    override val chatStartError = "Could not open chat. Please try again."
    override val chatSendError = "Could not send encrypted message."
    override val commentSendError = "Could not send comment. Please try again."
    override val feedEmptyTitle = "No videos yet"
    override val feedEmptySub = "Real community videos will appear here once published."
    override val feedEmptyCta = "Post first video"
    override val fieldVideoDescriptionRequired = "Description * (required — #hashtag & @mention)"
    override val videoDescriptionError = "Please add a video description before publishing."
    override val videoDescriptionHelper = "Add a short description (#hashtag or @mention)"
    override val chatEncryptionBanner = "Messages in this chat are fully encrypted."
    override val callIncomingVideo = "Incoming video call…"
    override val callIncomingAudio = "Incoming voice call…"
    override val callConnecting = "Connecting…"
    override val callDeclined = "Call declined"
    override val callEnded = "Call ended"
    override val callMissed = "Missed call"
    override val callBadgeVideo = "Nabd Video Call"
    override val callBadgeAudio = "Nabd Voice Call"
    override val callMuteLabel = "Mic"
    override val callMutedLabel = "Mute"
    override val callSpeakerLabel = "Speaker"
    override val callCameraLabel = "Camera"
    override val callCameraOffLabel = "Off"
    override val callSwitchCameraLabel = "Flip camera"
    override val callDeclineLabel = "Decline"
    override val callAcceptLabel = "Accept"
    override val callEndLabel = "End"
    override val callCancelLabel = "Cancel"
    override val callMicPermissionNeeded = "Microphone permission is required for voice calls."
    override val callPermissionsNeeded = "Microphone and camera permissions are required for video calls."
    override val photoSendModeTitle = "Send photo as"
    override val photoSendNormal = "Regular photo"
    override val photoSendNormalSub = "Stays visible in the conversation"
    override val photoSendTimed = "Timed photo (auto-delete)"
    override val photoSendTimedSub = "Deletes for both sides after timer • screenshots blocked"
    override val timedPhotoSeconds: (Int) -> String = { "${it}s" }
    override val timedPhotoTapToView = "Timed photo • tap to view"
    override val timedPhotoSentWaiting = "Timed photo sent"
    override val timedPhotoExpiredLabel = "Timed photo expired and deleted"
    override val timedPhotoRemainingSec: (Int) -> String = { "Vanishes in ${it}s" }
    override val timedPhotoSecureBadge = "Screenshots blocked"
    override val timedPhotoPreviewLabel = "⏱ Timed photo"
    override val voiceNoteRecordDesc = "Record voice note"
    override val voiceNoteRecording: (String) -> String = { "Recording $it" }
    override val voiceNoteSendDesc = "Send voice note"
    override val voiceNoteCancelDesc = "Cancel recording"
    override val voiceNotePreviewLabel = "🎤 Voice note"
    override val voiceNoteSending = "Encrypting and sending voice note…"
    override val voiceNoteSendError = "Could not send voice note. Try again."
    override val voiceNotePlayDesc = "Play voice note"
    override val voiceNotePauseDesc = "Pause"
    override val voiceNotePermissionNeeded = "Microphone permission is needed to record voice notes."
    override val voiceNoteTooShort = "Recording is too short."
    override val chatsTabPrimary = "Chats"
    override val chatsTabRequests = "Requests"
    override val requestsEmptyTitle = "No message requests"
    override val requestsEmptySub = "Messages from accounts you do not follow will appear here."
    override val requestAccept = "Accept"
    override val requestDelete = "Delete"
    override val requestBlockChat = "Block chat"
    override val requestAcceptedMsg = "Request accepted"
    override val chatMenuDesc = "Chat options"
    override val chatDeleteTitle = "Delete entire conversation?"
    override val chatDeleteConfirmMsg = "All messages, photos, and call records in this chat will be permanently deleted."
    override val chatDeletedMsg = "Conversation deleted"
    override val chatBlockOnlyAction = "Block chat only"
    override val chatUnblockOnlyAction = "Unblock chat"
    override val chatBlockedOnlyMsg: (String) -> String = { "Blocked messages and calls from @$it" }
    override val chatUnblockedOnlyMsg: (String) -> String = { "Unblocked chat with @$it" }
    override val chatBlockedBanner = "This chat is blocked. Unblock to send messages or call."
    override val blockedChatsSectionTitle: (Int) -> String = { "Chat-only blocked ($it)" }
    override val blockedFullSectionTitle: (Int) -> String = { "Fully blocked ($it)" }
    override val blockedChatsEmpty = "No chat-only blocked accounts."
    override val editorNext = "Next"
    override val editorYourStory = "Your Story"
    override val editorFilters = "Filters"
    override val editorText = "Text"
    override val editorVoiceover = "Voiceover"
    override val editorMusic = "Music"
    override val editorCover = "Cover"
    override val editorFilterNormal = "Normal"
    override val editorFilterVivid = "Vivid"
    override val editorFilterWarm = "Warm"
    override val editorFilterCool = "Cool"
    override val editorFilterBw = "B&W"
    override val editorFilterCinema = "Cinema"
    override val editorAddTextHint = "Enter text overlay…"
    override val editorClearText = "Clear text"
    override val editorRecordStart = "Start recording"
    override val editorRecordStop = "Stop recording"
    override val editorAudioOriginal = "Original"
    override val editorAudioMix = "Mix"
    override val editorAudioReplace = "Replace"
    override val editorRemoveAudio = "Remove audio"
    override val previewTitle = "Preview"
    override val previewDescriptionHint = "Add description..."
    override val previewEditCover = "Edit cover"
    override val previewHashtagsPill = "# Hashtags"
    override val previewMentionPill = "@ Mention"
    override val previewAudienceFollowers = "Followers can view this post"
    override val previewAudienceEveryone = "Everyone can view this post"
    override val previewDraftsButton = "Draft"
    override val previewDraftSavedMsg = "Saved to drafts so you can return anytime"
    override val previewExporting = "Rendering edits and effects…"
    override val previewCoverDialogTitle = "Select cover frame"
    override val previewHashtagDialogTitle = "Add hashtags"
    override val previewMentionDialogTitle = "Mention someone (@)"
    override val safetyBlockedGeneric = "Content automatically blocked by safety policy."
    override val brandRefreshDesc = "Refresh feed"
    override val globalMuteOnLabel = "Videos muted"
    override val globalMuteOffLabel = "Video sound unmuted"
    override val globalMuteOptionTitle = "Mute all videos"
    override val globalMuteOptionSub = "Play all feed videos and stories silently"
    override val createStoryTitle = "Story"
    override val createStorySub = "Photo or video shown inside your avatar for 24h"
    override val storyAddAction = "Add story"
    override val storyPublishedMsg = "Your story is live"
    override val storyPublishingMsg = "Publishing story…"
    override val storyDeletedMsg = "Story deleted"
    override val storyDeleteConfirmTitle = "Delete this story?"
    override val storyDeleteDesc = "Delete story"
    override val storyViewDesc = "View story"
    override val storyHoursLeft: (Int) -> String = { "${it}h left" }
    override val storyMinutesLeft: (Int) -> String = { "${it}m left" }
    override val storyJustNow = "Just now"
    override val storyAudioBadge = "Attached audio"
    override val editorVoiceoverHeading = "Voiceover"
    override val editorOriginalVolumeLabel = "Original video audio"
    override val editorAddedVolumeLabel = "Added audio"
    override val editorMuteTrackDesc = "Mute track"
    override val editorUnmuteTrackDesc = "Unmute track"
    override val editorOriginalMutedBadge = "Muted"
    override val editorVolumeHint = "Balance original & added audio or mute original"
    override val editorPickAudioTrack = "Pick audio track"
    override val editorStoryButtonLabel = "Your Story"
    override val editorVideoMutedToast = "Original video audio muted"
}

fun stringsFor(language: ResolvedLanguage): NabdStrings = when (language) {
    ResolvedLanguage.ARABIC -> ArabicStrings
    ResolvedLanguage.KURDISH -> KurdishStrings
    ResolvedLanguage.ENGLISH -> EnglishStrings
}

val LocalNabdStrings = staticCompositionLocalOf<NabdStrings> { ArabicStrings }
val LocalLanguagePreference = staticCompositionLocalOf<AppLanguagePreference> { AppLanguagePreference.SYSTEM }

@Composable
fun LanguagePickerDialog(
    current: AppLanguagePreference,
    onSelect: (AppLanguagePreference) -> Unit,
    onDismiss: () -> Unit,
) {
    val s = LocalNabdStrings.current
    val options = listOf(
        Triple(AppLanguagePreference.SYSTEM, s.languageSystem, s.languageSystemHint),
        Triple(AppLanguagePreference.ARABIC, s.languageArabic, "RTL"),
        Triple(AppLanguagePreference.KURDISH, s.languageKurdish, "RTL"),
        Triple(AppLanguagePreference.ENGLISH, s.languageEnglish, "LTR"),
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NabdSurface,
        titleContentColor = NabdText,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Language, contentDescription = null, tint = NabdCoral, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(8.dp))
                Text(s.languageTitle, color = NabdText, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                options.forEach { (pref, title, hint) ->
                    val selected = pref == current
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (selected) NabdCoral.copy(alpha = 0.16f) else NabdSurfaceHigh)
                            .border(
                                1.dp,
                                if (selected) NabdCoral.copy(alpha = 0.55f) else NabdOutline,
                                RoundedCornerShape(14.dp),
                            )
                            .clickable { onSelect(pref) }
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                            .testTag("lang_option_${pref.storageKey}"),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(title, color = NabdText, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Text(hint, color = NabdMuted, fontSize = 11.sp)
                        }
                        if (selected) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = NabdCoral, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(s.close, color = NabdText) }
        },
    )
}
