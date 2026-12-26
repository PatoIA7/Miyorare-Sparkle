package org.koitharu.kotatsu.core.image

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ImageDecoder as PlatformImageDecoder
import android.graphics.Point
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.util.LruCache
import androidx.core.graphics.scale
import androidx.core.net.toFile
import com.davemorrissey.labs.subscaleview.ImageSource
import com.davemorrissey.labs.subscaleview.decoder.DecoderFactory
import com.davemorrissey.labs.subscaleview.decoder.ImageDecoder
import com.davemorrissey.labs.subscaleview.decoder.ImageRegionDecoder
import com.davemorrissey.labs.subscaleview.decoder.SkiaImageDecoder
import com.davemorrissey.labs.subscaleview.decoder.SkiaImageRegionDecoder
import com.davemorrissey.labs.subscaleview.decoder.SkiaPooledImageRegionDecoder
import org.koitharu.kotatsu.core.util.ext.MimeType
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch

// Some sources (e.g. Mangago) serve AVIF images mislabelled as image/jpeg. The subsampling
// library's stock Skia decoders hand them to the platform BitmapRegionDecoder, which doesn't
// support AVIF tiles and can fail on tall webtoon frames — surfacing as "Cannot decode image -
// format image/jpeg may not be supported". On API 31+ we prefer Android's native ImageDecoder
// (much faster multi-threaded/hardware AV1 path) and fall back to the bundled software decoder
// (BitmapDecoderCompat/AvifDecoder) on older APIs or if the platform decoder rejects the frame.
private val AVIF_MIME = MimeType("image/avif")

private val avifCacheMaxBytes: Int =
	minOf(192 * 1024 * 1024, (Runtime.getRuntime().maxMemory() / 5L).toInt())

private class CachedAvifBitmap(
	val bitmap: Bitmap,
	val byteSize: Int,
)

private val avifBitmapCache = object : LruCache<String, CachedAvifBitmap>(avifCacheMaxBytes) {
	override fun sizeOf(key: String, value: CachedAvifBitmap): Int = value.byteSize
}

private class InFlightAvifDecode {
	val latch = CountDownLatch(1)

	@Volatile
	var bitmap: Bitmap? = null

	@Volatile
	var error: Throwable? = null
}

private val inFlightAvifDecodes = ConcurrentHashMap<String, InFlightAvifDecode>()

private fun Uri.lastModifiedOrZero(): Long = if (scheme == ContentResolver.SCHEME_FILE) {
	runCatching { toFile().lastModified() }.getOrDefault(0L)
} else {
	0L
}

private fun avifCacheKey(uri: Uri, bitmapConfig: Bitmap.Config, sampleSize: Int): String =
	"$uri|${uri.lastModifiedOrZero()}|$sampleSize|$bitmapConfig"

private fun getOrDecodeAvif(
	context: Context,
	uri: Uri,
	bitmapConfig: Bitmap.Config,
	sampleSize: Int = 1,
): Bitmap {
	val key = avifCacheKey(uri, bitmapConfig, sampleSize)
	while (true) {
		avifBitmapCache.get(key)?.takeIf { !it.bitmap.isRecycled }?.let { return it.bitmap }
		val mine = InFlightAvifDecode()
		val existing = inFlightAvifDecodes.putIfAbsent(key, mine)
		if (existing != null) {
			existing.latch.await()
			existing.bitmap?.takeIf { !it.isRecycled }?.let { return it }
			existing.error?.let { throw it }
			continue
		}
		try {
			avifBitmapCache.get(key)?.takeIf { !it.bitmap.isRecycled }?.let { cached ->
				mine.bitmap = cached.bitmap
				return cached.bitmap
			}
			val decoded = uri.decodeAvif(context, bitmapConfig, sampleSize)
			if (!decoded.isRecycled) {
				val byteSize = decoded.allocationByteCount.coerceAtLeast(1)
				if (byteSize <= avifCacheMaxBytes) {
					avifBitmapCache.put(key, CachedAvifBitmap(decoded, byteSize))
				}
			}
			mine.bitmap = decoded
			return decoded
		} catch (t: Throwable) {
			mine.error = t
			throw t
		} finally {
			inFlightAvifDecodes.remove(key, mine)
			mine.latch.countDown()
		}
	}
}

