package org.koitharu.kotatsu.discovery.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.core.prefs.ListMode
import org.koitharu.kotatsu.list.domain.ListSortOrder

@Composable
internal fun HistorySortDialog(
	current: ListSortOrder,
	onDismiss: () -> Unit,
	onSelect: (ListSortOrder) -> Unit,
) {
	val cs = MaterialTheme.colorScheme
	val context = LocalContext.current
	var selectedType by remember(current) { mutableStateOf(current.type) }
	var isAscending by remember(current) { mutableStateOf(current.isAscending) }

	Dialog(onDismissRequest = onDismiss) {
		Column(
			modifier = Modifier
				.fillMaxWidth()
				.historySurface(shape = RoundedCornerShape(24.dp))
				.padding(20.dp),
			verticalArrangement = Arrangement.spacedBy(12.dp),
		) {
			Text(
				text = stringResource(R.string.sort_order),
				style = MaterialTheme.typography.titleLarge,
				fontWeight = FontWeight.Bold,
				color = cs.onSurface,
			)

			Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
				ListSortOrder.HISTORY.forEach { type ->
					val checked = type == selectedType
					Row(
						modifier = Modifier
							.fillMaxWidth()
							.clip(RoundedCornerShape(12.dp))
							.clickable { selectedType = type }
							.padding(horizontal = 4.dp, vertical = 4.dp),
						verticalAlignment = Alignment.CenterVertically,
					) {
						RadioButton(
							selected = checked,
							onClick = { selectedType = type },
							colors = RadioButtonDefaults.colors(
								selectedColor = cs.primary,
								unselectedColor = cs.onSurfaceVariant,
							),
						)
						Text(
							text = sortTypeLabel(context, type),
							style = MaterialTheme.typography.bodyMedium,
							color = cs.onSurface,
						)
					}
				}
			}

			// Direction pills
			Row(
				modifier = Modifier.fillMaxWidth(),
				horizontalArrangement = Arrangement.spacedBy(8.dp),
			) {
				listOf(
					false to stringResource(R.string.home_hub_sort_descending),
					true to stringResource(R.string.home_hub_sort_ascending),
				).forEach { (asc, label) ->
					val selected = isAscending == asc
					val pillShape = RoundedCornerShape(50)
					Box(
						modifier = Modifier
							.weight(1f)
							.clip(pillShape)
							.background(
								if (selected) cs.primaryContainer else cs.surfaceContainerHigh,
								pillShape,
							)
							.clickable { isAscending = asc }
							.padding(vertical = 8.dp),
						contentAlignment = Alignment.Center,
					) {
						Text(
							text = label,
							style = MaterialTheme.typography.labelMedium,
							fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
							color = if (selected) cs.onPrimaryContainer else cs.onSurfaceVariant,
						)
					}
				}
			}

			Row(
				modifier = Modifier.fillMaxWidth(),
				horizontalArrangement = Arrangement.End,
			) {
				TextButton(onClick = onDismiss) {
					Text(stringResource(R.string.home_hub_cancel), color = cs.onSurfaceVariant)
				}
				Spacer(modifier = Modifier.width(8.dp))
				Button(
					onClick = { onSelect(selectedType.toSortOrder(isAscending)) },
					modifier = Modifier.heightIn(min = 42.dp),
				) {
					Text(stringResource(R.string.apply), color = cs.onPrimary)
				}
			}
		}
	}
}

