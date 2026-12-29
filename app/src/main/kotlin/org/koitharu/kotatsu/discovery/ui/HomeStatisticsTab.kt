package org.koitharu.kotatsu.discovery.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.koitharu.kotatsu.R

private fun formatHour12Label(hour24: Int): String = when {
	hour24 == 0 -> "12 AM"
	hour24 < 12 -> "$hour24 AM"
	hour24 == 12 -> "12 PM"
	else -> "${hour24 - 12} PM"
}

@Composable
private fun localizedRhythmSummary(activity: HomeHourlyActivity): String {
	val peak = activity.peakHour ?: return stringResource(R.string.home_hub_rhythm_empty)
	val hourLabel = remember(peak) { formatHour12Label(peak) }
	return when (peak) {
		in 5..11 -> stringResource(R.string.home_hub_rhythm_morning, hourLabel)
		in 12..16 -> stringResource(R.string.home_hub_rhythm_afternoon, hourLabel)
		in 17..21 -> stringResource(R.string.home_hub_rhythm_evening, hourLabel)
		else -> stringResource(R.string.home_hub_rhythm_night, hourLabel)
	}
}

@Composable
fun HomeStatisticsTab(
	snapshot: HomeSummarySnapshot,
	selectedTimeframe: HomeSummaryTimeframe,
	onTimeframeSelect: (HomeSummaryTimeframe) -> Unit,
	bottomInset: Dp,
	modifier: Modifier = Modifier,
) {
	val cs = MaterialTheme.colorScheme
	val timeframes = remember { HomeSummaryTimeframe.entries }

	LazyColumn(
		modifier = modifier.fillMaxSize(),
		contentPadding = PaddingValues(
			top = 10.dp,
			bottom = bottomInset + FLOATING_NAV_BOTTOM_CLEARANCE,
		),
		verticalArrangement = Arrangement.spacedBy(16.dp),
	) {
		// Timeframe filter chips
		item(key = "timeframe_chips", contentType = "stats_timeframe_chips") {
			LazyRow(
				modifier = Modifier.fillMaxWidth(),
				contentPadding = PaddingValues(horizontal = 16.dp),
				horizontalArrangement = Arrangement.spacedBy(8.dp),
			) {
				items(
					items = timeframes,
					key = { it.name },
					contentType = { "stats_timeframe_chip" },
				) { tf ->
					val selected = tf == selectedTimeframe
					FilterChip(
						selected = selected,
						onClick = { onTimeframeSelect(tf) },
						label = {
							Text(
								text = stringResource(tf.labelRes),
								color = if (selected) cs.onPrimaryContainer else cs.onSurfaceVariant,
								fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
								maxLines = 1,
							)
						},
						colors = FilterChipDefaults.filterChipColors(
							containerColor = cs.surfaceContainerHigh,
							selectedContainerColor = cs.primaryContainer,
							labelColor = cs.onSurfaceVariant,
							selectedLabelColor = cs.onPrimaryContainer,
						),
						border = FilterChipDefaults.filterChipBorder(
							enabled = true,
							selected = selected,
							borderColor = cs.onSurface.copy(alpha = 0.10f),
							selectedBorderColor = Color.Transparent,
						),
					)
				}
			}
		}

		// 2x2 Summary Stat Grid
		item(key = "stat_grid", contentType = "stats_summary_grid") {
			Column(
				modifier = Modifier
					.fillMaxWidth()
					.padding(horizontal = 16.dp),
				verticalArrangement = Arrangement.spacedBy(10.dp),
			) {
				Row(
					modifier = Modifier.fillMaxWidth(),
					horizontalArrangement = Arrangement.spacedBy(10.dp),
				) {
					val deltaText = snapshot.chaptersDelta?.let { delta ->
						when {
							delta > 0 -> stringResource(R.string.home_hub_delta_plus, delta)
							delta < 0 -> stringResource(R.string.home_hub_delta_minus, delta)
							else -> stringResource(R.string.home_hub_delta_same)
						}
					} ?: stringResource(R.string.home_hub_delta_all_time)
					val totalChaptersText = remember(snapshot.totalChapters) { formatCount(snapshot.totalChapters) }
					val totalDurationText = remember(snapshot.totalDurationMs) { formatDurationCompact(snapshot.totalDurationMs) }
					val dailyAvgText = remember(snapshot.dailyAvgDurationMs) { formatDurationCompact(snapshot.dailyAvgDurationMs) }
					StatGridTile(
						title = stringResource(R.string.home_hub_total_chapters_stat),
						value = totalChaptersText,
						subtitle = deltaText,
						icon = R.drawable.ic_book_page,
						modifier = Modifier.weight(1f),
					)
					StatGridTile(
						title = stringResource(R.string.home_hub_reading_time),
						value = totalDurationText,
						subtitle = stringResource(R.string.home_hub_daily_avg, dailyAvgText),
						icon = R.drawable.ic_timer,
						modifier = Modifier.weight(1f),
					)
				}
				Row(
					modifier = Modifier.fillMaxWidth(),
					horizontalArrangement = Arrangement.spacedBy(10.dp),
				) {
					val completedText = remember(snapshot.completedWorksTotal) { formatCount(snapshot.completedWorksTotal) }
					StatGridTile(
						title = stringResource(R.string.home_hub_completed_works),
						value = completedText,
						subtitle = stringResource(
							R.string.home_hub_completed_breakdown,
							snapshot.completedMangaCount,
							snapshot.completedNovelCount,
						),
						icon = R.drawable.ic_check,
						modifier = Modifier.weight(1f),
					)
					StatGridTile(
						title = stringResource(R.string.home_hub_current_streak),
						value = stringResource(R.string.home_hub_streak_days, snapshot.currentStreak),
						subtitle = stringResource(R.string.home_hub_max_streak, snapshot.longestStreak),
						icon = R.drawable.ic_local_fire,
						modifier = Modifier.weight(1f),
					)
				}
			}
		}

		// Reading Distribution Card (Donut chart + breakdown + top genres)
		item(key = "reading_distribution", contentType = "stats_distribution_card") {
			ReadingDistributionCard(
				formats = snapshot.formatDistribution,
				topGenres = snapshot.topGenres,
				modifier = Modifier.padding(horizontal = 16.dp),
			)
		}

		// Weekly & Hourly Activity Card
		item(key = "weekly_hourly_activity", contentType = "stats_activity_card") {
			WeeklyAndHourlyActivityCard(
				weeklyActivity = snapshot.weeklyActivity,
				hourlyActivity = snapshot.hourlyActivity,
				modifier = Modifier.padding(horizontal = 16.dp),
			)
		}
	}
}

