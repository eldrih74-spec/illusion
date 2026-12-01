package com.illusion.messenger.data

import android.content.Context
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID
import java.util.concurrent.Executors

/** Локальное хранилище: всё лежит только на устройстве (P2P — серверов нет). */
class Store(context: Context) {
    private val prefs = context.getSharedPreferences("illusion", Context.MODE_PRIVATE)
    private val main = Handler(Looper.getMainLooper())
    private val writer = Executors.newSingleThreadExecutor()
    private val dbFile = File(context.filesDir, "data.json")
    // Отдельный лёгкий файл для «Хлама» (избранные смайлики/стикеры и сохранённые файлы/тексты):
    // даже если основной data.json повредится при вылете или ошибка парсинга затронет старые чаты,
    // «Хлам» не очистится. Дублируется также в data.json для обратной совместимости и бэкапов.
    private val trashFile = File(context.filesDir, "trash.json")
    val mediaDir = File(context.filesDir, "media").apply { mkdirs() }
    private val appCtx = context.applicationContext

    /** true во время восстановления из бэкапа — запись на диск запрещена. */
    @Volatile var frozen = false

    val myId: String = prefs.getString("id", null)
        ?: UUID.randomUUID().toString().also { prefs.edit().putString("id", it).apply() }

    var myName by mutableStateOf(prefs.getString("name", null) ?: "User-${myId.take(4)}")
        private set

    val peers = mutableStateListOf<Peer>()
    val messages = mutableStateListOf<ChatMessage>()
    val emojis = mutableStateListOf<CustomEmoji>()
    val packs = mutableStateListOf<StickerPack>()
    /** Весь набор стикеров, присланный вместе с сообщением (чтобы предложить добавить сразу
     *  весь набор, а не один стикер) — msgId -> (имя набора, файлы). Только в памяти, не
     *  сохраняется на диск: переживает только текущий запуск приложения. */
    val receivedPacks = mutableStateMapOf<String, ReceivedStickerPack>()
    val online = mutableStateMapOf<String, Boolean>()
    val unread = mutableStateMapOf<String, Int>()
    val typing = mutableStateMapOf<String, Long>()          // chatId -> когда пришло «печатает»
    val typingWho = mutableStateMapOf<String, String>()     // chatId -> кто печатает (для групп)
    val typingAct = mutableStateMapOf<String, String>()     // chatId -> что делает: typing | voice | video | sticker | emoji
    val groups = mutableStateListOf<Group>()
    /** Папки чатов (Telegram-style). Порядок в списке — порядок вкладок. */
    val folders = mutableStateListOf<ChatFolder>()
    /** Включена ли функция папок вообще — можно полностью выключить, если не нужна. */
    var foldersEnabled by mutableStateOf(prefs.getBoolean("folders_enabled", true))
        private set
    /** Закреплено ли «Избранное» сверху списка чатов, или скрыто (видно только из поиска/иначе). */
    var favoritesPinned by mutableStateOf(prefs.getBoolean("favorites_pinned", true))
        private set
    /** Закреплённые сообщения: чат → id сообщений (последнее закреплённое — в конце). */
    val pins = mutableStateMapOf<String, List<String>>()
    /** Удалённые сообщения и группы — чтобы пересыльщики не «воскрешали» их. */
    private val tombstones = java.util.Collections.synchronizedSet(LinkedHashSet<String>())
    val keyWarnings = mutableStateMapOf<String, String>()   // peerId -> новый (непринятый) ключ

    var activeChat by mutableStateOf<String?>(null)
    var appForeground by mutableStateOf(false)

    // Потокобезопасные снимки для фоновых потоков (P2PNode, CallManager, уведомления),
    // чтобы они не читали SnapshotStateList напрямую и не вызывали гонки/O(N)-сканы.
    @Volatile private var peersById: Map<String, Peer> = emptyMap()
    @Volatile private var groupsById: Map<String, Group> = emptyMap()
    @Volatile private var msgsById: Map<String, ChatMessage> = emptyMap()
    @Volatile private var msgsSnapshot: List<ChatMessage> = emptyList()
    @Volatile private var emojiCodes: Set<String> = emptySet()
    @Volatile private var emojisSnap: List<CustomEmoji> = emptyList()

    fun messagesSnapshot(): List<ChatMessage> = msgsSnapshot
    fun emojisSnapshot(): List<CustomEmoji> = emojisSnap

    private fun syncPeers() { peersById = peers.associateBy { it.id } }
    private fun syncGroups() { groupsById = groups.associateBy { it.id } }
    private fun syncMessages() {
        val list = messages.toList()
        msgsSnapshot = list
        msgsById = list.associateBy { it.id }
    }
    private fun syncEmojis() {
        val list = emojis.toList()
        emojisSnap = list
        emojiCodes = list.mapTo(HashSet()) { it.code }
    }

    private val purgeTask = object : Runnable {
        override fun run() { purgeExpired(); main.postDelayed(this, 5000) }
    }

