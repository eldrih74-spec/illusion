package com.illusion.messenger.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.illusion.messenger.IllusionApp
import com.illusion.messenger.i18n.LocalStrings
import com.illusion.messenger.theme.LocalAppTheme
import com.illusion.messenger.theme.TitleIdleAnim
import com.illusion.messenger.ui.icons.Ic
import com.illusion.messenger.ui.icons.IconStyle

private val PREVIEW = listOf("ChatBubble", "People", "Settings", "PhotoCamera", "Send")

/** Пункт «Стиль значков»: окно с шестью стилями, у каждого — живое превью пяти значков. */
@Composable
fun IconStyleItem() {
    val s = LocalStrings.current
    val t = LocalAppTheme.current
    var open by remember { mutableStateOf(false) }
    SettingsItem(Ic.Palette, s["icon_style"], s["icon_style_" + Ic.style.key]) { open = true }

    if (open) {
        var choice by remember { mutableStateOf(Ic.style) }
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(s["icon_style"]) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconStyle.entries.forEach { st ->
                        val sel = choice == st
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                                .background(if (sel) Color(t.accent).copy(alpha = 0.10f) else Color.Transparent)
                                .clickable { choice = st }.padding(horizontal = 6.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = sel, onClick = { choice = st })
                            Column(Modifier.weight(1f)) {
                                Text(s["icon_style_" + st.key], color = Color(t.text), fontSize = 15.sp)
                                Spacer(Modifier.size(4.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    PREVIEW.forEach { n ->
                                        Icon(Ic.of(n, st, emphasized = n == "Send"), null, tint = Color(t.accent), modifier = Modifier.size(24.dp))
                                    }
                                }
                            }
                            Spacer(Modifier.width(4.dp))
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { Ic.style = choice; open = false }) { Text(s["save"]) } },
            dismissButton = { TextButton(onClick = { open = false }) { Text(s["cancel"]) } }
        )
    }
}

/** Пункт «Анимация "Иллюзии"»: диалог выбора анимации ожидания на главном экране с живым превью. */
@Composable
fun TitleIdleAnimItem() {
    val app = IllusionApp.instance
    val s = LocalStrings.current
    val t = LocalAppTheme.current
    var open by remember { mutableStateOf(false) }
    val current = app.themes.titleIdleAnim
    SettingsItem(Ic.Movie, s["title_anim"], s["title_anim_" + current.key]) { open = true }

    if (open) {
        var choice by remember { mutableStateOf(current) }
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(s["title_anim"]) },
            text = {
                Column(
                    Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(s["title_anim_hint"], color = Color(t.secondary), fontSize = 12.sp)
                    Spacer(Modifier.size(2.dp))
                    TitleIdleAnim.entries.forEach { anim ->
                        val sel = choice == anim
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                                .background(if (sel) Color(t.accent).copy(alpha = 0.10f) else Color.Transparent)
                                .clickable { choice = anim }.padding(horizontal = 6.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = sel, onClick = { choice = anim })
                            Column(Modifier.weight(1f)) {
                                Text(s["title_anim_" + anim.key], color = Color(t.text), fontSize = 14.sp)
                                Spacer(Modifier.size(4.dp))
                                Box(
                                    Modifier.fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color(t.primary))
                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    IllusionAppear(
                                        text = s["app_name"],
                                        modifier = Modifier.fillMaxWidth(),
                                        idleAnim = anim,
                                        skipEntrance = true,
                                        fontSize = 15.sp
                                    )
                                }
                            }
                            Spacer(Modifier.width(4.dp))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { app.themes.updateTitleIdleAnim(choice); open = false }) { Text(s["save"]) }
            },
            dismissButton = { TextButton(onClick = { open = false }) { Text(s["cancel"]) } }
        )
    }
}