@Composable
private fun StatGridTile(
	title: String,
	value: String,
	subtitle: String,
	@DrawableRes icon: Int,
	modifier: Modifier = Modifier,
) {
	val cs = MaterialTheme.colorScheme
	Column(
		modifier = modifier
			.summaryCardSurface(shape = RoundedCornerShape(18.dp))
			.padding(14.dp),
		verticalArrangement = Arrangement.spacedBy(8.dp),
	) {
		Row(
			verticalAlignment = Alignment.CenterVertically,
			horizontalArrangement = Arrangement.spacedBy(6.dp),
		) {
			Icon(
				painter = painterResource(icon),
				contentDescription = null,
				tint = cs.onSurfaceVariant,
				modifier = Modifier.size(16.dp),
			)
			Text(
				text = title,
				style = MaterialTheme.typography.labelMedium,
				color = cs.onSurfaceVariant,
				maxLines = 1,
				overflow = TextOverflow.Ellipsis,
			)
		}
		Text(
			text = value,
			style = MaterialTheme.typography.headlineSmall,
			fontWeight = FontWeight.Bold,
			color = cs.onSurface,
			maxLines = 1,
			overflow = TextOverflow.Ellipsis,
		)
		Text(
			text = subtitle,
			style = MaterialTheme.typography.labelSmall,
			color = cs.onSurfaceVariant,
			maxLines = 1,
			overflow = TextOverflow.Ellipsis,
		)
	}
}