    init {
        load()
        syncPeers(); syncGroups(); syncMessages(); syncEmojis()
        runCatching { seedBundledEmojiPacks() }.onFailure { Log.e("Store", "seedBundledEmojiPacks failed", it) }
        main.post(purgeTask)
    }

    /** Все изменения состояния — только в главном потоке. */
    fun ui(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block() else main.post(block)
    }

    fun setName(n: String) = ui {
        myName = n.ifBlank { myName }
        prefs.edit().putString("name", myName).apply()
    }

    // ---------- Собеседники ----------
    fun peer(id: String): Peer? =
        if (Looper.myLooper() == Looper.getMainLooper()) peers.firstOrNull { it.id == id } else peersById[id]

    /** Создать или обновить собеседника; null-поля не трогаются. ik ставится, только если ключа ещё нет. */
    fun touchPeer(id: String, name: String?, host: String?, port: Int?, ik: String? = null, contact: Boolean = true) = ui {
        if (id.isBlank() || id == myId || id == TRASH_ID || isGroup(id)) return@ui
        val safeName = name?.trim()?.take(64)?.ifBlank { null }
        val safePort = port?.takeIf { it in 1..65535 }
        val safeHost = host?.trim()?.ifBlank { null }
        val i = peers.indexOfFirst { it.id == id }
        if (i >= 0) {
            val p = peers[i]
            peers[i] = p.copy(
                name = safeName ?: p.name,
                host = safeHost ?: p.host,
                port = safePort ?: p.port,
                identityKey = p.identityKey ?: ik,
                contact = p.contact || contact
            )
        } else {
            peers.add(Peer(id, safeName ?: "?", safeHost, safePort ?: 47474, ik, contact = contact))
        }
        syncPeers()
        save()
    }

    // ---------- Группы ----------
    fun isGroup(id: String) = id.startsWith("g:")
    fun group(id: String): Group? =
        if (Looper.myLooper() == Looper.getMainLooper()) groups.firstOrNull { it.id == id } else groupsById[id]
    fun upsertGroup(g: Group) = ui {
        val clean = g.copy(members = g.members.distinct())
        val i = groups.indexOfFirst { it.id == clean.id }
        if (i >= 0) groups[i] = clean else groups.add(clean)
        syncGroups()
        save()
    }
    fun updateGroup(id: String, f: (Group) -> Group) = ui {
        val i = groups.indexOfFirst { it.id == id }
        if (i >= 0) {
            val updated = f(groups[i])
            groups[i] = updated.copy(members = updated.members.distinct())
            syncGroups()
            save()
        }
    }
    fun removeGroup(id: String) = ui {
        pins.remove(id)
        removeChatFromFolders(id)
        bury(id)
        messages.filter { it.peerId == id }.forEach { m ->
            bury(m.id)
            m.file?.let { runCatching { media(it).delete() } }
        }
        messages.removeAll { it.peerId == id }
        groups.removeAll { it.id == id }
        unread.remove(id)
        typing.remove(id); typingWho.remove(id); typingAct.remove(id)
        syncMessages(); syncGroups()
        save()
    }

    private fun removeChatFromFolders(chatId: String) {
        for (i in folders.indices) {
            if (chatId in folders[i].chatIds) {
                folders[i] = folders[i].copy(chatIds = folders[i].chatIds - chatId)
            }
        }
    }

    // ---------- Папки чатов ----------
    fun addFolder(name: String, icon: String = "\ud83d\udcc1"): String {
        val id = UUID.randomUUID().toString()
        ui { folders.add(ChatFolder(id, name, icon)); save() }
        return id
    }
    // Названа не setFoldersEnabled, т.к. свойство foldersEnabled (объявлено выше) само генерирует
    // JVM-метод setFoldersEnabled(Boolean) — одинаковое имя вызывало ошибку компиляции
    // "Platform declaration clash".
    fun updateFoldersEnabled(v: Boolean) = ui {
        foldersEnabled = v
        prefs.edit().putBoolean("folders_enabled", v).apply()
    }
    fun updateFavoritesPinned(v: Boolean) = ui {
        favoritesPinned = v
        prefs.edit().putBoolean("favorites_pinned", v).apply()
    }
    fun renameFolder(id: String, name: String) = ui {
        val i = folders.indexOfFirst { it.id == id }
        if (i >= 0) { folders[i] = folders[i].copy(name = name); save() }
    }
    fun deleteFolder(id: String) = ui { folders.removeAll { it.id == id }; save() }
    fun reorderFolders(newOrder: List<String>) = ui {
        val byId = folders.associateBy { it.id }
        folders.clear(); newOrder.forEach { id -> byId[id]?.let { folders.add(it) } }
        save()
    }
    /** Включает/выключает чат в указанной папке. */
    fun setChatInFolder(folderId: String, chatId: String, inFolder: Boolean) = ui {
        val i = folders.indexOfFirst { it.id == folderId }
        if (i < 0) return@ui
        val cur = folders[i].chatIds
        folders[i] = folders[i].copy(chatIds = if (inFolder) (cur + chatId).distinct() else cur - chatId)
        save()
    }
    /** Имя для чата (собеседник или группа). */
    fun chatName(id: String): String = group(id)?.name ?: peer(id)?.name ?: "?"
    fun removePendingTo(msgId: String, pid: String) = ui {
        val i = messages.indexOfFirst { it.id == msgId }
        if (i >= 0 && pid in messages[i].pendingTo) {
            messages[i] = messages[i].copy(pendingTo = messages[i].pendingTo - pid)
            syncMessages()
            save()
        }
    }

