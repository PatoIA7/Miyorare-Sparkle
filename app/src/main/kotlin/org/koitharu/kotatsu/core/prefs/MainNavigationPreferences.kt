package org.koitharu.kotatsu.core.prefs

/** One deterministic migration for old, corrupt and current primary-navigation preferences. */
object MainNavigationPreferences {
	const val CONFIGURABLE_COUNT = 3
	val fixed = setOf(NavItem.FAVORITES, NavItem.READER_JOURNEY)
	val removed = setOf(NavItem.HISTORY)
	private val fallback = listOf(NavItem.FEED, NavItem.DISCOVERY_HUB, NavItem.EXPLORE, NavItem.LOCAL, NavItem.BOOKMARKS, NavItem.SUGGESTIONS, NavItem.UPDATED)

	fun configurable(raw: List<String>?, available: Set<NavItem> = NavItem.entries.toSet()): List<NavItem> {
		val selected = raw.orEmpty().mapNotNull { name -> NavItem.entries.firstOrNull { it.name == name.trim() } }
			.filterNot { it in fixed || it in removed }
			.distinct()
		val eligible = (selected + fallback).filter { it !in fixed && it !in removed && it in available }.distinct()
		// Keep Home (Discovery Hub) in the bar for legacy configurations that did not store it,
		// positioned right after Feed instead of silently dropping it.
		val isLegacyConfig = selected.size <= 2 && NavItem.DISCOVERY_HUB !in selected
		val slots = if (isLegacyConfig && NavItem.DISCOVERY_HUB in available) {
			val base = eligible.take(2).toMutableList()
			base.add(minOf(1, base.size), NavItem.DISCOVERY_HUB)
			(base + eligible).distinct().take(CONFIGURABLE_COUNT)
		} else {
			eligible.take(CONFIGURABLE_COUNT)
		}
		return slots.also { require(it.size == CONFIGURABLE_COUNT) }
	}

	fun primary(raw: List<String>?, available: Set<NavItem> = NavItem.entries.toSet()): List<NavItem> {
		return listOf(NavItem.FAVORITES) + configurable(raw, available)
	}
}
