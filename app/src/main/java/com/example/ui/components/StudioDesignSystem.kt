package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.AmberMeter
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.EmeraldDeep
import com.example.ui.theme.EmeraldMeter
import com.example.ui.theme.GoldAntique
import com.example.ui.theme.GoldBright
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlin.math.abs
import kotlin.math.sin

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MihrabStudioTopBar(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    actions: @Composable () -> Unit = {}
) {
    TopAppBar(
        title = {
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onBackground
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = GoldAntique,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        },
        navigationIcon = {
            if (onBack != null) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("top_bar_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = GoldBright
                    )
                }
            }
        },
        actions = { actions() },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.background.copy(alpha = 0.96f)
        )
    )
}

@Composable
fun LuxuryStudioCard(
    modifier: Modifier = Modifier,
    highlightGold: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        ),
        border = BorderStroke(
            width = if (highlightGold) 1.2.dp else 1.dp,
            color = if (highlightGold) GoldAntique.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outline
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            content = content
        )
    }
}

@Composable
fun GoldHairlineDivider(modifier: Modifier = Modifier) {
    HorizontalDivider(
        modifier = modifier,
        thickness = 1.dp,
        color = GoldAntique.copy(alpha = 0.25f)
    )
}

@Composable
fun StudioMetricBadge(
    label: String,
    value: String,
    icon: ImageVector? = null,
    accentColor: Color = GoldBright,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = EmeraldDeep.copy(alpha = 0.6f),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.3f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (icon != null) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(accentColor.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = label,
                        tint = accentColor,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Column {
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = accentColor,
                    maxLines = 1
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun StudioStatusPill(
    text: String,
    color: Color = EmeraldBright,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = color.copy(alpha = 0.15f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.5f))
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            maxLines = 1
        )
    }
}

@Composable
fun LiveWaveformCanvas(
    amplitudes: List<Float>,
    isActive: Boolean,
    playheadFraction: Float? = null,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "wave_pulse")
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF07130F), Color(0xFF0C1D17), Color(0xFF07130F))
                )
            )
            .border(1.dp, GoldAntique.copy(alpha = 0.3f), RoundedCornerShape(14.dp))
    ) {
        val midY = size.height / 2f
        // Center zero-line
        drawLine(
            color = GoldAntique.copy(alpha = 0.25f),
            start = Offset(0f, midY),
            end = Offset(size.width, midY),
            strokeWidth = 1.dp.toPx()
        )
        // Subtle dB grid lines
        listOf(0.25f, 0.75f).forEach { yFrac ->
            drawLine(
                color = Color.White.copy(alpha = 0.06f),
                start = Offset(0f, size.height * yFrac),
                end = Offset(size.width, size.height * yFrac),
                strokeWidth = 1f
            )
        }

        val count = amplitudes.size.coerceAtLeast(1)
        val barSlot = size.width / count.toFloat()
        val barWidth = (barSlot * 0.65f).coerceAtLeast(2f)
        val activeScale = if (isActive) pulse else 1f

        amplitudes.forEachIndexed { index, rawAmp ->
            val amp = rawAmp.coerceIn(0.02f, 1f) * activeScale
            val halfH = (size.height * 0.44f) * amp
            val x = index * barSlot + barSlot / 2f
            val color = when {
                rawAmp > 0.94f -> CrimsonAlert
                rawAmp > 0.78f -> GoldBright
                else -> EmeraldBright
            }
            drawLine(
                color = color,
                start = Offset(x, midY - halfH),
                end = Offset(x, midY + halfH),
                strokeWidth = barWidth,
                cap = StrokeCap.Round
            )
        }

        if (playheadFraction != null) {
            val px = (playheadFraction.coerceIn(0f, 1f)) * size.width
            drawLine(
                color = GoldBright,
                start = Offset(px, 0f),
                end = Offset(px, size.height),
                strokeWidth = 2.dp.toPx()
            )
        }
    }
}