    fun updatePeer(id: String, f: (Peer) -> Peer) = ui {
        val i = peers.indexOfFirst { it.id == id }
        if (i >= 0) {
            peers[i] = f(peers[i])
            syncPeers()
            save()
        }
    }

    /** Пользователь согласился с новым ключом собеседника. */
    fun acceptNewKey(id: String) = ui {
        val k = keyWarnings.remove(id) ?: return@ui
        updatePeer(id) { it.copy(identityKey = k, verified = false) }
    }

    fun removePeer(id: String) = ui {
        pins.remove(id)
        removeChatFromFolders(id)
        messages.filter { it.peerId == id }.forEach { m -> m.file?.let { runCatching { media(it).delete() } } }
        peers.removeAll { it.id == id }
        messages.removeAll { it.peerId == id }
        unread.remove(id)
        typing.remove(id); typingWho.remove(id); typingAct.remove(id)
        online.remove(id)
        keyWarnings.remove(id)
        syncPeers(); syncMessages()
        save()
    }

    fun setOnline(id: String, v: Boolean) = ui { online[id] = v }
    fun incUnread(id: String) = ui { unread[id] = (unread[id] ?: 0) + 1 }
    fun clearUnread(id: String) = ui { unread.remove(id) }

    // ---------- Сообщения ----------
    fun hasMessage(id: String) = msgsById.containsKey(id)
    fun isTombstoned(id: String) = id in tombstones
    /** Сообщение уже есть или было удалено. */
    fun knows(id: String) = isTombstoned(id) || hasMessage(id)
    private fun bury(id: String) {
        tombstones.add(id)
        synchronized(tombstones) { while (tombstones.size > 5000) tombstones.remove(tombstones.first()) }
    }

    /** Эти участники уже получили сообщение. Своё сообщение получает ✓✓, когда получили все. */
    fun markHave(id: String, who: Collection<String>) = ui {
        val i = messages.indexOfFirst { it.id == id }
        if (i < 0) return@ui
        val m = messages[i]
        val left = m.pendingTo - who.toSet()
        if (left.size == m.pendingTo.size) return@ui
        messages[i] = m.copy(pendingTo = left,
            status = if (m.outgoing && left.isEmpty()) maxOf(m.status, MsgStatus.DELIVERED) else m.status)
        syncMessages()
        save()
    }

    fun setSig(id: String, sig: String) = ui { modify(id) { it.copy(sig = sig) } }
    fun message(id: String): ChatMessage? =
        if (Looper.myLooper() == Looper.getMainLooper()) messages.firstOrNull { it.id == id } else msgsById[id]

    fun addMessage(m: ChatMessage) = ui {
        if (m.id.isBlank() || m.peerId.isBlank()) return@ui
        if (!hasMessage(m.id) && messages.none { it.id == m.id }) {
            messages.add(m)
            syncMessages()
            save()
        }
    }

    private fun modify(id: String, f: (ChatMessage) -> ChatMessage) {
        val i = messages.indexOfFirst { it.id == id }
        if (i >= 0) {
            messages[i] = f(messages[i])
            syncMessages()
            save()
        }
    }

    fun updateStatus(id: String, status: Int) = ui {
        val i = messages.indexOfFirst { it.id == id }
        if (i >= 0 && messages[i].status < status) {
            var mm = messages[i].copy(status = status)
            // Исчезающее сообщение: таймер запускается только теперь, когда собеседник
            // подтвердил прочтение (пришёл ответ "read"), а не в момент отправки.
            if (status >= MsgStatus.READ && mm.ttlSec > 0 && mm.expiresAt == 0L) {
                mm = mm.copy(expiresAt = System.currentTimeMillis() + mm.ttlSec * 1000L)
            }
            messages[i] = mm
            syncMessages()
            save()
        }
    }

    fun markRead(ids: Collection<String>) = ui {
        val set = ids.toSet()
        var changed = false
        val now = System.currentTimeMillis()
        for (i in messages.indices) {
            if (messages[i].id in set && messages[i].status < MsgStatus.READ) {
                var mm = messages[i].copy(status = MsgStatus.READ)
                // Аналогично: для своей (принимающей) стороны таймер исчезновения
                // стартует только в момент, когда сообщение реально просмотрено.
                if (mm.ttlSec > 0 && mm.expiresAt == 0L) mm = mm.copy(expiresAt = now + mm.ttlSec * 1000L)
                messages[i] = mm; changed = true
            }
        }
        if (changed) {
            syncMessages()
            save()
        }
    }

