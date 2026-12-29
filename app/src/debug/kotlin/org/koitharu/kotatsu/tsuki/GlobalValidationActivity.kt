package org.koitharu.kotatsu.tsuki

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import org.koitharu.kotatsu.local.data.LocalMangaRepository
import org.koitharu.kotatsu.local.data.MangaIndex
import org.koitharu.kotatsu.local.data.index.LocalMangaIndex
import org.koitharu.kotatsu.local.data.input.LocalMangaParser
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import android.os.Bundle
import android.util.Log
import android.widget.TextView
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.CookieJar
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.json.JSONArray
import org.json.JSONObject
import org.koitharu.kotatsu.BuildConfig
import org.koitharu.kotatsu.core.cache.MemoryContentCache
import org.koitharu.kotatsu.details.data.MangaDetails
import org.koitharu.kotatsu.main.ui.MainActivity
import org.koitharu.kotatsu.tsuki.model.TsukiMangaSource
import org.koitharu.kotatsu.tsuki.runtime.TsukiPluginRuntime
import org.koitharu.kotatsu.tsuki.runtime.TsukiWebViewExecutor
import org.koitharu.kotatsu.tsuki.runtime.toMiyorare
import org.koitharu.kotatsu.tsuki.runtime.toTsuki
import org.koitharu.kotatsu.sources.compat.EhentaiSourceFamily
import org.koitharu.kotatsu.tsuki.model.TsukiPluginProvider
import java.io.File
import java.security.MessageDigest
import javax.inject.Inject

/** Owner validation only. No external input, network installation, or stable-app data access. */
@AndroidEntryPoint
class GlobalValidationActivity : FragmentActivity() {
	@Inject lateinit var plugins: TsukiPluginManager
	@Inject lateinit var memoryCache: MemoryContentCache
	@Inject lateinit var webViewExecutor: TsukiWebViewExecutor
	@Inject lateinit var localRepository: LocalMangaRepository
	@Inject lateinit var localIndex: LocalMangaIndex

	override fun onCreate(savedInstanceState: Bundle?) {
		super.onCreate(savedInstanceState)
		val status = TextView(this).apply { text = "Verifying bundled Miyorare validation pack…" }
		setContentView(status)
		lifecycleScope.launch {
			try {
				val proof = withContext(Dispatchers.IO) {
					val verifyFixture = intent.getBooleanExtra("verify_title_fixture", false)
					if (verifyFixture) {
						val source = plugins.getAvailableSources().single { EhentaiSourceFamily.isOfficialSource(it.name) }
						verifyTitleFixture(source)
					}
					"GLOBAL_VALIDATION_SKIPPED"
				}
				Log.i(TAG, proof)
				startActivity(Intent(this@GlobalValidationActivity, MainActivity::class.java))
				finish()
			} catch (e: CancellationException) {
				throw e
			} catch (e: Exception) {
				Log.e(TAG, "Global validation setup failed", e)
				status.text = "Validation setup failed: ${e.message}"
			}
		}
	}

	/** A valid ZIP with distinct bytes, without changing its DEX or source contents. */
	private fun distinctZipBytes(bytes: ByteArray): ByteArray {
		check(bytes.size > 30 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4b.toByte())
		return bytes.copyOf().also { it[10] = (it[10].toInt() xor 1).toByte() }
	}

