package com.illusion.messenger

import android.app.Application
import com.illusion.messenger.call.CallManager
import com.illusion.messenger.data.Avatars
import com.illusion.messenger.data.Store
import com.illusion.messenger.i18n.LangManager
import com.illusion.messenger.notify.Notifier
import com.illusion.messenger.p2p.P2PNode
import com.illusion.messenger.p2p.WifiDirect
import com.illusion.messenger.security.AppLock
import com.illusion.messenger.security.Identity
import com.illusion.messenger.theme.ThemeManager
import com.illusion.messenger.ui.Nav

class IllusionApp : Application() {
    lateinit var store: Store
    lateinit var node: P2PNode
    lateinit var themes: ThemeManager
    lateinit var langs: LangManager
    lateinit var identity: Identity
    lateinit var lock: AppLock
    lateinit var calls: CallManager
    lateinit var wifiDirect: WifiDirect
    val nav = Nav()

    override fun onCreate() {
        super.onCreate()
        instance = this
        com.illusion.messenger.ui.CrashLog.install(this)
        Avatars.init(this)
        com.illusion.messenger.ui.icons.Ic.init(this)
        com.illusion.messenger.ui.NotoEmoji.init(this)
        store = Store(this)
        themes = ThemeManager(this)
        langs = LangManager(this)
        identity = Identity(this)
        lock = AppLock(this)
        Notifier.init(this)
        node = P2PNode(this, store, identity)
        node.start()
        calls = CallManager(this, store, node)
        wifiDirect = WifiDirect(this, node)
    }

    companion object {
        lateinit var instance: IllusionApp
            private set
    }
}
