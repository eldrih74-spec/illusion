package com.illusion.messenger.data

enum class MsgKind { TEXT, VOICE, VIDEO, STICKER, PHOTO, FILE, CALL }

object MsgStatus {
    const val PENDING = 0    // 🕓 ждёт отправки
    const val SENT = 1       // ✓  ушло
    const val DELIVERED = 2  // ✓✓ доставлено (серые)
    const val READ = 3       // ✓✓ прочитано (цвет акцента)
}

data class Peer(
    val id: String,
    val name: String,
    val host: String?,
    val port: Int,
    val identityKey: String? = null,   // постоянный публичный ключ (TOFU)
    val verified: Boolean = false,     // пользователь сверил код безопасности
    val disappearSec: Int = 0,         // таймер исчезающих сообщений, 0 = выкл.
    val contact: Boolean = true        // false — знаком только по группе (не показывается в списке чатов)
)

/** Группа. id начинается с "g:". Сообщения группы хранятся с peerId = id группы. */
data class Group(
    val id: String,
    val name: String,
    val owner: String,
    val members: List<String>,         // включая меня
    val disappearSec: Int = 0,
    val left: Boolean = false          // я вышел / меня удалили
)

/** Папка чатов (как «Личные»/«Работа» в Telegram) — набор id чатов (личных и групповых), которые в неё включены. */
data class ChatFolder(val id: String, val name: String, val icon: String = "\ud83d\udcc1", val chatIds: List<String> = emptyList())

data class ChatMessage(
    val id: String,
    val peerId: String,
    val outgoing: Boolean,
    val kind: MsgKind,
    val text: String,
    val file: String?,
    val ts: Long,
    val status: Int,
    val fileName: String? = null,
    val replyTo: String? = null,
    val reactions: Map<String, String> = emptyMap(),  // userId -> эмодзи
    val edited: Boolean = false,
    val expiresAt: Long = 0L,                         // 0 = не исчезает
    val sender: String? = null,                       // автор входящего сообщения в группе
    val pendingTo: List<String> = emptyList(),        // кому из группы ещё не доставлено (я автор или пересыльщик)
    val sig: String? = null,                          // подпись автора (группы, 1.3+) — защищает от подделки при пересылке
    val ttlSec: Int = 0,                              // исходный таймер исчезновения (входит в подпись)
    val origText: String? = null,                     // исходный текст, если сообщение отредактировано
    val editHistory: List<Pair<String, Long>> = emptyList(), // история правок: (предыдущий текст, когда заменён), от старых к новым, origText = первая запись
    val fwdFrom: String? = null                       // «Переслано от …» — имя автора оригинала
)

data class CustomEmoji(val code: String, val file: String)
data class Sticker(val id: String, val file: String)
data class StickerPack(val id: String, val name: String, val stickers: List<Sticker>)
/** Весь набор стикеров, присланный отправителем вместе с сообщением (см. Store.receivedPacks). */
data class ReceivedStickerPack(val name: String, val files: List<String>)

/** Зарезервированный id папки «Хлам» — локальное хранилище, никогда не совпадает с id собеседника (UUID) или группы ("g:..."). */
const val TRASH_ID = "trash"

/** Что-то пересланное себе в «Хлам»: медиафайл или текст из любого чата. Хранится только на этом телефоне, никуда не отправляется. */
data class TrashItem(
    val id: String,
    val kind: MsgKind,
    val text: String,
    val file: String?,
    val fileName: String? = null,
    val ts: Long,
    val sourceName: String? = null   // откуда переслано — для подписи в «Хламе»
)
