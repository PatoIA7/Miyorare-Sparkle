package org.koitharu.kotatsu.details.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.core.prefs.VisualEffectLevel
import org.koitharu.kotatsu.core.ui.LocalMiyorareVisualPalette
import org.koitharu.kotatsu.core.ui.MiyorareVisualTokens
import org.koitharu.kotatsu.details.ui.model.HistoryInfo
import org.koitharu.kotatsu.list.domain.ReadingProgress
import kotlin.math.PI
import kotlin.math.sin

@Composable
internal fun WavyProgressBar(progress: Float, color: Color, trackColor: Color, modifier: Modifier) {
	val palette = LocalMiyorareVisualPalette.current
	val animatedProgress by animateFloatAsState(
		targetValue = progress.coerceIn(0f, 1f),
		animationSpec = tween(
			durationMillis = if (palette.isModern) MiyorareVisualTokens.MOTION_EMPHASIZED_MS else 600,
		),
		label = "progress",
	)
	val phase = if (palette.isModern) {
		// Modern keeps the expressive wave but only moves while the progress value itself changes.
		// This avoids a permanent animation loop on a long, scrollable details screen.
		animatedProgress * (2f * PI).toFloat()
	} else {
		val transition = rememberInfiniteTransition(label = "wave")
		val classicPhase by transition.animateFloat(
			initialValue = 0f,
			targetValue = (2f * PI).toFloat(),
			animationSpec = infiniteRepeatable(tween(1300, easing = LinearEasing), RepeatMode.Restart),
			label = "phase",
		)
		classicPhase
	}
	// Material 3 Expressive flattens the wave outside [0.1, 0.9]. Ramping the amplitude across
	// those two bands instead of snapping lets the wave grow out of — and settle back into —
	// the flat line as the progress animates.
	val amplitudeFraction = when {
		animatedProgress < FULL_AMPLITUDE_MIN -> animatedProgress / FULL_AMPLITUDE_MIN
		animatedProgress > FULL_AMPLITUDE_MAX -> (1f - animatedProgress) / (1f - FULL_AMPLITUDE_MAX)
		else -> 1f
	}.coerceIn(0f, 1f)
	Canvas(modifier = modifier) {
		val midY = size.height / 2f
		val stroke = TRACK_THICKNESS.dp.toPx()
		val amplitude = WAVE_AMPLITUDE.dp.toPx() * amplitudeFraction
		val waveLength = WAVELENGTH.dp.toPx()
		val stopRadius = STOP_INDICATOR_SIZE.dp.toPx() / 2f
		// The gap between the active indicator and the track closes over the last percent,
		// so a finished bar reads as one continuous line.
		val gap = GAP_SIZE.dp.toPx() *
			((1f - animatedProgress).coerceAtMost(GAP_RAMP_THRESHOLD) / GAP_RAMP_THRESHOLD)
		val activeW = size.width * animatedProgress
		val trackStart = activeW + gap
		if (trackStart < size.width - stroke / 2f) {
			drawLine(
				color = trackColor,
				start = Offset(trackStart, midY),
				end = Offset(size.width - stroke / 2f, midY),
				strokeWidth = stroke,
				cap = StrokeCap.Round,
			)
		}
		if (activeW > 0f) {
			val path = Path().apply {
				moveTo(0f, midY + amplitude * sin(phase))
				var x = 0f
				while (x < activeW) {
					lineTo(x, midY + amplitude * sin((x / waveLength) * 2f * PI.toFloat() + phase))
					x += 3f
				}
				lineTo(activeW, midY + amplitude * sin((activeW / waveLength) * 2f * PI.toFloat() + phase))
			}
			drawPath(
				path = path,
				color = color,
				style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round),
			)
		}
		drawCircle(color = color, radius = stopRadius, center = Offset(size.width - stopRadius, midY))
	}
}

// Material 3 Expressive linear wavy progress indicator tokens.
private const val TRACK_THICKNESS = 4f
private const val WAVE_AMPLITUDE = 3f
private const val WAVELENGTH = 40f
private const val GAP_SIZE = 4f
private const val STOP_INDICATOR_SIZE = 4f
private const val GAP_RAMP_THRESHOLD = 0.01f
private const val FULL_AMPLITUDE_MIN = 0.1f
private const val FULL_AMPLITUDE_MAX = 0.9f

private fun withTime(base: String, info: HistoryInfo, res: android.content.res.Resources): String {
	val time = info.estimatedTime?.formatShort(res) ?: return base
	return res.getString(R.string.chapters_time_pattern, base, time)
}
