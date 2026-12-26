package org.koitharu.kotatsu.details.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.details.ui.model.ChapterListItem

@Composable
internal fun ChapterPersonalNoteViewer(
	item: ChapterListItem,
	onDismiss: () -> Unit,
	applyGlobalSurfaceStyle: Boolean = true,
) {
	val note = item.personalMetadata.note ?: return
	val surfaceConfig = org.koitharu.kotatsu.core.ui.LocalSurfaceStyleConfig.current
	val darkTheme = MaterialTheme.colorScheme.background.luminanceIsLight().not()
	val useSurfaceStyle = applyGlobalSurfaceStyle && surfaceConfig.isDetailsStyleActive()
	val titleText = stringResource(R.string.chapter_personal_note_title)
	val bodyContent: @Composable () -> Unit = {
		Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
			Text(item.getTitle(LocalContext.current.resources), style = MaterialTheme.typography.bodyMedium)
			ReadOnlyNoteText(note)
		}
	}
	if (useSurfaceStyle) {
		val containerColor = surfaceConfig.detailsOverlayContainerColor(
			baseColor = MaterialTheme.colorScheme.surfaceContainerHigh,
			darkTheme = darkTheme,
			accent = MaterialTheme.colorScheme.primary,
			minSolidAlpha = 0.92f,
			hasScrim = true,
		)
		val border = surfaceConfig.detailsOverlayBorder(
			darkTheme = darkTheme,
			accent = MaterialTheme.colorScheme.primary,
		)
		Dialog(onDismissRequest = onDismiss) {
			Surface(
				shape = RoundedCornerShape(28.dp),
				color = containerColor,
				contentColor = MaterialTheme.colorScheme.onSurface,
				border = border,
				tonalElevation = 0.dp,
				modifier = Modifier.fillMaxWidth(),
			) {
				Column(
					modifier = Modifier.padding(24.dp),
					verticalArrangement = Arrangement.spacedBy(16.dp),
				) {
					Text(
						text = titleText,
						style = MaterialTheme.typography.headlineSmall,
						color = MaterialTheme.colorScheme.onSurface,
					)
					Column(modifier = Modifier.weight(1f, fill = false)) {
						bodyContent()
					}
					Row(
						modifier = Modifier.fillMaxWidth(),
						horizontalArrangement = Arrangement.End,
					) {
						TextButton(onClick = onDismiss) {
							Text(stringResource(R.string.close), color = MaterialTheme.colorScheme.onSurface)
						}
					}
				}
			}
		}
	} else {
		AlertDialog(
			onDismissRequest = onDismiss,
			containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
			title = { Text(titleText) },
			text = { bodyContent() },
			confirmButton = {
				TextButton(onClick = onDismiss) {
					Text(stringResource(R.string.close), color = MaterialTheme.colorScheme.onSurface)
				}
			},
		)
	}
}
