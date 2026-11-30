package com.illusion.messenger.ui

import com.illusion.messenger.ui.icons.Ic
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.illusion.messenger.IllusionApp
import com.illusion.messenger.i18n.LocalStrings
import com.illusion.messenger.p2p.P2PNode
import com.illusion.messenger.theme.LocalAppTheme

@Composable
fun NewChatScreen(nav: Nav) {
    val app = IllusionApp.instance
    val node = app.node
    val s = LocalStrings.current
    val t = LocalAppTheme.current
    val ctx = LocalContext.current
    var host by remember { mutableStateOf("") }
    var port by remember { mutableStateOf(P2PNode.PORT.toString()) }
    var connecting by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val addrs = remember { node.myAddresses() }

    val uuidRe = remember { Regex("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$") }

    fun relayHint(why: String): String = when {
        why.contains("connected to self") -> "Это ваш собственный ID. Вставьте ID собеседника."
        why.contains("not configured") -> "Укажите сервер-посредник: Настройки → Сеть."
        why.contains("offline") -> "Собеседник сейчас не в сети через интернет: у него закрыта «Иллюзия» или указан другой сервер-посредник."
        why.contains("timeout") -> "Посредник или собеседник не ответил вовремя. Попробуйте ещё раз."
        why.contains("HTTP") || why.contains("Unable to resolve", true) || why.contains("failed to connect", true) -> "Сервер-посредник недоступен. Проверьте адрес в Настройках → Сеть и интернет."
        why.contains("identity key changed") -> "Ключ собеседника сменился. Подтвердите его в чате."
        else -> ""
    }

    fun connect(h: String, p: Int) {
        val idIn = h.trim().removePrefix("illusion:")
        if (uuidRe.matches(idIn)) {
            connecting = true; error = null
            node.connectToId(idIn.lowercase()) { id ->
                connecting = false
                if (id != null) {
                    if (nav.top == Screen.NewChat) nav.replace(Screen.Chat(id))
                } else {
                    val why = node.lastConnectError ?: ""
                    error = listOf(s["connect_failed"], relayHint(why), why).filter { it.isNotBlank() }.joinToString("\n")
                }
            }
            return
        }
        // Допускаем ввод «192.168.1.5:47474», «[::1]:47474», лишние пробелы и «http://»
        var hh = h.trim().removePrefix("http://").removePrefix("https://").trimEnd('/')
        var pp = p
        val ipv6 = Regex("^\\[([^\\]]+)\\]:(\\d{1,5})$").find(hh)
        val m = ipv6 ?: Regex("^([^:]+):(\\d{1,5})$").find(hh)
        if (m != null) {
            val parsed = m.groupValues[2].toIntOrNull()
            if (parsed != null && parsed in 1..65535) { hh = m.groupValues[1]; pp = parsed }
        } else if (hh.startsWith("[") && hh.endsWith("]")) {
            hh = hh.substring(1, hh.length - 1)
        }
        connecting = true; error = null
        node.connectTo(hh, pp) { id ->
            connecting = false
            if (id != null) {
                if (nav.top == Screen.NewChat) nav.replace(Screen.Chat(id))
            } else {
                val why = node.lastConnectError ?: ""
                val hint = when {
                    why.contains("connected to self") -> "Это адрес этого же телефона. Введите IP другого устройства."
                    why.contains("ECONNREFUSED") || why.contains("refused", true) -> "Устройство найдено, но «Иллюзия» на нём не принимает подключения. Откройте приложение на втором телефоне."
                    why.contains("SocketTimeout") || why.contains("timed out", true) || why.contains("ETIMEDOUT") -> "Нет ответа. Телефоны в разных сетях, или роутер изолирует устройства (гостевая сеть)."
                    why.contains("EHOSTUNREACH") || why.contains("ENETUNREACH") || why.contains("unreachable", true) -> "Адрес недоступен из этой сети."
                    why.contains("old protocol") -> "На втором телефоне старая версия. Обновите её."
                    why.contains("identity key changed") -> "Ключ собеседника сменился. Подтвердите его в чате."
                    else -> ""
                }
                error = listOf(s["connect_failed"], hint, why).filter { it.isNotBlank() }.joinToString("\n")
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        TgTopBar(s["new_chat"], onBack = { nav.back() })
        LazyColumn(Modifier.fillMaxSize()) {
            item {
                SectionHeader(s["my_address"])
                Column(Modifier.padding(horizontal = 16.dp)) {
                    if (addrs.isEmpty()) Text(s["no_network"], color = Color(t.secondary))
                    addrs.forEach { a ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("$a:${P2PNode.PORT}", fontFamily = FontFamily.Monospace, fontSize = 17.sp,
                                color = Color(t.text), modifier = Modifier.weight(1f))
                            IconButton(onClick = { copyToClipboard(ctx, a); toast(ctx, s["copied"]) }) {
                                Icon(Ic.ContentCopy, null, tint = Color(t.secondary))
                            }
                        }
                    }
                    Text("ID: ${app.store.myId.take(8)} · ${app.store.myName}", color = Color(t.secondary), fontSize = 13.sp)
                    Spacer(Modifier.size(8.dp))
                    Text(s["my_id"], color = Color(t.secondary), fontSize = 13.sp)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(app.store.myId, fontFamily = FontFamily.Monospace, fontSize = 13.sp,
                            color = Color(t.text), modifier = Modifier.weight(1f))
                        IconButton(onClick = { copyToClipboard(ctx, app.store.myId); toast(ctx, s["copied"]) }) {
                            Icon(Ic.ContentCopy, null, tint = Color(t.secondary))
                        }
                    }
                    Text(
                        when (node.relay.status) {
                            "online" -> s["relay_online"]
                            "off" -> s["relay_off"]
                            "connecting" -> s["relay_connecting"]
                            else -> s["relay_error"] + " " + node.relay.status.removePrefix("error: ")
                        },
                        color = if (node.relay.status == "online") Color(0xFF4CAF50) else Color(t.secondary), fontSize = 13.sp
                    )
                    node.serverError?.let { Text("Приём подключений не работает: $it", color = Color(0xFFE53935), fontSize = 13.sp) }
                }
            }
            item {
                SectionHeader(s["connect_by_ip"])
                Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(s["id_or_ip_hint"], color = Color(t.secondary), fontSize = 13.sp)
                    OutlinedTextField(host, { host = it }, label = { Text(s["ip_or_id"]) }, singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
                    OutlinedTextField(port, { v -> port = v.filter { it.isDigit() }.take(5) }, label = { Text(s["port"]) },
                        singleLine = true, modifier = Modifier.fillMaxWidth(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                    Button(
                        onClick = { connect(host, port.toIntOrNull() ?: P2PNode.PORT) },
                        enabled = host.isNotBlank() && !connecting,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (connecting) { CircularProgressIndicator(Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp); Spacer(Modifier.width(8.dp)) }
                        Text(if (connecting) s["connecting"] else s["connect"])
                    }
                    error?.let { Text(it, color = Color(0xFFE53935)) }
                }
            }
            item { OfflineSection(nav) }
            item { SectionHeader(s["nearby"]) }
            if (node.nearby.isEmpty()) item {
                Text(s["nearby_empty"], color = Color(t.secondary), modifier = Modifier.padding(horizontal = 16.dp))
            }
            items(node.nearby, key = { it.id }) { np ->
                Row(
                    Modifier.fillMaxWidth().clickable(enabled = !connecting) { connect(np.host, np.port) }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Avatar(np.name, np.id, 46.dp, true)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(np.name, fontWeight = FontWeight.SemiBold, color = Color(t.text))
                        Text("${np.host}:${np.port}", color = Color(t.secondary), fontSize = 13.sp)
                    }
                }
            }
        }
    }
}