@Composable
internal fun HistoryDisplayOptionsDialog(
	current: ListMode,
	onDismiss: () -> Unit,
	onSelect: (ListMode) -> Unit,
) {
	val cs = MaterialTheme.colorScheme
	val options = listOf(
		Triple(ListMode.DETAILED_LIST, stringResource(R.string.detailed_list), stringResource(R.string.home_hub_display_detailed_desc)),
		Triple(ListMode.LIST, stringResource(R.string.home_hub_display_compact), stringResource(R.string.home_hub_display_compact_desc)),
		Triple(ListMode.GRID, stringResource(R.string.grid), stringResource(R.string.home_hub_display_grid_desc)),
		Triple(ListMode.COVER_ONLY, stringResource(R.string.cover_only), stringResource(R.string.home_hub_display_cover_desc)),
	)

	Dialog(onDismissRequest = onDismiss) {
		Column(
			modifier = Modifier
				.fillMaxWidth()
				.historySurface(shape = RoundedCornerShape(24.dp))
				.padding(20.dp),
			verticalArrangement = Arrangement.spacedBy(12.dp),
		) {
			Text(
				text = stringResource(R.string.home_hub_display_options),
				style = MaterialTheme.typography.titleLarge,
				fontWeight = FontWeight.Bold,
				color = cs.onSurface,
			)

			Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
				options.forEach { (mode, title, subtitle) ->
					val checked = mode == current
					Row(
						modifier = Modifier
							.fillMaxWidth()
							.clip(RoundedCornerShape(12.dp))
							.clickable { onSelect(mode) }
							.padding(horizontal = 4.dp, vertical = 6.dp),
						verticalAlignment = Alignment.CenterVertically,
					) {
						RadioButton(
							selected = checked,
							onClick = { onSelect(mode) },
							colors = RadioButtonDefaults.colors(
								selectedColor = cs.primary,
								unselectedColor = cs.onSurfaceVariant,
							),
						)
						Column(modifier = Modifier.weight(1f)) {
							Text(
								text = title,
								style = MaterialTheme.typography.bodyMedium,
								fontWeight = if (checked) FontWeight.SemiBold else FontWeight.Normal,
								color = cs.onSurface,
							)
							Text(
								text = subtitle,
								style = MaterialTheme.typography.bodySmall,
								color = cs.onSurfaceVariant,
							)
						}
					}
				}
			}

			Row(
				modifier = Modifier.fillMaxWidth(),
				horizontalArrangement = Arrangement.End,
			) {
				TextButton(onClick = onDismiss) {
					Text(stringResource(R.string.close), color = cs.onSurfaceVariant)
				}
			}
		}
	}
}

@Composable
internal fun HistoryClearDialog(
	onDismiss: () -> Unit,
	onConfirm: (Int) -> Unit,
) {
	val cs = MaterialTheme.colorScheme
	val options = listOf(
		stringResource(R.string.home_hub_clear_last_2_hours),
		stringResource(R.string.today),
		stringResource(R.string.home_hub_clear_not_favorites),
		stringResource(R.string.home_hub_clear_all_history),
	)
	var selectedIndex by rememberSaveable { mutableIntStateOf(1) }

	Dialog(onDismissRequest = onDismiss) {
		Column(
			modifier = Modifier
				.fillMaxWidth()
				.historySurface(shape = RoundedCornerShape(24.dp))
				.padding(20.dp),
			verticalArrangement = Arrangement.spacedBy(12.dp),
		) {
			Text(
				text = stringResource(R.string.clear_history),
				style = MaterialTheme.typography.titleLarge,
				fontWeight = FontWeight.Bold,
				color = cs.onSurface,
			)

			Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
				options.forEachIndexed { index, label ->
					Row(
						modifier = Modifier
							.fillMaxWidth()
							.clip(RoundedCornerShape(12.dp))
							.clickable { selectedIndex = index }
							.padding(horizontal = 4.dp, vertical = 4.dp),
						verticalAlignment = Alignment.CenterVertically,
					) {
						RadioButton(
							selected = selectedIndex == index,
							onClick = { selectedIndex = index },
							colors = RadioButtonDefaults.colors(
								selectedColor = cs.error,
								unselectedColor = cs.onSurfaceVariant,
							),
						)
						Text(
							text = label,
							style = MaterialTheme.typography.bodyMedium,
							color = cs.onSurface,
						)
					}
				}
			}

			Row(
				modifier = Modifier.fillMaxWidth(),
				horizontalArrangement = Arrangement.End,
			) {
				TextButton(onClick = onDismiss) {
					Text(stringResource(R.string.home_hub_cancel), color = cs.onSurfaceVariant)
				}
				Spacer(modifier = Modifier.width(8.dp))
				Button(
					onClick = { onConfirm(selectedIndex) },
					colors = ButtonDefaults.buttonColors(
						containerColor = cs.error,
						contentColor = cs.onError,
					),
					modifier = Modifier.heightIn(min = 42.dp),
				) {
					Text(stringResource(R.string.clear), color = cs.onError)
				}
			}
		}
	}
}
