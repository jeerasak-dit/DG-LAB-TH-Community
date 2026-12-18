@file:OptIn(ExperimentalMaterial3Api::class)

package com.dglab.android.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dglab.android.MainViewModel
import com.dglab.android.PlayMode
import com.dglab.android.core.AudioChannelConfig
import com.dglab.android.core.RangeProfile
import com.dglab.android.core.ScriptMapping
import com.dglab.android.formatMMSS
import com.dglab.android.ui.theme.*
import kotlin.math.roundToInt

@Composable
fun PlayScreen(
    vm: MainViewModel,
    onStartPhoneAudioSync: () -> Unit,
    onToggleFloating: () -> Unit
) {
    val ui by vm.ui.collectAsState()
    val waves by vm.waves.collectAsState()
    val seqA by vm.sequenceA.collectAsState()
    val seqB by vm.sequenceB.collectAsState()
    val phoneCapturing by vm.phoneAudio.isCapturing.collectAsState()
    val phoneMeters by vm.phoneAudio.meters.collectAsState()
    val floatingOn by vm.floatingRunning.collectAsState()
    val isEn = LocalIsEnglish.current

    val accentA = if (ui.darkMode) TealAccentBright else TealAccent
    val accentB = if (ui.darkMode) BlueChannelBBright else BlueChannelB

    val openSessionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.loadSessionJsonFromUri(uri)
    }
    val saveSessionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) vm.saveSessionJsonToUri(uri)
    }
    val openSequenceLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.loadSequenceJsonFromUri(uri)
    }
    val saveSequenceLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) vm.saveSequenceJsonToUri(uri)
    }
    val openFunscriptLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.loadFunscriptFromUri(uri)
    }
    val openAudioLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.loadAudioFileFromUri(uri)
    }

    var manualWavePickerFor by remember { mutableStateOf<Int?>(null) }
    var editingLimitFor by remember { mutableStateOf<Int?>(null) }

    manualWavePickerFor?.let { ch ->
        val curName = waves.getOrNull(if (ch == 0) ui.waveIndexA else ui.waveIndexB)?.name
        val chLbl = if (ch == 0) "A" else "B"
        WavePickerDialog(
            title = tr("เลือกคลื่นฐานช่อง $chLbl", "Select Base Wave CH $chLbl"),
            waves = waves,
            selectedName = curName,
            onSelect = { idx, _ -> if (ch == 0) vm.setWaveA(idx) else vm.setWaveB(idx) },
            onDismiss = { manualWavePickerFor = null }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 1. Hero Card
        MinimalCard {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            "${formatMMSS(ui.elapsedSec)} / ${formatMMSS(ui.remainingSec)}",
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (ui.paused) GoldText else MaterialTheme.colorScheme.onSurface
                        )
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFF15803D).copy(alpha = 0.22f),
                            border = BorderStroke(1.dp, Color(0xFF22C55E).copy(alpha = 0.5f))
                        ) {
                            Text(
                                tr("บันทึกอัตโนมัติ ✓", "Auto-Save ✓"),
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF4ADE80),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    val modeTitle = ui.mode.title(isEn)
                    val stateTxt = when {
                        ui.funscriptWaitingAudio -> if (isEn) "Waiting for phone audio…" else "รอเสียงจากมือถือ…"
                        ui.playing -> if (isEn) "Playing • $modeTitle" else "กำลังส่ง • $modeTitle"
                        ui.paused -> if (isEn) "Paused • $modeTitle" else "หยุดชั่วคราว • $modeTitle"
                        else -> if (isEn) "Ready • $modeTitle" else "พร้อมเริ่ม • $modeTitle"
                    }
                    val stateColor = when {
                        ui.funscriptWaitingAudio -> AmberPause
                        ui.playing -> accentA
                        ui.paused -> AmberPause
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    Text(stateTxt, fontSize = 11.5.sp, color = stateColor)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutputPill("A", ui.commandA, accentA)
                    OutputPill("B", ui.commandB, accentB)
                }
            }

            // Graph View Switcher (คลื่นสด / ระดับ & ความร้อน) + Floating Mini Controller Button
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MiniModePill(
                        label = tr("คลื่นสด", "Live Wave"),
                        selected = ui.graphViewMode == 0,
                        accent = accentA,
                        onClick = { vm.setGraphViewMode(0) }
                    )
                    MiniModePill(
                        label = tr("ระดับ & ความร้อน", "Level & Heat"),
                        selected = ui.graphViewMode == 1,
                        accent = accentA,
                        onClick = { vm.setGraphViewMode(1) }
                    )
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (floatingOn) GoldBorder.copy(alpha = 0.25f) else Color.Transparent,
                    border = BorderStroke(1.dp, GoldBorder),
                    modifier = Modifier.clickable { onToggleFloating() }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Rounded.PictureInPictureAlt, null, Modifier.size(13.dp), tint = GoldText)
                        Text(
                            if (floatingOn) tr("ปิดหน้าต่างลอย", "Close Float") else tr("หน้าต่างลอย", "Floating"),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = GoldText
                        )
                    }
                }
            }

            LiveWaveformCanvas(
                history = ui.liveWaveHistory,
                graphViewMode = ui.graphViewMode,
                playing = ui.playing,
                paused = ui.paused,
                hzA = ui.currentHzA,
                hzB = ui.currentHzB,
                heatA = ui.heatA,
                heatB = ui.heatB,
                darkMode = ui.darkMode
            )

            // Side-by-Side Compact CH A | CH B Row right below Live Graph, BEFORE buttons
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CompactChannelTile(
                    label = tr("ช่อง A", "CH A"),
                    accent = accentA,
                    target = ui.targetA,
                    limit = ui.limitA,
                    enabled = ui.enabledA,
                    muted = ui.mutedA,
                    limitActive = editingLimitFor == 0,
                    onLimitClick = { editingLimitFor = if (editingLimitFor == 0) null else 0 },
                    onToggleEnabled = { vm.toggleEnabledA(it) },
                    onToggleMute = { vm.toggleMuteA() },
                    onTargetChange = { vm.setTargetA(it) },
                    modifier = Modifier.weight(1f)
                )
                CompactChannelTile(
                    label = tr("ช่อง B", "CH B"),
                    accent = accentB,
                    target = ui.targetB,
                    limit = ui.limitB,
                    enabled = ui.enabledB,
                    muted = ui.mutedB,
                    limitActive = editingLimitFor == 1,
                    onLimitClick = { editingLimitFor = if (editingLimitFor == 1) null else 1 },
                    onToggleEnabled = { vm.toggleEnabledB(it) },
                    onToggleMute = { vm.toggleMuteB() },
                    onTargetChange = { vm.setTargetB(it) },
                    modifier = Modifier.weight(1f)
                )
            }

            AnimatedVisibility(visible = editingLimitFor != null) {
                val isA = editingLimitFor == 0
                val lim = if (isA) ui.limitA else ui.limitB
                val chName = if (isA) "A" else "B"
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, if (isA) accentA else accentB)
                ) {
                    Column(Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                        MinimalSlider(
                            label = tr("ปรับเพดานสูงสุด ช่อง $chName (Hard Limit)", "Hard Limit CH $chName"),
                            valueText = "$lim / 200",
                            value = lim.toFloat(),
                            range = 0f..200f
                        ) {
                            if (isA) vm.setLimitA(it.toInt()) else vm.setLimitB(it.toInt())
                        }
                    }
                }
            }

            // 3-State Transport Row
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val mainBtnColor = if (ui.playing) AmberPause else TealAccent
                val mainBtnIcon = if (ui.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow
                val mainBtnText = when {
                    ui.playing -> tr("หยุดชั่วคราว", "Pause")
                    ui.paused -> tr("เล่นต่อ", "Resume")
                    else -> tr("เริ่มจากศูนย์", "Start from Zero")
                }
                Button(
                    onClick = { vm.togglePlayPause() },
                    modifier = Modifier.weight(1f).height(44.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = mainBtnColor, contentColor = Color.White)
                ) {
                    Icon(mainBtnIcon, null, Modifier.size(19.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(mainBtnText, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                }
                Button(
                    onClick = { vm.stopAll(if (isEn) "User Stop All" else "ผู้ใช้กดหยุดทั้งหมด") },
                    modifier = Modifier.weight(1f).height(44.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonStop, contentColor = Color.White)
                ) {
                    Icon(Icons.Rounded.Stop, null, Modifier.size(19.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(tr("หยุดทั้งหมด", "Stop All"), fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                }
            }

            // Secondary Row: โหลด JSON | บันทึก JSON | เสียง / เงียบ
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(
                    onClick = { openSessionLauncher.launch(arrayOf("application/json", "*/*")) },
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Rounded.FolderOpen, null, Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(tr("โหลด JSON", "Load JSON"), fontSize = 11.5.sp)
                }
                OutlinedButton(
                    onClick = { saveSessionLauncher.launch("session.json") },
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Rounded.Save, null, Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(tr("บันทึก JSON", "Save JSON"), fontSize = 11.5.sp)
                }
                val bothMuted = ui.mutedA && ui.mutedB
                OutlinedButton(
                    onClick = { vm.toggleMuteBoth() },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = if (bothMuted) CrimsonStop.copy(alpha = 0.16f) else Color.Transparent
                    ),
                    border = BorderStroke(1.dp, if (bothMuted) CrimsonStop else MaterialTheme.colorScheme.outline)
                ) {
                    Icon(
                        if (bothMuted) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
                        null,
                        Modifier.size(15.dp),
                        tint = if (bothMuted) CrimsonStop else MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.width(3.dp))
                    Text(
                        if (bothMuted) tr("เงียบ", "Silent") else tr("เสียง", "Sound"),
                        fontSize = 11.5.sp,
                        fontWeight = if (bothMuted) FontWeight.Bold else FontWeight.Medium,
                        color = if (bothMuted) CrimsonStop else MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        // 2. Clean 4-Mode Selector
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PlayMode.entries.forEach { m ->
                FilterChip(
                    selected = ui.mode == m,
                    onClick = { vm.setMode(m) },
                    label = {
                        Text(
                            m.title(isEn),
                            fontSize = 12.5.sp,
                            fontWeight = if (ui.mode == m) FontWeight.SemiBold else FontWeight.Normal
                        )
                    },
                    shape = RoundedCornerShape(20.dp)
                )
            }
        }

        // 3. Contextual Mode Card
        when (ui.mode) {
            PlayMode.MANUAL -> {
                MinimalCard {
                    Text(tr("คลื่นฐาน & ไต่ช่วงความแรงอัตโนมัติ (ช่อง A และ B)", "Base Waves & Auto Ramp (CH A & B)"), fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { manualWavePickerFor = 0 },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, accentA.copy(alpha = 0.6f))
                        ) {
                            Text("A: ${waves.getOrNull(ui.waveIndexA)?.displayName(isEn) ?: "—"}", fontSize = 12.sp, maxLines = 1, color = accentA)
                        }
                        OutlinedButton(
                            onClick = { manualWavePickerFor = 1 },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, accentB.copy(alpha = 0.6f))
                        ) {
                            Text("B: ${waves.getOrNull(ui.waveIndexB)?.displayName(isEn) ?: "—"}", fontSize = 12.sp, maxLines = 1, color = accentB)
                        }
                    }

                    RangeProfileConfigCard(
                        title = tr("ไต่ช่วงความแรงอัตโนมัติ (ช่อง A)", "Auto Intensity Ramp (CH A)"),
                        accent = accentA,
                        profile = ui.manualRangeA,
                        onChange = { vm.setManualRangeA(it) }
                    )
                    RangeProfileConfigCard(
                        title = tr("ไต่ช่วงความแรงอัตโนมัติ (ช่อง B)", "Auto Intensity Ramp (CH B)"),
                        accent = accentB,
                        profile = ui.manualRangeB,
                        onChange = { vm.setManualRangeB(it) }
                    )
                }
            }

            PlayMode.SEQUENCE -> {
                SequenceModeCard(
                    vm = vm,
                    seqA = seqA,
                    seqB = seqB,
                    waves = waves,
                    sequenceLabel = ui.sequenceLabel,
                    onLoadJson = { openSequenceLauncher.launch(arrayOf("application/json", "*/*")) },
                    onSaveJson = { saveSequenceLauncher.launch("sequence.json") }
                )
            }

            PlayMode.FUNSCRIPT -> {
                val m = ui.funscriptMapping
                val locked = ui.playing || ui.paused
                val secUnit = tr("วิ", "s")
                MinimalCard {
                    Text(tr("โหมด Funscript", "Funscript Mode"), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Text(
                        if (isEn && ui.funscriptName == "ยังไม่ได้เลือกไฟล์ Funscript") "No Funscript file selected" else ui.funscriptName,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(ui.funscriptAxesInfo, fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Button(
                            onClick = { openFunscriptLauncher.launch(arrayOf("*/*")) },
                            enabled = !locked,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Rounded.FolderOpen, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(tr("โหลด Funscript", "Load Funscript"), fontSize = 12.sp)
                        }
                        OutlinedButton(
                            onClick = {
                                vm.updateFunscriptMapping(
                                    ScriptMapping(
                                        scale = 2.50, motion = 0.60, pan = 0.00, window = 0.12,
                                        energy = 0.15, direction = 0.10, flip = false, normalize = false,
                                        lowHz = 15.0, highHz = 100.0, speed = 1.0, offset = 0.0, startAt = 0.0
                                    )
                                )
                            },
                            enabled = !locked,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp)
                        ) { Text("1 CH", fontSize = 11.5.sp) }
                        OutlinedButton(
                            onClick = { vm.updateFunscriptMapping(m.copy(pan = 1.00)) },
                            enabled = !locked,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp)
                        ) { Text("2 CH", fontSize = 11.5.sp) }
                    }

                    // Phone Audio Sync Panel for Funscript (Replaces Video Player!)
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = if (ui.funscriptPhoneAudioSync) TealAccent.copy(alpha = 0.10f) else MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, if (ui.funscriptPhoneAudioSync) accentA else MaterialTheme.colorScheme.outline)
                    ) {
                        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            MinimalSwitchRow(
                                label = tr("ซิงก์เสียงจากมือถือ", "Phone Audio Sync"),
                                subtitle = tr(
                                    "จับเสียงจากแอปวิดีโอ/เพลงในเครื่อง เพื่อเล่น-พัก Funscript อัตโนมัติ",
                                    "Capture internal system audio to auto-play/pause Funscript"
                                ),
                                checked = ui.funscriptPhoneAudioSync,
                                onCheckedChange = { vm.setFunscriptPhoneAudioSync(it) }
                            )
                            AnimatedVisibility(visible = ui.funscriptPhoneAudioSync) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(
                                        Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Box(
                                                Modifier
                                                    .size(7.dp)
                                                    .clip(CircleShape)
                                                    .background(if (phoneCapturing) Color(0xFF22C55E) else Color(0xFF94A3B8))
                                            )
                                            Text(
                                                if (phoneCapturing) tr("ตรวจพบเสียงจากมือถือ (Internal)", "Capturing System Audio")
                                                else tr("ยังไม่เริ่มจับเสียงระบบ", "Audio capture stopped"),
                                                fontSize = 11.sp,
                                                color = if (phoneCapturing) accentA else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Button(
                                            onClick = { if (phoneCapturing) vm.stopPhoneAudioSync() else onStartPhoneAudioSync() },
                                            shape = RoundedCornerShape(8.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = if (phoneCapturing) CrimsonStop else TealAccent,
                                                contentColor = Color.White
                                            ),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                        ) {
                                            Text(
                                                if (phoneCapturing) tr("หยุดจับ", "Stop") else tr("เริ่มจับเสียง", "Start Sync"),
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                    AudioMeterBar(
                                        label = tr("ระดับเสียง", "Level"),
                                        level = phoneMeters.overall,
                                        barColor = accentA
                                    )
                                    MinimalSlider(
                                        label = tr("ขีดตัดเสียงเงียบ (พัก Funscript อัตโนมัติ)", "Silence Threshold (Auto-Pause)"),
                                        valueText = "${ui.funscriptSilenceThreshold}%",
                                        value = ui.funscriptSilenceThreshold.toFloat(),
                                        range = 1f..40f
                                    ) { vm.setFunscriptSilenceThreshold(it.toInt()) }
                                }
                            }
                        }
                    }

                    ExpandableCard(
                        title = tr("ตั้งค่า Funscript", "Funscript Settings"),
                        subtitle = "scale=${"%.2f".format(m.scale)} • pan=${"%.2f".format(m.pan)} • ${m.lowHz.toInt()}–${m.highHz.toInt()}Hz • ${"%.2f".format(m.speed)}×",
                        initiallyExpanded = false
                    ) {
                        MinimalSlider(tr("1. ตัวคูณความแรง (scale)", "1. Intensity Scale"), "${"%.2f".format(m.scale)}", m.scale.toFloat(), 0.10f..5.00f, !locked) {
                            vm.updateFunscriptMapping(m.copy(scale = it.toDouble()))
                        }
                        MinimalSlider(tr("2. ความโค้งการเคลื่อนไหว (motion)", "2. Motion Curve"), "${"%.2f".format(m.motion)}", m.motion.toFloat(), 0f..1f, !locked) {
                            vm.updateFunscriptMapping(m.copy(motion = it.toDouble()))
                        }
                        MinimalSlider(tr("3. แยก A/B ตามตำแหน่ง (pan • 0=1CH, 1=2CH)", "3. A/B Pan (0=1CH, 1=2CH)"), "${"%.2f".format(m.pan)}", m.pan.toFloat(), 0f..1f, !locked) {
                            vm.updateFunscriptMapping(m.copy(pan = it.toDouble()))
                        }
                        MinimalSlider(tr("4. หน้าต่างเฉลี่ย (window)", "4. Smoothing Window"), "${(m.window * 1000).roundToInt()} ms", m.window.toFloat(), 0.01f..0.50f, !locked) {
                            vm.updateFunscriptMapping(m.copy(window = it.toDouble()))
                        }
                        MinimalSlider(tr("5. อิทธิพลพลังงานต่อความถี่ (energy)", "5. Energy Weight"), "${"%.2f".format(m.energy)}", m.energy.toFloat(), 0f..1f, !locked) {
                            vm.updateFunscriptMapping(m.copy(energy = it.toDouble()))
                        }
                        MinimalSlider(tr("6. เบี่ยงความถี่ตามทิศ (direction)", "6. Direction Shift"), "${"%.2f".format(m.direction)}", m.direction.toFloat(), 0f..1f, !locked) {
                            vm.updateFunscriptMapping(m.copy(direction = it.toDouble()))
                        }
                        MinimalSlider(tr("7. ความถี่ต่ำสุด (low_hz)", "7. Low Frequency"), "${m.lowHz.toInt()} Hz", m.lowHz.toFloat(), 1f..100f, !locked) {
                            vm.updateFunscriptMapping(m.copy(lowHz = it.toDouble().coerceAtMost(m.highHz)))
                        }
                        MinimalSlider(tr("8. ความถี่สูงสุด (high_hz)", "8. High Frequency"), "${m.highHz.toInt()} Hz", m.highHz.toFloat(), 1f..100f, !locked) {
                            vm.updateFunscriptMapping(m.copy(highHz = it.toDouble().coerceAtLeast(m.lowHz)))
                        }
                        MinimalSlider(tr("9. ความเร็วเล่น (speed)", "9. Playback Speed"), "${"%.2f".format(m.speed)}×", m.speed.toFloat(), 0.25f..3.00f, !locked) {
                            vm.updateFunscriptMapping(m.copy(speed = it.toDouble()))
                        }
                        MinimalSlider(tr("10. ชดเชยเวลา (offset)", "10. Time Offset"), "${"%+.1f".format(m.offset)} $secUnit", m.offset.toFloat(), -60f..60f, !locked) {
                            vm.updateFunscriptMapping(m.copy(offset = it.toDouble()))
                        }
                        MinimalSlider(tr("11. จุดเริ่มเล่น (start_at)", "11. Start At"), "${m.startAt.toInt()} $secUnit", m.startAt.toFloat(), 0f..1800f, !locked) {
                            vm.updateFunscriptMapping(m.copy(startAt = it.toDouble()))
                        }
                        MinimalSwitchRow(tr("12. ขยายช่วงแกน (normalize)", "12. Normalize Axes"), checked = m.normalize, enabled = !locked) {
                            vm.updateFunscriptMapping(m.copy(normalize = it))
                        }
                        MinimalSwitchRow(tr("13. กลับทิศความถี่ (flip)", "13. Flip Direction"), checked = m.flip, enabled = !locked) {
                            vm.updateFunscriptMapping(m.copy(flip = it))
                        }
                    }
                }
            }

            PlayMode.AUDIO_FILE -> {
                val isPhoneMode = ui.audioSourceMode == "phone"
                MinimalCard {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(tr("โหมดเสียง", "Audio Mode"), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        Text(
                            if (isPhoneMode) tr("ไม่ใช้ไมค์ (Internal)", "Internal Audio") else tr("ไฟล์เสียง", "Audio File"),
                            fontSize = 11.sp,
                            color = accentA,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    // 2-Source Switch: ไฟล์เสียง vs ซิงก์เสียงจากมือถือ
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = !isPhoneMode,
                            onClick = { vm.setAudioSourceMode("file") },
                            label = { Text(tr("ไฟล์เสียง", "Audio File"), fontSize = 12.sp) },
                            modifier = Modifier.weight(1f)
                        )
                        FilterChip(
                            selected = isPhoneMode,
                            onClick = { vm.setAudioSourceMode("phone") },
                            label = { Text(tr("ซิงก์เสียงจากมือถือ", "Phone Audio Sync"), fontSize = 12.sp) },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    if (!isPhoneMode) {
                        Text(
                            if (isEn && ui.audioFileName == "ยังไม่ได้เลือกไฟล์เสียง") "No audio file selected" else ui.audioFileName,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            if (isEn && ui.audioFileInfo.startsWith("รองรับ")) "Supports WAV, MP3, FLAC, OGG, M4A" else ui.audioFileInfo,
                            fontSize = 11.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (ui.audioLoading) {
                            LinearProgressIndicator(Modifier.fillMaxWidth())
                        }
                        Button(
                            onClick = { openAudioLauncher.launch(arrayOf("audio/*", "*/*")) },
                            enabled = !ui.playing && !ui.paused && !ui.audioLoading,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Rounded.Audiotrack, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(tr("เลือกไฟล์เสียง (WAV / MP3 / FLAC / OGG)", "Choose Audio File (WAV / MP3 / FLAC / OGG)"))
                        }
                        MinimalSwitchRow(
                            label = tr("ฟังเสียงออกลำโพง/หูฟัง (Monitor)", "Audio Monitor (Speaker/Headphones)"),
                            checked = ui.audioMonitor,
                            enabled = !ui.playing && !ui.paused,
                            onCheckedChange = { vm.setAudioMonitor(it) }
                        )
                    } else {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = TealAccent.copy(alpha = 0.10f),
                            border = BorderStroke(1.dp, accentA)
                        ) {
                            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Box(
                                                Modifier
                                                    .size(7.dp)
                                                    .clip(CircleShape)
                                                    .background(if (phoneCapturing) Color(0xFF22C55E) else Color(0xFF94A3B8))
                                            )
                                            Text(
                                                if (phoneCapturing) tr("กำลังดักจับเสียงจากระบบมือถือ", "Capturing System Audio")
                                                else tr("พร้อมจับเสียงจากระบบมือถือ", "Ready for System Audio Sync"),
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = accentA
                                            )
                                        }
                                        Text(
                                            tr("ใช้ได้กับ YouTube, เบราว์เซอร์, เครื่องเล่นวิดีโอ, แอปเพลง", "Works with YouTube, Browser, Video & Music apps"),
                                            fontSize = 10.5.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Button(
                                        onClick = { if (phoneCapturing) vm.stopPhoneAudioSync() else onStartPhoneAudioSync() },
                                        shape = RoundedCornerShape(9.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = if (phoneCapturing) CrimsonStop else TealAccent,
                                            contentColor = Color.White
                                        ),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                    ) {
                                        Text(
                                            if (phoneCapturing) tr("หยุดจับ", "Stop") else tr("เริ่มจับเสียงมือถือ", "Start Capture"),
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }

                                // Live 3-Band Meters (เบส / กลาง / แหลม)
                                AudioMeterBar(tr("เบส", "Bass"), phoneMeters.bass, accentA)
                                AudioMeterBar(tr("กลาง", "Mid"), phoneMeters.mid, accentB)
                                AudioMeterBar(tr("แหลม", "High"), phoneMeters.high, Color(0xFFF59E0B))
                            }
                        }
                    }

                    AudioChannelTuningCard(tr("ปรับย่านเสียงช่อง A", "Audio Band CH A"), ui.audioConfigA) { vm.updateAudioConfigA(it) }
                    AudioChannelTuningCard(tr("ปรับย่านเสียงช่อง B", "Audio Band CH B"), ui.audioConfigB) { vm.updateAudioConfigB(it) }
                }
            }
        }

        // 4. สมดุลพัลส์ (BF)
        val minUnit = tr("นาที", "min")
        ExpandableCard(
            title = tr("สมดุลพัลส์ (BF)", "Pulse Balance (BF)"),
            subtitle = "${tr("หยุด", "Stop")} ${ui.durationMinutes} $minUnit • Ramp ${ui.rampMs}ms • A(${ui.freqBalA}/${ui.pwBalA}) B(${ui.freqBalB}/${ui.pwBalB})"
        ) {
            MinimalSlider(tr("เวลาหยุดอัตโนมัติ", "Auto Stop Timer"), "${ui.durationMinutes} $minUnit", ui.durationMinutes.toFloat(), 1f..60f) {
                vm.setDurationMinutes(it.toInt())
            }
            MinimalSlider(tr("เวลาเพิ่ม 1 ระดับ (Ramp)", "Ramp Speed (ms/step)"), "${ui.rampMs} ms", ui.rampMs.toFloat(), 10f..1000f) {
                vm.setRampMs(it.toInt())
            }
            HorizontalDivider()
            Text(tr("สมดุลพัลส์ (BF) • ช่อง A", "Pulse Balance (BF) • CH A"), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = accentA)
            MinimalSlider(tr("สมดุลความถี่ ช่อง A", "Frequency Balance A"), "${ui.freqBalA}", ui.freqBalA.toFloat(), 0f..255f) {
                vm.updateBalance(it.toInt(), ui.freqBalB, ui.pwBalA, ui.pwBalB)
            }
            MinimalSlider(tr("สมดุลความกว้างพัลส์ ช่อง A", "Pulse Width Balance A"), "${ui.pwBalA}", ui.pwBalA.toFloat(), 0f..255f) {
                vm.updateBalance(ui.freqBalA, ui.freqBalB, it.toInt(), ui.pwBalB)
            }
            HorizontalDivider()
            Text(tr("สมดุลพัลส์ (BF) • ช่อง B", "Pulse Balance (BF) • CH B"), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = accentB)
            MinimalSlider(tr("สมดุลความถี่ ช่อง B", "Frequency Balance B"), "${ui.freqBalB}", ui.freqBalB.toFloat(), 0f..255f) {
                vm.updateBalance(ui.freqBalA, it.toInt(), ui.pwBalA, ui.pwBalB)
            }
            MinimalSlider(tr("สมดุลความกว้างพัลส์ ช่อง B", "Pulse Width Balance B"), "${ui.pwBalB}", ui.pwBalB.toFloat(), 0f..255f) {
                vm.updateBalance(ui.freqBalA, ui.freqBalB, ui.pwBalA, it.toInt())
            }
        }
        Spacer(Modifier.height(6.dp))
    }
}

@Composable
private fun MiniModePill(
    label: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) accent else MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, if (selected) accent else MaterialTheme.colorScheme.outline),
        modifier = Modifier.clickable { onClick() }
    ) {
        Text(
            label,
            fontSize = 10.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) Color(0xFF042F2E) else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun CompactChannelTile(
    label: String,
    accent: Color,
    target: Int,
    limit: Int,
    enabled: Boolean,
    muted: Boolean,
    limitActive: Boolean,
    onLimitClick: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onToggleMute: () -> Unit,
    onTargetChange: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val activeAccent = if (enabled && !muted) accent else MaterialTheme.colorScheme.onSurfaceVariant
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(
            width = if (limitActive) 1.5.dp else 1.dp,
            color = if (limitActive) accent else MaterialTheme.colorScheme.outline
        )
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(label, fontWeight = FontWeight.Bold, fontSize = 12.5.sp, color = accent)
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, if (limitActive) accent else MaterialTheme.colorScheme.outline),
                        modifier = Modifier.clickable { onLimitClick() }
                    ) {
                        Text(
                            "${tr("เพดาน", "Cap")} $limit",
                            fontSize = 9.5.sp,
                            color = if (limitActive) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp)
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (enabled) accent.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, if (enabled) accent else MaterialTheme.colorScheme.outline),
                    modifier = Modifier.clickable { onToggleEnabled(!enabled) }
                ) {
                    Text(
                        if (enabled) tr("เปิด", "ON") else tr("ปิด", "OFF"),
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (enabled) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.5.dp)
                    )
                }
            }

            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                FilledTonalIconButton(
                    onClick = { onTargetChange(target - 1) },
                    enabled = enabled,
                    modifier = Modifier.size(30.dp),
                    shape = CircleShape
                ) { Icon(Icons.Rounded.Remove, "−", Modifier.size(16.dp)) }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        "$target",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = activeAccent,
                        lineHeight = 22.sp
                    )
                    Text(
                        if (muted) tr("เงียบ", "Silent") else tr("เสียง", "Sound"),
                        fontSize = 9.5.sp,
                        fontWeight = if (muted) FontWeight.Bold else FontWeight.Medium,
                        color = if (muted) CrimsonStop else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.clickable { onToggleMute() }
                    )
                }

                FilledTonalIconButton(
                    onClick = { onTargetChange(target + 1) },
                    enabled = enabled,
                    modifier = Modifier.size(30.dp),
                    shape = CircleShape
                ) { Icon(Icons.Rounded.Add, "+", Modifier.size(16.dp)) }
            }

            Slider(
                value = target.coerceIn(0, limit.coerceAtLeast(1)).toFloat(),
                onValueChange = { onTargetChange(it.toInt()) },
                valueRange = 0f..limit.coerceAtLeast(1).toFloat(),
                enabled = enabled && limit > 0,
                modifier = Modifier.fillMaxWidth().height(26.dp)
            )
        }
    }
}

