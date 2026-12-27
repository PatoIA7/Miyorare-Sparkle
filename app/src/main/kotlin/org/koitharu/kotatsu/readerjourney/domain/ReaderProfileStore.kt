package org.koitharu.kotatsu.readerjourney.domain

import android.content.Context
import androidx.core.content.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Device-local Reader Profile preferences.
 *
 * This intentionally uses its own SharedPreferences file rather than AppSettings so display name,
 * selected Reader Title and showcase choices are not included in the generic settings backup/cloud
 * sync payload. The profile therefore works fully offline and never requires an account.
 */
@Singleton
class ReaderProfileStore @Inject constructor(
	@ApplicationContext context: Context,
) {

	private val appContext = context.applicationContext
	private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
	private val _profile = MutableStateFlow(load())
	val profile: StateFlow<ReaderProfileSettings> = _profile.asStateFlow()

	fun update(
		displayName: String,
		selectedTitle: ReaderAchievementId?,
		showcase: List<ReaderAchievementId>,
	) {
		val safeName = displayName.trim().take(MAX_DISPLAY_NAME_LENGTH)
		val safeShowcase = showcase.distinct().take(MAX_SHOWCASE)
		val current = _profile.value
		val updated = current.copy(
			displayName = safeName,
			selectedTitle = selectedTitle,
			showcase = safeShowcase,
		)
		if (current == updated) return
		prefs.edit {
			putString(KEY_DISPLAY_NAME, updated.displayName)
			if (updated.selectedTitle == null) {
				remove(KEY_SELECTED_TITLE)
			} else {
				putString(KEY_SELECTED_TITLE, updated.selectedTitle.name)
			}
			putStringSet(KEY_SHOWCASE, updated.showcase.mapTo(LinkedHashSet()) { it.name })
		}
		_profile.value = updated
	}

	fun updateDisplayName(displayName: String) {
		val current = _profile.value
		update(
			displayName = displayName,
			selectedTitle = current.selectedTitle,
			showcase = current.showcase,
		)
	}

	fun updateBannerUri(bannerUri: String?) {
		val current = _profile.value
		if (current.bannerUri == bannerUri) return
		prefs.edit {
			if (bannerUri.isNullOrBlank()) remove(KEY_BANNER_URI) else putString(KEY_BANNER_URI, bannerUri)
		}
		_profile.value = current.copy(bannerUri = bannerUri?.takeIf { it.isNotBlank() })
	}

	fun updateAvatarUri(avatarUri: String?) {
		val current = _profile.value
		if (current.avatarUri == avatarUri) return
		prefs.edit {
			if (avatarUri.isNullOrBlank()) remove(KEY_AVATAR_URI) else putString(KEY_AVATAR_URI, avatarUri)
		}
		_profile.value = current.copy(avatarUri = avatarUri?.takeIf { it.isNotBlank() })
	}

	fun updateAnnualGoal(goal: Int) {
		val safeGoal = goal.coerceIn(MIN_ANNUAL_GOAL, MAX_ANNUAL_GOAL)
		val current = _profile.value
		if (current.annualGoal == safeGoal) return
		prefs.edit {
			putInt(KEY_ANNUAL_GOAL, safeGoal)
		}
		_profile.value = current.copy(annualGoal = safeGoal)
	}

	/**
	 * Copies a picked media URI into app-private storage so the image stays readable offline and
	 * across reboots without relying on expiring SAF URI permissions.
	 */
	fun saveLocalImage(sourceUri: android.net.Uri, slot: String): String? = runCatching {
		val dir = java.io.File(appContext.filesDir, PROFILE_MEDIA_DIR).apply { mkdirs() }
		val file = java.io.File(dir, "${slot}_${System.currentTimeMillis()}.img")
		dir.listFiles { existing -> existing.name.startsWith("${slot}_") }?.forEach { it.delete() }
		appContext.contentResolver.openInputStream(sourceUri)?.use { input ->
			file.outputStream().use { output -> input.copyTo(output) }
		} ?: return null
		android.net.Uri.fromFile(file).toString()
	}.getOrNull()

	fun updateCosmetics(loadout: ReaderJourneyCosmeticLoadout) {
		val current = _profile.value
		if (current.cosmetics == loadout) return
		prefs.edit {
			putRank(KEY_COSMETIC_FRAME, loadout.frame)
			putRank(KEY_COSMETIC_GLOW, loadout.glow)
			putRank(KEY_COSMETIC_BACKGROUND, loadout.background)
			putRank(KEY_COSMETIC_PROGRESS, loadout.progressBar)
		}
		_profile.value = current.copy(cosmetics = loadout)
	}

	private fun android.content.SharedPreferences.Editor.putRank(key: String, rank: ReaderRank?) {
		if (rank == null) remove(key) else putString(key, rank.name)
	}

	private fun loadRank(key: String): ReaderRank? =
		prefs.getString(key, null)?.let { raw -> ReaderRank.entries.firstOrNull { it.name == raw } }

	private fun load(): ReaderProfileSettings {
		val selectedTitle = prefs.getString(KEY_SELECTED_TITLE, null)
			?.let { raw -> ReaderAchievementId.entries.firstOrNull { it.name == raw } }
		val showcaseNames = prefs.getStringSet(KEY_SHOWCASE, emptySet()).orEmpty()
		val showcase = ReaderAchievementId.entries.filter { it.name in showcaseNames }.take(MAX_SHOWCASE)
		return ReaderProfileSettings(
			displayName = prefs.getString(KEY_DISPLAY_NAME, "").orEmpty().trim().take(MAX_DISPLAY_NAME_LENGTH),
			selectedTitle = selectedTitle,
			showcase = showcase,
			cosmetics = ReaderJourneyCosmeticLoadout(
				frame = loadRank(KEY_COSMETIC_FRAME),
				glow = loadRank(KEY_COSMETIC_GLOW),
				background = loadRank(KEY_COSMETIC_BACKGROUND),
				progressBar = loadRank(KEY_COSMETIC_PROGRESS),
			),
			bannerUri = prefs.getString(KEY_BANNER_URI, null)?.takeIf { it.isNotBlank() },
			avatarUri = prefs.getString(KEY_AVATAR_URI, null)?.takeIf { it.isNotBlank() },
			annualGoal = prefs.getInt(KEY_ANNUAL_GOAL, ReaderProfileSettings.DEFAULT_ANNUAL_GOAL)
				.coerceIn(MIN_ANNUAL_GOAL, MAX_ANNUAL_GOAL),
		)
	}

	private companion object {
		const val PREFS_NAME = "reader_journey_profile"
		const val PROFILE_MEDIA_DIR = "reader_profile"
		const val KEY_DISPLAY_NAME = "display_name"
		const val KEY_SELECTED_TITLE = "selected_title"
		const val KEY_SHOWCASE = "showcase"
		const val KEY_BANNER_URI = "banner_uri"
		const val KEY_AVATAR_URI = "avatar_uri"
		const val KEY_ANNUAL_GOAL = "annual_goal"
		const val KEY_COSMETIC_FRAME = "cosmetic_frame"
		const val KEY_COSMETIC_GLOW = "cosmetic_glow"
		const val KEY_COSMETIC_BACKGROUND = "cosmetic_background"
		const val KEY_COSMETIC_PROGRESS = "cosmetic_progress"
		const val MAX_DISPLAY_NAME_LENGTH = 40
		const val MAX_SHOWCASE = 3
		const val MIN_ANNUAL_GOAL = 1
		const val MAX_ANNUAL_GOAL = 999
	}
}
