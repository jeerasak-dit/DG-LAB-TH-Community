@file:OptIn(ExperimentalMaterial3Api::class)

package com.dglab.android.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dglab.android.LiveWavePoint
import com.dglab.android.core.Wave
import com.dglab.android.ui.theme.*
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

@Composable
fun MinimalCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    borderColor: Color = MaterialTheme.colorScheme.outline,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        tonalElevation = 0.dp
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            content = content
        )
    }
}

@Composable
fun ExpandableCard(
    title: String,
    subtitle: String? = null,
    initiallyExpanded: Boolean = false,
    accentColor: Color? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    var expanded by remember { mutableStateOf(initiallyExpanded) }
    val titleCol = accentColor ?: MaterialTheme.colorScheme.onSurface
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(horizontal = 14.dp, vertical = 11.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(title, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = titleCol)
                    if (!subtitle.isNullOrBlank()) {
                        Text(subtitle, fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    content = content
                )
            }
        }
    }
}

@Composable
fun MinimalSwitchRow(
    label: String,
    subtitle: String? = null,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f).padding(end = 8.dp)) {
            Text(label, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface)
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Switch(checked = checked, enabled = enabled, onCheckedChange = onCheckedChange)
    }
}

@Composable
fun MinimalSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    enabled: Boolean = true,
    steps: Int = 0,
    onValueChange: (Float) -> Unit
) {
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(valueText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            steps = steps,
            enabled = enabled
        )
    }
}

@Composable
fun AudioMeterBar(
    label: String,
    level: Float,
    barColor: Color,
    modifier: Modifier = Modifier
) {
    val pct = (level * 100f).roundToInt().coerceIn(0, 100)
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(46.dp))
        Box(
            modifier = Modifier
                .weight(1f)
                .height(7.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(level.coerceIn(0f, 1f))
                    .clip(RoundedCornerShape(4.dp))
                    .background(barColor)
            )
        }
        Text("$pct%", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = barColor, modifier = Modifier.width(34.dp))
    }
}