	private suspend fun readVoraToonFixture(source: TsukiMangaSource, legacy: Boolean): Pair<
		org.koitharu.kotatsu.parsers.model.Manga, org.koitharu.kotatsu.parsers.model.MangaChapter,
	> {
		fun flight(json: String) = "<html><script>self.__next_f.push(${JSONArray().put(1).put("0:$json\n")})</script></html>"
		val series = "/series/fixture"
		val pageUrl = "https://images.example.invalid/001.jpg"
		val client = OkHttpClient.Builder().addInterceptor { chain ->
			val request = chain.request()
			val path = request.url.encodedPath
			check(request.url.host == if (legacy) "v2.voratoon.com" else "voratoon.co")
			val body = when (path) {
				"/backend/series" -> """{"data":[{"data":{"slug":"fixture","title":"Fixture VoraToon"}}]}"""
				"/backend$series" -> """{"data":{"data":{"title":"Fixture VoraToon"}}}"""
				"/backend$series/chapters" -> """{"data":[{"data":{"index":1.5,"title":"Fractional"}}]}"""
				"/browse" -> flight("""{"series":[{"data":{"slug":"fixture","title":"Fixture VoraToon"}}],"seriesMeta":{}}""")
				series -> flight("""{"series":[{"data":{"title":"Fixture VoraToon"}}],"chapters":[{"chapterIndex":1.5,"data":{"title":"Fractional"}}]}""")
				"$series/chapter/1.5" -> """<html><img data-chapter-page="$pageUrl"></html>"""
				else -> error("Unexpected VoraToon fixture request: $path")
			}
			Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200)
				.message("OK").body(body.toResponseBody((if (legacy) "application/json" else "text/html").toMediaType()))
				.build()
		}.build()
		val runtime = TsukiPluginRuntime(applicationContext, plugins, client, CookieJar.NO_COOKIES, webViewExecutor)
		val handle = runtime.getHandle(source)
		val seed = handle.parser.getList(0, tsuki.model.SortOrder.POPULARITY, tsuki.model.MangaListFilter.EMPTY).single()
		val manga = handle.parser.getDetails(seed)
		val chapter = checkNotNull(manga.chapters).single()
		check(manga.url == series && chapter.url == "$series/chapter/1.5")
		if (!legacy) check(handle.parser.getPages(chapter).single().url == pageUrl)
		return manga.toMiyorare(source) to chapter.toMiyorare(source)
	}

	/** Use the installed DEX and production loader, replacing only the HTTP response. */
	private suspend fun verifyTitleFixture(source: TsukiMangaSource) {
		val seedTitle = "[List prefix] Fixture (Ongoing) [List suffix]"
		val fullTitle = "[Detail prefix] Fixture (Ongoing) [Spanish] [Translator]"
		val alternative = "[Alt prefix] Alternative [Alt suffix]"
		val gallery = "/g/4323075/testtoken/"
		val requests = java.util.concurrent.ConcurrentLinkedQueue<String>()
		val pageScenario = java.util.concurrent.atomic.AtomicReference("single")
		fun indexHtml(page: Int, scenario: String): String {
			val incremental = scenario == "incremental" || scenario == "unconfirmedEnd"
			val length = if (incremental) "" else {
				val expected = if (scenario == "single") 2 else 4
				"""<div id="gdd"><table><tr><td>Length:</td><td>$expected pages</td></tr></table></div>"""
			}
			val images = when {
				incremental -> (page * 2 + 1)..(page * 2 + 2)
				page == 0 || scenario == "repeated" -> 1..2
				scenario == "empty" -> IntRange.EMPTY
				else -> 3..4
			}
			val pager = when (scenario) {
				"incremental", "unconfirmedEnd" -> {
					val next = when {
						page < 2 -> """<a href="?p=${page + 1}">&gt;</a>"""
						scenario == "incremental" -> "&gt;"
						else -> ""
					}
					"""<table class="ptt"><tr><td class="ptds">${page + 1}</td><td>$next</td></tr></table>"""
				}
				"single", "noPager" -> ""
				"footer" -> """<table class="ptb"><tr><td><a href="?p=1">2</a></td></tr></table>"""
				else -> """<table class="ptt"><tr><td><a href="?p=1">2</a></td></tr></table>"""
			}
			return """
				$length$pager<div id="gdt">${images.joinToString("") { """<a href="/sample/image-$it"></a>""" }}</div>
			""".trimIndent()
		}
		val client = OkHttpClient.Builder().addInterceptor { chain ->
			val request = chain.request()
			val path = request.url.encodedPath
			requests.add(path)
			val html = when (path) {
				"/" -> """
					<table class="itg"><tbody><tr><td></td><td>
					<a href="$gallery"><div class="glink">$seedTitle</div><div></div></a>
					</td></tr></tbody></table>
				""".trimIndent()
				gallery, gallery.trimEnd('/') -> """
					<div class="gm"><div id="gd2">
					<h1 id="gn">$fullTitle</h1><h1 id="gj">$alternative</h1>
					</div></div>
				""".trimIndent() + indexHtml(request.url.queryParameter("p")?.toIntOrNull() ?: 0, pageScenario.get())
				else -> error("Unexpected fixture request: $path")
			}
			Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200)
				.message("OK").body("<html><body>$html</body></html>".toResponseBody("text/html".toMediaType()))
				.build()
		}.build()
		val runtime = TsukiPluginRuntime(applicationContext, plugins, client, CookieJar.NO_COOKIES, webViewExecutor)
		val handle = runtime.getHandle(source)
		val parser = handle.parser
		Log.i(TAG, "TITLE_TRACE parser=${parser.javaClass.name} loader=${parser.javaClass.classLoader?.javaClass?.name} jar=${handle.source.plugin.sha256}")
		val rawSeed = parser.getList(0, tsuki.model.SortOrder.NEWEST, tsuki.model.MangaListFilter.EMPTY).single()
		Log.i(TAG, "TITLE_TRACE list=${rawSeed.title}")
		val seed = rawSeed.toMiyorare(handle.source)
		val rawDetails = parser.getDetails(seed.toTsuki(handle.rawSource, handle.source))
		Log.i(TAG, "TITLE_TRACE detail=${rawDetails.title} alt=${rawDetails.altTitles}")
		val repository = TsukiMangaRepository(source, memoryCache, applicationContext, runtime)
		val details = repository.getFreshDetails(seed)
		val display = MangaDetails(details)
		val full = display.displayTitle(full = true)
		val compact = display.displayTitle(full = false)
		Log.i(TAG, "TITLE_TRACE repo=${details.title} full=$full compact=$compact paths=$requests")
		check(rawSeed.title == seedTitle) { "List parser discarded source title segments" }
		check(rawDetails.title == fullTitle && rawDetails.altTitles == setOf(alternative)) { "Detail parser discarded source title segments" }
		check(details.title == fullTitle && full == fullTitle && compact == "Fixture (Ongoing)") { "Repository or presentation changed the source title" }
		check(EhentaiSourceFamily.isOfficialSource(details.source.name))
		Log.i(TAG, "TITLE_FIXTURE_OK")

		val chapter = checkNotNull(details.chapters).single()
		for ((scenario, expected) in listOf("single" to 2, "normal" to 4, "footer" to 4, "incremental" to 6)) {
			pageScenario.set(scenario)
			val pages = repository.getFreshPages(chapter)
			check(pages.map { it.url.substringAfterLast('/') } == (1..expected).map { "image-$it" }) {
				"Expected ordered, complete pages for $scenario"
			}
		}
		for (scenario in listOf("repeated", "empty", "noPager", "unconfirmedEnd")) {
			pageScenario.set(scenario)
			try {
				repository.getFreshPages(chapter)
				error("An incomplete $scenario gallery was accepted")
			} catch (failure: java.io.IOException) {
				check(failure.message.orEmpty().contains("Please retry")) {
					"An incomplete $scenario gallery failed without a retryable message: $failure"
				}
			}
		}
		Log.i(TAG, "GALLERY_PAGES_FIXTURE_OK")
	}

	private companion object {
		const val TAG = "GlobalValidation"
		val installLock = Any()
	}
}
