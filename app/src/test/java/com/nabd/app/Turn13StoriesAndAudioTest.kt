package com.nabd.app

import android.app.Application
import android.content.pm.ActivityInfo
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.nabd.app.data.AudioMixMode
import com.nabd.app.data.MediaEditConfig
import com.nabd.app.data.STORY_LIFETIME_MS
import com.nabd.app.data.StoryItem
import com.nabd.app.data.DownloadState
import com.nabd.app.ui.ActionRail
import com.nabd.app.ui.AppThemeMode
import com.nabd.app.ui.CreatePostTypeDialog
import com.nabd.app.ui.LocalNabdStrings
import com.nabd.app.ui.MediaEditorScreen
import com.nabd.app.ui.NabdTheme
import com.nabd.app.ui.ResolvedLanguage
import com.nabd.app.ui.TopBar
import com.nabd.app.ui.stringsFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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
class Turn13StoriesAndAudioTest {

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
    fun mediaEditConfig_volumeModesAndEditsFlagWorkCorrectly() {
        val defaults = MediaEditConfig()
        assertEquals(1f, defaults.effectiveOriginalVolume, 0.001f)
        assertEquals(0f, defaults.effectiveExtraVolume, 0.001f)
        assertFalse(defaults.hasAnyEdits)

        val mutedOriginal = defaults.copy(originalVolume = 0f)
        assertEquals(0f, mutedOriginal.effectiveOriginalVolume, 0.001f)
        assertTrue(mutedOriginal.hasAudioEdits)
        assertTrue(mutedOriginal.hasAnyEdits)

        val fakeAudio = Uri.parse("content://test/voice.m4a")
        val mixed = defaults.copy(
            voiceoverUri = fakeAudio,
            audioMixMode = AudioMixMode.MIX,
            originalVolume = 0.35f,
            extraAudioVolume = 0.9f,
        )
        assertEquals(0.35f, mixed.effectiveOriginalVolume, 0.001f)
        assertEquals(0.9f, mixed.effectiveExtraVolume, 0.001f)
        assertTrue(mixed.hasAnyEdits)

        val replaced = mixed.copy(audioMixMode = AudioMixMode.REPLACE)
        assertEquals(0f, replaced.effectiveOriginalVolume, 0.001f)
        assertEquals(0.9f, replaced.effectiveExtraVolume, 0.001f)

        val originalOnly = mixed.copy(audioMixMode = AudioMixMode.ORIGINAL)
        assertEquals(0f, originalOnly.effectiveExtraVolume, 0.001f)
    }

    @Test
    fun storyItem_expirationCheckUses24HourWindow() {
        val now = 1_700_000_000_000L
        val freshStory = StoryItem(
            id = "story_fresh",
            ownerId = "u1",
            authorName = "أحمد",
            authorUsername = "ahmed",
            createdAt = now - 60_000L,
            expiresAtMs = now + STORY_LIFETIME_MS - 60_000L,
        )
        val expiredStory = freshStory.copy(
            id = "story_old",
            createdAt = now - STORY_LIFETIME_MS - 10_000L,
            expiresAtMs = now - 10_000L,
        )
        assertFalse(freshStory.isExpired(now))
        assertTrue(expiredStory.isExpired(now))
    }

    @Test
    fun topBar_brandRefreshAndActionRailMuteToggleInvokeCallbacks() {
        var refreshed = false
        var mutedToggled = false
        composeRule.setContent {
            CompositionLocalProvider(LocalNabdStrings provides stringsFor(ResolvedLanguage.ARABIC)) {
                NabdTheme(isRtl = true, themeMode = AppThemeMode.OBSIDIAN) {
                    Column {
                        TopBar(
                            unreadChatsCount = 0,
                            unreadNotificationsCount = 0,
                            onBrandClick = { refreshed = true },
                            onSearchClick = {},
                            onChatsClick = {},
                            onNotificationsClick = {},
                            onProfileClick = {},
                        )
                        ActionRail(
                            showAdd = true,
                            globalMuted = false,
                            liked = false,
                            saved = false,
                            likeCount = 0,
                            commentCount = 0,
                            download = DownloadState.Idle,
                            onAdd = {},
                            onToggleMute = { mutedToggled = true },
                            onLike = {},
                            onSave = {},
                            onShare = {},
                            onComment = {},
                            onDownload = {},
                        )
                    }
                }
            }
        }

        composeRule.onNodeWithTag("top_brand_refresh_button").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("rail_mute_button").assertIsDisplayed().performClick()
        assertTrue(refreshed)
        assertTrue(mutedToggled)
    }

    @Test
    fun createPostTypeDialog_showsStoryOptionAndInvokesCallback() {
        var storyPicked = false
        composeRule.setContent {
            CompositionLocalProvider(LocalNabdStrings provides stringsFor(ResolvedLanguage.ARABIC)) {
                NabdTheme(isRtl = true, themeMode = AppThemeMode.OBSIDIAN) {
                    CreatePostTypeDialog(
                        onPickVideo = {},
                        onPickPhoto = {},
                        onPickStory = { storyPicked = true },
                        onDismiss = {},
                    )
                }
            }
        }

        composeRule.onNodeWithTag("create_story_option").assertIsDisplayed().performClick()
        assertTrue(storyPicked)
    }

    @Test
    fun mediaEditor_voiceoverPanelShowsAudioMixerWithoutDuplicateStartLabel() {
        composeRule.setContent {
            CompositionLocalProvider(LocalNabdStrings provides stringsFor(ResolvedLanguage.ARABIC)) {
                NabdTheme(isRtl = true, themeMode = AppThemeMode.OBSIDIAN) {
                    MediaEditorScreen(
                        mediaUri = Uri.parse("content://test/video.mp4"),
                        isPhoto = false,
                        onPickMusic = {},
                        onClearMusic = {},
                        onCancel = {},
                        onNext = {},
                    )
                }
            }
        }

        composeRule.onNodeWithTag("editor_tool_voiceover").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("editor_audio_mixer").assertIsDisplayed()
        composeRule.onNodeWithTag("editor_original_mute_button").assertIsDisplayed()
        composeRule.onNodeWithTag("editor_original_volume_slider").assertIsDisplayed()
        // Ensure "بدء التسجيل" appears at most once (only on the record button, not duplicated as a heading)
        composeRule.onAllNodesWithText("بدء التسجيل").assertCountEquals(1)
    }
}