@Composable
fun LiveWaveformCanvas(
    history: List<LiveWavePoint>,
    graphViewMode: Int, // 0 = คลื่นสด, 1 = ระดับ & ความร้อน
    playing: Boolean,
    paused: Boolean,
    hzA: Int,
    hzB: Int,
    heatA: Int,
    heatB: Int,
    darkMode: Boolean,
    modifier: Modifier = Modifier
) {
    val bgTop = if (darkMode) Color(0xFF04060A) else Color(0xFF0F172A)
    val bgBot = if (darkMode) Color(0xFF0B111C) else Color(0xFF1E293B)
    val gridCol = Color(0xFF283548)
    val colorA = TealAccentBright
    val colorB = BlueChannelBBright
    val colorHeatA = Color(0xFFF59E0B)
    val colorHeatB = Color(0xFFEF4444)
    val dashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(10f, 6f), 0f) }

    val statusDotColor = when {
        playing -> Color(0xFF22C55E)
        paused -> Color(0xFFF59E0B)
        else -> Color(0xFF64748B)
    }
    val isEn = LocalIsEnglish.current
    val statusLabel = when {
        graphViewMode == 1 -> if (isEn) "Level & Heat" else "ระดับ & ความร้อน"
        playing -> if (isEn) "Live Waveform" else "คลื่นสด (Live)"
        paused -> if (isEn) "Paused (Holding)" else "หยุดชั่วคราว (คงเวลา)"
        else -> if (isEn) "Live Waveform (Ready)" else "คลื่นสด (รอเริ่ม)"
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = bgTop,
        border = BorderStroke(1.dp, if (darkMode) DarkBorder else Color(0xFF334155))
    ) {
        Column(Modifier.padding(horizontal = 9.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.size(7.dp).clip(CircleShape).background(statusDotColor))
                    Text(statusLabel, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFFE2E8F0))
                }
                if (graphViewMode == 0) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("A ${if (hzA > 0) "${hzA}Hz" else "—"}", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = colorA)
                        Text("B ${if (hzB > 0) "${hzB}Hz" else "—"}", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = colorB)
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Heat A ${heatA}%", fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = colorHeatA)
                        Text("B ${heatB}%", fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = colorHeatB)
                    }
                }
            }

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(60.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(Brush.verticalGradient(listOf(bgTop, bgBot)))
            ) {
                val w = size.width
                val h = size.height
                val padTop = 6f
                val padBot = 5f
                val usableH = (h - padTop - padBot).coerceAtLeast(1f)

                for (g in 1..3) {
                    val y = padTop + usableH * (g / 4f)
                    drawLine(
                        color = gridCol.copy(alpha = 0.5f),
                        start = Offset(0f, y),
                        end = Offset(w, y),
                        strokeWidth = 1f
                    )
                }

                if (history.size < 2) return@Canvas
                val stepX = w / (history.size - 1).toFloat()

                fun drawChannel(selector: (LiveWavePoint) -> Float, strokeColor: Color, fillAlpha: Float, dashed: Boolean = false) {
                    val strokePath = Path()
                    val fillPath = Path()
                    history.forEachIndexed { idx, pt ->
                        val x = idx * stepX
                        val y = padTop + usableH * (1f - selector(pt).coerceIn(0f, 1f))
                        if (idx == 0) {
                            strokePath.moveTo(x, y)
                            fillPath.moveTo(x, h - padBot)
                            fillPath.lineTo(x, y)
                        } else {
                            strokePath.lineTo(x, y)
                            fillPath.lineTo(x, y)
                        }
                    }
                    fillPath.lineTo(w, h - padBot)
                    fillPath.close()

                    if (fillAlpha > 0f) {
                        drawPath(
                            path = fillPath,
                            brush = Brush.verticalGradient(
                                listOf(strokeColor.copy(alpha = fillAlpha), strokeColor.copy(alpha = 0.02f))
                            )
                        )
                    }
                    drawPath(
                        path = strokePath,
                        color = strokeColor,
                        style = Stroke(
                            width = if (dashed) 2.2f else 3.0f,
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round,
                            pathEffect = if (dashed) dashEffect else null
                        )
                    )
                    if (!dashed) {
                        val lastAmp = selector(history.last()).coerceIn(0f, 1f)
                        if (playing && lastAmp > 0.01f) {
                            val lastY = padTop + usableH * (1f - lastAmp)
                            drawCircle(color = strokeColor.copy(alpha = 0.35f), radius = 8f, center = Offset(w - 2f, lastY))
                            drawCircle(color = Color.White, radius = 3.5f, center = Offset(w - 2f, lastY))
                        }
                    }
                }

                if (graphViewMode == 0) {
                    drawChannel({ it.ampB }, colorB, 0.18f)
                    drawChannel({ it.ampA }, colorA, 0.30f)
                } else {
                    drawChannel({ it.levelB }, colorB, 0.14f)
                    drawChannel({ it.levelA }, colorA, 0.24f)
                    drawChannel({ it.heatB }, colorHeatB, 0f, dashed = true)
                    drawChannel({ it.heatA }, colorHeatA, 0f, dashed = true)
                }
            }
        }
    }
}

