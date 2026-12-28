package com.nabd.app

import android.app.Application
import android.content.pm.ActivityInfo
import androidx.activity.ComponentActivity
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import com.nabd.app.data.Account
import com.nabd.app.data.AuthorProfile
import com.nabd.app.data.Comment
import com.nabd.app.data.NotificationItem
import com.nabd.app.data.SourceType
import com.nabd.app.data.VideoItem
import com.nabd.app.ui.AppThemeMode
import com.nabd.app.ui.CommentsSheet
import com.nabd.app.ui.LocalNabdStrings
import com.nabd.app.ui.NabdTheme
import com.nabd.app.ui.NotificationsScreen
import com.nabd.app.ui.ResolvedLanguage
import com.nabd.app.ui.VideoFeedScreen
import com.nabd.app.ui.stringsFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class FeedFeaturesUiTest {

    private val composeRule = createComposeRule()

    @get:Rule
    val ruleChain: RuleChain = RuleChain.outerRule(
        object : ExternalResource() {
            override fun before() {
                val app = ApplicationProvider.getApplicationContext<Application>()
                val info = ActivityInfo().apply {
                    packageName = app.packageName
                    name = ComponentActivity::class.java.name
                }
                @Suppress("DEPRECATION")
                Shadows.shadowOf(app.packageManager).addOrUpdateActivity(info)
            }
        },
    ).around(composeRule)

    @Test
    fun notificationsScreen_showsDisplayNameWithoutUsername_andRoutesClick() {
        var openedNotification: NotificationItem? = null
        val item = NotificationItem(
            id = "notif_1",
            recipientId = "u_me",
            actorId = "u_actor",
            actorName = "محمد شهيد",
            actorUsername = "ae.22.02_gclm",
            type = "COMMENT",
            videoId = "v_1",
            videoTitle = "مقطع جميل",
            preview = "مراحب",
            read = false,
            createdAt = System.currentTimeMillis(),
        )
        val profiles = mapOf(
            "u_actor" to AuthorProfile(
                id = "u_actor",
                displayName = "محمد شهيد رحيم",
                username = "ae.22.02_gclm",
                bio = "",
                createdAt = 1L,
            ),
        )

        composeRule.setContent {
            CompositionLocalProvider(LocalNabdStrings provides stringsFor(ResolvedLanguage.ARABIC)) {
                NabdTheme(isRtl = true, themeMode = AppThemeMode.OBSIDIAN) {
                    NotificationsScreen(
                        notifications = listOf(item),
                        unreadChats = emptyList(),
                        publicProfiles = profiles,
                        onBack = {},
                        onMarkAllRead = {},
                        onOpenNotification = { openedNotification = it },
                        onDeleteNotification = {},
                        onOpenChat = {},
                    )
                }
            }
        }

        composeRule.onNodeWithText("محمد شهيد رحيم", substring = true).assertIsDisplayed()
        composeRule.onAllNodesWithText("@ae.22.02_gclm", substring = true).assertCountEquals(0)
        composeRule.onNodeWithTag("notification_row_notif_1").performClick()
        assertEquals("notif_1", openedNotification?.id)
    }

    @Test
    fun commentsSheet_displaysCommenterAndComposerAvatars() {
        val sampleVideo = VideoItem(
            id = "v_1",
            title = "فيديوي",
            author = "محمد",
            authorId = "u_owner",
            sourceType = SourceType.REMOTE,
            source = "https://example.com/v.mp4",
        )
        val comment = Comment(
            id = "c_1",
            videoId = "v_1",
            userId = "u_me",
            authorName = "محمد شهيد",
            text = "مراحب",
            createdAt = System.currentTimeMillis(),
        )
        val me = Account(
            id = "u_me",
            username = "medoshrh",
            displayName = "محمد شهيد",
            bio = "",
            photoUrl = "https://example.com/avatar.jpg",
        )

        composeRule.setContent {
            CompositionLocalProvider(LocalNabdStrings provides stringsFor(ResolvedLanguage.ARABIC)) {
                NabdTheme(isRtl = true, themeMode = AppThemeMode.OBSIDIAN) {
                    CommentsSheet(
                        item = sampleVideo,
                        comments = listOf(comment),
                        currentUser = me,
                        publicProfiles = mapOf(
                            "u_me" to AuthorProfile(
                                id = "u_me",
                                displayName = "محمد شهيد",
                                username = "medoshrh",
                                bio = "",
                                createdAt = 1L,
                                photoUrl = "https://example.com/avatar.jpg",
                            ),
                        ),
                        onAddComment = { _, _, done -> done(null) },
                        onDeleteComment = {},
                        onLoginClick = {},
                        onDismiss = {},
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("مراحب").assertIsDisplayed()
        composeRule.onNodeWithTag("comment_avatar_c_1", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("comment_composer_avatar", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun arabicPublishString_isOnlyVideoPublished_andSpeedOptionsWork() {
        val ar = stringsFor(ResolvedLanguage.ARABIC)
        assertEquals("تم نشر الفيديو", ar.videoPublished)
        assertFalse(ar.videoPublished.contains("Google"))

        var selectedSpeed = 1f
        val video = VideoItem(
            id = "v_speed",
            title = "اختبار السرعة",
            description = "وصف",
            author = "محمد",
            authorId = "u_1",
            mediaType = "VIDEO",
            sourceType = SourceType.FILE,
            source = "/nonexistent.mp4",
        )

        composeRule.setContent {
            CompositionLocalProvider(LocalNabdStrings provides ar) {
                NabdTheme(isRtl = true, themeMode = AppThemeMode.OBSIDIAN) {
                    val pagerState = rememberPagerState(pageCount = { 1 })
                    VideoFeedScreen(
                        items = listOf(video),
                        pagerState = pagerState,
                        likedIds = emptySet(),
                        savedIds = emptySet(),
                        repostIds = emptySet(),
                        downloads = emptyMap(),
                        autoScrollEnabled = false,
                        playbackSpeed = selectedSpeed,
                        onPlaybackSpeedChange = { selectedSpeed = it },
                        likeCountFor = { 0 },
                        commentCountFor = { 0 },
                        profileFor = {
                            AuthorProfile("u_1", "محمد", "medo", "", 1L)
                        },
                        onLikeClick = {},
                        onSaveClick = {},
                        onRepostClick = {},
                        onDownloadClick = {},
                        onAuthorClick = {},
                        onCommentClick = {},
                    )
                }
            }
        }

        composeRule.onNodeWithTag("v_speed", useUnmergedTree = true)
        composeRule.onNodeWithTag("speed_chip_1.5x").assertDoesNotExist()
        // Long press anywhere on the feed card to open Display Options sheet
        composeRule.onNodeWithTag("rail_add_post_button")
        composeRule.onNodeWithText("اختبار السرعة").performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("option_video_speed").assertIsDisplayed()
        composeRule.onNodeWithTag("speed_chip_1.5x").performClick()
        assertEquals(1.5f, selectedSpeed, 0.001f)
    }
}
