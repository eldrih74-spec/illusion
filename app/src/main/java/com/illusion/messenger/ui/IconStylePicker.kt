package com.illusion.messenger.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.illusion.messenger.IllusionApp
import com.illusion.messenger.i18n.LocalStrings
import com.illusion.messenger.theme.LocalAppTheme
import com.illusion.messenger.theme.TitleIdleAnim
import com.illusion.messenger.ui.icons.Ic
import com.illusion.messenger.ui.icons.IconStyle

private val PREVIEW = listOf("ChatBubble", "People", "Settings", "PhotoCamera", "Send")

/** Пункт «Стиль значков»: нижняя шторка с шестью стилями, у каждого — живое превью пяти значков. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IconStyleItem() {
    val s = LocalStrings.current
    val t = LocalAppTheme.current
    var open by remember { mutableStateOf(false) }
    SettingsItem(Ic.Palette, s["icon_style"], s["icon_style_" + Ic.style.key]) { open = true }

    if (open) {
        var choice by remember { mutableStateOf(Ic.style) }
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { open = false },
            sheetState = sheetState,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            containerColor = Color(t.background),
            dragHandle = { BottomSheetDefaults.DragHandle(color = Color(t.secondary).copy(alpha = 0.4f)) }
        ) {
            Column(
                Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    s["icon_style"],
                    color = Color(t.text),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(bottom = 6.dp)
                )
                IconStyle.entries.forEach { st ->
                    val sel = choice == st
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                            .background(if (sel) Color(t.accent).copy(alpha = 0.12f) else Color(t.bubbleIn).copy(alpha = 0.45f))
                            .clickable { choice = st }.padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = sel, onClick = { choice = st })
                        Column(Modifier.weight(1f)) {
                            Text(s["icon_style_" + st.key], color = Color(t.text), fontSize = 15.sp, fontWeight = FontWeight.Medium)
                            Spacer(Modifier.size(4.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                PREVIEW.forEach { n ->
                                    Icon(Ic.of(n, st, emphasized = n == "Send"), null, tint = Color(t.accent), modifier = Modifier.size(22.dp))
                                }
                            }
                        }
                        Spacer(Modifier.width(4.dp))
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TextButton(onClick = { open = false }, modifier = Modifier.weight(1f)) {
                        Text(s["cancel"], color = Color(t.secondary))
                    }
                    Button(
                        onClick = { Ic.style = choice; open = false },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(t.accent))
                    ) {
                        Text(s["save"], color = Color.White)
                    }
                }
            }
        }
    }
}

/** Пункт «Анимация "Иллюзии"»: нижняя шторка выбора анимации ожидания на главном экране с живым превью. */
@OptIn(ExperimentalMaterial3Api::class)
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
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { open = false },
            sheetState = sheetState,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            containerColor = Color(t.background),
            dragHandle = { BottomSheetDefaults.DragHandle(color = Color(t.secondary).copy(alpha = 0.4f)) }
        ) {
            Column(
                Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    s["title_anim"],
                    color = Color(t.text),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(s["title_anim_hint"], color = Color(t.secondary), fontSize = 12.sp)
                Spacer(Modifier.height(2.dp))
                Column(
                    Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TitleIdleAnim.entries.forEach { anim ->
                        val sel = choice == anim
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                                .background(if (sel) Color(t.accent).copy(alpha = 0.12f) else Color(t.bubbleIn).copy(alpha = 0.45f))
                                .clickable { choice = anim }.padding(horizontal = 8.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = sel, onClick = { choice = anim })
                            Column(Modifier.weight(1f)) {
                                Text(s["title_anim_" + anim.key], color = Color(t.text), fontSize = 14.sp, fontWeight = FontWeight.Medium)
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
                Spacer(Modifier.height(6.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TextButton(onClick = { open = false }, modifier = Modifier.weight(1f)) {
                        Text(s["cancel"], color = Color(t.secondary))
                    }
                    Button(
                        onClick = { app.themes.updateTitleIdleAnim(choice); open = false },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(t.accent))
                    ) {
                        Text(s["save"], color = Color.White)
                    }
                }
            }
        }
    }
}