@Composable
fun InteractiveWaveGraphEditor(
    levels: List<Double>,
    selectedIndex: Int,
    onSelectIndex: (Int) -> Unit,
    onUpdatePoint: (Int, Double) -> Unit,
    modifier: Modifier = Modifier
) {
    val currentLevels by rememberUpdatedState(levels)
    val currentOnSelect by rememberUpdatedState(onSelectIndex)
    val currentOnUpdate by rememberUpdatedState(onUpdatePoint)
    val dashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f) }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = Color(0xFF04060A),
        border = BorderStroke(1.dp, DarkBorder)
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(172.dp)
                .pointerInput(currentLevels.size) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val count = currentLevels.size
                        if (count < 2) return@awaitEachGesture

                        val padX = 28f
                        val padTop = 20f
                        val padBot = 20f
                        val usableW = (size.width - padX * 2f).coerceAtLeast(1f)
                        val usableH = (size.height - padTop - padBot).coerceAtLeast(1f)

                        fun pickNearest(xPos: Float): Int {
                            var best = 0
                            var bestDist = Float.MAX_VALUE
                            for (i in 0 until count) {
                                val px = padX + usableW * (i.toFloat() / (count - 1).toFloat())
                                val d = abs(px - xPos)
                                if (d < bestDist) {
                                    bestDist = d
                                    best = i
                                }
                            }
                            return best
                        }

                        fun levelFromY(yPos: Float): Double {
                            val norm = 1f - ((yPos - padTop) / usableH).coerceIn(0f, 1f)
                            return (norm * 100.0).roundToInt().toDouble().coerceIn(0.0, 100.0)
                        }

                        val activeIdx = pickNearest(down.position.x)
                        currentOnSelect(activeIdx)
                        currentOnUpdate(activeIdx, levelFromY(down.position.y))
                        down.consume()

                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull() ?: break
                            if (!change.pressed) break
                            currentOnUpdate(activeIdx, levelFromY(change.position.y))
                            change.consume()
                        }
                    }
                }
        ) {
            val w = size.width
            val h = size.height
            val padX = 28f
            val padTop = 20f
            val padBot = 20f
            val usableW = (w - padX * 2f).coerceAtLeast(1f)
            val usableH = (h - padTop - padBot).coerceAtLeast(1f)

            // Reference horizontal lines (100%, 50%, 0%)
            for (row in 0..2) {
                val y = padTop + usableH * (row / 2f)
                drawLine(
                    color = Color(0xFF1E293B),
                    start = Offset(padX, y),
                    end = Offset(w - padX, y),
                    strokeWidth = 1.5f,
                    pathEffect = dashEffect
                )
            }

            if (levels.size < 2) return@Canvas
            val strokePath = Path()
            val fillPath = Path()
            val pts = ArrayList<Offset>(levels.size)

            levels.forEachIndexed { i, lv ->
                val x = padX + usableW * (i.toFloat() / (levels.size - 1).toFloat())
                val y = padTop + usableH * (1f - (lv.toFloat() / 100f).coerceIn(0f, 1f))
                pts.add(Offset(x, y))
                // Vertical guide
                drawLine(Color(0xFF141B29), Offset(x, padTop), Offset(x, h - padBot), strokeWidth = 1f)
                if (i == 0) {
                    strokePath.moveTo(x, y)
                    fillPath.moveTo(x, h - padBot)
                    fillPath.lineTo(x, y)
                } else {
                    strokePath.lineTo(x, y)
                    fillPath.lineTo(x, y)
                }
            }
            fillPath.lineTo(pts.last().x, h - padBot)
            fillPath.close()

            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    listOf(TealAccentBright.copy(alpha = 0.28f), TealAccentBright.copy(alpha = 0.03f))
                )
            )
            drawPath(
                path = strokePath,
                color = TealAccentBright,
                style = Stroke(width = 4.0f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )

            // Draw draggable control nodes
            pts.forEachIndexed { i, center ->
                val isSel = i == selectedIndex
                if (isSel) {
                    drawCircle(TealAccentBright.copy(alpha = 0.28f), radius = 22f, center = center)
                    drawCircle(TealAccentBright, radius = 12f, center = center)
                    drawCircle(Color.White, radius = 5f, center = center)
                } else {
                    drawCircle(Color(0xFF0B0E14), radius = 10f, center = center)
                    drawCircle(TealAccentBright, radius = 10f, center = center, style = Stroke(width = 3f))
                    drawCircle(TealAccentBright, radius = 3.5f, center = center)
                }
            }
        }
    }
}

