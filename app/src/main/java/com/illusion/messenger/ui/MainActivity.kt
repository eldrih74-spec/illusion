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
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.core.animation.doOnEnd
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.WindowCompat
import com.illusion.messenger.update.UpdateChecker
import com.illusion.messenger.update.UpdateResult
import kotlinx.coroutines.launch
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
    data class ChatLook(val peerId: String) : Screen
    data class UserProfile(val peerId: String) : Screen
    data object Trash : Screen
    data object SettingsNetwork : Screen
    data object SettingsAppearance : Screen
    data object SettingsContent : Screen
    data object SettingsNotifications : Screen
    data object SettingsPrivacy : Screen
    data object SettingsAbout : Screen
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
        // Android 12+: плавный уход заставки — знак «уходит под воду», экран гаснет.
        // При запуске из уведомления система часто показывает заставку БЕЗ значка — тогда iconView бросает
        // исключение (из-за этого приложение и вылетало). Значок берём осторожно, без него — просто гасим экран.
        if (Build.VERSION.SDK_INT >= 31) {
            splash.setOnExitAnimationListener { provider ->
                try {
                    val root = provider.view
                    val icon: View? = runCatching { provider.iconView }.getOrNull()
                    val anims = mutableListOf(ObjectAnimator.ofFloat(root, View.ALPHA, 1f, 0f))
                    if (icon != null && icon.height > 0) {
                        anims += ObjectAnimator.ofFloat(icon, View.TRANSLATION_Y, 0f, icon.height * 0.12f)
                        anims += ObjectAnimator.ofFloat(icon, View.ALPHA, 1f, 0f)
                    }
                    AnimatorSet().apply {
                        playTogether(anims.toList())
                        duration = 280L
                        doOnEnd { runCatching { provider.remove() } }
                        start()
                    }
                } catch (e: Exception) {
                    runCatching { provider.remove() }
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
            val ctx = LocalContext.current
            val updateScope = rememberCoroutineScope()
            // Отдельный от настроек баннер "Доступно обновление": тихая фоновая проверка не чаще раза
            // в несколько часов, и если найдена версия новее текущей (и пользователь ещё не закрывал
            // баннер именно для неё) — показываем красивую карточку поверх всего интерфейса.
            var updateAvailable by remember { mutableStateOf<UpdateResult.Available?>(null) }
            LaunchedEffect(Unit) {
                if (UpdateChecker.shouldAutoCheck(ctx)) {
                    updateScope.launch {
                        val r = UpdateChecker.check()
                        UpdateChecker.markChecked(ctx)
                        if (r is UpdateResult.Available && r.version != UpdateChecker.dismissedVersion(ctx)) {
                            updateAvailable = r
                        }
                    }
                }
            }

            val barTheme = when (val tp = nav.top) {
                is Screen.Chat -> app.themes.themeFor(tp.peerId)
                is Screen.UserProfile -> app.themes.themeFor(tp.peerId)
                else -> theme
            }
            SideEffect {
                window.statusBarColor = barTheme.primary
                window.navigationBarColor = android.graphics.Color.TRANSPARENT
                if (Build.VERSION.SDK_INT >= 29) {
                    window.isNavigationBarContrastEnforced = false
                }
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = false
                    isAppearanceLightNavigationBars = !theme.dark
                }
                // Экран защищён, если включена общая настройка "Скрывать содержимое" ИЛИ сейчас
                // открыт просмотр исчезающего фото/файла (secureViews > 0) — их нельзя заскриншотить
                // независимо от общей настройки.
                if (lock.secure || lock.secureViews > 0) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                // Входящий звонок показываем поверх экрана блокировки
                val ringing = calls.state != CallState.IDLE
                if (Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(ringing); setTurnScreenOn(ringing) }
                if (ringing) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }

            IllusionMaterialTheme(theme) {
                CompositionLocalProvider(LocalStrings provides strings) {
                    CrashReportDialog()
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
                                Screen.SettingsNetwork -> SettingsNetworkScreen(nav)
                                Screen.SettingsAppearance -> SettingsAppearanceScreen(nav)
                                Screen.SettingsContent -> SettingsContentScreen(nav)
                                Screen.SettingsNotifications -> SettingsNotificationsScreen(nav)
                                Screen.SettingsPrivacy -> SettingsPrivacyScreen(nav)
                                Screen.SettingsAbout -> SettingsAboutScreen(nav)
                                Screen.Themes -> ThemesScreen(nav)
                                is Screen.ThemeEdit -> key(sc.id) { ThemeEditScreen(nav, sc.id) }
                                Screen.Languages -> LanguagesScreen(nav)
                                is Screen.LangEdit -> key(sc.code) { LangEditScreen(nav, sc.code) }
                                Screen.EmojiManager -> EmojiManagerScreen(nav)
                                Screen.StickerManager -> StickerManagerScreen(nav)
                                is Screen.Creator -> key(sc) { CreatorScreen(nav, sc.sticker, sc.packId) }
                                Screen.NewGroup -> NewGroupScreen(nav)
                                is Screen.GroupInfo -> key(sc.id) { GroupInfoScreen(nav, sc.id) }
                                is Screen.ChatLook -> key(sc.peerId) { ChatLookScreen(nav, sc.peerId) }
                                is Screen.UserProfile -> key(sc.peerId) { UserProfileScreen(nav, sc.peerId) }
                                Screen.Trash -> TrashScreen(nav)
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
                            val unread = app.store.unread.filterKeys { !com.illusion.messenger.notify.Notifier.isMuted(it) }.values.sum()
                            Box(contentAlignment = Alignment.Center) {
                                GlassBottomBar(glass, Tab.of(nav.top) ?: Tab.CHATS, unread) { tab ->
                                    if (nav.top != tab.screen) nav.tab(tab.screen)
                                }
                            }
                        }
                        // Единый слой анимации сезонной темы (снег/листья/звёзды и т.п.) на весь экран,
                        // поверх абсолютно всего — экрана чатов, списка чатов, обоев чата, нижней панели
                        // и любого другого экрана приложения. Раньше анимация рисовалась отдельными узкими
                        // кусками в разных местах (и пряталась под обоями в чате) — теперь она везде одна
                        // и всегда поверх остального контента.
                        // Оборачиваем в отдельный Box, чтобы у .align(...) ниже был BoxScope-получатель —
                        // раньше это было вне Box, из-за чего "align" не распознавался при компиляции.
                        Box(Modifier.fillMaxSize()) {
                            val seasonalGlobal = app.themes.activeSeasonalConfig()
                            // Тёмный праздничный градиент-оверлей под частицами — даёт ощущение
                            // "праздничной ночи" и делает сами частицы (снег/звёзды и т.п.) контрастнее.
                            if (seasonalGlobal != null) SeasonalDim(seasonalGlobal, modifier = Modifier.fillMaxSize())
                            if (seasonalGlobal != null) SeasonalParticles(
                                seasonalGlobal, modifier = Modifier.fillMaxSize(), count = 16, alpha = 0.45f
                            )
                            // Баннер "Доступно обновление" — поверх всего, у самого верха экрана, с плавным
                            // появлением/скрытием. Независим от ручной проверки в Настройках.
                            AnimatedVisibility(
                                visible = updateAvailable != null,
                                modifier = Modifier.align(Alignment.TopCenter).padding(top = 8.dp),
                                enter = fadeIn() + slideInVertically { -it },
                                exit = fadeOut() + slideOutVertically { -it }
                            ) {
                                updateAvailable?.let { u -> UpdateBanner(u, theme) { updateAvailable = null } }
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
        val pid = runCatching { i?.getStringExtra(Notifier.EXTRA_PEER) }.getOrNull() ?: return
        i?.removeExtra(Notifier.EXTRA_PEER)
        // Переходим после того, как экран готов, — не посреди запуска или возврата из фона
        window.decorView.post {
            runCatching {
                val store = app.store
                if (!store.isGroup(pid) && store.peer(pid) == null) return@runCatching    // чат уже удалён
                val nav = app.nav
                if ((nav.top as? Screen.Chat)?.peerId == pid) return@runCatching
                // Этот чат уже открыт глубже — возвращаемся к нему, а не открываем второй раз
                val idx = nav.stack.indexOfLast { it == Screen.Chat(pid) }
                if (idx >= 0) { while (nav.stack.size > idx + 1) nav.stack.removeAt(nav.stack.lastIndex) }
                else { if (!nav.onTabRoot || nav.top != Screen.Chats) nav.tab(Screen.Chats); nav.go(Screen.Chat(pid)) }
            }
        }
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
