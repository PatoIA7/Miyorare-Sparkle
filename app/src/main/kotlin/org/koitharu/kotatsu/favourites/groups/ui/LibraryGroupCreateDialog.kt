package org.koitharu.kotatsu.favourites.groups.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.core.ui.LocalSurfaceStyleConfig
import org.koitharu.kotatsu.details.ui.detailsOverlayBorder
import org.koitharu.kotatsu.details.ui.detailsOverlayContainerColor
import org.koitharu.kotatsu.details.ui.isDetailsStyleActive
import org.koitharu.kotatsu.favourites.groups.domain.LibraryGroup

@Composable
internal fun LibraryGroupCreateDialogContent(
	selectedCount: Int,
	canCreate: Boolean,
	existingGroups: List<LibraryGroup>,
	isSubmitting: Boolean = false,
	onDismiss: () -> Unit,
	onCreateGroup: (String) -> Unit,
	onSelectExisting: (LibraryGroup) -> Unit,
) {
	val scheme = MaterialTheme.colorScheme
	val surfaceConfig = LocalSurfaceStyleConfig.current
	val darkTheme = scheme.background.luminance() < 0.5f
	val applyStyle = surfaceConfig.isDetailsStyleActive()
	val shape = RoundedCornerShape(24.dp)
	val containerColor = if (applyStyle) {
		surfaceConfig.detailsOverlayContainerColor(
			baseColor = scheme.surfaceContainerHigh,
			darkTheme = darkTheme,
			accent = scheme.primary,
			minSolidAlpha = 0.92f,
			hasScrim = true,
		)
	} else {
		scheme.surfaceContainerHigh
	}
	val border = if (applyStyle) {
		surfaceConfig.detailsOverlayBorder(darkTheme = darkTheme, accent = scheme.primary)
	} else {
		null
	}

	var activeTab by remember(canCreate, existingGroups.isEmpty()) {
		mutableIntStateOf(if (canCreate) 0 else 1)
	}
	var title by remember { mutableStateOf("") }
	var titleError by remember { mutableStateOf(false) }
	var searchQuery by remember { mutableStateOf("") }
	val focusRequester = remember { FocusRequester() }

	LaunchedEffect(activeTab, canCreate) {
		if (activeTab == 0 && canCreate) {
			runCatching { focusRequester.requestFocus() }
		}
	}

	val filteredGroups = remember(existingGroups, searchQuery) {
		val q = searchQuery.trim()
		if (q.isEmpty()) existingGroups
		else existingGroups.filter { it.title.contains(q, ignoreCase = true) }
	}

	Surface(
		modifier = Modifier
			.fillMaxWidth()
			.padding(horizontal = 20.dp),
		shape = shape,
		color = containerColor,
		border = border,
		tonalElevation = if (applyStyle) 0.dp else 6.dp,
		shadowElevation = if (applyStyle && surfaceConfig.entireUi.isGlass) 0.dp else 10.dp,
	) {
		Column(
			modifier = Modifier
				.fillMaxWidth()
				.padding(20.dp),
		) {
			Text(
				text = if (activeTab == 0 && canCreate) {
					stringResource(R.string.library_group_create_new)
				} else {
					stringResource(R.string.library_group_add_existing)
				},
				style = MaterialTheme.typography.headlineSmall,
				fontWeight = FontWeight.SemiBold,
				color = scheme.onSurface,
			)
			Spacer(Modifier.height(4.dp))
			Text(
				text = pluralStringResource(R.plurals.library_group_selected_manga, selectedCount, selectedCount),
				style = MaterialTheme.typography.bodySmall,
				color = scheme.onSurfaceVariant,
			)

			if (canCreate && existingGroups.isNotEmpty()) {
				Spacer(Modifier.height(14.dp))
				Row(
					modifier = Modifier
						.fillMaxWidth()
						.clip(RoundedCornerShape(14.dp))
						.background(scheme.surfaceContainerHighest.copy(alpha = 0.65f))
						.padding(3.dp),
					horizontalArrangement = Arrangement.spacedBy(4.dp),
				) {
					DialogTabChip(
						label = stringResource(R.string.library_group_create_new),
						selected = activeTab == 0,
						modifier = Modifier.weight(1f),
						onClick = { activeTab = 0 },
					)
					DialogTabChip(
						label = stringResource(R.string.library_group_add_existing),
						selected = activeTab == 1,
						modifier = Modifier.weight(1f),
						onClick = { activeTab = 1 },
					)
				}
			}

			Spacer(Modifier.height(16.dp))

			if (activeTab == 0 && canCreate) {
				OutlinedTextField(
					value = title,
					onValueChange = {
						title = it.take(80)
						if (titleError) titleError = false
					},
					label = { Text(stringResource(R.string.library_group_title_hint)) },
					isError = titleError,
					singleLine = true,
					modifier = Modifier
						.fillMaxWidth()
						.focusRequester(focusRequester),
				)
				if (titleError) {
					Spacer(Modifier.height(4.dp))
					Text(
						text = stringResource(R.string.library_group_title_hint),
						style = MaterialTheme.typography.labelSmall,
						color = scheme.error,
					)
				}
				Spacer(Modifier.height(18.dp))
				Row(
					modifier = Modifier.fillMaxWidth(),
					horizontalArrangement = Arrangement.End,
					verticalAlignment = Alignment.CenterVertically,
				) {
					TextButton(onClick = onDismiss, enabled = !isSubmitting) {
						Text(stringResource(android.R.string.cancel))
					}
					Spacer(Modifier.width(8.dp))
					Button(
						onClick = {
							val trimmed = title.trim()
							if (trimmed.isEmpty()) {
								titleError = true
							} else {
								onCreateGroup(trimmed)
							}
						},
						enabled = !isSubmitting,
					) {
						if (isSubmitting) {
							CircularProgressIndicator(
								modifier = Modifier
									.height(16.dp)
									.width(16.dp),
								strokeWidth = 2.dp,
								color = scheme.onPrimary,
							)
							Spacer(Modifier.width(8.dp))
						}
						Text(stringResource(R.string.library_group_create))
					}
				}
			} else {
				if (existingGroups.size > 4) {
					OutlinedTextField(
						value = searchQuery,
						onValueChange = { searchQuery = it },
						label = { Text(stringResource(R.string.library_group_search)) },
						singleLine = true,
						modifier = Modifier.fillMaxWidth(),
					)
					Spacer(Modifier.height(10.dp))
				}
				if (filteredGroups.isEmpty()) {
					Box(
						modifier = Modifier
							.fillMaxWidth()
							.padding(vertical = 20.dp),
						contentAlignment = Alignment.Center,
					) {
						Text(
							text = stringResource(R.string.library_group_search_empty),
							style = MaterialTheme.typography.bodyMedium,
							color = scheme.onSurfaceVariant,
						)
					}
				} else {
					LazyColumn(
						modifier = Modifier
							.fillMaxWidth()
							.heightIn(max = 280.dp),
						verticalArrangement = Arrangement.spacedBy(8.dp),
					) {
						items(filteredGroups, key = { it.id }) { group ->
							Surface(
								shape = RoundedCornerShape(14.dp),
								color = scheme.surfaceContainerHighest.copy(alpha = 0.72f),
								modifier = Modifier
									.fillMaxWidth()
									.clip(RoundedCornerShape(14.dp))
									.clickable { onSelectExisting(group) },
							) {
								Row(
									modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
									verticalAlignment = Alignment.CenterVertically,
								) {
									Text(
										text = group.title,
										style = MaterialTheme.typography.bodyLarge,
										fontWeight = FontWeight.Medium,
										color = scheme.onSurface,
										maxLines = 1,
										overflow = TextOverflow.Ellipsis,
										modifier = Modifier.weight(1f),
									)
									Spacer(Modifier.width(8.dp))
									Text(
										text = pluralStringResource(
											R.plurals.library_group_members,
											group.members.size,
											group.members.size,
										),
										style = MaterialTheme.typography.labelMedium,
										color = scheme.onSurfaceVariant,
									)
								}
							}
						}
					}
				}
				Spacer(Modifier.height(12.dp))
				Row(
					modifier = Modifier.fillMaxWidth(),
					horizontalArrangement = Arrangement.End,
				) {
					TextButton(onClick = onDismiss) {
						Text(stringResource(android.R.string.cancel))
					}
				}
			}
		}
	}
}

@Composable
private fun DialogTabChip(
	label: String,
	selected: Boolean,
	modifier: Modifier = Modifier,
	onClick: () -> Unit,
) {
	val scheme = MaterialTheme.colorScheme
	val shape = RoundedCornerShape(11.dp)
	Box(
		modifier = modifier
			.clip(shape)
			.background(if (selected) scheme.primaryContainer else Color.Transparent)
			.then(
				if (selected) Modifier.border(0.75.dp, scheme.primary.copy(alpha = 0.35f), shape)
				else Modifier,
			)
			.clickable(onClick = onClick)
			.padding(horizontal = 10.dp, vertical = 8.dp),
		contentAlignment = Alignment.Center,
	) {
		Text(
			text = label,
			style = MaterialTheme.typography.labelMedium,
			fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
			color = if (selected) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
			maxLines = 1,
			overflow = TextOverflow.Ellipsis,
		)
	}
}
