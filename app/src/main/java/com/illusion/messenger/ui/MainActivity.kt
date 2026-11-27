package com.illusion.messenger.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.core.animation.doOnEnd
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.WindowCompat
import com.illusion.messenger.IllusionApp
import com.illusion.messenger.call.CallState
import com.illusion.messenger.i18n.LocalStrings
import com.illusion.messenger.i18n.Strings
import com.illusion.messenger.notify.Notifier
import com.illusion.messenger.service.IllusionService
import com.illusion.messenger.theme.IllusionMaterialTheme

sealed interface Screen {
    data object Chats : Screen
    data object Contacts : Screen
    data object Profile : Screen
    data class Chat(val peerId: String) : Screen
    data object NewChat : Screen
    data object Settings : Screen
    data object Themes : Screen
    data class ThemeEdit(val id: String) : Screen
    data object Languages : Screen
    data class LangEdit(val code: String) : Screen
    data object EmojiManager : Screen
    data object StickerManager : Screen
    data class Creator(val sticker: Boolean, val packId: String?) : Screen
    data object NewGroup : Screen
    data class GroupInfo(val id: String) : Screen
}

/** Простейшая навигация со стеком (живёт в Application → переживает поворот экрана). */
class Nav {
    val stack = mutableStateListOf<Screen>(Screen.Chats)
    val top: Screen get() = stack.last()
    fun go(s: Screen) { stack.add(s) }
    fun replace(s: Screen) { stack[stack.lastIndex] = s }
    fun back() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
    /** Переключить вкладку нижней панели: стек начинается заново с неё. */
    fun tab(s: Screen) { stack.clear(); stack.add(s) }
    /** На корне стоит вкладка — показываем нижнюю панель. */
    val onTabRoot: Boolean get() = stack.size == 1 && Tab.of(stack[0]) != null
}

class MainActivity : ComponentActivity() {
    private val app get() = application as IllusionApp
    private val notifPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()          // строго ДО super.onCreate()
        super.onCreate(savedInstanceState)
        // Android 12+: плавный уход заставки — знак «уходит под воду», экран гаснет
        if (Build.VERSION.SDK_INT >= 31) {
            splash.setOnExitAnimationListener { provider ->
                val icon = provider.iconView
                val root = provider.view
                AnimatorSet().apply {
                    playTogether(
                        ObjectAnimator.ofFloat(icon, View.TRANSLATION_Y, 0f, icon.height * 0.12f),
                        ObjectAnimator.ofFloat(icon, View.ALPHA, 1f, 0f),
                        ObjectAnimator.ofFloat(root, View.ALPHA, 1f, 0f)
                    )
                    duration = 280L
                    doOnEnd { provider.remove() }
                    start()
                }
            }
        }
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (IllusionService.enabled(this)) IllusionService.start(this)
        handleIntent(intent)

        setContent {
            val theme = app.themes.current
            val lang = app.langs.current
            val strings = remember(lang) { Strings(lang.strings) }
            val nav = app.nav
            val lock = app.lock
            val calls = app.calls

            SideEffect {
                window.statusBarColor = theme.primary
                window.navigationBarColor = theme.background
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = false
                    isAppearanceLightNavigationBars = !theme.dark
                }
                if (lock.secure) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                // Входящий звонок показываем поверх экрана блокировки
                val ringing = calls.state != CallState.IDLE
                if (Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(ringing); setTurnScreenOn(ringing) }
                if (ringing) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }

            IllusionMaterialTheme(theme) {
                CompositionLocalProvider(LocalStrings provides strings) {
                    if (calls.state != CallState.IDLE) {
                        CallScreen()
                    } else if (lock.locked) {
                        LockScreen()
                    } else {
                        BackHandler(enabled = nav.stack.size > 1) { nav.back() }
                        // С другой вкладки «Назад» ведёт на «Чаты», как в Telegram
                        BackHandler(enabled = nav.stack.size == 1 && nav.top != Screen.Chats) { nav.tab(Screen.Chats) }
                        val glass = rememberGlassState()
                        val showBar = nav.onTabRoot
                        Box(Modifier.fillMaxSize()) {
                        CompositionLocalProvider(LocalBottomInset provides if (showBar) (BOTTOM_BAR_HEIGHT + 40).dp else 0.dp) {
                        Surface(Modifier.fillMaxSize().glassSource(glass), color = Color(theme.background)) {
                          SwipeNavHost(nav) { sc ->
                            when (sc) {
                                Screen.Chats -> ChatListScreen(nav)
                                Screen.Contacts -> ContactsScreen(nav)
                                Screen.Profile -> ProfileScreen(nav)
                                is Screen.Chat -> key(sc.peerId) { ChatScreen(nav, sc.peerId) }
                                Screen.NewChat -> NewChatScreen(nav)
                                Screen.Settings -> SettingsScreen(nav)
                                Screen.Themes -> ThemesScreen(nav)
                                is Screen.ThemeEdit -> key(sc.id) { ThemeEditScreen(nav, sc.id) }
                                Screen.Languages -> LanguagesScreen(nav)
                                is Screen.LangEdit -> key(sc.code) { LangEditScreen(nav, sc.code) }
                                Screen.EmojiManager -> EmojiManagerScreen(nav)
                                Screen.StickerManager -> StickerManagerScreen(nav)
                                is Screen.Creator -> key(sc) { CreatorScreen(nav, sc.sticker, sc.packId) }
                                Screen.NewGroup -> NewGroupScreen(nav)
                                is Screen.GroupInfo -> key(sc.id) { GroupInfoScreen(nav, sc.id) }
                            }
                          }
                        }
                        }
                        AnimatedVisibility(
                            visible = showBar,
                            modifier = Modifier.align(Alignment.BottomCenter),
                            enter = fadeIn() + slideInVertically { it / 2 },
                            exit = fadeOut() + slideOutVertically { it / 2 }
                        ) {
                            val unread = app.store.unread.values.sum()
                            GlassBottomBar(glass, Tab.of(nav.top) ?: Tab.CHATS, unread) { tab ->
                                if (nav.top != tab.screen) nav.tab(tab.screen)
                            }
                        }
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    /** Нажали на уведомление → открываем нужный чат. */
    private fun handleIntent(i: Intent?) {
        val pid = i?.getStringExtra(Notifier.EXTRA_PEER) ?: return
        i.removeExtra(Notifier.EXTRA_PEER)
        val nav = app.nav
        if ((nav.top as? Screen.Chat)?.peerId != pid) nav.go(Screen.Chat(pid))
    }

    override fun onStart() {
        super.onStart()
        app.store.appForeground = true
        app.lock.onForeground()
    }

    override fun onStop() {
        app.store.appForeground = false
        app.lock.onBackground()
        super.onStop()
    }
}