@Composable
fun CivetPressureGraphCanvas(
    history: List<Double>,
    blueLineKpa: Double,
    redLineKpa: Double,
    currentKpa: Double?,
    darkMode: Boolean,
    modifier: Modifier = Modifier
) {
    val bg = if (darkMode) Color(0xFF04060A) else Color(0xFF0F172A)
    val dashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f) }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val isEn = LocalIsEnglish.current
            Text(
                if (isEn) "— — Red ${"%.1f".format(redLineKpa)} kPa (Rest)" else "— — เส้นแดง ${"%.1f".format(redLineKpa)} kPa (พัก)",
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFFF87171)
            )
            Text(
                if (isEn) "— — Blue ${"%.1f".format(blueLineKpa)} kPa (Resume)" else "— — เส้นน้ำเงิน ${"%.1f".format(blueLineKpa)} kPa (เล่นต่อ)",
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = BlueChannelBBright
            )
        }
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(10.dp),
            color = bg,
            border = BorderStroke(1.dp, if (darkMode) DarkBorder else Color(0xFF334155))
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(104.dp)
                    .padding(horizontal = 4.dp, vertical = 6.dp)
            ) {
                val w = size.width
                val h = size.height
                val maxObserved = history.maxOrNull() ?: 0.0
                val maxScale = max(25.0, max(redLineKpa * 1.25, maxObserved * 1.15)).toFloat()

                fun yOf(kpa: Double): Float {
                    val norm = (kpa.toFloat() / maxScale).coerceIn(0f, 1f)
                    return h * (1f - norm)
                }

                for (g in 1..3) {
                    val gy = h * (g / 4f)
                    drawLine(Color(0xFF1E293B), Offset(0f, gy), Offset(w, gy), strokeWidth = 1f)
                }

                val yRed = yOf(redLineKpa)
                val yBlue = yOf(blueLineKpa)
                drawLine(Color(0xFFEF4444), Offset(0f, yRed), Offset(w, yRed), strokeWidth = 2.4f, pathEffect = dashEffect)
                drawLine(Color(0xFF3B82F6), Offset(0f, yBlue), Offset(w, yBlue), strokeWidth = 2.4f, pathEffect = dashEffect)

                val data = if (history.isEmpty() && currentKpa != null) listOf(currentKpa, currentKpa) else history
                if (data.size >= 2) {
                    val stepX = w / (data.size - 1).toFloat()
                    val strokePath = Path()
                    val fillPath = Path()
                    data.forEachIndexed { idx, v ->
                        val x = idx * stepX
                        val y = yOf(v)
                        if (idx == 0) {
                            strokePath.moveTo(x, y)
                            fillPath.moveTo(x, h)
                            fillPath.lineTo(x, y)
                        } else {
                            strokePath.lineTo(x, y)
                            fillPath.lineTo(x, y)
                        }
                    }
                    fillPath.lineTo(w, h)
                    fillPath.close()

                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            listOf(TealAccentBright.copy(alpha = 0.25f), TealAccentBright.copy(alpha = 0.02f))
                        )
                    )
                    drawPath(
                        path = strokePath,
                        color = TealAccentBright,
                        style = Stroke(width = 3.2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                    val lastY = yOf(data.last())
                    drawCircle(TealAccentBright.copy(alpha = 0.35f), radius = 8f, center = Offset(w - 2f, lastY))
                    drawCircle(Color.White, radius = 3.5f, center = Offset(w - 2f, lastY))
                }
            }
        }
    }
}