    fun setReaction(id: String, who: String, emoji: String?) = ui {
        modify(id) { m ->
            val r = m.reactions.toMutableMap()
            if (emoji.isNullOrEmpty()) r.remove(who) else r[who] = emoji
            m.copy(reactions = r)
        }
    }

    fun editMessage(id: String, text: String) = ui {
        modify(id) {
            // Каждая правка добавляет предыдущий текст в конец истории — так накапливается полный список версий.
            it.copy(text = text, edited = true, origText = it.origText ?: it.text,
                editHistory = it.editHistory + (it.text to System.currentTimeMillis()))
        }
    }

    // ---------- Закрепление ----------
    /** Закреплённые сообщения чата, которые ещё существуют (старые → новые). */
    fun pinnedOf(chatId: String): List<ChatMessage> {
        val ids = pins[chatId] ?: return emptyList()
        val byId = if (Looper.myLooper() == Looper.getMainLooper()) messages.associateBy { it.id } else msgsById
        return ids.mapNotNull { id -> byId[id]?.takeIf { it.peerId == chatId } }
    }
    fun isPinned(chatId: String, msgId: String) = pins[chatId]?.contains(msgId) == true
    fun setPinned(chatId: String, msgId: String, on: Boolean) = ui {
        val cur = pins[chatId].orEmpty() - msgId
        val next = if (on) (cur + msgId).takeLast(100) else cur
        if (next.isEmpty()) pins.remove(chatId) else pins[chatId] = next
        save()
    }
    fun clearPins(chatId: String) = ui { pins.remove(chatId); save() }

    private fun removeIdsFromPins(ids: Set<String>) {
        pins.keys.toList().forEach { c ->
            pins[c]?.let { l ->
                val n = l.filter { it !in ids }
                if (n.size != l.size) {
                    if (n.isEmpty()) pins.remove(c) else pins[c] = n
                }
            }
        }
    }

    fun deleteMessage(id: String) = ui {
        removeIdsFromPins(setOf(id))
        bury(id)
        messages.firstOrNull { it.id == id }?.file?.let { runCatching { media(it).delete() } }
        messages.removeAll { it.id == id }
        syncMessages()
        save()
    }

    private fun purgeExpired() {
        if (frozen) return
        val now = System.currentTimeMillis()
        val dead = messages.filter { it.expiresAt in 1L..now }
        if (dead.isEmpty()) return
        dead.forEach { m -> m.file?.let { runCatching { media(it).delete() } } }
        val ids = dead.map { it.id }.toSet()
        removeIdsFromPins(ids)
        ids.forEach { bury(it) }
        messages.removeAll { it.id in ids }
        syncMessages()
        save()
    }

    // ---------- Медиа ----------
    fun saveMedia(bytes: ByteArray, ext: String): String {
        val safe = ext.filter { it.isLetterOrDigit() }.take(8).lowercase().ifBlank { "bin" }
        val name = "${UUID.randomUUID()}.$safe"
        File(mediaDir, name).writeBytes(bytes)
        return name
    }
    fun media(name: String) = File(mediaDir, name)

    // ---------- Смайлики ----------
    fun addEmoji(code: String, file: String) = ui {
        emojis.removeAll { it.code == code }
        emojis.add(CustomEmoji(code, file))
        syncEmojis()
        save()
    }
    fun importEmojiIfMissing(code: String, bytes: ByteArray) {
        if (code.isBlank() || bytes.isEmpty() || bytes.size > 512_000) return
        if (code in emojiCodes) return
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return
        val f = runCatching { saveMedia(bytes, "png") }.getOrNull() ?: return
        ui {
            if (emojis.none { it.code == code }) {
                emojis.add(CustomEmoji(code, f))
                syncEmojis()
                save()
            } else {
                runCatching { media(f).delete() }
            }
        }
    }
    fun removeEmoji(code: String) = ui {
        emojis.removeAll { it.code == code }
        syncEmojis()
        save()
    }

