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

// Some sources (e.g. Mangago) serve AVIF images mislabelled as image/jpeg. The subsampling
// library's stock Skia decoders hand them to the platform BitmapRegionDecoder, which doesn't
// support AVIF tiles and can fail on tall webtoon frames — surfacing as "Cannot decode image -
// format image/jpeg may not be supported". On API 31+ we prefer Android's native ImageDecoder
// (much faster multi-threaded/hardware AV1 path) and fall back to the bundled software decoder
// (BitmapDecoderCompat/AvifDecoder) on older APIs or if the platform decoder rejects the frame.
private val AVIF_MIME = MimeType("image/avif")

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
			uri.decodeAvif(context, bitmapConfig, sampleSize)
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
	private var full: Bitmap? = null

	private fun newDelegate(): ImageRegionDecoder = if (lowRam) {
		SkiaImageRegionDecoder(bitmapConfig)
	} else {
		SkiaPooledImageRegionDecoder(bitmapConfig)
	}

	override fun init(context: Context, uri: Uri): Point {
		if (uri.sniffAvif(context)) {
			val bmp = uri.decodeAvif(context, bitmapConfig)
			full = bmp
			return Point(bmp.width, bmp.height)
		}
		return newDelegate().also { delegate = it }.init(context, uri)
	}

	override fun init(context: Context, source: ImageSource): Point {
		val uri = (source as? ImageSource.Uri)?.uri
		if (uri != null && uri.sniffAvif(context)) {
			val bmp = uri.decodeAvif(context, bitmapConfig)
			full = bmp
			return Point(bmp.width, bmp.height)
		}
		// Delegate with the original ImageSource so any region/crop it carries is preserved.
		return newDelegate().also { delegate = it }.init(context, source)
	}

	override fun decodeRegion(sRect: Rect, sampleSize: Int): Bitmap {
		full?.let { src ->
			val w = (sRect.width() / sampleSize).coerceAtLeast(1)
			val h = (sRect.height() / sampleSize).coerceAtLeast(1)
			val out = Bitmap.createBitmap(w, h, src.config ?: bitmapConfig)
			Canvas(out).drawBitmap(src, sRect, Rect(0, 0, w, h), null)
			return out
		}
		return requireNotNull(delegate).decodeRegion(sRect, sampleSize)
	}

	override val isReady: Boolean
		get() = full != null || delegate?.isReady == true

	override fun recycle() {
		full?.recycle()
		full = null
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
