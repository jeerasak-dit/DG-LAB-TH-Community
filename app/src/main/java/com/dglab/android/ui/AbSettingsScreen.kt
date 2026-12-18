@file:OptIn(ExperimentalMaterial3Api::class)

package com.dglab.android.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dglab.android.MainViewModel
import com.dglab.android.core.ChannelSettings
import com.dglab.android.ui.theme.CrimsonStop
import com.dglab.android.ui.theme.LocalIsEnglish
import com.dglab.android.ui.theme.tr

@Composable
fun AbSettingsScreen(vm: MainViewModel) {
    var channel by remember { mutableIntStateOf(0) }
    val sA by vm.abSettingsA.collectAsState()
    val sB by vm.abSettingsB.collectAsState()
    val waves by vm.waves.collectAsState()
    val s = if (channel == 0) sA else sB
    fun save(next: ChannelSettings) = vm.updateAbSettings(channel, next)

    var showOverrideWavePicker by remember { mutableStateOf(false) }

    if (showOverrideWavePicker) {
        WavePickerDialog(
            title = tr("เลือกคลื่นทับชั่วคราว (Override Wave)", "Select Override Wave"),
            waves = waves,
            selectedName = s.overrideWave?.name,
            onSelect = { _, w -> save(s.copy(overrideWave = w)) },
            onDismiss = { showOverrideWavePicker = false }
        )
    }

    val loadJsonLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.loadAbSettingsJsonFromUri(uri, channel)
    }
    val saveJsonLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) vm.saveAbSettingsJsonToUri(uri)
    }

    val secUnit = tr("วิ", "s")
    val onWord = tr("เปิด", "ON")
    val offWord = tr("ปิด", "OFF")

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        MinimalCard {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    FilterChip(selected = channel == 0, onClick = { channel = 0 }, label = { Text(tr("ช่อง A", "CH A")) }, shape = RoundedCornerShape(20.dp))
                    FilterChip(selected = channel == 1, onClick = { channel = 1 }, label = { Text(tr("ช่อง B", "CH B")) }, shape = RoundedCornerShape(20.dp))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFF15803D).copy(alpha = 0.22f),
                        border = BorderStroke(1.dp, Color(0xFF22C55E).copy(alpha = 0.5f))
                    ) {
                        Text(
                            "Auto-Save ✓",
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF4ADE80),
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                TextButton(onClick = { vm.resetAbDefaults() }) { Text(tr("คืนค่าเดิม", "Reset"), fontSize = 12.sp) }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { loadJsonLauncher.launch(arrayOf("application/json", "*/*")) },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Rounded.FolderOpen, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(tr("โหลด JSON", "Load JSON"), fontSize = 12.5.sp)
                }
                OutlinedButton(
                    onClick = { saveJsonLauncher.launch("settings.json") },
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Rounded.Save, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(tr("บันทึก", "Save"), fontSize = 12.5.sp)
                }
            }
        }

        // 1. Heat Limit & Adaptive (Full Unlocked)
        ExpandableCard(
            title = tr("1. ขีดจำกัดและการสะสม (Heat Limit)", "1. Limits & Heat Accumulation"),
            subtitle = "${if (s.mode == "complex") tr("แบบละเอียด", "Complex") else tr("แบบง่าย", "Simple")} • ${tr("สบาย", "Comfort")} ${s.comfort} / ${tr("สูงสุด", "Max")} ${s.absolute}${if (s.adaptive) " • Adaptive +${s.adaptiveMax}" else ""}",
            initiallyExpanded = true
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = s.mode == "simple", onClick = { save(s.copy(mode = "simple")) }, label = { Text(tr("แบบง่าย", "Simple"), fontSize = 12.sp) })
                FilterChip(selected = s.mode == "complex", onClick = { save(s.copy(mode = "complex")) }, label = { Text(tr("แบบละเอียด", "Complex"), fontSize = 12.sp) })
            }
            MinimalSlider(tr("ระดับสบาย (Comfort)", "Comfort Level"), "${s.comfort}", s.comfort.toFloat(), 1f..200f) {
                save(s.copy(comfort = it.toInt().coerceAtMost(s.absolute)))
            }
            MinimalSlider(tr("สูงสุดโปรไฟล์ (Absolute)", "Absolute Cap"), "${s.absolute}", s.absolute.toFloat(), 1f..200f) {
                save(s.copy(absolute = it.toInt().coerceAtLeast(s.comfort)))
            }
            if (s.mode == "complex") {
                MinimalSlider(tr("สะสมเต็มใน (heatUp)", "Heat Up Time"), "${s.heatUp} $secUnit", s.heatUp.toFloat(), 1f..120f) { save(s.copy(heatUp = it.toInt())) }
                MinimalSlider(tr("หน่วงก่อนคายความร้อน (heatDelay)", "Heat Delay"), "${s.heatDelay} $secUnit", s.heatDelay.toFloat(), 0f..60f) { save(s.copy(heatDelay = it.toInt())) }
                MinimalSlider(tr("คายความร้อนหมดใน (heatDown)", "Heat Down Time"), "${s.heatDown} $secUnit", s.heatDown.toFloat(), 1f..120f) { save(s.copy(heatDown = it.toInt())) }
                MinimalSlider(tr("จำกัดที่ระดับสบายต่ออีก (heatHold)", "Heat Hold Time"), "${s.heatHold} $secUnit", s.heatHold.toFloat(), 1f..180f) { save(s.copy(heatHold = it.toInt())) }
            }
            HorizontalDivider()
            MinimalSwitchRow(tr("ปรับขีดจำกัดอัตโนมัติ (Adaptive)", "Adaptive Limit"), checked = s.adaptive) { save(s.copy(adaptive = it)) }
            if (s.adaptive) {
                Text(tr("ขอบเขต Adaptive", "Adaptive Scope"), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(1 to tr("สบาย", "Comfort"), 2 to tr("สูงสุด", "Max"), 3 to tr("ทั้งคู่", "Both")).forEach { (sc, lbl) ->
                        FilterChip(selected = s.adaptiveScope == sc, onClick = { save(s.copy(adaptiveScope = sc)) }, label = { Text(lbl, fontSize = 11.5.sp) })
                    }
                }
                MinimalSlider(tr("เพิ่มเพดานสูงสุด (adaptiveMax)", "Adaptive Max Bonus"), "+${s.adaptiveMax}", s.adaptiveMax.toFloat(), 1f..100f) {
                    save(s.copy(adaptiveMax = it.toInt()))
                }
                MinimalSlider(tr("เวลาไต่ขึ้น (adaptiveUp)", "Adaptive Up Time"), "${s.adaptiveUp} $secUnit", s.adaptiveUp.toFloat(), 1f..180f) {
                    save(s.copy(adaptiveUp = it.toInt()))
                }
                MinimalSlider(tr("เวลาลดลง (adaptiveDown)", "Adaptive Down Time"), "${s.adaptiveDown} $secUnit", s.adaptiveDown.toFloat(), 1f..180f) {
                    save(s.copy(adaptiveDown = it.toInt()))
                }
            }
        }

        // 2. Warmup & Cooldown (Full Unlocked)
        ExpandableCard(
            title = tr("2. อุ่นและลดระดับพัลส์ (Warmup / Cooldown)", "2. Pulse Warmup / Cooldown"),
            subtitle = "${tr("อุ่น", "Warmup")}: ${if (s.warmup) onWord else offWord} • ${tr("ลดสเกล", "Cooldown")}: ${if (s.cooldown) onWord else offWord}",
            accentColor = MaterialTheme.colorScheme.secondary
        ) {
            Text(
                tr("แนะนำปิดทั้ง 2 ตัวเมื่อใช้ Funscript หรือโหมดลำดับที่มีช่วงพัก ≥ 10 วิ", "Recommended OFF for Funscript or sequences with pauses ≥ 10s"),
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            MinimalSwitchRow(tr("อุ่นพัลส์ (Warmup)", "Warmup"), checked = s.warmup) { save(s.copy(warmup = it)) }
            if (s.warmup) {
                MinimalSlider(tr("เวลาอุ่นระดับต่ำ (warmLow)", "Warmup Low Time"), "${s.warmLow} $secUnit", s.warmLow.toFloat(), 1f..120f) {
                    val v = it.toInt()
                    save(s.copy(warmLow = v, warmHigh = s.warmHigh.coerceAtLeast(v)))
                }
                MinimalSlider(tr("เวลาอุ่นระดับสูง (warmHigh)", "Warmup High Time"), "${s.warmHigh} $secUnit", s.warmHigh.toFloat(), 1f..180f) {
                    save(s.copy(warmHigh = it.toInt().coerceAtLeast(s.warmLow)))
                }
            }
            HorizontalDivider()
            MinimalSwitchRow(tr("ลดสเกลเมื่อเงียบ (Cooldown)", "Cooldown on Silence"), checked = s.cooldown) { save(s.copy(cooldown = it)) }
            if (s.cooldown) {
                MinimalSlider(tr("หน่วงก่อนลดสเกล (coolDelay)", "Cooldown Delay"), "${s.coolDelay} $secUnit", s.coolDelay.toFloat(), 0f..120f) {
                    save(s.copy(coolDelay = it.toInt()))
                }
                MinimalSlider(tr("เวลาลดสเกลระดับต่ำ (coolLow)", "Cooldown Low Time"), "${s.coolLow} $secUnit", s.coolLow.toFloat(), 1f..180f) {
                    save(s.copy(coolLow = it.toInt()))
                }
                MinimalSlider(tr("เวลาลดสเกลระดับสูง (coolHigh)", "Cooldown High Time"), "${s.coolHigh} $secUnit", s.coolHigh.toFloat(), 1f..180f) {
                    save(s.copy(coolHigh = it.toInt()))
                }
            }
        }

        // 3. Auto Increase (Full Unlocked)
        ExpandableCard(
            title = tr("3. เพิ่มระดับอัตโนมัติ", "3. Auto Increase"),
            subtitle = if (s.auto) "$onWord (+1 / ${s.autoMinTime}–${s.autoMaxTime}s, max +${s.autoMax})" else offWord
        ) {
            MinimalSwitchRow(tr("เปิดเพิ่มระดับอัตโนมัติ", "Enable Auto Increase"), checked = s.auto) { save(s.copy(auto = it)) }
            if (s.auto) {
                MinimalSlider(tr("เพิ่มสูงสุด (autoMax)", "Max Bonus"), "+${s.autoMax}", s.autoMax.toFloat(), 1f..100f) { save(s.copy(autoMax = it.toInt())) }
                MinimalSwitchRow(tr("สุ่มช่วงเวลาเพิ่มระดับ (autoRandom)", "Random Interval"), checked = s.autoRandom) { save(s.copy(autoRandom = it)) }
                MinimalSlider(tr("ระยะเวลาต่ำสุดต่อ +1", "Min Interval per +1"), "${s.autoMinTime} $secUnit", s.autoMinTime.toFloat(), 1f..300f) {
                    val v = it.toInt()
                    save(s.copy(autoMinTime = v, autoMaxTime = s.autoMaxTime.coerceAtLeast(v)))
                }
                if (s.autoRandom) {
                    MinimalSlider(tr("ระยะเวลาสูงสุดต่อ +1", "Max Interval per +1"), "${s.autoMaxTime} $secUnit", s.autoMaxTime.toFloat(), 1f..300f) {
                        save(s.copy(autoMaxTime = it.toInt().coerceAtLeast(s.autoMinTime)))
                    }
                }
                MinimalSwitchRow(tr("คืนระดับเมื่อหยุดพัก (restore)", "Restore on Pause"), checked = s.restore) { save(s.copy(restore = it)) }
                if (s.restore) {
                    MinimalSlider(tr("เวลาคืนระดับเมื่อพัก (restoreTime)", "Restore Time"), "${s.restoreTime} $secUnit", s.restoreTime.toFloat(), 1f..300f) {
                        save(s.copy(restoreTime = it.toInt()))
                    }
                }
            }
        }

        // 4. Temporary Variation (Full Unlocked: classic/rhythm + curve + overrideWave + intervals/durations)
        ExpandableCard(
            title = tr("4. เปลี่ยนระดับชั่วคราว (Variation)", "4. Temporary Variation"),
            subtitle = if (s.variation) "$onWord (${if (s.variationMode == "rhythm") tr("จังหวะ", "Rhythm") else tr("คลาสสิก", "Classic")} • +${s.variationMin}..${s.variationMax})" else offWord
        ) {
            MinimalSwitchRow(tr("เปิดเปลี่ยนระดับชั่วคราว", "Enable Variation"), checked = s.variation) { save(s.copy(variation = it)) }
            if (s.variation) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = s.variationMode != "rhythm",
                        onClick = { save(s.copy(variationMode = "classic")) },
                        label = { Text(tr("คลาสสิก (Classic)", "Classic"), fontSize = 12.sp) }
                    )
                    FilterChip(
                        selected = s.variationMode == "rhythm",
                        onClick = { save(s.copy(variationMode = "rhythm")) },
                        label = { Text(tr("จังหวะ (Rhythm)", "Rhythm"), fontSize = 12.sp) }
                    )
                }
                MinimalSlider(tr("เพิ่มต่ำสุดชั่วคราว (variationMin)", "Min Variation"), "+${s.variationMin}", s.variationMin.toFloat(), 0f..50f) {
                    val v = it.toInt()
                    save(s.copy(variationMin = v, variationMax = s.variationMax.coerceAtLeast(v)))
                }
                MinimalSlider(tr("เพิ่มสูงสุดชั่วคราว (variationMax)", "Max Variation"), "+${s.variationMax}", s.variationMax.toFloat(), 1f..50f) {
                    val v = it.toInt()
                    save(s.copy(variationMax = v, variationMin = s.variationMin.coerceAtMost(v)))
                }
                MinimalSwitchRow(tr("สุ่มระยะห่าง (intervalRandom)", "Random Interval"), checked = s.intervalRandom) { save(s.copy(intervalRandom = it)) }
                MinimalSlider(tr("ระยะห่างต่ำสุด (intervalMin)", "Min Interval"), "${s.intervalMin} $secUnit", s.intervalMin.toFloat(), 5f..300f) {
                    val v = it.toInt()
                    save(s.copy(intervalMin = v, intervalMax = s.intervalMax.coerceAtLeast(v)))
                }
                if (s.intervalRandom) {
                    MinimalSlider(tr("ระยะห่างสูงสุด (intervalMax)", "Max Interval"), "${s.intervalMax} $secUnit", s.intervalMax.toFloat(), 5f..300f) {
                        save(s.copy(intervalMax = it.toInt().coerceAtLeast(s.intervalMin)))
                    }
                }
                MinimalSwitchRow(tr("สุ่มระยะเวลา (durationRandom)", "Random Duration"), checked = s.durationRandom) { save(s.copy(durationRandom = it)) }
                MinimalSlider(tr("ระยะเวลานานต่ำสุด", "Min Duration"), "${s.variationDurationMin} $secUnit", s.variationDurationMin.toFloat(), 5f..300f) {
                    val v = it.toInt()
                    save(s.copy(variationDurationMin = v, variationDurationMax = s.variationDurationMax.coerceAtLeast(v)))
                }
                if (s.durationRandom) {
                    MinimalSlider(tr("ระยะเวลานานสูงสุด", "Max Duration"), "${s.variationDurationMax} $secUnit", s.variationDurationMax.toFloat(), 5f..300f) {
                        save(s.copy(variationDurationMax = it.toInt().coerceAtLeast(s.variationDurationMin)))
                    }
                }
                if (s.variationMode == "rhythm") {
                    OutlinedTextField(
                        value = s.variationCurve,
                        onValueChange = { save(s.copy(variationCurve = it)) },
                        label = { Text(tr("เส้นโค้งจังหวะ (0–100 คั่นด้วย ,)", "Rhythm Curve (0–100 comma-separated)"), fontSize = 11.5.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(
                        onClick = { showOverrideWavePicker = true },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            "${tr("คลื่นทับชั่วคราว", "Override Wave")}: ${s.overrideWave?.displayName(LocalIsEnglish.current) ?: tr("ไม่ใช้", "None")}",
                            fontSize = 12.sp,
                            maxLines = 1
                        )
                    }
                    if (s.overrideWave != null) {
                        TextButton(onClick = { save(s.copy(overrideWave = null)) }) {
                            Text(tr("ล้าง", "Clear"), fontSize = 11.5.sp, color = CrimsonStop)
                        }
                    }
                }
            }
        }

        // 5. Channel Timers (Full Unlocked: Delay, Stop, Intermittent Work/Pause + Random)
        ExpandableCard(
            title = tr("5. เวลาของช่องนี้", "5. Channel Timers"),
            subtitle = "${tr("หน่วง", "Delay")}:${if (s.delay) "${s.delaySeconds}s" else offWord} • ${tr("หยุด", "Stop")}:${if (s.stopTimer) "${s.stopSeconds}s" else offWord} • ${tr("สลับพัก", "Interval")}:${if (s.intermittent) onWord else offWord}"
        ) {
            MinimalSwitchRow(tr("หน่วงเวลาก่อนเริ่ม (delay)", "Start Delay"), checked = s.delay) { save(s.copy(delay = it)) }
            if (s.delay) {
                MinimalSlider(tr("เวลาหน่วง (delaySeconds)", "Delay Seconds"), "${s.delaySeconds} $secUnit", s.delaySeconds.toFloat(), 1f..600f) {
                    save(s.copy(delaySeconds = it.toInt()))
                }
            }
            HorizontalDivider()
            MinimalSwitchRow(tr("หยุดช่องนี้ตามเวลา (stopTimer)", "Stop Timer"), checked = s.stopTimer) { save(s.copy(stopTimer = it)) }
            if (s.stopTimer) {
                MinimalSlider(tr("หยุดหลังเริ่ม (stopSeconds)", "Stop After"), "${s.stopSeconds} $secUnit", s.stopSeconds.toFloat(), 5f..3600f) {
                    save(s.copy(stopSeconds = it.toInt()))
                }
            }
            HorizontalDivider()
            MinimalSwitchRow(tr("เล่นสลับพัก (intermittent)", "Intermittent Work/Pause"), checked = s.intermittent) { save(s.copy(intermittent = it)) }
            if (s.intermittent) {
                MinimalSwitchRow(tr("สุ่มเวลาทำงาน (workRandom)", "Random Work Time"), checked = s.workRandom) { save(s.copy(workRandom = it)) }
                MinimalSlider(tr("เวลาทำงานต่ำสุด (workMin)", "Work Min"), "${s.workMin} $secUnit", s.workMin.toFloat(), 1f..300f) {
                    val v = it.toInt()
                    save(s.copy(workMin = v, workMax = s.workMax.coerceAtLeast(v)))
                }
                if (s.workRandom) {
                    MinimalSlider(tr("เวลาทำงานสูงสุด (workMax)", "Work Max"), "${s.workMax} $secUnit", s.workMax.toFloat(), 1f..300f) {
                        save(s.copy(workMax = it.toInt().coerceAtLeast(s.workMin)))
                    }
                }
                MinimalSwitchRow(tr("สุ่มเวลาพัก (pauseRandom)", "Random Pause Time"), checked = s.pauseRandom) { save(s.copy(pauseRandom = it)) }
                MinimalSlider(tr("เวลาพักต่ำสุด (pauseMin)", "Pause Min"), "${s.pauseMin} $secUnit", s.pauseMin.toFloat(), 1f..300f) {
                    val v = it.toInt()
                    save(s.copy(pauseMin = v, pauseMax = s.pauseMax.coerceAtLeast(v)))
                }
                if (s.pauseRandom) {
                    MinimalSlider(tr("เวลาพักสูงสุด (pauseMax)", "Pause Max"), "${s.pauseMax} $secUnit", s.pauseMax.toFloat(), 1f..300f) {
                        save(s.copy(pauseMax = it.toInt().coerceAtLeast(s.pauseMin)))
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}