    /**
     * Разовый импорт готового набора анимированных смайликов из assets/emoji_pack/
     * (91 шт., источник — паки emoji.gg: Gojo, Alpha Signals, Simple Expression Pack, Peachy Emojis/goma).
     * Выполняется один раз (флаг в prefs), ничего не перезатирает, если смайлик с таким кодом уже есть
     * (например, пользователь успел создать свой с тем же кодом).
     */
    private fun seedBundledEmojiPacks() {
        val flag = "seeded_emoji_pack_v1"
        if (prefs.getBoolean(flag, false)) return
        val names = runCatching { appCtx.assets.list("emoji_pack")?.toList() }.getOrNull() ?: emptyList()
        if (names.isEmpty()) { prefs.edit().putBoolean(flag, true).apply(); return }
        val existing = emojis.toList().map { it.code }.toHashSet()
        val added = mutableListOf<CustomEmoji>()
        for (name in names) {
            val code = name.substringBeforeLast('.')
            val ext = name.substringAfterLast('.', "png")
            if (code.isBlank() || code in existing) continue
            val bytes = runCatching { appCtx.assets.open("emoji_pack/$name").use { it.readBytes() } }.getOrNull() ?: continue
            val file = saveMedia(bytes, ext)
            added += CustomEmoji(code, file)
            existing += code
        }
        ui {
            if (added.isNotEmpty()) {
                emojis.addAll(added)
                syncEmojis()
                save()
            }
            prefs.edit().putBoolean(flag, true).apply()
        }
    }

    // ---------- Стикеры ----------
    fun createPack(name: String): String {
        val id = UUID.randomUUID().toString()
        ui { packs.add(StickerPack(id, name, emptyList())); save() }
        return id
    }
    fun deletePack(id: String) = ui { packs.removeAll { it.id == id }; save() }
    fun addSticker(packId: String, file: String) = ui {
        val i = packs.indexOfFirst { it.id == packId }
        if (i >= 0) {
            packs[i] = packs[i].copy(stickers = packs[i].stickers + Sticker(UUID.randomUUID().toString(), file))
            save()
        }
    }
    fun removeSticker(packId: String, stickerId: String) = ui {
        val i = packs.indexOfFirst { it.id == packId }
        if (i >= 0) { packs[i] = packs[i].copy(stickers = packs[i].stickers.filter { it.id != stickerId }); save() }
    }
    /** Сохранить чужой стикер из чата в свой набор. */
    fun saveReceivedSticker(file: String, packName: String) = ui {
        val src = media(file)
        if (!src.exists()) return@ui
        val pack = packs.firstOrNull { it.name == packName }
            ?: StickerPack(UUID.randomUUID().toString(), packName, emptyList()).also { packs.add(it) }
        val copy = saveMedia(src.readBytes(), file.substringAfterLast('.', "webp"))
        val i = packs.indexOfFirst { it.id == pack.id }
        packs[i] = packs[i].copy(stickers = packs[i].stickers + Sticker(UUID.randomUUID().toString(), copy))
        save()
    }
    /** Добавляет уже полученный стикер (из чата) в выбранный пользователем существующий набор
     *  (в отличие от saveReceivedSticker, которая всегда кладёт в набор с фиксированным именем). */
    fun addReceivedStickerToPack(file: String, packId: String) = ui {
        val src = media(file)
        if (!src.exists()) return@ui
        val copy = saveMedia(src.readBytes(), file.substringAfterLast('.', "webp"))
        val i = packs.indexOfFirst { it.id == packId }
        if (i >= 0) {
            packs[i] = packs[i].copy(stickers = packs[i].stickers + Sticker(UUID.randomUUID().toString(), copy))
            save()
        }
    }
    /** Запоминает весь набор, присланный вместе со стикерным сообщением (только в памяти).
     *  Файлы уже сохранены на диск к этому моменту — тут только группировка для UI. */
    fun cacheReceivedPack(msgId: String, name: String, files: List<String>) {
        receivedPacks[msgId] = ReceivedStickerPack(name, files)
    }
    /** Добавляет СРАЗУ ВЕСЬ присланный набор (не один стикер) в выбранный существующий набор. */
    fun addReceivedPackToPack(files: List<String>, packId: String) = ui {
        val i = packs.indexOfFirst { it.id == packId }
        if (i < 0) return@ui
        val added = files.mapNotNull { f ->
            val src = media(f)
            if (!src.exists()) return@mapNotNull null
            val copy = saveMedia(src.readBytes(), f.substringAfterLast('.', "webp"))
            Sticker(UUID.randomUUID().toString(), copy)
        }
        if (added.isNotEmpty()) { packs[i] = packs[i].copy(stickers = packs[i].stickers + added); save() }
    }

    // ---------- «Хлам»: избранные эмодзи и стикеры под рукой ----------
    // favoriteEmoji хранит то же, что вставляется в текст: литеральный символ для обычных,
    // ":code:" для своих смайликов «Иллюзия» — так один список покрывает оба случая без путаницы.
    val favoriteEmoji = mutableStateListOf<String>()
    val favoriteStickers = mutableStateListOf<String>()   // имена файлов стикеров (как Sticker.file)

    fun isFavoriteEmoji(token: String) = token in favoriteEmoji
    fun toggleFavoriteEmoji(token: String) = ui {
        if (!favoriteEmoji.remove(token)) favoriteEmoji.add(token)
        save()
    }