@Composable
private fun RangeProfileConfigCard(
    title: String,
    accent: Color,
    profile: RangeProfile,
    onChange: (RangeProfile) -> Unit
) {
    val modeLbl = when (profile.mode) {
        "triangle" -> tr("ขึ้นลง", "Triangle")
        "restart" -> tr("เริ่มใหม่", "Restart")
        else -> tr("ค้าง", "Hold")
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, if (profile.enabled) accent.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outline)
    ) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            MinimalSwitchRow(
                label = title,
                subtitle = if (profile.enabled) "${profile.low} → ${profile.high} (${profile.stepMs}ms • $modeLbl)" else tr("ปิดอยู่ (แตะเปิดเพื่อตั้งค่า)", "OFF (tap to configure)"),
                checked = profile.enabled,
                onCheckedChange = { onChange(profile.copy(enabled = it)) }
            )
            AnimatedVisibility(visible = profile.enabled) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    MinimalSlider(tr("ความแรงต่ำสุด", "Low Level"), "${profile.low}", profile.low.toFloat(), 0f..200f) {
                        val v = it.toInt()
                        onChange(profile.copy(low = v, high = profile.high.coerceAtLeast(v)))
                    }
                    MinimalSlider(tr("ความแรงสูงสุด", "High Level"), "${profile.high}", profile.high.toFloat(), 0f..200f) {
                        val v = it.toInt().coerceAtLeast(profile.low)
                        onChange(profile.copy(high = v))
                    }
                    MinimalSlider(tr("เวลาต่อ 1 ขั้น", "Step Time"), "${profile.stepMs} ms", profile.stepMs.toFloat(), 200f..10000f) {
                        onChange(profile.copy(stepMs = it.toInt()))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            "hold" to tr("ค้าง", "Hold"),
                            "triangle" to tr("ขึ้นลง", "Triangle"),
                            "restart" to tr("เริ่มใหม่", "Restart")
                        ).forEach { (k, lbl) ->
                            FilterChip(
                                selected = profile.mode == k,
                                onClick = { onChange(profile.copy(mode = k)) },
                                label = { Text(lbl, fontSize = 11.5.sp) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SequenceModeCard(
    vm: MainViewModel,
    seqA: List<com.dglab.android.core.SequenceSegment>,
    seqB: List<com.dglab.android.core.SequenceSegment>,
    waves: List<com.dglab.android.core.Wave>,
    sequenceLabel: String,
    onLoadJson: () -> Unit,
    onSaveJson: () -> Unit
) {
    var editTrack by remember { mutableIntStateOf(0) }
    var editingIndex by remember { mutableStateOf<Int?>(null) }
    var pickedWaveIdx by remember { mutableIntStateOf(6.coerceAtMost(waves.lastIndex.coerceAtLeast(0))) }
    var secText by remember { mutableStateOf("60") }
    var useRange by remember { mutableStateOf(false) }
    var rangeLow by remember { mutableIntStateOf(30) }
    var rangeHigh by remember { mutableIntStateOf(45) }
    var rangeStepMs by remember { mutableIntStateOf(2000) }
    var rangeMode by remember { mutableStateOf("hold") }
    var showWavePicker by remember { mutableStateOf(false) }

    val currentList = if (editTrack == 0) seqA else seqB
    val pickedWave = waves.getOrNull(pickedWaveIdx) ?: waves.first()
    val chLbl = if (editTrack == 0) "A" else "B"

    if (showWavePicker) {
        WavePickerDialog(
            title = tr("เลือกคลื่นสำหรับช่วงลำดับ", "Select Wave for Segment"),
            waves = waves,
            selectedName = pickedWave.name,
            onSelect = { idx, _ -> pickedWaveIdx = idx },
            onDismiss = { showWavePicker = false }
        )
    }

    MinimalCard {
        Text(tr("ลำดับ (สูงสุด 100 ช่วง/ช่อง)", "Sequence (Max 100 segments/ch)"), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
        Text(sequenceLabel, fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Button(
                onClick = onLoadJson,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
            ) {
                Icon(Icons.Rounded.FolderOpen, null, Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(tr("เลือกลำดับ .JSON", "Load .JSON"), fontSize = 12.sp)
            }
            OutlinedButton(
                onClick = onSaveJson,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
            ) {
                Icon(Icons.Rounded.Save, null, Modifier.size(15.dp))
                Spacer(Modifier.width(3.dp))
                Text(tr("บันทึก", "Save"), fontSize = 12.sp)
            }
            if (seqA.isNotEmpty() || seqB.isNotEmpty()) {
                OutlinedButton(
                    onClick = {
                        editingIndex = null
                        vm.clearSequence(editTrack)
                    },
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                ) { Text(tr("ล้าง", "Clear"), fontSize = 12.sp, color = CrimsonStop) }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val durA = seqA.sumOf { it.durationSeconds }.roundToInt()
            val durB = seqB.sumOf { it.durationSeconds }.roundToInt()
            FilterChip(
                selected = editTrack == 0,
                onClick = { editTrack = 0; editingIndex = null },
                label = { Text("${tr("ช่อง A", "CH A")} (${seqA.size}/100 • ${durA}s)", fontSize = 11.5.sp) },
                modifier = Modifier.weight(1f)
            )
            FilterChip(
                selected = editTrack == 1,
                onClick = { editTrack = 1; editingIndex = null },
                label = { Text("${tr("ช่อง B", "CH B")} (${seqB.size}/100 • ${durB}s)", fontSize = 11.5.sp) },
                modifier = Modifier.weight(1f)
            )
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    if (editingIndex == null) tr("สร้างช่วงใหม่ในช่อง $chLbl", "Add Segment to CH $chLbl")
                    else tr("แก้ไขช่วงที่ #${editingIndex!! + 1} (ช่อง $chLbl)", "Edit Segment #${editingIndex!! + 1} (CH $chLbl)"),
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.5.sp
                )
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = { showWavePicker = true },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("${tr("คลื่น", "Wave")}: ${pickedWave.displayName(LocalIsEnglish.current)}", fontSize = 12.sp, maxLines = 1)
                    }
                    OutlinedTextField(
                        value = secText,
                        onValueChange = { secText = it },
                        label = { Text(tr("วินาที", "Sec"), fontSize = 11.sp) },
                        singleLine = true,
                        modifier = Modifier.width(84.dp)
                    )
                }

                MinimalSwitchRow(
                    label = tr("ตั้งช่วงความแรงเฉพาะช่วงนี้", "Per-Segment Intensity Range"),
                    subtitle = if (useRange) "$rangeLow–$rangeHigh (${rangeStepMs}ms • $rangeMode)" else tr("ใช้เป้าหมายปกติ", "Use normal target"),
                    checked = useRange,
                    onCheckedChange = { useRange = it }
                )

                if (useRange) {
                    MinimalSlider(tr("ต่ำสุด", "Low"), "$rangeLow", rangeLow.toFloat(), 0f..200f) {
                        val v = it.toInt()
                        rangeLow = v
                        if (rangeHigh < v) rangeHigh = v
                    }
                    MinimalSlider(tr("สูงสุด", "High"), "$rangeHigh", rangeHigh.toFloat(), 0f..200f) {
                        rangeHigh = it.toInt().coerceAtLeast(rangeLow)
                    }
                    MinimalSlider(tr("เวลาต่อ 1 ขั้น", "Step Time"), "${rangeStepMs} ms", rangeStepMs.toFloat(), 200f..10000f) {
                        rangeStepMs = it.toInt()
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("hold" to tr("ค้าง", "Hold"), "triangle" to tr("ขึ้นลง", "Triangle"), "restart" to tr("เริ่มใหม่", "Restart")).forEach { (k, lbl) ->
                            FilterChip(selected = rangeMode == k, onClick = { rangeMode = k }, label = { Text(lbl, fontSize = 11.5.sp) })
                        }
                    }
                }

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            val sec = (secText.toDoubleOrNull() ?: 60.0).coerceIn(0.1, 3600.0)
                            val prof = RangeProfile(useRange, rangeLow, rangeHigh, rangeStepMs, rangeMode)
                            val idx = editingIndex
                            if (idx == null) {
                                vm.addSequenceSegment(editTrack, pickedWave, sec, prof)
                            } else {
                                vm.updateSequenceSegment(editTrack, idx, pickedWave, sec, prof)
                                editingIndex = null
                            }
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(if (editingIndex == null) Icons.Rounded.Add else Icons.Rounded.Check, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (editingIndex == null) tr("เพิ่มช่วงลงลำดับ", "Add Segment") else tr("บันทึกช่วงที่แก้", "Save Segment"), fontSize = 12.5.sp)
                    }
                    if (editingIndex != null) {
                        OutlinedButton(onClick = { editingIndex = null }, shape = RoundedCornerShape(10.dp)) {
                            Text(tr("ยกเลิก", "Cancel"), fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        if (currentList.isNotEmpty()) {
            ExpandableCard(
                title = tr("รายการไทม์ไลน์ช่อง $chLbl (${currentList.size} ช่วง)", "CH $chLbl Timeline (${currentList.size} segments)"),
                initiallyExpanded = true
            ) {
                currentList.forEachIndexed { idx, seg ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("#${idx + 1} ${seg.wave.displayName(LocalIsEnglish.current)} • ${seg.durationSeconds.roundToInt()}s", fontWeight = FontWeight.Medium, fontSize = 12.5.sp)
                                if (seg.range.enabled) {
                                    Text(
                                        "${tr("ช่วงแรง", "Range")} ${seg.range.low}–${seg.range.high} (${seg.range.mode})",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = { vm.moveSequenceSegment(editTrack, idx, -1) }, modifier = Modifier.size(30.dp)) {
                                    Icon(Icons.Rounded.KeyboardArrowUp, "Up", Modifier.size(18.dp))
                                }
                                IconButton(onClick = { vm.moveSequenceSegment(editTrack, idx, 1) }, modifier = Modifier.size(30.dp)) {
                                    Icon(Icons.Rounded.KeyboardArrowDown, "Down", Modifier.size(18.dp))
                                }
                                IconButton(
                                    onClick = {
                                        editingIndex = idx
                                        val wIdx = waves.indexOfFirst { it.name == seg.wave.name }
                                        if (wIdx >= 0) pickedWaveIdx = wIdx
                                        secText = seg.durationSeconds.roundToInt().toString()
                                        useRange = seg.range.enabled
                                        rangeLow = seg.range.low
                                        rangeHigh = seg.range.high
                                        rangeStepMs = seg.range.stepMs
                                        rangeMode = seg.range.mode
                                    },
                                    modifier = Modifier.size(30.dp)
                                ) { Icon(Icons.Rounded.Edit, "Edit", Modifier.size(16.dp)) }
                                IconButton(
                                    onClick = {
                                        if (editingIndex == idx) editingIndex = null
                                        vm.removeSequenceSegment(editTrack, idx)
                                    },
                                    modifier = Modifier.size(30.dp)
                                ) { Icon(Icons.Rounded.Delete, "Del", Modifier.size(16.dp), tint = CrimsonStop) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OutputPill(ch: String, value: Int, color: Color) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = color.copy(alpha = 0.14f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(ch, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = color)
            Spacer(Modifier.width(4.dp))
            Text("$value", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = color)
        }
    }
}

@Composable
private fun AudioChannelTuningCard(
    title: String,
    cfg: AudioChannelConfig,
    onChange: (AudioChannelConfig) -> Unit
) {
    val bands = listOf(tr("ทั้งหมด", "All"), tr("เบส", "Bass"), tr("กลาง", "Mid"), tr("แหลม", "High"))
    val modes = listOf(tr("แรง+ถี่", "Amp+Freq"), tr("แรงอย่างเดียว", "Amp Only"), tr("ถี่อย่างเดียว", "Freq Only"))
    ExpandableCard(title, "${bands.getOrElse(cfg.band) { bands.first() }} • Gain ${"%.1f".format(cfg.gain)}× • Gate ${cfg.gatePercent}%") {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            bands.forEachIndexed { idx, lbl ->
                FilterChip(selected = cfg.band == idx, onClick = { onChange(cfg.copy(band = idx)) }, label = { Text(lbl, fontSize = 12.sp) })
            }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            modes.forEachIndexed { idx, lbl ->
                FilterChip(selected = cfg.mapMode == idx, onClick = { onChange(cfg.copy(mapMode = idx)) }, label = { Text(lbl, fontSize = 12.sp) })
            }
        }
        MinimalSlider(tr("ความไว (Gain)", "Sensitivity (Gain)"), "${"%.1f".format(cfg.gain)}×", cfg.gain.toFloat(), 0.2f..10.0f) {
            onChange(cfg.copy(gain = it.toDouble()))
        }
        MinimalSlider(tr("ตัดเสียงรบกวน (Gate)", "Noise Gate"), "${cfg.gatePercent}%", cfg.gatePercent.toFloat(), 0f..50f) {
            onChange(cfg.copy(gatePercent = it.toInt()))
        }
        MinimalSlider(tr("เวลาลดระดับ (Release)", "Release Time"), "${cfg.releaseMs} ms", cfg.releaseMs.toFloat(), 50f..2000f) {
            onChange(cfg.copy(releaseMs = it.toInt()))
        }
        MinimalSlider(tr("คาบเสียงเบา", "Quiet Period"), "${cfg.quietPeriodMs} ms", cfg.quietPeriodMs.toFloat(), 10f..1000f) {
            onChange(cfg.copy(quietPeriodMs = it.toInt()))
        }
        MinimalSlider(tr("คาบเสียงดัง", "Loud Period"), "${cfg.loudPeriodMs} ms", cfg.loudPeriodMs.toFloat(), 10f..1000f) {
            onChange(cfg.copy(loudPeriodMs = it.toInt()))
        }
    }
}
