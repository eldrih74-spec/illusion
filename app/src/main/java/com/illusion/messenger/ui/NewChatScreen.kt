package com.illusion.messenger.ui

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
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

    fun connect(h: String, p: Int) {
        connecting = true; error = null
        node.connectTo(h.trim(), p) { id ->
            connecting = false
            if (id != null) nav.replace(Screen.Chat(id)) else error = s["connect_failed"]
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
                                Icon(Icons.Filled.ContentCopy, null, tint = Color(t.secondary))
                            }
                        }
                    }
                    Text("ID: ${app.store.myId.take(8)} · ${app.store.myName}", color = Color(t.secondary), fontSize = 13.sp)
                }
            }
            item {
                SectionHeader(s["connect_by_ip"])
                Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(host, { host = it }, label = { Text(s["ip_address"]) }, singleLine = true,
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
