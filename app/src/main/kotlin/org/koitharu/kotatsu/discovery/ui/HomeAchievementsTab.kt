package org.koitharu.kotatsu.discovery.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.readerjourney.domain.ReaderAchievementProgress
import org.koitharu.kotatsu.readerjourney.domain.ReaderJourneyRules
import org.koitharu.kotatsu.stats.domain.ReadingStats
import org.koitharu.kotatsu.stats.ui.titleRes as achievementTitleRes
import kotlin.math.roundToInt

@Composable
fun HomeAchievementsTab(
	stats: ReadingStats,
	bottomInset: Dp,
	modifier: Modifier = Modifier,
) {
	val cs = MaterialTheme.colorScheme
	var filter by rememberSaveable { mutableStateOf(HomeAchievementFilter.ALL) }
	val filterOptions = remember { HomeAchievementFilter.entries }

	val allAchievements = stats.achievements
	val unlockedCount = remember(allAchievements) { allAchievements.count { it.isUnlocked } }
	val totalCount = remember(allAchievements) { allAchievements.size.coerceAtLeast(1) }
	val overallFraction = remember(unlockedCount, totalCount) { unlockedCount.toFloat() / totalCount.toFloat() }
	val lockedCount = remember(allAchievements, unlockedCount) { (allAchievements.size - unlockedCount).coerceAtLeast(0) }

	val journeyProgress = remember(stats.lifetimeXp) { ReaderJourneyRules.progress(stats.lifetimeXp) }
	val levelPercent = remember(journeyProgress.levelFraction) { (journeyProgress.levelFraction * 100f).roundToInt() }
	val lifetimeXpText = remember(stats.lifetimeXp) { formatCount(stats.lifetimeXp) }

	val filtered by remember(allAchievements, filter) {
		derivedStateOf {
			when (filter) {
				HomeAchievementFilter.ALL -> allAchievements
				HomeAchievementFilter.UNLOCKED -> allAchievements.filter { it.isUnlocked }
				HomeAchievementFilter.LOCKED -> allAchievements.filter { !it.isUnlocked }
			}
		}
	}

	LazyColumn(
		modifier = modifier.fillMaxSize(),
		contentPadding = PaddingValues(
			start = 16.dp,
			end = 16.dp,
			top = 10.dp,
			bottom = bottomInset + FLOATING_NAV_BOTTOM_CLEARANCE,
		),
		verticalArrangement = Arrangement.spacedBy(14.dp),
	) {
		// Summary header card
		item(key = "achievements_header", contentType = "achievements_header_card") {
			Column(
				modifier = Modifier
					.fillMaxWidth()
					.summaryCardSurface()
					.padding(16.dp),
				verticalArrangement = Arrangement.spacedBy(12.dp),
			) {
				Row(
					modifier = Modifier.fillMaxWidth(),
					horizontalArrangement = Arrangement.SpaceBetween,
					verticalAlignment = Alignment.CenterVertically,
				) {
					Row(
						verticalAlignment = Alignment.CenterVertically,
						horizontalArrangement = Arrangement.spacedBy(10.dp),
					) {
						Box(
							modifier = Modifier
								.size(40.dp)
								.clip(CircleShape)
								.background(cs.primaryContainer),
							contentAlignment = Alignment.Center,
						) {
							Icon(
								painter = painterResource(R.drawable.ic_trophy),
								contentDescription = null,
								tint = cs.onPrimaryContainer,
								modifier = Modifier.size(22.dp),
							)
						}
						Column {
							Text(
								text = stringResource(
									R.string.home_hub_achievements_unlocked_count,
									unlockedCount,
									allAchievements.size,
								),
								style = MaterialTheme.typography.titleMedium,
								fontWeight = FontWeight.Bold,
								color = cs.onSurface,
							)
							Text(
								text = stringResource(
									R.string.home_hub_level_xp_summary,
									journeyProgress.level,
									levelPercent,
									lifetimeXpText,
								),
								style = MaterialTheme.typography.labelMedium,
								color = cs.onSurfaceVariant,
							)
						}
					}
				}

				LinearProgressIndicator(
					progress = { overallFraction },
					modifier = Modifier
						.fillMaxWidth()
						.height(8.dp)
						.clip(RoundedCornerShape(50)),
					color = cs.primary,
					trackColor = cs.onSurface.copy(alpha = 0.14f),
					strokeCap = StrokeCap.Round,
				)
			}
		}

		// Filter chips: All, Unlocked, Locked
		item(key = "achievements_filters", contentType = "achievements_filter_row") {
			LazyRow(
				modifier = Modifier.fillMaxWidth(),
				horizontalArrangement = Arrangement.spacedBy(8.dp),
			) {
				items(
					items = filterOptions,
					key = { it.name },
					contentType = { "achievement_filter_chip" },
				) { option ->
					val selected = option == filter
					val count = when (option) {
						HomeAchievementFilter.ALL -> allAchievements.size
						HomeAchievementFilter.UNLOCKED -> unlockedCount
						HomeAchievementFilter.LOCKED -> lockedCount
					}
					FilterChip(
						selected = selected,
						onClick = { filter = option },
						label = {
							Text(
								text = "${stringResource(option.labelRes)} ($count)",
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

		// Grouped Achievement Cards
		if (filtered.isEmpty()) {
			item(key = "achievements_empty", contentType = "achievements_empty_card") {
				Column(
					modifier = Modifier
						.fillMaxWidth()
						.summaryCardSurface()
						.padding(24.dp),
					horizontalAlignment = Alignment.CenterHorizontally,
					verticalArrangement = Arrangement.spacedBy(6.dp),
				) {
					Text(
						text = if (filter == HomeAchievementFilter.UNLOCKED) {
							stringResource(R.string.home_hub_no_unlocked_achievements)
						} else {
							stringResource(R.string.home_hub_all_achievements_unlocked)
						},
						style = MaterialTheme.typography.titleSmall,
						fontWeight = FontWeight.Bold,
						color = cs.onSurface,
					)
					Text(
						text = if (filter == HomeAchievementFilter.UNLOCKED) {
							stringResource(R.string.home_hub_no_unlocked_summary)
						} else {
							stringResource(R.string.home_hub_all_unlocked_summary)
						},
						style = MaterialTheme.typography.bodySmall,
						color = cs.onSurfaceVariant,
						textAlign = TextAlign.Center,
					)
				}
			}
		} else {
			itemsIndexed(
				items = filtered,
				key = { _, achievement -> achievement.id.name },
				contentType = { _, _ -> "achievement_item_row" },
			) { index, achievement ->
				val shape = when {
					filtered.size == 1 -> RoundedCornerShape(22.dp)
					index == 0 -> RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)
					index == filtered.lastIndex -> RoundedCornerShape(bottomStart = 22.dp, bottomEnd = 22.dp)
					else -> RoundedCornerShape(0.dp)
				}
				Column(
					modifier = Modifier
						.fillMaxWidth()
						.summaryCardSurface(shape = shape),
				) {
					if (index > 0) {
						HorizontalDivider(
							modifier = Modifier.padding(horizontal = 16.dp),
							color = cs.onSurface.copy(alpha = 0.08f),
						)
					}
					AchievementItemRow(achievement = achievement)
				}
			}
		}
	}
}

@Composable
private fun AchievementItemRow(
	achievement: ReaderAchievementProgress,
) {
	val cs = MaterialTheme.colorScheme
	val percent = remember(achievement.fraction) { (achievement.fraction * 100f).roundToInt() }
	val progressText = remember(achievement.progress) { formatCount(achievement.progress) }
	val targetText = remember(achievement.target) { formatCount(achievement.target) }

	Row(
		modifier = Modifier
			.fillMaxWidth()
			.padding(horizontal = 16.dp, vertical = 12.dp),
		verticalAlignment = Alignment.Top,
		horizontalArrangement = Arrangement.spacedBy(12.dp),
	) {
		// Icon Badge
		Box(
			modifier = Modifier
				.size(44.dp)
				.clip(RoundedCornerShape(14.dp))
				.background(
					if (achievement.isUnlocked) cs.primaryContainer else cs.surfaceContainerHigh,
				),
			contentAlignment = Alignment.Center,
		) {
			Icon(
				painter = painterResource(
					if (achievement.isUnlocked) achievement.id.iconRes() else R.drawable.ic_lock,
				),
				contentDescription = null,
				tint = if (achievement.isUnlocked) cs.onPrimaryContainer else cs.onSurfaceVariant,
				modifier = Modifier.size(20.dp),
			)
		}

		Column(
			modifier = Modifier.weight(1f),
			verticalArrangement = Arrangement.spacedBy(5.dp),
		) {
			Row(
				modifier = Modifier.fillMaxWidth(),
				horizontalArrangement = Arrangement.SpaceBetween,
				verticalAlignment = Alignment.CenterVertically,
			) {
				Text(
					text = stringResource(achievement.id.achievementTitleRes),
					style = MaterialTheme.typography.bodyMedium,
					fontWeight = FontWeight.Bold,
					color = if (achievement.isUnlocked) cs.onSurface else cs.onSurface.copy(alpha = 0.88f),
					maxLines = 1,
					overflow = TextOverflow.Ellipsis,
					modifier = Modifier.weight(1f),
				)
				Spacer(modifier = Modifier.width(8.dp))
				// XP Reward Pill
				Box(
					modifier = Modifier
						.clip(RoundedCornerShape(50))
						.background(
							if (achievement.isUnlocked) cs.primaryContainer else cs.surfaceContainerHigh,
						)
						.padding(horizontal = 8.dp, vertical = 3.dp),
				) {
					Text(
						text = "+${achievement.id.xpReward} XP",
						style = MaterialTheme.typography.labelSmall,
						fontWeight = FontWeight.SemiBold,
						color = if (achievement.isUnlocked) cs.onPrimaryContainer else cs.onSurfaceVariant,
					)
				}
			}

			Text(
				text = stringResource(achievement.id.descRes),
				style = MaterialTheme.typography.bodySmall,
				color = cs.onSurfaceVariant,
			)

			if (achievement.isUnlocked) {
				Row(
					verticalAlignment = Alignment.CenterVertically,
					horizontalArrangement = Arrangement.spacedBy(5.dp),
				) {
					Icon(
						painter = painterResource(R.drawable.ic_check),
						contentDescription = null,
						tint = cs.primary,
						modifier = Modifier.size(14.dp),
					)
					Text(
						text = stringResource(R.string.home_hub_filter_unlocked),
						style = MaterialTheme.typography.labelSmall,
						fontWeight = FontWeight.SemiBold,
						color = cs.primary,
					)
				}
			} else {
				Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
					LinearProgressIndicator(
						progress = { achievement.fraction },
						modifier = Modifier
							.fillMaxWidth()
							.height(5.dp)
							.clip(RoundedCornerShape(50)),
						color = cs.primary,
						trackColor = cs.onSurface.copy(alpha = 0.12f),
						strokeCap = StrokeCap.Round,
					)
					Text(
						text = "$progressText / $targetText ${stringResource(achievement.id.metric.unitLabelRes())} ($percent%)",
						style = MaterialTheme.typography.labelSmall,
						color = cs.onSurfaceVariant,
					)
				}
			}
		}
	}
}
