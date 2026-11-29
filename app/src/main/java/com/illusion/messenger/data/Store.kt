package com.illusion.messenger.data

import android.content.Context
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
    /** Закреплённые сообщения: чат → id сообщений (последнее закреплённое — в конце). */
    val pins = mutableStateMapOf<String, List<String>>()
    /** Удалённые сообщения и группы — чтобы пересыльщики не «воскрешали» их. */
    private val tombstones = java.util.Collections.synchronizedSet(LinkedHashSet<String>())
    val keyWarnings = mutableStateMapOf<String, String>()   // peerId -> новый (непринятый) ключ

    var activeChat by mutableStateOf<String?>(null)
    var appForeground by mutableStateOf(false)

    private val purgeTask = object : Runnable {
        override fun run() { purgeExpired(); main.postDelayed(this, 5000) }
    }

    init {
        load()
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
    fun peer(id: String): Peer? = peers.toList().firstOrNull { it.id == id }

    /** Создать или обновить собеседника; null-поля не трогаются. ik ставится, только если ключа ещё нет. */
    fun touchPeer(id: String, name: String?, host: String?, port: Int?, ik: String? = null, contact: Boolean = true) = ui {
        if (id == myId) return@ui
        val i = peers.indexOfFirst { it.id == id }
        if (i >= 0) {
            val p = peers[i]
            peers[i] = p.copy(name = name ?: p.name, host = host ?: p.host, port = port ?: p.port,
                identityKey = p.identityKey ?: ik, contact = p.contact || contact)
        } else peers.add(Peer(id, name ?: "?", host, port ?: 47474, ik, contact = contact))
        save()
    }

    // ---------- Группы ----------
    fun isGroup(id: String) = id.startsWith("g:")
    fun group(id: String): Group? = groups.toList().firstOrNull { it.id == id }
    fun upsertGroup(g: Group) = ui {
        val i = groups.indexOfFirst { it.id == g.id }
        if (i >= 0) groups[i] = g else groups.add(g)
        save()
    }
    fun updateGroup(id: String, f: (Group) -> Group) = ui {
        val i = groups.indexOfFirst { it.id == id }
        if (i >= 0) { groups[i] = f(groups[i]); save() }
    }
    fun removeGroup(id: String) = ui {
        pins.remove(id)
        bury(id)
        messages.filter { it.peerId == id }.forEach { bury(it.id) }
        messages.filter { it.peerId == id }.forEach { m -> m.file?.let { media(it).delete() } }
        messages.removeAll { it.peerId == id }
        groups.removeAll { it.id == id }
        unread.remove(id)
        save()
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
            messages[i] = messages[i].copy(pendingTo = messages[i].pendingTo - pid); save()
        }
    }

    fun updatePeer(id: String, f: (Peer) -> Peer) = ui {
        val i = peers.indexOfFirst { it.id == id }
        if (i >= 0) { peers[i] = f(peers[i]); save() }
    }

    /** Пользователь согласился с новым ключом собеседника. */
    fun acceptNewKey(id: String) = ui {
        val k = keyWarnings.remove(id) ?: return@ui
        updatePeer(id) { it.copy(identityKey = k, verified = false) }
    }

    fun removePeer(id: String) = ui {
        pins.remove(id)
        messages.filter { it.peerId == id }.forEach { m -> m.file?.let { media(it).delete() } }
        peers.removeAll { it.id == id }
        messages.removeAll { it.peerId == id }
        unread.remove(id)
        keyWarnings.remove(id)
        save()
    }

    fun setOnline(id: String, v: Boolean) = ui { online[id] = v }
    fun incUnread(id: String) = ui { unread[id] = (unread[id] ?: 0) + 1 }
    fun clearUnread(id: String) = ui { unread.remove(id) }

    // ---------- Сообщения ----------
    fun hasMessage(id: String) = messages.toList().any { it.id == id }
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
        save()
    }

    fun setSig(id: String, sig: String) = ui { modify(id) { it.copy(sig = sig) } }
    fun message(id: String): ChatMessage? = messages.toList().firstOrNull { it.id == id }

    fun addMessage(m: ChatMessage) = ui {
        if (messages.none { it.id == m.id }) { messages.add(m); save() }
    }

    private fun modify(id: String, f: (ChatMessage) -> ChatMessage) {
        val i = messages.indexOfFirst { it.id == id }
        if (i >= 0) { messages[i] = f(messages[i]); save() }
    }

    fun updateStatus(id: String, status: Int) = ui {
        val i = messages.indexOfFirst { it.id == id }
        if (i >= 0 && messages[i].status < status) { messages[i] = messages[i].copy(status = status); save() }
    }

    fun markRead(ids: Collection<String>) = ui {
        val set = ids.toSet()
        var changed = false
        for (i in messages.indices) {
            if (messages[i].id in set && messages[i].status < MsgStatus.READ) {
                messages[i] = messages[i].copy(status = MsgStatus.READ); changed = true
            }
        }
        if (changed) save()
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
        val all = messages.toList()
        return ids.mapNotNull { id -> all.firstOrNull { it.id == id && it.peerId == chatId } }
    }
    fun isPinned(chatId: String, msgId: String) = pins[chatId]?.contains(msgId) == true
    fun setPinned(chatId: String, msgId: String, on: Boolean) = ui {
        val cur = pins[chatId].orEmpty() - msgId
        val next = if (on) (cur + msgId).takeLast(100) else cur
        if (next.isEmpty()) pins.remove(chatId) else pins[chatId] = next
        save()
    }
    fun clearPins(chatId: String) = ui { pins.remove(chatId); save() }

    fun deleteMessage(id: String) = ui {
        pins.keys.toList().forEach { c -> pins[c]?.let { l -> if (id in l) { val n = l - id; if (n.isEmpty()) pins.remove(c) else pins[c] = n } } }
        bury(id)
        messages.firstOrNull { it.id == id }?.file?.let { media(it).delete() }
        messages.removeAll { it.id == id }
        save()
    }

    private fun purgeExpired() {
        val now = System.currentTimeMillis()
        val dead = messages.filter { it.expiresAt in 1L..now }
        if (dead.isEmpty()) return
        dead.forEach { m -> m.file?.let { media(it).delete() } }
        val ids = dead.map { it.id }.toSet()
        ids.forEach { bury(it) }
        messages.removeAll { it.id in ids }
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
        emojis.add(CustomEmoji(code, file)); save()
    }
    fun importEmojiIfMissing(code: String, bytes: ByteArray) {
        if (emojis.toList().any { it.code == code }) return
        val f = saveMedia(bytes, "png")
        ui { if (emojis.none { it.code == code }) { emojis.add(CustomEmoji(code, f)); save() } }
    }
    fun removeEmoji(code: String) = ui { emojis.removeAll { it.code == code }; save() }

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
            if (added.isNotEmpty()) { emojis.addAll(added); save() }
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

    // ---------- «Хлам»: избранные эмодзи и стикеры под рукой ----------
    // favoriteEmoji хранит то же, что вставляется в текст: литеральный символ для обычных,
    // ":code:" для своих смайликов «Иллюзия» — так один список покрывает оба случая без путаницы.
    val favoriteEmoji = mutableStateListOf<String>()
    val favoriteStickers = mutableStateListOf<String>()   // имена файлов стикеров (как Sticker.file)

    fun isFavoriteEmoji(token: String) = token in favoriteEmoji
    fun toggleFavoriteEmoji(token: String) = ui {
        if (!favoriteEmoji.remove(token)) favoriteEmoji.add(token)
        saveTrash()
        save()
    }

    fun isFavoriteSticker(file: String) = file in favoriteStickers
    fun toggleFavoriteSticker(file: String) = ui {
        if (!favoriteStickers.remove(file)) favoriteStickers.add(file)
        saveTrash()
        save()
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
        saveTrash()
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
        saveTrash()
        save()
    }

    fun removeFromTrash(id: String) = ui {
        trash.firstOrNull { it.id == id }?.file?.let { media(it).delete() }
        trash.removeAll { it.id == id }
        saveTrash()
        save()
    }

    // ---------- Сохранение на диск ----------
    /** Дождаться, пока все отложенные записи попадут на диск (вызывать НЕ из главного потока). */
    fun flush() { writer.submit {}.get() }

    private fun save() {
        if (frozen) return
        val o = JSONObject().put("schema", 4)
        o.put("peers", JSONArray().apply {
            peers.forEach {
                put(JSONObject().put("id", it.id).put("name", it.name).put("host", it.host ?: "").put("port", it.port)
                    .put("ik", it.identityKey ?: "").put("ver", it.verified).put("dis", it.disappearSec).put("ct", it.contact))
            }
        })
        o.put("messages", JSONArray().apply {
            messages.forEach { m ->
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
        o.put("pins", JSONObject().apply { pins.forEach { (chat, ids) -> if (ids.isNotEmpty()) put(chat, JSONArray(ids)) } })
        o.put("groups", JSONArray().apply {
            groups.forEach { g ->
                put(JSONObject().put("id", g.id).put("name", g.name).put("owner", g.owner)
                    .put("members", JSONArray(g.members)).put("dis", g.disappearSec).put("left", g.left))
            }
        })
        o.put("folders", JSONArray().apply {
            folders.forEach { fo ->
                put(JSONObject().put("id", fo.id).put("name", fo.name).put("icon", fo.icon).put("chats", JSONArray(fo.chatIds)))
            }
        })
        o.put("tomb", JSONArray(synchronized(tombstones) { tombstones.toList() }))
        o.put("emojis", JSONArray().apply { emojis.forEach { put(JSONObject().put("code", it.code).put("file", it.file)) } })
        o.put("packs", JSONArray().apply {
            packs.forEach { p ->
                put(JSONObject().put("id", p.id).put("name", p.name).put("stickers", JSONArray().apply {
                    p.stickers.forEach { s -> put(JSONObject().put("id", s.id).put("file", s.file)) }
                }))
            }
        })
        o.put("favEmoji", JSONArray(favoriteEmoji))
        o.put("favStickers", JSONArray(favoriteStickers))
        o.put("trash", trashJsonArray())
        val text = o.toString()
        val trashText = trashJsonString()
        writer.execute {
            if (frozen) return@execute
            writeAtomically(trashFile, trashText)
            writeAtomically(dbFile, text)
        }
    }

    private fun trashJsonArray() = JSONArray().apply {
        trash.forEach { ti ->
            put(JSONObject().put("id", ti.id).put("kind", ti.kind.name).put("text", ti.text)
                .put("file", ti.file ?: "").put("fname", ti.fileName ?: "").put("ts", ti.ts).put("src", ti.sourceName ?: ""))
        }
    }

    private fun trashJsonString(): String = JSONObject()
        .put("favEmoji", JSONArray(favoriteEmoji))
        .put("favStickers", JSONArray(favoriteStickers))
        .put("trash", trashJsonArray())
        .toString()

    private fun saveTrash() {
        if (frozen) return
        val trashText = trashJsonString()
        writer.execute {
            if (frozen) return@execute
            writeAtomically(trashFile, trashText)
        }
    }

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
            favoriteEmoji.addAll(o.optJSONArray("favEmoji").strings())
        }
        runCatching {
            favoriteStickers.clear()
            favoriteStickers.addAll(o.optJSONArray("favStickers").strings())
        }
        runCatching {
            trash.clear()
            o.optJSONArray("trash").objects().forEach { ti ->
                runCatching {
                    val id = ti.optString("id").ifEmpty { UUID.randomUUID().toString() }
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

    private fun load() {
        val o = readJsonSafely(dbFile)
        if (o != null) {
            runCatching {
                o.optJSONArray("peers").objects().forEach {
                    runCatching {
                        peers.add(Peer(it.getString("id"), it.optString("name", "?"), it.optString("host").ifEmpty { null },
                            it.optInt("port", 47474), it.optString("ik").ifEmpty { null }, it.optBoolean("ver"), it.optInt("dis"),
                            it.optBoolean("ct", true)))
                    }
                }
            }
            runCatching {
                o.optJSONArray("messages").objects().forEach {
                    runCatching {
                        val r = it.optJSONObject("reacts")
                        val reacts = HashMap<String, String>()
                        r?.keys()?.forEach { k -> reacts[k] = r.optString(k) }
                        messages.add(ChatMessage(
                            it.getString("id"), it.getString("peer"), it.optBoolean("out"),
                            runCatching { MsgKind.valueOf(it.optString("kind", "TEXT")) }.getOrDefault(MsgKind.TEXT),
                            it.optString("text"), it.optString("file").ifEmpty { null }, it.optLong("ts"), it.optInt("st"),
                            it.optString("fname").ifEmpty { null }, it.optString("reply").ifEmpty { null },
                            reacts, it.optBoolean("edited"), it.optLong("exp"),
                            it.optString("sender").ifEmpty { null }, it.optJSONArray("pto").strings(),
                            it.optString("sig").ifEmpty { null }, it.optInt("ttl"), it.optString("otext").ifEmpty { null },
                            it.optJSONArray("ehist").objects().mapNotNull { h -> runCatching { h.getString("text") to h.optLong("at") }.getOrNull() },
                            it.optString("fwd").ifEmpty { null }
                        ))
                    }
                }
            }
            runCatching {
                o.optJSONObject("pins")?.let { po -> po.keys().forEach { chat -> pins[chat] = po.optJSONArray(chat).strings() } }
            }
            runCatching {
                o.optJSONArray("groups").objects().forEach { g ->
                    runCatching {
                        groups.add(Group(g.getString("id"), g.optString("name"), g.optString("owner"),
                            g.optJSONArray("members").strings(), g.optInt("dis"), g.optBoolean("left")))
                    }
                }
            }
            runCatching {
                o.optJSONArray("folders").objects().forEach { fo ->
                    runCatching {
                        folders.add(ChatFolder(fo.getString("id"), fo.optString("name"), fo.optString("icon", "\ud83d\udcc1"),
                            fo.optJSONArray("chats").strings()))
                    }
                }
            }
            runCatching { tombstones.addAll(o.optJSONArray("tomb").strings()) }
            runCatching {
                o.optJSONArray("emojis").objects().forEach {
                    runCatching { emojis.add(CustomEmoji(it.getString("code"), it.getString("file"))) }
                }
            }
            runCatching {
                o.optJSONArray("packs").objects().forEach { p ->
                    runCatching {
                        packs.add(StickerPack(p.getString("id"), p.optString("name"),
                            p.optJSONArray("stickers").objects().mapNotNull { s ->
                                runCatching { Sticker(s.getString("id"), s.getString("file")) }.getOrNull()
                            }))
                    }
                }
            }
            loadTrashFromJson(o)
        }
        // Если есть отдельный файл trash.json и в нём непустые данные (или основной data.json не загрузился/потерял поля),
        // подгружаем/дополняем «Хлам» из него, а при первом обновлении создаём trash.json из data.json.
        val separate = readJsonSafely(trashFile)
        if (separate != null) {
            if (trash.isEmpty() && favoriteEmoji.isEmpty() && favoriteStickers.isEmpty()) {
                loadTrashFromJson(separate)
            } else {
                // Отдельный файл свежее — объединяем без дублей, чтобы ничего не пропало после вылета
                val existingTrashIds = trash.mapTo(HashSet()) { it.id }
                separate.optJSONArray("trash").objects().forEach { ti ->
                    runCatching {
                        val id = ti.optString("id")
                        if (id.isNotEmpty() && id !in existingTrashIds) {
                            trash.add(TrashItem(
                                id,
                                runCatching { MsgKind.valueOf(ti.optString("kind", "TEXT")) }.getOrDefault(MsgKind.TEXT),
                                ti.optString("text"),
                                ti.optString("file").ifEmpty { null },
                                ti.optString("fname").ifEmpty { null },
                                ti.optLong("ts", 0L),
                                ti.optString("src").ifEmpty { null }
                            ))
                            existingTrashIds.add(id)
                        }
                    }
                }
                separate.optJSONArray("favEmoji").strings().forEach { if (it !in favoriteEmoji) favoriteEmoji.add(it) }
                separate.optJSONArray("favStickers").strings().forEach { if (it !in favoriteStickers) favoriteStickers.add(it) }
            }
        } else if (trash.isNotEmpty() || favoriteEmoji.isNotEmpty() || favoriteStickers.isNotEmpty()) {
            writeAtomically(trashFile, trashJsonString())
        }
    }
}