fun getCachedAvifBitmap(
	uri: Uri,
	bitmapConfig: Bitmap.Config,
	sampleSize: Int = 1,
): Bitmap? {
	if (avifBitmapCache.size() == 0) return null
	return avifBitmapCache.get(avifCacheKey(uri, bitmapConfig, sampleSize))
		?.takeIf { !it.bitmap.isRecycled }
		?.bitmap
}

fun predecodeAvif(
	context: Context,
	uri: Uri,
	bitmapConfig: Bitmap.Config,
	sampleSize: Int = 1,
) {
	if (!uri.sniffAvif(context)) return
	getOrDecodeAvif(context, uri, bitmapConfig, sampleSize)
}

// ponytail: header sniff (ISO-BMFF `ftyp` + avif/avis brand) instead of full parse; enough since
// we only need to divert AVIF away from the crashing platform path.
fun isAvifHeader(head: ByteArray, length: Int = head.size): Boolean {
	if (length < 12) return false
	val s = String(head, 0, length, Charsets.ISO_8859_1)
	return s.contains("ftyp") && (s.contains("avif") || s.contains("avis"))
}

private fun Uri.sniffAvif(context: Context): Boolean = runCatching {
	val stream = if (scheme == ContentResolver.SCHEME_FILE) {
		toFile().inputStream()
	} else {
		context.contentResolver.openInputStream(this)
	}
	stream?.use { input ->
		val head = ByteArray(64)
		val n = input.read(head)
		isAvifHeader(head, n)
	} ?: false
}.getOrDefault(false)

private fun Uri.decodeAvif(
	context: Context,
	bitmapConfig: Bitmap.Config,
	sampleSize: Int = 1,
): Bitmap {
	if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
		val decoded = runCatching {
			val source = if (scheme == ContentResolver.SCHEME_FILE) {
				PlatformImageDecoder.createSource(toFile())
			} else {
				PlatformImageDecoder.createSource(context.contentResolver, this)
			}
			PlatformImageDecoder.decodeBitmap(source) { decoder, _, _ ->
				// SubsamplingScaleImageView blits regions via software Canvas(out).drawBitmap(),
				// which throws on HARDWARE bitmaps.
				decoder.allocator = PlatformImageDecoder.ALLOCATOR_SOFTWARE
				decoder.isMutableRequired = false
				if (bitmapConfig == Bitmap.Config.RGB_565) {
					decoder.memorySizePolicy = PlatformImageDecoder.MEMORY_POLICY_LOW_RAM
				}
				if (sampleSize > 1) {
					decoder.setTargetSampleSize(sampleSize)
				}
			}
		}.getOrNull()
		if (decoded != null) {
			return decoded
		}
	}
	val stream = if (scheme == ContentResolver.SCHEME_FILE) {
		toFile().inputStream()
	} else {
		context.contentResolver.openInputStream(this)
	}
	return stream.use { input ->
		requireNotNull(input) { "Cannot open image stream for $this" }
		val bmp = BitmapDecoderCompat.decode(input, AVIF_MIME)
		if (sampleSize > 1) {
			val dstWidth = (bmp.width / sampleSize).coerceAtLeast(1)
			val dstHeight = (bmp.height / sampleSize).coerceAtLeast(1)
			bmp.scale(dstWidth, dstHeight).also { if (it !== bmp) bmp.recycle() }
		} else {
			bmp
		}
	}
}

class AvifCapableImageDecoder(private val bitmapConfig: Bitmap.Config) : ImageDecoder {

