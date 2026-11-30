package com.illusion.messenger.ui

import com.illusion.messenger.ui.icons.Ic
import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.illusion.messenger.IllusionApp
import com.illusion.messenger.i18n.LocalStrings
import com.illusion.messenger.theme.LocalAppTheme

/** Раздел «Без интернета» на экране нового чата: Wi‑Fi Direct и Bluetooth. */
@SuppressLint("MissingPermission")
@Composable
fun OfflineSection(nav: Nav) {
    val app = IllusionApp.instance
    val wd = app.wifiDirect
    val node = app.node
    val s = LocalStrings.current
    val t = LocalAppTheme.current
    val ctx = LocalContext.current
    var btBusy by remember { mutableStateOf<String?>(null) }
    var btRefresh by remember { mutableIntStateOf(0) }

    // ---- разрешения
    val wdPerms = if (Build.VERSION.SDK_INT >= 33) arrayOf(Manifest.permission.NEARBY_WIFI_DEVICES)
                  else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
    val wdLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        if (res.values.all { it }) wd.discover() else toast(ctx, s["perm_needed"])
    }
    val btLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) { node.startBluetooth(); btRefresh++ } else toast(ctx, s["perm_needed"])
    }
    val btEnable = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == android.app.Activity.RESULT_OK) {
            node.startBluetooth(); btRefresh++
        }
    }
    fun granted(p: String) = ContextCompat.checkSelfPermission(ctx, p) == PackageManager.PERMISSION_GRANTED

    LaunchedEffect(wd.connectedPeer) {
        wd.connectedPeer?.let { id ->
            wd.connectedPeer = null
            if (nav.top == Screen.NewChat) nav.replace(Screen.Chat(id))
        }
    }

    SectionHeader(s["offline_mode"] + " — " + s["no_internet"])
    Text(s["offline_hint"], color = Color(t.secondary), fontSize = 13.sp, modifier = Modifier.padding(horizontal = 16.dp))

    // ================= Wi‑Fi Direct =================
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Ic.WifiTethering, null, tint = Color(t.accent))
        Spacer(Modifier.width(10.dp))
        Text("Wi‑Fi Direct", fontWeight = FontWeight.SemiBold, color = Color(t.text), modifier = Modifier.weight(1f))
        if (wd.searching) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
    }
    if (!wd.supported) {
        Text(s["not_supported"], color = Color(t.secondary), modifier = Modifier.padding(horizontal = 16.dp))
    } else {
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {
                if (wdPerms.all { granted(it) }) wd.discover() else wdLauncher.launch(wdPerms)
            }) { Text(s["wd_search"]) }
            if (wd.status == "wd_connected" || wd.status == "wd_owner") TextButton(onClick = { wd.disconnect() }) { Text(s["wd_disconnect"]) }
        }
        if (wd.status.isNotEmpty()) Text(s[wd.status], color = Color(t.accent), fontSize = 13.sp, modifier = Modifier.padding(horizontal = 16.dp))
        if (!wd.enabled) Text(s["wifi_off"], color = Color(0xFFE53935), fontSize = 13.sp, modifier = Modifier.padding(horizontal = 16.dp))
        wd.devices.distinctBy { it.deviceAddress }.forEach { d ->
            Row(
                Modifier.fillMaxWidth().clickable { wd.connect(d) }.padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Avatar(d.deviceName.ifBlank { "?" }, d.deviceAddress, 40.dp)
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(d.deviceName.ifBlank { d.deviceAddress }, color = Color(t.text))
                    Text(d.deviceAddress, color = Color(t.secondary), fontSize = 12.sp)
                }
            }
        }
    }

    // ================= Bluetooth =================
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Ic.Bluetooth, null, tint = Color(t.accent))
        Spacer(Modifier.width(10.dp))
        Text("Bluetooth", fontWeight = FontWeight.SemiBold, color = Color(t.text), modifier = Modifier.weight(1f))
    }
    val adapter = node.btAdapter()
    when {
        adapter == null -> Text(s["not_supported"], color = Color(t.secondary), modifier = Modifier.padding(horizontal = 16.dp))
        !node.btAllowed() -> OutlinedButton(onClick = {
            if (Build.VERSION.SDK_INT >= 31) btLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
        }, modifier = Modifier.padding(horizontal = 16.dp)) { Text(s["bt_allow"]) }
        !runCatching { adapter.isEnabled }.getOrDefault(false) -> OutlinedButton(onClick = {
            runCatching { btEnable.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)) }
        }, modifier = Modifier.padding(horizontal = 16.dp)) { Text(s["bt_enable"]) }
        else -> {
            val bonded = remember(btRefresh) { runCatching { adapter.bondedDevices?.toList() ?: emptyList() }.getOrDefault(emptyList()) }
            Text(s["bt_hint"], color = Color(t.secondary), fontSize = 13.sp, modifier = Modifier.padding(horizontal = 16.dp))
            Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { runCatching { ctx.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) } }) { Text(s["bt_pair"]) }
                TextButton(onClick = { btRefresh++; node.startBluetooth() }) { Text(s["refresh"]) }
            }
            bonded.forEach { d ->
                val mac = d.address
                val name = runCatching { d.name }.getOrNull() ?: mac
                Row(
                    Modifier.fillMaxWidth().clickable(enabled = btBusy == null) {
                        btBusy = mac
                        node.connectBluetooth(mac) { id ->
                            btBusy = null
                            if (id != null) {
                                if (nav.top == Screen.NewChat) nav.replace(Screen.Chat(id))
                            } else toast(ctx, s["bt_failed"])
                        }
                    }.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Avatar(name, mac, 40.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(name, color = Color(t.text))
                        Text(mac, color = Color(t.secondary), fontSize = 12.sp)
                    }
                    if (btBusy == mac) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                }
            }
        }
    }
}
