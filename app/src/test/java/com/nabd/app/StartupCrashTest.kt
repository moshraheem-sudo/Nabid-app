package com.nabd.app

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.nabd.app.ui.ResolvedLanguage
import com.nabd.app.ui.stringsFor
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class StartupCrashTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun mainActivity_coldStartEmptyFeed_andAuthFlow_workWithoutCrash() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertTrue(context.getString(R.string.app_name).isNotBlank())

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("top_profile_button").assertIsDisplayed()
        composeRule.onNodeWithTag("empty_feed_post_button").assertIsDisplayed()
        composeRule.onNodeWithTag("empty_feed_refresh_button").assertIsDisplayed()

        // Tap profile/post CTA while signed out -> opens AuthScreen
        composeRule.onNodeWithTag("empty_feed_post_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("google_sign_in_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("continue_guest_button").performScrollTo().assertIsDisplayed()

        // Return to guest feed
        composeRule.onNodeWithTag("continue_guest_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("empty_feed_post_button").assertIsDisplayed()
    }

    @Test
    fun nabdStrings_loadCleanly_forAllLanguages() {
        ResolvedLanguage.entries.forEach { lang ->
            val s = stringsFor(lang)
            assertTrue(s.appName.isNotBlank())
            assertTrue(s.feedEmptyTitle.isNotBlank())
            assertTrue(s.videoDescriptionError.isNotBlank())
        }
    }
}