@Composable
private fun ReadingDistributionCard(
	formats: List<HomeFormatBucket>,
	topGenres: List<HomeGenreBucket>,
	modifier: Modifier = Modifier,
) {
	val cs = MaterialTheme.colorScheme
	val totalDurationText = remember(formats) { formatHoursDecimal(formats.sumOf { it.durationMs }) }
	val totalPct = remember(formats) { formats.sumOf { it.percentage } }
	val trackColor = cs.onSurface.copy(alpha = 0.12f)
	val segmentColors = remember(formats, cs.primary, cs.tertiary) {
		formats.map { formatColor(it.format, cs.primary, cs.tertiary) }
	}

	Column(
		modifier = modifier
			.fillMaxWidth()
			.summaryCardSurface()
			.padding(16.dp),
		verticalArrangement = Arrangement.spacedBy(16.dp),
	) {
		Text(
			text = stringResource(R.string.home_hub_reading_distribution),
			style = MaterialTheme.typography.titleMedium,
			fontWeight = FontWeight.Bold,
			color = cs.onSurface,
		)

		Row(
			modifier = Modifier.fillMaxWidth(),
			verticalAlignment = Alignment.CenterVertically,
			horizontalArrangement = Arrangement.spacedBy(18.dp),
		) {
			// Donut / Ring chart
			Box(
				modifier = Modifier.size(116.dp),
				contentAlignment = Alignment.Center,
			) {
				Canvas(modifier = Modifier.fillMaxSize()) {
					val strokeWidth = 14.dp.toPx()
					val diameter = size.minDimension - strokeWidth
					val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
					val arcSize = Size(diameter, diameter)
					drawArc(
						color = trackColor,
						startAngle = 0f,
						sweepAngle = 360f,
						useCenter = false,
						topLeft = topLeft,
						size = arcSize,
						style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
					)
					if (totalPct > 0) {
						var startAngle = -90f
						formats.forEachIndexed { idx, bucket ->
							if (bucket.percentage > 0) {
								val sweep = (bucket.percentage.toFloat() / totalPct.toFloat()) * 360f
								drawArc(
									color = segmentColors[idx],
									startAngle = startAngle,
									sweepAngle = sweep.coerceAtLeast(3f),
									useCenter = false,
									topLeft = topLeft,
									size = arcSize,
									style = Stroke(width = strokeWidth, cap = StrokeCap.Butt),
								)
								startAngle += sweep
							}
						}
					}
				}
				Column(horizontalAlignment = Alignment.CenterHorizontally) {
					Text(
						text = totalDurationText,
						style = MaterialTheme.typography.titleMedium,
						fontWeight = FontWeight.Bold,
						color = cs.onSurface,
					)
					Text(
						text = stringResource(R.string.home_hub_total),
						style = MaterialTheme.typography.labelSmall,
						color = cs.onSurfaceVariant,
					)
				}
			}

			// Format breakdown
			Column(
				modifier = Modifier.weight(1f),
				verticalArrangement = Arrangement.spacedBy(10.dp),
			) {
				formats.forEachIndexed { idx, bucket ->
					val durationText = remember(bucket.durationMs) { formatHoursDecimal(bucket.durationMs) }
					Row(
						modifier = Modifier.fillMaxWidth(),
						verticalAlignment = Alignment.CenterVertically,
						horizontalArrangement = Arrangement.SpaceBetween,
					) {
						Row(
							verticalAlignment = Alignment.CenterVertically,
							horizontalArrangement = Arrangement.spacedBy(8.dp),
						) {
							Box(
								modifier = Modifier
									.size(10.dp)
									.clip(CircleShape)
									.background(segmentColors[idx]),
							)
							Text(
								text = stringResource(bucket.format.labelRes),
								style = MaterialTheme.typography.bodyMedium,
								fontWeight = FontWeight.Medium,
								color = cs.onSurface,
							)
						}
						Text(
							text = "${bucket.percentage}% · $durationText",
							style = MaterialTheme.typography.labelMedium,
							color = cs.onSurfaceVariant,
						)
					}
				}
			}
		}

		HorizontalDivider(color = cs.onSurface.copy(alpha = 0.08f))

		// Top genres list with chapter counts and %
		Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
			Text(
				text = stringResource(R.string.home_hub_top_genres),
				style = MaterialTheme.typography.labelLarge,
				fontWeight = FontWeight.SemiBold,
				color = cs.onSurface,
			)
			if (topGenres.isEmpty()) {
				Text(
					text = stringResource(R.string.home_hub_no_genre_data),
					style = MaterialTheme.typography.bodySmall,
					color = cs.onSurfaceVariant,
				)
			} else {
				topGenres.forEach { genre ->
					val chaptersText = remember(genre.chapters) { formatCount(genre.chapters) }
					Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
						Row(
							modifier = Modifier.fillMaxWidth(),
							horizontalArrangement = Arrangement.SpaceBetween,
						) {
							Text(
								text = genre.label,
								style = MaterialTheme.typography.bodySmall,
								fontWeight = FontWeight.SemiBold,
								color = cs.onSurface,
							)
							Text(
								text = stringResource(R.string.home_hub_genre_chapters, chaptersText, genre.percentage),
								style = MaterialTheme.typography.labelSmall,
								color = cs.onSurfaceVariant,
							)
						}
						LinearProgressIndicator(
							progress = { (genre.percentage / 100f).coerceIn(0f, 1f) },
							modifier = Modifier
								.fillMaxWidth()
								.height(5.dp)
								.clip(RoundedCornerShape(50)),
							color = cs.primary,
							trackColor = cs.onSurface.copy(alpha = 0.12f),
							strokeCap = StrokeCap.Round,
						)
					}
				}
			}
		}
	}
}