@Composable
fun StereoVuMeterBar(
    rmsDb: Float,
    peakDb: Float,
    isClipping: Boolean,
    label: String,
    modifier: Modifier = Modifier
) {
    val rmsNorm = ((rmsDb + 60f) / 60f).coerceIn(0f, 1f)
    val peakNorm = ((peakDb + 60f) / 60f).coerceIn(0f, 1f)

    Column(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = String.format("RMS %.1f dBFS | PK %.1f dBFS", rmsDb, peakDb),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isClipping) CrimsonAlert else GoldBright
                )
                if (isClipping) {
                    Text(
                        text = "CLIP",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = CrimsonAlert
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(14.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(Color(0xFF0A110F))
                .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(7.dp))
        ) {
            val rmsWidth = size.width * rmsNorm
            drawRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(EmeraldMeter, GoldAntique, AmberMeter, CrimsonAlert)
                ),
                size = Size(rmsWidth, size.height)
            )
            val peakX = (size.width * peakNorm).coerceIn(2f, size.width - 2f)
            drawLine(
                color = if (isClipping) CrimsonAlert else Color.White,
                start = Offset(peakX, 0f),
                end = Offset(peakX, size.height),
                strokeWidth = 2.5.dp.toPx()
            )
        }
    }
}

@Composable
fun FrequencySpectrumCanvas(
    magnitudesDb: List<Float>,
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF08110E))
            .border(1.dp, GoldAntique.copy(alpha = 0.3f), RoundedCornerShape(14.dp))
    ) {
        if (magnitudesDb.isEmpty()) return@Canvas
        val w = size.width
        val h = size.height
        // Horizontal dB lines (-60, -40, -20, 0)
        listOf(0.25f, 0.5f, 0.75f).forEach { f ->
            drawLine(
                color = Color.White.copy(alpha = 0.07f),
                start = Offset(0f, h * f),
                end = Offset(w, h * f),
                strokeWidth = 1f
            )
        }

        val path = Path()
        val fillPath = Path()
        val step = w / (magnitudesDb.size - 1).coerceAtLeast(1)

        magnitudesDb.forEachIndexed { idx, db ->
            val norm = ((db + 80f) / 80f).coerceIn(0f, 1f)
            val x = idx * step
            val y = h - (norm * h * 0.9f) - h * 0.05f
            if (idx == 0) {
                path.moveTo(x, y)
                fillPath.moveTo(x, h)
                fillPath.lineTo(x, y)
            } else {
                path.lineTo(x, y)
                fillPath.lineTo(x, y)
            }
        }
        fillPath.lineTo(w, h)
        fillPath.close()

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(GoldAntique.copy(alpha = 0.38f), EmeraldDeep.copy(alpha = 0.05f))
            )
        )
        drawPath(
            path = path,
            color = GoldBright,
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
        )
    }
}

@Composable
fun SpectrogramCanvas(
    columns: List<List<Float>>,
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF050A08))
            .border(1.dp, GoldAntique.copy(alpha = 0.25f), RoundedCornerShape(14.dp))
    ) {
        if (columns.isEmpty()) return@Canvas
        val colW = size.width / columns.size.toFloat()
        columns.forEachIndexed { xIdx, bins ->
            if (bins.isEmpty()) return@forEachIndexed
            val binH = size.height / bins.size.toFloat()
            bins.forEachIndexed { yIdx, norm ->
                val clamped = norm.coerceIn(0f, 1f)
                val color = when {
                    clamped > 0.8f -> GoldBright
                    clamped > 0.55f -> GoldAntique
                    clamped > 0.3f -> EmeraldBright
                    clamped > 0.12f -> EmeraldDeep
                    else -> Color(0xFF08120F)
                }
                val top = size.height - ((yIdx + 1) * binH)
                drawRect(
                    color = color,
                    topLeft = Offset(xIdx * colW, top),
                    size = Size(colW + 0.8f, binH + 0.8f)
                )
            }
        }
    }
}

@Composable
fun StudioEmptyState(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    LuxuryStudioCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(EmeraldDeep),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = GoldBright,
                    modifier = Modifier.size(28.dp)
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

fun formatDurationMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val hours = totalSec / 3600L
    val mins = (totalSec % 3600L) / 60L
    val secs = totalSec % 60L
    val tenths = ((ms % 1000L) / 100L).coerceIn(0L, 9L)
    return if (hours > 0) {
        String.format("%02d:%02d:%02d", hours, mins, secs)
    } else {
        String.format("%02d:%02d.%d", mins, secs, tenths)
    }
}

fun buildSyntheticPreviewWave(seed: Int, bars: Int = 48): List<Float> =
    List(bars) { i ->
        val v = abs(sin((i + 1) * 0.35f + seed * 0.7f) * 0.65f + sin(i * 0.9f) * 0.25f)
        v.coerceIn(0.08f, 0.95f)
    }