@Composable
fun StaticWavePreviewCanvas(
    wave: Wave,
    height: Dp = 36.dp,
    lineColor: Color = MaterialTheme.colorScheme.secondary,
    modifier: Modifier = Modifier
) {
    val surfaceVar = MaterialTheme.colorScheme.surfaceVariant
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(8.dp))
            .background(surfaceVar)
    ) {
        val samples = ArrayList<Float>(wave.frames.size * 4)
        for (f in wave.frames) {
            for (j in 0 until 4) {
                samples.add((f[4 + j].toInt() and 0xFF) / 100f)
            }
        }
        if (samples.isEmpty()) return@Canvas
        val count = samples.size.coerceAtMost(120)
        val stride = (samples.size.toFloat() / count).coerceAtLeast(1f)
        val w = size.width
        val h = size.height
        val pad = 4f
        val usableH = (h - pad * 2f).coerceAtLeast(1f)
        val strokePath = Path()
        val fillPath = Path()

        for (i in 0 until count) {
            val sIdx = (i * stride).toInt().coerceIn(0, samples.lastIndex)
            val x = if (count <= 1) w else w * i / (count - 1).toFloat()
            val y = pad + usableH * (1f - samples[sIdx])
            if (i == 0) {
                strokePath.moveTo(x, y)
                fillPath.moveTo(x, h - pad)
                fillPath.lineTo(x, y)
            } else {
                strokePath.lineTo(x, y)
                fillPath.lineTo(x, y)
            }
        }
        fillPath.lineTo(w, h - pad)
        fillPath.close()

        drawPath(fillPath, color = lineColor.copy(alpha = 0.16f))
        drawPath(strokePath, color = lineColor, style = Stroke(width = 2.4f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
fun WavePickerDialog(
    title: String,
    waves: List<Wave>,
    selectedName: String?,
    onSelect: (Int, Wave) -> Unit,
    onDismiss: () -> Unit
) {
    val isEn = LocalIsEnglish.current
    var query by remember { mutableStateOf("") }
    val filtered = remember(waves, query, isEn) {
        waves.mapIndexed { idx, w -> idx to w }
            .filter {
                query.isBlank() ||
                    it.second.name.contains(query, ignoreCase = true) ||
                    it.second.displayName(isEn).contains(query, ignoreCase = true)
            }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontSize = 16.sp, fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.fillMaxWidth().heightIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text(tr("ค้นหาคลื่น…", "Search waves…"), fontSize = 13.sp) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    itemsIndexed(filtered) { _, (origIdx, w) ->
                        val isSel = w.name == selectedName
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSelect(origIdx, w)
                                    onDismiss()
                                },
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSel) MaterialTheme.colorScheme.secondary.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, if (isSel) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outline)
                        ) {
                            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(w.displayName(isEn), fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp)
                                    Text("${"%.1f".format(w.durationSeconds)} ${tr("วิ", "s")}", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                StaticWavePreviewCanvas(w, height = 24.dp)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(tr("ปิด", "Close")) }
        }
    )
}

@Composable
fun LanguageFlagButton(
    isEnglish: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.clickable { onClick() },
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFF141923),
        border = BorderStroke(1.dp, Color(0xFF334155))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Canvas(
                modifier = Modifier
                    .width(22.dp)
                    .height(15.dp)
                    .clip(RoundedCornerShape(2.5.dp))
            ) {
                val w = size.width
                val h = size.height
                if (!isEnglish) {
                    drawRect(Color(0xFFA51931), Offset.Zero, Size(w, h))
                    drawRect(Color(0xFFF4F5F8), Offset(0f, h / 6f), Size(w, h * 4f / 6f))
                    drawRect(Color(0xFF2D2A4A), Offset(0f, h * 2f / 6f), Size(w, h * 2f / 6f))
                } else {
                    drawRect(Color.White, Offset.Zero, Size(w, h))
                    val stripeH = h / 13f
                    for (i in 0 until 13 step 2) {
                        drawRect(Color(0xFFB22234), Offset(0f, i * stripeH), Size(w, stripeH))
                    }
                    val cw = w * 0.45f
                    val ch = stripeH * 7f
                    drawRect(Color(0xFF3C3B6E), Offset.Zero, Size(cw, ch))
                    for (r in 0..2) {
                        for (c in 0..2) {
                            drawCircle(
                                color = Color.White,
                                radius = 0.85f,
                                center = Offset(cw * (c + 0.7f) / 3.4f, ch * (r + 0.7f) / 3.4f)
                            )
                        }
                    }
                }
            }
            Text(
                text = if (isEnglish) "EN" else "TH",
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFFE2E8F0)
            )
        }
    }
}