@Composable
private fun WeeklyAndHourlyActivityCard(
	weeklyActivity: List<HomeWeeklyBar>,
	hourlyActivity: HomeHourlyActivity,
	modifier: Modifier = Modifier,
) {
	val cs = MaterialTheme.colorScheme
	val peakDay = remember(weeklyActivity) { weeklyActivity.firstOrNull { it.isPeak && it.durationMs > 0L } }
	val maxHour = remember(hourlyActivity) { hourlyActivity.hourDurationsMs.maxOrNull()?.coerceAtLeast(1L) ?: 1L }
	val hasHourly = remember(hourlyActivity) { hourlyActivity.hourDurationsMs.any { it > 0L } }

	Column(
		modifier = modifier
			.fillMaxWidth()
			.summaryCardSurface()
			.padding(16.dp),
		verticalArrangement = Arrangement.spacedBy(14.dp),
	) {
		Row(
			modifier = Modifier.fillMaxWidth(),
			horizontalArrangement = Arrangement.SpaceBetween,
			verticalAlignment = Alignment.CenterVertically,
		) {
			Text(
				text = stringResource(R.string.home_hub_weekly_hourly_activity),
				style = MaterialTheme.typography.titleMedium,
				fontWeight = FontWeight.Bold,
				color = cs.onSurface,
			)
			if (peakDay != null) {
				Box(
					modifier = Modifier
						.clip(RoundedCornerShape(50))
						.background(cs.primaryContainer)
						.padding(horizontal = 10.dp, vertical = 4.dp),
				) {
					Text(
						text = stringResource(
							R.string.home_hub_peak_day,
							localizedDayLabel(peakDay.dayOfWeekIndex, peakDay.dayLabel),
						),
						style = MaterialTheme.typography.labelSmall,
						fontWeight = FontWeight.SemiBold,
						color = cs.onPrimaryContainer,
					)
				}
			}
		}

		WeeklyBarChart(
			bars = weeklyActivity,
			highlightPeak = true,
			chartHeight = 96.dp,
		)

		// Reading Rhythm summary + 24h mini bar chart
		Column(
			modifier = Modifier
				.fillMaxWidth()
				.summaryInsetSurface()
				.padding(12.dp),
			verticalArrangement = Arrangement.spacedBy(10.dp),
		) {
			Row(
				verticalAlignment = Alignment.CenterVertically,
				horizontalArrangement = Arrangement.spacedBy(8.dp),
			) {
				Icon(
					painter = painterResource(R.drawable.ic_timer),
					contentDescription = null,
					tint = cs.onSurface,
					modifier = Modifier.size(16.dp),
				)
				Text(
					text = localizedRhythmSummary(hourlyActivity),
					style = MaterialTheme.typography.labelLarge,
					fontWeight = FontWeight.SemiBold,
					color = cs.onSurface,
				)
			}

			Row(
				modifier = Modifier
					.fillMaxWidth()
					.height(34.dp),
				horizontalArrangement = Arrangement.spacedBy(2.dp),
				verticalAlignment = Alignment.Bottom,
			) {
				hourlyActivity.hourDurationsMs.forEachIndexed { hour, value ->
					val fraction = if (hasHourly && value > 0L) {
						(value.toFloat() / maxHour.toFloat()).coerceIn(0.14f, 1f)
					} else {
						0.08f
					}
					val color = when {
						hasHourly && hour == hourlyActivity.peakHour -> cs.primary
						value > 0L -> cs.primary.copy(alpha = 0.50f)
						else -> cs.onSurface.copy(alpha = 0.12f)
					}
					Box(
						modifier = Modifier
							.weight(1f)
							.fillMaxHeight(fraction)
							.clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
							.background(color),
					)
				}
			}

			Row(
				modifier = Modifier.fillMaxWidth(),
				horizontalArrangement = Arrangement.SpaceBetween,
			) {
				Text("12 AM", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
				Text("6 AM", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
				Text("12 PM", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
				Text("6 PM", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
				Text("11 PM", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
			}
		}
	}
}