    /** Автоматически добавляет в «Избранное» при ОТПРАВКЕ (в отличие от toggle — никогда не
     *  снимает, если уже там есть). Используется, когда пользователь реально отправил эмодзи/
     *  стикер/GIF собеседнику, а не только долгим нажатием отметил вручную. */
    fun addFavoriteEmoji(token: String) = ui {
        if (token !in favoriteEmoji) { favoriteEmoji.add(token); save() }
    }

    fun isFavoriteSticker(file: String) = file in favoriteStickers
    fun toggleFavoriteSticker(file: String) = ui {
        if (!favoriteStickers.remove(file)) favoriteStickers.add(file)
        save()
    }

    fun addFavoriteSticker(file: String) = ui {
        if (file !in favoriteStickers) { favoriteStickers.add(file); save() }
    }

    // ---------- «Хлам»: пересланные себе медиафайлы и тексты ----------
    // Чисто локальное хранилище — никуда не отправляется и не проходит через P2P. Новое — сверху.
    val trash = mutableStateListOf<TrashItem>()

    fun addToTrash(kind: MsgKind, text: String, file: String?, fileName: String?, sourceName: String?) = ui {
        val copy = file?.let { name ->
            val f = media(name)
            if (f.exists()) runCatching { saveMedia(f.readBytes(), name.substringAfterLast('.', "bin")) }.getOrNull() else null
        }
        if (file != null && copy == null) return@ui   // исходный файл уже удалён — нечего копировать
        trash.add(0, TrashItem(UUID.randomUUID().toString(), kind, text, copy, fileName, System.currentTimeMillis(), sourceName))
        save()
    }

    /**
     * Добавить в «Хлам» файл прямо с устройства (минуя чужой чат): [bytes] уже прочитаны из
     * выбранного пользователем файла/фото/видео, [ext] — расширение для хранения в media/.
     * sourceName всегда null — пометки «Переслано от…» здесь не бывает, это не пересылка.
     */
    fun addToTrashFromDevice(kind: MsgKind, bytes: ByteArray, ext: String, fileName: String?) = ui {
        val name = runCatching { saveMedia(bytes, ext) }.getOrNull() ?: return@ui
        trash.add(0, TrashItem(UUID.randomUUID().toString(), kind, "", name, fileName, System.currentTimeMillis(), null))
        save()
    }

    fun removeFromTrash(id: String) = ui {
        trash.firstOrNull { it.id == id }?.file?.let { runCatching { media(it).delete() } }
        trash.removeAll { it.id == id }
        save()
    }

    // ---------- Сохранение на диск ----------
    /** Дождаться, пока все отложенные записи попадут на диск (вызывать НЕ из главного потока). */
    fun flush() { writer.submit {}.get() }

    private fun save() {
        if (frozen) return
        val peersSnap = peers.toList()
        val msgsSnap = messages.toList()
        val pinsSnap = pins.mapValues { it.value.toList() }
        val groupsSnap = groups.toList()
        val foldersSnap = folders.toList()
        val tombSnap = synchronized(tombstones) { tombstones.toList() }
        val emojisSnap = emojis.toList()
        val packsSnap = packs.toList()
        val favEmojiSnap = favoriteEmoji.toList()
        val favStickersSnap = favoriteStickers.toList()
        val trashSnap = trash.toList()
        writer.execute {
            if (frozen) return@execute
            val o = JSONObject().put("schema", 4)
            o.put("peers", JSONArray().apply {
                peersSnap.forEach {
                    put(JSONObject().put("id", it.id).put("name", it.name).put("host", it.host ?: "").put("port", it.port)
                        .put("ik", it.identityKey ?: "").put("ver", it.verified).put("dis", it.disappearSec).put("ct", it.contact))
                }
            })
            o.put("messages", JSONArray().apply {
                msgsSnap.forEach { m ->
                    put(JSONObject().put("id", m.id).put("peer", m.peerId).put("out", m.outgoing).put("kind", m.kind.name)
                        .put("text", m.text).put("file", m.file ?: "").put("ts", m.ts).put("st", m.status)
                        .put("fname", m.fileName ?: "").put("reply", m.replyTo ?: "")
                        .put("reacts", JSONObject(m.reactions)).put("edited", m.edited).put("exp", m.expiresAt)
                        .put("sender", m.sender ?: "").put("pto", JSONArray(m.pendingTo))
                        .put("sig", m.sig ?: "").put("ttl", m.ttlSec).put("otext", m.origText ?: "").put("fwd", m.fwdFrom ?: "")
                        .put("ehist", JSONArray().apply { m.editHistory.forEach { (txt, at) ->
                            put(JSONObject().put("text", txt).put("at", at)) } }))
                }
            })
            o.put("pins", JSONObject().apply { pinsSnap.forEach { (chat, ids) -> if (ids.isNotEmpty()) put(chat, JSONArray(ids)) } })
            o.put("groups", JSONArray().apply {
                groupsSnap.forEach { g ->
                    put(JSONObject().put("id", g.id).put("name", g.name).put("owner", g.owner)
                        .put("members", JSONArray(g.members)).put("dis", g.disappearSec).put("left", g.left))
                }
            })
            o.put("folders", JSONArray().apply {
                foldersSnap.forEach { fo ->
                    put(JSONObject().put("id", fo.id).put("name", fo.name).put("icon", fo.icon).put("chats", JSONArray(fo.chatIds)))
                }
            })
            o.put("tomb", JSONArray(tombSnap))
            o.put("emojis", JSONArray().apply { emojisSnap.forEach { put(JSONObject().put("code", it.code).put("file", it.file)) } })
            o.put("packs", JSONArray().apply {
                packsSnap.forEach { p ->
                    put(JSONObject().put("id", p.id).put("name", p.name).put("stickers", JSONArray().apply {
                        p.stickers.forEach { s -> put(JSONObject().put("id", s.id).put("file", s.file)) }
                    }))
                }
            })
            o.put("favEmoji", JSONArray(favEmojiSnap))
            o.put("favStickers", JSONArray(favStickersSnap))
            val trashArr = trashJsonArray(trashSnap)
            o.put("trash", trashArr)
            val trashText = JSONObject()
                .put("favEmoji", JSONArray(favEmojiSnap))
                .put("favStickers", JSONArray(favStickersSnap))
                .put("trash", trashJsonArray(trashSnap))
                .toString()
            writeAtomically(trashFile, trashText)
            writeAtomically(dbFile, o.toString())
        }
    }

