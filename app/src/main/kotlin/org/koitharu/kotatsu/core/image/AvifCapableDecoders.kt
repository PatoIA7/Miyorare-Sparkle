package org.koitharu.kotatsu.core.image

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Point
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import androidx.core.graphics.scale
import com.davemorrissey.labs.subscaleview.ImageSource
import com.davemorrissey.labs.subscaleview.decoder.DecoderFactory
import com.davemorrissey.labs.subscaleview.decoder.ImageDecoder
import com.davemorrissey.labs.subscaleview.decoder.ImageRegionDecoder
import com.davemorrissey.labs.subscaleview.decoder.SkiaImageDecoder
import com.davemorrissey.labs.subscaleview.decoder.SkiaImageRegionDecoder
import com.davemorrissey.labs.subscaleview.decoder.SkiaPooledImageRegionDecoder
import okio.buffer
import okio.source
import org.aomedia.avif.android.AvifDecoder
import org.koitharu.kotatsu.core.util.ext.MimeType
import org.koitharu.kotatsu.core.util.ext.readByteBuffer
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch

// Some sources (e.g. Mangago) serve AVIF images mislabelled as image/jpeg. The subsampling
// library's stock Skia decoders hand them to the platform decoder, whose hardware AV1 path
// rejects tall webtoon frames — surfacing as "Cannot decode image - format image/jpeg may not
// be supported". These wrappers sniff the real format and decode AVIF with the app's bundled
// software decoder (BitmapDecoderCompat/AvifDecoder — already present, so no size increase),
// delegating every other format to the untouched Skia decoders.
private val AVIF_MIME = MimeType("image/avif")
private val inFlightTranscodes = ConcurrentHashMap<String, CountDownLatch>()

// ponytail: header sniff (ISO-BMFF `ftyp` + avif/avis brand) instead of full parse; enough since
// we only need to divert AVIF away from the crashing platform path.
fun isAvifHeader(head: ByteArray, length: Int = head.size): Boolean {
	if (length < 12) return false
	val s = String(head, 0, length, Charsets.ISO_8859_1)
	return s.contains("ftyp") && (s.contains("avif") || s.contains("avis"))
}

private fun File.isAvifFile(): Boolean = runCatching {
	inputStream().use { stream ->
		val head = ByteArray(64)
		val n = stream.read(head)
		isAvifHeader(head, n)
	}
}.getOrDefault(false)

fun transcodeAvifFileToWebpIfNeeded(
	@Suppress("UNUSED_PARAMETER") context: Context,
	file: File,
): File {
	if (!file.isAvifFile()) return file
	val parent = file.parentFile ?: return file
	val target = File(parent, "${file.name}.webp")
	if (target.exists() && target.length() > 0L) return target

	val key = file.absolutePath
	while (true) {
		val existing = inFlightTranscodes[key]
		if (existing != null) {
			runCatching { existing.await() }
			return if (target.exists() && target.length() > 0L) target else file
		}
		val latch = CountDownLatch(1)
		if (inFlightTranscodes.putIfAbsent(key, latch) == null) {
			val tmpFile = File(parent, "${file.name}.webp.tmp")
			try {
				if (target.exists() && target.length() > 0L) return target
				val bytes = file.source().buffer().use { it.readByteBuffer() }
				val info = AvifDecoder.Info()
				if (!AvifDecoder.getInfo(bytes, bytes.remaining(), info)) return file
				val bitmap = Bitmap.createBitmap(info.width, info.height, Bitmap.Config.ARGB_8888)
				val compressed = try {
					if (!AvifDecoder.decode(bytes, bytes.remaining(), bitmap)) {
						false
					} else {
						val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
							Bitmap.CompressFormat.WEBP_LOSSY
						} else {
							@Suppress("DEPRECATION")
							Bitmap.CompressFormat.WEBP
						}
						tmpFile.outputStream().buffered().use { out ->
							bitmap.compress(format, 96, out)
						}
					}
				} finally {
					bitmap.recycle()
				}
				if (compressed && tmpFile.renameTo(target) && target.exists() && target.length() > 0L) {
					return target
				}
				tmpFile.delete()
				return if (target.exists() && target.length() > 0L) target else file
			} catch (_: Throwable) {
				tmpFile.delete()
				return file
			} finally {
				inFlightTranscodes.remove(key, latch)
				latch.countDown()
			}
		}
	}
}

private fun Uri.sniffAvif(context: Context): Boolean = runCatching {
	context.contentResolver.openInputStream(this)?.use { stream ->
		val head = ByteArray(64)
		val n = stream.read(head)
		isAvifHeader(head, n)
	} ?: false
}.getOrDefault(false)

private fun Uri.decodeAvif(context: Context): Bitmap =
	context.contentResolver.openInputStream(this).use { stream ->
		requireNotNull(stream) { "Cannot open image stream for $this" }
		BitmapDecoderCompat.decode(stream, AVIF_MIME)
	}

class AvifCapableImageDecoder(private val bitmapConfig: Bitmap.Config) : ImageDecoder {

	private val delegate = SkiaImageDecoder(bitmapConfig)

	override fun decode(context: Context, uri: Uri, sampleSize: Int): Bitmap =
		if (uri.sniffAvif(context)) {
			val bmp = uri.decodeAvif(context)
			if (sampleSize > 1) {
				bmp.scale(bmp.width / sampleSize, bmp.height / sampleSize).also { if (it !== bmp) bmp.recycle() }
			} else {
				bmp
			}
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
			val bmp = uri.decodeAvif(context)
			full = bmp
			return Point(bmp.width, bmp.height)
		}
		return newDelegate().also { delegate = it }.init(context, uri)
	}

	override fun init(context: Context, source: ImageSource): Point {
		val uri = (source as? ImageSource.Uri)?.uri
		if (uri != null && uri.sniffAvif(context)) {
			val bmp = uri.decodeAvif(context)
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
