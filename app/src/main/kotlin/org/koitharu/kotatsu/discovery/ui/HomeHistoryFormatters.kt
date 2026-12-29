package org.koitharu.kotatsu.discovery.ui

import android.content.Context
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.core.model.LocalMangaSource
import org.koitharu.kotatsu.core.model.unwrap
import org.koitharu.kotatsu.history.ui.NativeHistoryEntry
import org.koitharu.kotatsu.list.domain.ListFilterOption
import org.koitharu.kotatsu.list.domain.ListSortOrder
import org.koitharu.kotatsu.list.domain.ReadingProgress
import org.koitharu.kotatsu.parsers.model.MangaState
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import java.util.concurrent.TimeUnit

private class HistoryDateFormatters(
	val locale: Locale,
	val time: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", locale),
	val monthDay: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d", locale),
	val monthDayYear: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d, yyyy", locale),
	val monthYear: DateTimeFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", locale),
)

@Volatile
private var cachedDateFormatters: HistoryDateFormatters? = null

private fun dateFormattersFor(locale: Locale): HistoryDateFormatters {
	val current = cachedDateFormatters
	if (current != null && current.locale == locale) return current
	return HistoryDateFormatters(locale).also { cachedDateFormatters = it }
}

internal fun groupHistoryEntries(
	context: Context,
	entries: List<NativeHistoryEntry>,
	sortOrder: ListSortOrder,
	today: LocalDate,
): List<HistoryEntryGroup> {
	if (entries.isEmpty()) return emptyList()
	val locale = context.resources.configuration.locales[0] ?: Locale.getDefault()
	return when (sortOrder.type) {
		ListSortOrder.Type.LAST_READ -> {
			val zone = ZoneId.systemDefault()
			val formatters = dateFormattersFor(locale)
			val grouped = LinkedHashMap<String, MutableList<NativeHistoryEntry>>()
			for (entry in entries) {
				val date = entry.history.updatedAt.atZone(zone).toLocalDate()
				val daysAgo = ChronoUnit.DAYS.between(date, today)
				val label = when {
					daysAgo < 0L -> context.getString(R.string.home_hub_group_upcoming)
					daysAgo == 0L -> context.getString(R.string.today)
					daysAgo == 1L -> context.getString(R.string.yesterday)
					daysAgo == 2L -> context.getString(R.string.home_hub_group_day_before_yesterday)
					daysAgo in 3L..30L -> date.format(formatters.monthDay)
					else -> date.format(formatters.monthYear)
				}
				grouped.getOrPut(label) { ArrayList() }.add(entry)
			}
			grouped.map { (title, items) ->
				HistoryEntryGroup(
					key = "date:$title",
					title = title,
					items = items,
					gridRows = items.chunked(3),
				)
			}
		}

		ListSortOrder.Type.PROGRESS -> {
			val grouped = LinkedHashMap<String, MutableList<NativeHistoryEntry>>()
			for (entry in entries) {
				val percent = entry.history.percent
				val label = when {
					ReadingProgress.isCompleted(percent) -> context.getString(R.string.home_hub_completed)
					percent in 0f..0.01f -> context.getString(R.string.home_hub_group_planned)
					percent in 0f..1f -> context.getString(R.string.home_hub_group_reading)
					else -> context.getString(R.string.home_hub_group_unknown)
				}
				grouped.getOrPut(label) { ArrayList() }.add(entry)
			}
			grouped.map { (title, items) ->
				HistoryEntryGroup(
					key = "progress:$title",
					title = title,
					items = items,
					gridRows = items.chunked(3),
				)
			}
		}

		else -> listOf(
			HistoryEntryGroup(
				key = "flat",
				title = null,
				items = entries,
				gridRows = entries.chunked(3),
			),
		)
	}
}