    private fun trashJsonArray(items: List<TrashItem> = trash) = JSONArray().apply {
        items.forEach { ti ->
            put(JSONObject().put("id", ti.id).put("kind", ti.kind.name).put("text", ti.text)
                .put("file", ti.file ?: "").put("fname", ti.fileName ?: "").put("ts", ti.ts).put("src", ti.sourceName ?: ""))
        }
    }

    private fun trashJsonString(): String = JSONObject()
        .put("favEmoji", JSONArray(favoriteEmoji))
        .put("favStickers", JSONArray(favoriteStickers))
        .put("trash", trashJsonArray())
        .toString()

    private fun writeAtomically(target: File, text: String) {
        try {
            val tmp = File(target.path + ".tmp")
            val bak = File(target.path + ".bak")
            tmp.writeText(text)
            // Сначала сохраняем предыдущую исправную версию в .bak, и только затем подменяем основной файл.
            if (target.exists() && target.length() > 0L) {
                runCatching { target.copyTo(bak, overwrite = true) }
            }
            if (!tmp.renameTo(target)) {
                target.writeText(text)
                tmp.delete()
            }
        } catch (e: Exception) { Log.e("Store", "save failed: ${target.name}", e) }
    }

    private fun readJsonSafely(target: File): JSONObject? {
        for (candidate in listOf(target, File(target.path + ".bak"), File(target.path + ".tmp"))) {
            if (!candidate.exists() || candidate.length() == 0L) continue
            val parsed = runCatching { JSONObject(candidate.readText()) }.getOrNull()
            if (parsed != null) return parsed
        }
        return null
    }

    private fun JSONArray?.objects(): List<JSONObject> =
        if (this == null) emptyList() else (0 until length()).mapNotNull { runCatching { getJSONObject(it) }.getOrNull() }

    private fun JSONArray?.strings(): List<String> =
        if (this == null) emptyList() else (0 until length()).mapNotNull { runCatching { getString(it) }.getOrNull() }

    private fun loadTrashFromJson(o: JSONObject) {
        runCatching {
            favoriteEmoji.clear()
            favoriteEmoji.addAll(o.optJSONArray("favEmoji").strings().filter { it.isNotBlank() }.distinct())
        }
        runCatching {
            favoriteStickers.clear()
            favoriteStickers.addAll(o.optJSONArray("favStickers").strings().filter { it.isNotBlank() }.distinct())
        }
        runCatching {
            trash.clear()
            val seenIds = HashSet<String>()
            o.optJSONArray("trash").objects().forEach { ti ->
                runCatching {
                    val id = ti.optString("id").ifEmpty { UUID.randomUUID().toString() }
                    if (seenIds.add(id)) {
                        trash.add(TrashItem(
                            id,
                            runCatching { MsgKind.valueOf(ti.optString("kind", "TEXT")) }.getOrDefault(MsgKind.TEXT),
                            ti.optString("text"),
                            ti.optString("file").ifEmpty { null },
                            ti.optString("fname").ifEmpty { null },
                            ti.optLong("ts", 0L),
                            ti.optString("src").ifEmpty { null }
                        ))
                    }
                }
            }
        }
    }

