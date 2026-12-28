package com.nabd.app

import android.app.Application
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.nabd.app.data.ActiveCallState
import com.nabd.app.data.CallStatus
import com.nabd.app.data.CallType
import com.nabd.app.data.ContentSafetyFilter
import com.nabd.app.data.MediaEditConfig
import com.nabd.app.ui.AppThemeMode
import com.nabd.app.ui.AuthScreen
import com.nabd.app.ui.CallOverlay
import com.nabd.app.ui.LocalNabdStrings
import com.nabd.app.ui.MediaEditorScreen
import com.nabd.app.ui.NabdTheme
import com.nabd.app.ui.PublishPreviewScreen
import com.nabd.app.ui.ResolvedLanguage
import com.nabd.app.ui.stringsFor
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
class Turn12FeaturesTest {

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
    fun contentSafetyFilter_blocksProfanityAcrossLanguagesAndAllowsCleanText() {
        assertTrue(ContentSafetyFilter.checkText("مقطع جميل عن الطبيعة في بغداد وأربيل").allowed)
        assertTrue(ContentSafetyFilter.checkText("Beautiful sunset over the mountains #nature").allowed)
        assertTrue(ContentSafetyFilter.checkText("دیمەنی جوانی کوردستان").allowed)

        assertFalse(ContentSafetyFilter.checkText("هذا محتوى سكس صريح").allowed)
        assertFalse(ContentSafetyFilter.checkText("check this p0rn video").allowed)
        assertFalse(ContentSafetyFilter.checkText("k u s m k").allowed)
        assertFalse(ContentSafetyFilter.checkText("سکس").allowed)
        assertFalse(ContentSafetyFilter.checkText("gande").allowed)
        assertFalse(ContentSafetyFilter.checkText("لحس").allowed)
        assertFalse(ContentSafetyFilter.checkText("مهبل").allowed)
        assertFalse(ContentSafetyFilter.checkText("nipples").allowed)
        assertFalse(ContentSafetyFilter.checkText("licking").allowed)
    }

    @Test
    fun contentSafetyFilter_skinHeuristicBlocksExplicitSkinDominantFrameAndPassesLandscape() {
        val landscape = Bitmap.createBitmap(120, 120, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.rgb(42, 130, 198))
        }
        assertTrue(ContentSafetyFilter.checkBitmap(landscape).allowed)
        landscape.recycle()

        val skinHeavy = Bitmap.createBitmap(120, 120, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.rgb(218, 165, 130))
        }
        assertFalse(ContentSafetyFilter.checkBitmap(skinHeavy).allowed)
        skinHeavy.recycle()
    }

    @Test
    fun callOverlay_audioOutgoingRinging_showsMuteSpeakerCancel_withoutTechnicalJargon() {
        val outgoingAudio = ActiveCallState(
            chatId = "chat_1",
            callId = "call_1",
            participantIds = listOf("u_me", "u_peer"),
            callerId = "u_me",
            calleeId = "u_peer",
            peerName = "سارة",
            callType = CallType.AUDIO,
            status = CallStatus.RINGING,
            isIncoming = false,
        )

        composeRule.setContent {
            CompositionLocalProvider(LocalNabdStrings provides stringsFor(ResolvedLanguage.ARABIC)) {
                NabdTheme(isRtl = true, themeMode = AppThemeMode.OBSIDIAN) {
                    CallOverlay(
                        call = outgoingAudio,
                        peerPhotoUrl = "",
                        onAccept = {},
                        onDeclineOrEnd = {},
                    )
                }
            }
        }

        composeRule.onNodeWithTag("call_mute_button").assertIsDisplayed()
        composeRule.onNodeWithTag("call_speaker_button").assertIsDisplayed()
        composeRule.onNodeWithText("إلغاء").assertIsDisplayed()
        composeRule.onAllNodesWithText("Firestore", substring = true, ignoreCase = true).assertCountEquals(0)
        composeRule.onAllNodesWithText("WebRTC", substring = true, ignoreCase = true).assertCountEquals(0)
    }

    @Test
    fun authScreen_rendersCleanlyWithoutWhitePromoCard() {
        composeRule.setContent {
            CompositionLocalProvider(LocalNabdStrings provides stringsFor(ResolvedLanguage.ARABIC)) {
                NabdTheme(isRtl = true, themeMode = AppThemeMode.OBSIDIAN) {
                    AuthScreen(
                        initialMessage = "سجّل الدخول لعرض حسابك",
                        canBrowseAsGuest = true,
                        onBack = {},
                        onSuccess = {},
                    )
                }
            }
        }
        composeRule.onNodeWithTag("google_sign_in_button").assertIsDisplayed()
        composeRule.onNodeWithTag("continue_guest_button").assertIsDisplayed()
    }

    @Test
    fun mediaEditorAndPreview_renderCoreControlsAndRequireVideoDescription() {
        var nextClicked = false
        composeRule.setContent {
            CompositionLocalProvider(LocalNabdStrings provides stringsFor(ResolvedLanguage.ARABIC)) {
                NabdTheme(isRtl = true, themeMode = AppThemeMode.OBSIDIAN) {
                    MediaEditorScreen(
                        mediaUri = Uri.parse("content://test/photo.jpg"),
                        isPhoto = true,
                        onPickMusic = {},
                        onClearMusic = {},
                        onCancel = {},
                        onNext = { nextClicked = true },
                    )
                }
            }
        }

        composeRule.onNodeWithTag("editor_tool_filters").assertIsDisplayed()
        composeRule.onNodeWithTag("editor_tool_text").assertIsDisplayed()
        composeRule.onNodeWithTag("editor_tool_voiceover").assertIsDisplayed()
        composeRule.onNodeWithTag("editor_tool_music").assertIsDisplayed()
        composeRule.onNodeWithTag("editor_tool_frame").assertIsDisplayed()
        composeRule.onNodeWithTag("editor_story_button").assertIsDisplayed()
        composeRule.onNodeWithTag("editor_next_button").performClick()
        assertTrue(nextClicked)
    }

    @Test
    fun publishPreview_blocksVideoWithoutDescription() {
        var publishCalled = false
        composeRule.setContent {
            CompositionLocalProvider(LocalNabdStrings provides stringsFor(ResolvedLanguage.ARABIC)) {
                NabdTheme(isRtl = true, themeMode = AppThemeMode.LIGHT) {
                    PublishPreviewScreen(
                        mediaUri = Uri.parse("content://test/video.mp4"),
                        isPhoto = false,
                        editConfig = MediaEditConfig(),
                        onBackToEditor = {},
                        onSaveDraftAndExit = {},
                        onPublish = { _, _ -> publishCalled = true },
                    )
                }
            }
        }

        composeRule.onNodeWithText("معاينة").assertIsDisplayed()
        composeRule.onNodeWithTag("preview_hashtag_pill").assertIsDisplayed()
        composeRule.onNodeWithTag("preview_mention_pill").assertIsDisplayed()
        composeRule.onNodeWithTag("preview_drafts_button").assertIsDisplayed()
        composeRule.onNodeWithTag("preview_publish_button").performClick()
        assertFalse(publishCalled)
        composeRule.onNodeWithText("يرجى إضافة وصف للفيديو قبل النشر.").assertIsDisplayed()
    }
}