internal fun historyFilterOptionLabel(context: Context, option: ListFilterOption): String = when (option) {
	ListFilterOption.Downloaded -> context.getString(R.string.on_device)
	ListFilterOption.Macro.NEW_CHAPTERS -> context.getString(R.string.new_chapters)
	ListFilterOption.Macro.COMPLETED -> context.getString(R.string.home_hub_completed)
	ListFilterOption.Macro.FAVORITE -> context.getString(R.string.favourites)
	ListFilterOption.Macro.NSFW -> context.getString(R.string.home_hub_filter_18_plus)
	ListFilterOption.Macro.FEED_UNREAD -> context.getString(R.string.unread)
	is ListFilterOption.Inverted -> when (option.option) {
		ListFilterOption.Macro.FAVORITE -> context.getString(R.string.home_hub_clear_not_favorites)
		ListFilterOption.Macro.NSFW -> context.getString(R.string.home_hub_filter_sfw)
		ListFilterOption.Downloaded -> context.getString(R.string.home_hub_filter_not_downloaded)
		else -> option.titleText?.toString().orEmpty()
	}
	is ListFilterOption.State -> statusPillLabel(context, option.state)
	is ListFilterOption.Tag -> option.tag.title
	is ListFilterOption.Source -> {
		val customTitle = option.titleText?.toString()?.trim()
		when {
			!customTitle.isNullOrEmpty() -> customTitle
			option.mangaSource.unwrap() == LocalMangaSource -> context.getString(R.string.local_storage)
			else -> option.mangaSource.name
		}
	}
	is ListFilterOption.Favorite -> option.category.title
	is ListFilterOption.Branch -> option.titleText ?: context.getString(R.string.home_hub_filter_default)
	is ListFilterOption.ReadingProgress -> when (option) {
		ListFilterOption.ReadingProgress.UNREAD -> context.getString(R.string.unread)
		ListFilterOption.ReadingProgress.IN_PROGRESS -> context.getString(R.string.home_hub_group_reading)
		ListFilterOption.ReadingProgress.COMPLETED -> context.getString(R.string.home_hub_completed)
	}
	is ListFilterOption.SqlCondition -> historyFilterOptionLabel(context, option.delegate)
}

internal fun formatHistoryDuration(durationMs: Long): String {
	if (durationMs <= 0L) return "0m"
	val totalMinutes = TimeUnit.MILLISECONDS.toMinutes(durationMs)
	val hours = totalMinutes / 60
	val minutes = totalMinutes % 60
	return when {
		hours <= 0L -> "${minutes.coerceAtLeast(1)}m"
		minutes == 0L -> "${hours}h"
		else -> "${hours}h ${minutes}m"
	}
}

internal fun formatHistoryTimestamp(context: Context, instant: Instant, today: LocalDate): String {
	val locale = context.resources.configuration.locales[0] ?: Locale.getDefault()
	val formatters = dateFormattersFor(locale)
	val zone = ZoneId.systemDefault()
	val zoned = instant.atZone(zone)
	val now = Instant.now()
	val minutesAgo = ChronoUnit.MINUTES.between(instant, now)
	val hoursAgo = ChronoUnit.HOURS.between(instant, now)
	val date = zoned.toLocalDate()
	return when {
		minutesAgo in 0L..0L -> context.getString(R.string.just_now)
		minutesAgo in 1L..59L -> context.getString(R.string.home_hub_time_minutes_ago, minutesAgo)
		hoursAgo in 1L..11L && date == today -> context.getString(R.string.home_hub_time_hours_ago, hoursAgo)
		date == today -> zoned.format(formatters.time)
		date == today.minusDays(1) -> context.getString(
			R.string.home_hub_time_yesterday_at,
			zoned.format(formatters.time),
		)
		date.year == today.year -> zoned.format(formatters.monthDay)
		else -> zoned.format(formatters.monthDayYear)
	}
}

internal fun statusPillLabel(context: Context, state: MangaState?): String = when (state) {
	MangaState.ONGOING -> context.getString(R.string.home_hub_status_ongoing)
	MangaState.FINISHED -> context.getString(R.string.home_hub_status_finished)
	MangaState.PAUSED -> context.getString(R.string.home_hub_status_paused)
	MangaState.ABANDONED -> context.getString(R.string.home_hub_status_abandoned)
	MangaState.UPCOMING -> context.getString(R.string.home_hub_status_upcoming)
	MangaState.RESTRICTED -> context.getString(R.string.home_hub_status_restricted)
	null -> context.getString(R.string.status)
}

internal fun sortTypeLabel(context: Context, type: ListSortOrder.Type): String = when (type) {
	ListSortOrder.Type.ALPHABETICAL -> context.getString(R.string.home_hub_sort_title)
	ListSortOrder.Type.TOTAL_CHAPTERS -> context.getString(R.string.total_chapters)
	ListSortOrder.Type.LAST_READ -> context.getString(R.string.last_read)
	ListSortOrder.Type.UNREAD_COUNT -> context.getString(R.string.home_hub_sort_unread_count)
	ListSortOrder.Type.LATEST_CHAPTER -> context.getString(R.string.latest_chapter)
	ListSortOrder.Type.DATE_ADDED -> context.getString(R.string.home_hub_sort_date_added)
	ListSortOrder.Type.PROGRESS -> context.getString(R.string.progress)
	ListSortOrder.Type.NEW_CHAPTERS -> context.getString(R.string.new_chapters)
}
