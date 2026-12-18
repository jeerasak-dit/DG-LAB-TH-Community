@file:OptIn(ExperimentalMaterial3Api::class)

package com.dglab.android.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dglab.android.MainViewModel
import com.dglab.android.core.*
import com.dglab.android.ui.theme.CrimsonStop
import com.dglab.android.ui.theme.TealAccentBright
import com.dglab.android.ui.theme.LocalIsEnglish
import com.dglab.android.ui.theme.tr
import kotlin.math.roundToInt

@Composable
fun WavesScreen(vm: MainViewModel) {
    val waves by vm.waves.collectAsState()
    val ui by vm.ui.collectAsState()
    var pulseInput by remember { mutableStateOf("") }
    var editorTarget by remember { mutableStateOf<Pair<Int?, Wave?>?>(null) }
    var exportWavePending by remember { mutableStateOf<Wave?>(null) }

    val openWaveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importWaveFileFromUri(uri)
    }
    val saveWaveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        val w = exportWavePending
        if (uri != null && w != null) vm.exportWaveJsonToUri(uri, w)
        exportWavePending = null
    }

    editorTarget?.let { (editIdx, origWave) ->
        WaveEditorDialog(
            editingIndex = editIdx,
            initialWave = origWave,
            onTestWave = { vm.testWavePreview(it) },
            onSave = { finalWave, saveAsNew ->
                if (editIdx == null || saveAsNew) vm.addWave(finalWave)
                else vm.updateWave(editIdx, finalWave)
                editorTarget = null
            },
            onDismiss = { editorTarget = null }
        )
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Button(
            onClick = { editorTarget = null to null },
            modifier = Modifier.fillMaxWidth().height(44.dp),
            shape = RoundedCornerShape(12.dp)
        ) {
            Icon(Icons.Rounded.Add, null, Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text(tr("สร้างคลื่นใหม่", "Create New Wave"), fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp)
        }

        ExpandableCard(
            title = tr("นำเข้าไฟล์ Pulse หรือ JSON", "Import Pulse or JSON File"),
            subtitle = tr("เลือกไฟล์ .pulse / .json หรือวางข้อความ", "Open .pulse / .json file or paste text")
        ) {
            Button(
                onClick = { openWaveLauncher.launch(arrayOf("*/*")) },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(Icons.Rounded.FolderOpen, null, Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(tr("เลือกไฟล์ .pulse / .json", "Choose .pulse / .json File"), fontSize = 12.5.sp)
            }
            HorizontalDivider()
            OutlinedTextField(
                value = pulseInput,
                onValueChange = { pulseInput = it },
                label = { Text(tr("หรือวางข้อความ Dungeonlab+pulse:… / JSON", "Or paste Dungeonlab+pulse:… / JSON")) },
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedButton(
                onClick = {
                    vm.importWaveTextOrJson("คลื่นนำเข้า", pulseInput)
                    pulseInput = ""
                },
                shape = RoundedCornerShape(10.dp)
            ) { Text(tr("นำเข้าจากข้อความ", "Import from Text")) }
        }

        waves.forEachIndexed { idx, w ->
            val isA = ui.waveIndexA == idx
            val isB = ui.waveIndexB == idx
            MinimalCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(w.displayName(LocalIsEnglish.current), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        Text(
                            "${"%.1f".format(w.durationSeconds)} ${tr("วิ", "s")} • ${if (w.androidSource != null) "Android .pulse" else tr("คลื่นพื้นฐาน", "Basic Wave")}",
                            fontSize = 11.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        FilterChip(selected = isA, onClick = { vm.setWaveA(idx) }, label = { Text("A", fontSize = 11.5.sp) })
                        FilterChip(selected = isB, onClick = { vm.setWaveB(idx) }, label = { Text("B", fontSize = 11.5.sp) })
                    }
                }
                StaticWavePreviewCanvas(w, height = 34.dp)
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = { editorTarget = idx to w }, contentPadding = PaddingValues(horizontal = 8.dp)) {
                        Icon(Icons.Rounded.Edit, null, Modifier.size(15.dp))
                        Spacer(Modifier.width(3.dp))
                        Text(tr("แก้ไข", "Edit"), fontSize = 12.sp)
                    }
                    TextButton(onClick = { vm.duplicateWave(idx) }, contentPadding = PaddingValues(horizontal = 8.dp)) {
                        Icon(Icons.Rounded.ContentCopy, null, Modifier.size(15.dp))
                        Spacer(Modifier.width(3.dp))
                        Text(tr("คัดลอก", "Copy"), fontSize = 12.sp)
                    }
                    TextButton(
                        onClick = {
                            exportWavePending = w
                            saveWaveLauncher.launch("${w.name}.json")
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp)
                    ) {
                        Icon(Icons.Rounded.Save, null, Modifier.size(15.dp))
                        Spacer(Modifier.width(3.dp))
                        Text(tr("ส่งออก", "Export"), fontSize = 12.sp)
                    }
                    TextButton(onClick = { vm.deleteWave(idx) }, contentPadding = PaddingValues(horizontal = 8.dp)) {
                        Icon(Icons.Rounded.Delete, null, Modifier.size(15.dp), tint = CrimsonStop)
                        Text(tr("ลบ", "Delete"), fontSize = 12.sp, color = CrimsonStop)
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun WaveEditorDialog(
    editingIndex: Int?,
    initialWave: Wave?,
    onTestWave: (Wave) -> Unit,
    onSave: (Wave, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val initialAndroid = remember(initialWave) {
        when {
            initialWave?.androidSource != null -> runCatching {
                AndroidWave.parse(initialWave.androidSource, initialWave.name)
            }.getOrNull() ?: AndroidWave(name = initialWave.name)
            initialWave != null -> {
                val firstFrame = initialWave.frames.firstOrNull() ?: CoreProtocol.SILENT
                val pMs = CoreProtocol.periodMsFromCode(firstFrame[0].toInt() and 0xFF)
                val pIdx = AndroidWave.PERIODS.indices.minByOrNull { kotlin.math.abs(AndroidWave.PERIODS[it] - pMs) } ?: 0
                val samplePts = initialWave.frames.take(8).map { f ->
                    WavePoint((f[4].toInt() and 0xFF).toDouble(), 1)
                }.ifEmpty { listOf(WavePoint(20.0, 1), WavePoint(70.0, 1), WavePoint(100.0, 1), WavePoint(30.0, 1)) }
                val pts = if (samplePts.size < 2) listOf(WavePoint(0.0, 1), WavePoint(100.0, 1)) else samplePts
                AndroidWave(name = initialWave.name, sections = listOf(WaveSection(start = pIdx, end = pIdx, duration = 9, mode = 1, enabled = 1, points = pts)))
            }
            else -> AndroidWave(
                name = "คลื่นใหม่",
                sections = listOf(
                    WaveSection(
                        start = 10, end = 20, duration = 9, mode = 2, enabled = 1,
                        points = listOf(
                            WavePoint(15.0, 1),
                            WavePoint(55.0, 1),
                            WavePoint(30.0, 1),
                            WavePoint(90.0, 1),
                            WavePoint(60.0, 1),
                            WavePoint(25.0, 1)
                        )
                    )
                )
            )
        }
    }

    // Default to Touch-Drag Graph Editor (.pulse tab = 1) so users can drag points immediately
    var editorTab by remember { mutableIntStateOf(1) }
    var name by remember { mutableStateOf(initialWave?.name ?: "คลื่นใหม่") }

    val firstPeriod = remember(initialWave) {
        val f = initialWave?.frames?.firstOrNull() ?: CoreProtocol.SILENT
        CoreProtocol.periodMsFromCode(f[0].toInt() and 0xFF).coerceIn(10, 200)
    }
    val maxAmp = remember(initialWave) {
        initialWave?.frames?.maxOfOrNull { f -> (4..7).maxOf { f[it].toInt() and 0xFF } }?.coerceIn(0, 100) ?: 100
    }
    var basicShape by remember { mutableStateOf("sine") }
    var basicPeriodMs by remember { mutableIntStateOf(firstPeriod) }
    var basicAmp by remember { mutableIntStateOf(maxAmp) }
    var basicSeconds by remember { mutableIntStateOf((initialWave?.durationSeconds?.roundToInt() ?: 5).coerceIn(1, 30)) }

    var androidWave by remember { mutableStateOf(initialAndroid) }
    var sectionIdx by remember { mutableIntStateOf(0) }
    var selectedPointIdx by remember { mutableIntStateOf(0) }
    val curSectionIdx = sectionIdx.coerceIn(0, androidWave.sections.lastIndex.coerceAtLeast(0))
    val curSec = androidWave.sections.getOrElse(curSectionIdx) { WaveSection() }
    val safeSelectedPt = selectedPointIdx.coerceIn(0, curSec.points.lastIndex.coerceAtLeast(0))

    fun updateCurSection(transform: (WaveSection) -> WaveSection) {
        androidWave = androidWave.copy(
            sections = androidWave.sections.mapIndexed { idx, s -> if (idx == curSectionIdx) transform(s) else s }
        )
    }

    val previewWave = remember(editorTab, name, basicShape, basicPeriodMs, basicAmp, basicSeconds, androidWave) {
        val safeName = name.ifBlank { "คลื่นใหม่" }
        if (editorTab == 0) {
            Wave.generateBasic(safeName, basicShape, basicPeriodMs, basicAmp, basicSeconds)
        } else {
            androidWave.copy(name = safeName).compile()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (editingIndex == null) tr("สร้างคลื่นบนกราฟ", "Graph Wave Creator") else tr("แก้ไขคลื่นบนกราฟ", "Graph Wave Editor"),
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "${"%.1f".format(previewWave.durationSeconds)} ${tr("วิ", "s")}",
                    fontSize = 11.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 510.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(tr("ชื่อคลื่น", "Wave Name")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = editorTab == 1,
                        onClick = { editorTab = 1 },
                        label = { Text(tr("แตะลากบนกราฟ (.pulse)", "Touch-Drag (.pulse)"), fontSize = 11.5.sp) },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = editorTab == 0,
                        onClick = { editorTab = 0 },
                        label = { Text(tr("รูปทรงพื้นฐาน", "Basic Shapes"), fontSize = 11.5.sp) },
                        modifier = Modifier.weight(1f)
                    )
                }

                if (editorTab == 0) {
                    StaticWavePreviewCanvas(previewWave, height = 56.dp)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            "steady" to tr("คงที่", "Steady"),
                            "sine" to tr("ไซน์", "Sine"),
                            "ramp" to tr("ไต่ระดับ", "Ramp"),
                            "beat" to tr("เคาะ", "Beat")
                        ).forEach { (k, lbl) ->
                            FilterChip(selected = basicShape == k, onClick = { basicShape = k }, label = { Text(lbl, fontSize = 12.sp) })
                        }
                    }
                    MinimalSlider(tr("คาบพัลส์", "Pulse Period"), "$basicPeriodMs ms (${1000 / basicPeriodMs.coerceAtLeast(1)} Hz)", basicPeriodMs.toFloat(), 10f..200f) {
                        basicPeriodMs = it.toInt()
                    }
                    MinimalSlider(tr("ระดับพัลส์สูงสุด", "Max Amplitude"), "$basicAmp%", basicAmp.toFloat(), 0f..100f) {
                        basicAmp = it.toInt()
                    }
                    MinimalSlider(tr("ระยะเวลาหนึ่งรอบ", "Cycle Duration"), "$basicSeconds ${tr("วิ", "s")}", basicSeconds.toFloat(), 1f..30f) {
                        basicSeconds = it.toInt()
                    }
                    OutlinedButton(
                        onClick = { onTestWave(previewWave) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Rounded.PlayArrow, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(tr("ทดสอบคลื่น (2 วิ)", "Test Wave (2s)"), fontSize = 12.sp)
                    }
                } else {
                    // Interactive Touch-Drag Wave Graph Editor!
                    val curVal = curSec.points.getOrNull(safeSelectedPt)?.level?.roundToInt() ?: 0
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            tr("ใช้นิ้วแตะลากจุดขึ้น–ลงเพื่อปรับ (0–100%)", "Drag points up/down (0–100%)"),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            "P${safeSelectedPt + 1}: $curVal%",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = TealAccentBright
                        )
                    }

                    InteractiveWaveGraphEditor(
                        levels = curSec.points.map { it.level },
                        selectedIndex = safeSelectedPt,
                        onSelectIndex = { selectedPointIdx = it },
                        onUpdatePoint = { ptIdx, newLevel ->
                            updateCurSection { s ->
                                s.copy(points = s.points.mapIndexed { i, p -> if (i == ptIdx) p.copy(level = newLevel) else p })
                            }
                        }
                    )

                    // Point Action Bar: + เพิ่มจุด | − ลบจุด P# | ▶ ทดสอบคลื่น
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(
                            onClick = {
                                if (curSec.points.size < 16) {
                                    updateCurSection { s -> s.copy(points = s.points + WavePoint(75.0, 1)) }
                                    selectedPointIdx = curSec.points.size
                                }
                            },
                            enabled = curSec.points.size < 16,
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                            shape = RoundedCornerShape(9.dp)
                        ) { Text(tr("+ เพิ่มจุด", "+ Add Pt"), fontSize = 11.sp) }

                        OutlinedButton(
                            onClick = {
                                if (curSec.points.size > 2) {
                                    val rmIdx = safeSelectedPt
                                    updateCurSection { s -> s.copy(points = s.points.filterIndexed { i, _ -> i != rmIdx }) }
                                    selectedPointIdx = (rmIdx - 1).coerceAtLeast(0)
                                }
                            },
                            enabled = curSec.points.size > 2,
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                            shape = RoundedCornerShape(9.dp)
                        ) { Text(tr("− ลบ P${safeSelectedPt + 1}", "− Del P${safeSelectedPt + 1}"), fontSize = 11.sp, color = CrimsonStop) }

                        OutlinedButton(
                            onClick = { onTestWave(previewWave) },
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                            shape = RoundedCornerShape(9.dp)
                        ) { Text(tr("▶ ทดสอบ", "▶ Test"), fontSize = 11.sp) }
                    }

                    // Fine-tune slider for the selected point (optional precision)
                    MinimalSlider(
                        label = "${tr("ปรับละเอียดจุด", "Fine Tune")} P${safeSelectedPt + 1}",
                        valueText = "$curVal%",
                        value = curVal.toFloat(),
                        range = 0f..100f
                    ) { nextVal ->
                        updateCurSection { s ->
                            s.copy(points = s.points.mapIndexed { i, p -> if (i == safeSelectedPt) p.copy(level = nextVal.toDouble()) else p })
                        }
                    }

                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(tr("ความเร็ว:", "Speed:"), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        listOf(1, 2, 4).forEach { spd ->
                            FilterChip(
                                selected = androidWave.speed == spd,
                                onClick = { androidWave = androidWave.copy(speed = spd) },
                                label = { Text("${spd}×", fontSize = 11.5.sp) }
                            )
                        }
                    }
                    MinimalSlider(tr("พักท้ายรอบ (Rest)", "End Rest"), "${androidWave.rest * 100} ms", androidWave.rest.toFloat(), 0f..40f) {
                        androidWave = androidWave.copy(rest = it.toInt())
                    }

                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        androidWave.sections.forEachIndexed { idx, _ ->
                            FilterChip(
                                selected = idx == curSectionIdx,
                                onClick = { sectionIdx = idx; selectedPointIdx = 0 },
                                label = { Text("${tr("ช่วง", "Sec")} ${idx + 1}", fontSize = 11.5.sp) }
                            )
                        }
                        if (androidWave.sections.size < 10) {
                            OutlinedButton(
                                onClick = {
                                    androidWave = androidWave.copy(sections = androidWave.sections + WaveSection())
                                    sectionIdx = androidWave.sections.lastIndex
                                    selectedPointIdx = 0
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                            ) { Text(tr("+ช่วง", "+Sec"), fontSize = 11.sp) }
                        }
                        if (androidWave.sections.size > 1) {
                            TextButton(
                                onClick = {
                                    androidWave = androidWave.copy(
                                        sections = androidWave.sections.filterIndexed { i, _ -> i != curSectionIdx }
                                    )
                                    sectionIdx = (curSectionIdx - 1).coerceAtLeast(0)
                                    selectedPointIdx = 0
                                },
                                contentPadding = PaddingValues(horizontal = 6.dp)
                            ) { Text(tr("ลบช่วง", "Del"), fontSize = 11.sp, color = CrimsonStop) }
                        }
                    }

                    val startMs = AndroidWave.PERIODS[curSec.start.coerceIn(0, AndroidWave.PERIODS.lastIndex)]
                    val endMs = AndroidWave.PERIODS[curSec.end.coerceIn(0, AndroidWave.PERIODS.lastIndex)]
                    MinimalSlider(tr("คาบเริ่มช่วง", "Start Period"), "$startMs ms (${1000 / startMs} Hz)", curSec.start.toFloat(), 0f..AndroidWave.PERIODS.lastIndex.toFloat()) {
                        updateCurSection { s -> s.copy(start = it.toInt()) }
                    }
                    MinimalSlider(tr("คาบปลายช่วง", "End Period"), "$endMs ms (${1000 / endMs} Hz)", curSec.end.toFloat(), 0f..AndroidWave.PERIODS.lastIndex.toFloat()) {
                        updateCurSection { s -> s.copy(end = it.toInt()) }
                    }
                    MinimalSlider(tr("ความยาวช่วง", "Section Length"), "${AndroidWave.DURATIONS[curSec.duration.coerceIn(0, AndroidWave.DURATIONS.lastIndex)]}", curSec.duration.toFloat(), 0f..60f) {
                        updateCurSection { s -> s.copy(duration = it.toInt()) }
                    }
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf(
                            1 to tr("คาบคงที่", "Fixed"),
                            2 to tr("ไล่ทั้งช่วง", "Sweep"),
                            3 to tr("ไล่ในรอบ", "Per Cycle"),
                            4 to tr("ไล่ทีละรอบ", "Per Rep")
                        ).forEach { (mVal, lbl) ->
                            FilterChip(selected = curSec.mode == mVal, onClick = { updateCurSection { s -> s.copy(mode = mVal) } }, label = { Text(lbl, fontSize = 11.sp) })
                        }
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (editingIndex != null) {
                    OutlinedButton(onClick = { onSave(previewWave.copy(name = "${previewWave.name} (ใหม่)"), true) }) {
                        Text(tr("บันทึกเป็นใหม่", "Save New"), fontSize = 12.sp)
                    }
                }
                Button(onClick = { onSave(previewWave, false) }) {
                    Text(tr("บันทึก", "Save"), fontSize = 12.5.sp)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(tr("ยกเลิก", "Cancel")) }
        }
    )
}