	private val delegate = SkiaImageDecoder(bitmapConfig)

	override fun decode(context: Context, uri: Uri, sampleSize: Int): Bitmap =
		if (uri.sniffAvif(context)) {
			getOrDecodeAvif(context, uri, bitmapConfig, sampleSize)
		} else {
			delegate.decode(context, uri, sampleSize)
		}

	override fun decode(context: Context, source: ImageSource, sampleSize: Int): Bitmap {
		val uri = (source as? ImageSource.Uri)?.uri
		return if (uri != null) decode(context, uri, sampleSize) else delegate.decode(context, source, sampleSize)
	}

	class Factory(override val bitmapConfig: Bitmap.Config) : DecoderFactory<ImageDecoder> {
		override fun make(): ImageDecoder = AvifCapableImageDecoder(bitmapConfig)
	}
}

class AvifCapableRegionDecoder(
	private val bitmapConfig: Bitmap.Config,
	private val lowRam: Boolean,
) : ImageRegionDecoder {

	private var delegate: ImageRegionDecoder? = null

	@Volatile
	private var full: Bitmap? = null
	private var appContext: Context? = null
	private var avifUri: Uri? = null

	private fun newDelegate(): ImageRegionDecoder = if (lowRam) {
		SkiaImageRegionDecoder(bitmapConfig)
	} else {
		SkiaPooledImageRegionDecoder(bitmapConfig)
	}

	override fun init(context: Context, uri: Uri): Point {
		if (uri.sniffAvif(context)) {
			val bmp = getOrDecodeAvif(context, uri, bitmapConfig)
			appContext = context.applicationContext
			avifUri = uri
			full = bmp
			return Point(bmp.width, bmp.height)
		}
		return newDelegate().also { delegate = it }.init(context, uri)
	}

	override fun init(context: Context, source: ImageSource): Point {
		val uri = (source as? ImageSource.Uri)?.uri
		if (uri != null && uri.sniffAvif(context)) {
			val bmp = getOrDecodeAvif(context, uri, bitmapConfig)
			appContext = context.applicationContext
			avifUri = uri
			full = bmp
			return Point(bmp.width, bmp.height)
		}
		// Delegate with the original ImageSource so any region/crop it carries is preserved.
		return newDelegate().also { delegate = it }.init(context, source)
	}

	override fun decodeRegion(sRect: Rect, sampleSize: Int): Bitmap {
		val cached = full
		if (cached != null) {
			val src = if (!cached.isRecycled) {
				cached
			} else {
				val ctx = appContext
				val uri = avifUri
				if (ctx != null && uri != null) {
					getOrDecodeAvif(ctx, uri, bitmapConfig).also { full = it }
				} else {
					throw IllegalStateException("Cached AVIF bitmap was recycled")
				}
			}
			val w = (sRect.width() / sampleSize).coerceAtLeast(1)
			val h = (sRect.height() / sampleSize).coerceAtLeast(1)
			val out = Bitmap.createBitmap(w, h, src.config ?: bitmapConfig)
			Canvas(out).drawBitmap(src, sRect, Rect(0, 0, w, h), null)
			return out
		}
		return requireNotNull(delegate).decodeRegion(sRect, sampleSize)
	}

	override val isReady: Boolean
		get() = full?.takeIf { !it.isRecycled } != null || delegate?.isReady == true

	override fun recycle() {
		// Do not recycle the bitmap here: it is owned by the shared LruCache so scrolling back
		// to a recently viewed AVIF page reuses it without re-decoding on CPU.
		full = null
		appContext = null
		avifUri = null
		delegate?.recycle()
		delegate = null
	}

	class Factory(
		override val bitmapConfig: Bitmap.Config,
		private val lowRam: Boolean,
	) : DecoderFactory<ImageRegionDecoder> {
		override fun make(): ImageRegionDecoder = AvifCapableRegionDecoder(bitmapConfig, lowRam)
	}
}