    private fun load() {
        val o = readJsonSafely(dbFile)
        if (o != null) {
            runCatching {
                val seenPeers = HashSet<String>()
                o.optJSONArray("peers").objects().forEach {
                    runCatching {
                        val id = it.getString("id").trim()
                        if (id.isNotBlank() && id != myId && id != TRASH_ID && !isGroup(id) && seenPeers.add(id)) {
                            val port = it.optInt("port", 47474).takeIf { p -> p in 1..65535 } ?: 47474
                            peers.add(Peer(id, it.optString("name", "?"), it.optString("host").ifEmpty { null },
                                port, it.optString("ik").ifEmpty { null }, it.optBoolean("ver"), it.optInt("dis"),
                                it.optBoolean("ct", true)))
                        }
                    }
                }
            }
            runCatching {
                val seenMsgs = HashSet<String>()
                o.optJSONArray("messages").objects().forEach {
                    runCatching {
                        val id = it.getString("id")
                        val peerId = it.getString("peer")
                        if (id.isNotBlank() && peerId.isNotBlank() && seenMsgs.add(id)) {
                            val r = it.optJSONObject("reacts")
                            val reacts = HashMap<String, String>()
                            r?.keys()?.forEach { k -> reacts[k] = r.optString(k) }
                            messages.add(ChatMessage(
                                id, peerId, it.optBoolean("out"),
                                runCatching { MsgKind.valueOf(it.optString("kind", "TEXT")) }.getOrDefault(MsgKind.TEXT),
                                it.optString("text"), it.optString("file").ifEmpty { null }, it.optLong("ts"), it.optInt("st"),
                                it.optString("fname").ifEmpty { null }, it.optString("reply").ifEmpty { null },
                                reacts, it.optBoolean("edited"), it.optLong("exp"),
                                it.optString("sender").ifEmpty { null }, it.optJSONArray("pto").strings().distinct(),
                                it.optString("sig").ifEmpty { null }, it.optInt("ttl"), it.optString("otext").ifEmpty { null },
                                it.optJSONArray("ehist").objects().mapNotNull { h -> runCatching { h.getString("text") to h.optLong("at") }.getOrNull() },
                                it.optString("fwd").ifEmpty { null }
                            ))
                        }
                    }
                }
            }
            runCatching {
                o.optJSONObject("pins")?.let { po ->
                    po.keys().forEach { chat ->
                        val ids = po.optJSONArray(chat).strings().distinct()
                        if (ids.isNotEmpty()) pins[chat] = ids
                    }
                }
            }
            runCatching {
                val seenGroups = HashSet<String>()
                o.optJSONArray("groups").objects().forEach { g ->
                    runCatching {
                        val gid = g.getString("id")
                        if (isGroup(gid) && seenGroups.add(gid)) {
                            groups.add(Group(gid, g.optString("name"), g.optString("owner"),
                                g.optJSONArray("members").strings().distinct(), g.optInt("dis"), g.optBoolean("left")))
                        }
                    }
                }
            }
            runCatching {
                val seenFolders = HashSet<String>()
                o.optJSONArray("folders").objects().forEach { fo ->
                    runCatching {
                        val fid = fo.getString("id")
                        if (fid.isNotBlank() && seenFolders.add(fid)) {
                            folders.add(ChatFolder(fid, fo.optString("name"), fo.optString("icon", "\ud83d\udcc1"),
                                fo.optJSONArray("chats").strings().distinct()))
                        }
                    }
                }
            }
            runCatching { tombstones.addAll(o.optJSONArray("tomb").strings()) }
            runCatching {
                val seenEmoji = HashSet<String>()
                o.optJSONArray("emojis").objects().forEach {
                    runCatching {
                        val code = it.getString("code")
                        if (code.isNotBlank() && seenEmoji.add(code)) {
                            emojis.add(CustomEmoji(code, it.getString("file")))
                        }
                    }
                }
            }
            runCatching {
                val seenPacks = HashSet<String>()
                o.optJSONArray("packs").objects().forEach { p ->
                    runCatching {
                        val pid = p.getString("id")
                        if (pid.isNotBlank() && seenPacks.add(pid)) {
                            val seenStickers = HashSet<String>()
                            val stickers = p.optJSONArray("stickers").objects().mapNotNull { s ->
                                runCatching {
                                    val sid = s.getString("id")
                                    if (sid.isNotBlank() && seenStickers.add(sid)) Sticker(sid, s.getString("file")) else null
                                }.getOrNull()
                            }
                            packs.add(StickerPack(pid, p.optString("name"), stickers))
                        }
                    }
                }
            }
        }
        // Отдельный файл trash.json является источником истины для «Избранного»/«Хлама»,
        // чтобы удалённые элементы не воскресали из старого data.json; к o откатываемся только при первом переходе.
        val separate = readJsonSafely(trashFile)
        if (separate != null) {
            loadTrashFromJson(separate)
        } else if (o != null) {
            loadTrashFromJson(o)
            if (trash.isNotEmpty() || favoriteEmoji.isNotEmpty() || favoriteStickers.isNotEmpty()) {
                writeAtomically(trashFile, trashJsonString())
            }
        }
    }
}
