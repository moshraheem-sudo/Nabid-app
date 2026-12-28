package com.nabd.app

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import com.nabd.app.download.NabdNotifier
import com.nabd.app.ui.AppLanguagePreference
import com.nabd.app.ui.LocalLanguagePreference
import com.nabd.app.ui.LocalNabdStrings
import com.nabd.app.ui.NabdRoot
import com.nabd.app.ui.NabdTheme
import com.nabd.app.ui.detectSystemLanguage
import com.nabd.app.ui.stringsFor

class MainActivity : ComponentActivity() {
    private var pendingChatId by mutableStateOf<String?>(null)
    private var pendingProfileId by mutableStateOf<String?>(null)
    private var pendingVideoId by mutableStateOf<String?>(null)
    private var pendingOpenVideoComments by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        NabdNotifier.ensureChannels(this)
        consumeDeepLinks(intent)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.BLACK),
        )
        setContent {
            val app = application as NabdApp
            val rawLangPref by app.repository.languagePref.collectAsState()
            val rawThemePref by app.repository.themePref.collectAsState()
            val langPref = remember(rawLangPref) { AppLanguagePreference.fromStorage(rawLangPref) }
            val themeMode = remember(rawThemePref) { com.nabd.app.ui.AppThemeMode.fromStorage(rawThemePref) }
            DisposableEffect(themeMode) {
                if (themeMode.isLight) {
                    enableEdgeToEdge(
                        statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
                        navigationBarStyle = SystemBarStyle.light(Color.WHITE, Color.WHITE),
                    )
                } else {
                    enableEdgeToEdge(
                        statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
                        navigationBarStyle = SystemBarStyle.dark(Color.BLACK),
                    )
                }
                onDispose {}
            }
            val config = LocalConfiguration.current
            val resolvedLang = remember(langPref, config) {
                when (langPref) {
                    AppLanguagePreference.SYSTEM -> detectSystemLanguage(config)
                    AppLanguagePreference.ARABIC -> com.nabd.app.ui.ResolvedLanguage.ARABIC
                    AppLanguagePreference.KURDISH -> com.nabd.app.ui.ResolvedLanguage.KURDISH
                    AppLanguagePreference.ENGLISH -> com.nabd.app.ui.ResolvedLanguage.ENGLISH
                }
            }
            val strings = remember(resolvedLang) { stringsFor(resolvedLang) }

            CompositionLocalProvider(
                LocalNabdStrings provides strings,
                LocalLanguagePreference provides langPref,
            ) {
                NabdTheme(isRtl = resolvedLang.isRtl, themeMode = themeMode) {
                    NabdRoot(
                        initialChatId = pendingChatId,
                        onInitialChatConsumed = { pendingChatId = null },
                        initialProfileId = pendingProfileId,
                        onInitialProfileConsumed = { pendingProfileId = null },
                        initialVideoId = pendingVideoId,
                        initialOpenVideoComments = pendingOpenVideoComments,
                        onInitialVideoConsumed = {
                            pendingVideoId = null
                            pendingOpenVideoComments = false
                        },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeDeepLinks(intent)
    }

    private fun consumeDeepLinks(intent: Intent?) {
        if (intent == null) return
        intent.getStringExtra(EXTRA_OPEN_CHAT_ID)?.takeIf { it.isNotBlank() }?.let { pendingChatId = it }
        intent.getStringExtra(EXTRA_OPEN_PROFILE_ID)?.takeIf { it.isNotBlank() }?.let { pendingProfileId = it }
        intent.getStringExtra(EXTRA_OPEN_VIDEO_ID)?.takeIf { it.isNotBlank() }?.let {
            pendingVideoId = it
            pendingOpenVideoComments = intent.getBooleanExtra(EXTRA_OPEN_VIDEO_COMMENTS, false)
        }
    }

    companion object {
        const val EXTRA_OPEN_CHAT_ID = "open_chat_id"
        const val EXTRA_OPEN_PROFILE_ID = "open_profile_id"
        const val EXTRA_OPEN_VIDEO_ID = "open_video_id"
        const val EXTRA_OPEN_VIDEO_COMMENTS = "open_video_comments"
    }
}
