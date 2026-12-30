package org.koitharu.kotatsu.reader.ui.pager.webtoon

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.view.View
import androidx.core.net.toFile
import androidx.core.view.isVisible
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import com.davemorrissey.labs.subscaleview.ImageSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koitharu.kotatsu.core.exceptions.resolve.ExceptionResolver
import org.koitharu.kotatsu.core.image.isAvifHeader
import org.koitharu.kotatsu.core.os.NetworkState
import org.koitharu.kotatsu.core.util.ext.isFileUri
import org.koitharu.kotatsu.core.util.ext.isLowRamDevice
import org.koitharu.kotatsu.core.util.ext.isZipUri
import org.koitharu.kotatsu.databinding.ItemPageWebtoonBinding
import org.koitharu.kotatsu.reader.domain.PageLoader
import org.koitharu.kotatsu.reader.ui.PendingWebtoonScroll
import org.koitharu.kotatsu.reader.ui.ReaderState
import org.koitharu.kotatsu.reader.ui.config.ReaderSettings
import org.koitharu.kotatsu.reader.ui.pager.BasePageHolder
import org.koitharu.kotatsu.reader.ui.pager.ReaderPage
import org.koitharu.kotatsu.reader.ui.pager.vm.PageCrop
import org.koitharu.kotatsu.reader.ui.pager.vm.PageState
import java.io.FileInputStream
import java.io.InputStream
import java.util.zip.ZipFile

class WebtoonHolder(
	owner: LifecycleOwner,
	binding: ItemPageWebtoonBinding,
	loader: PageLoader,
	readerSettingsProducer: ReaderSettings.Producer,
	networkState: NetworkState,
	exceptionResolver: ExceptionResolver,
) : BasePageHolder<ItemPageWebtoonBinding>(
	binding = binding,
	loader = loader,
	readerSettingsProducer = readerSettingsProducer,
	networkState = networkState,
	exceptionResolver = exceptionResolver,
	lifecycleOwner = owner,
) {

	override val ssiv = binding.ssiv
	override val animatedImageView = binding.animatedImage

	private val pending = PendingWebtoonScroll()
	private var baseBitmap: Bitmap? = null
	private var baseDecodeJob: Job? = null
	private var renderedUri: Uri? = null
	private var renderedCrop: PageCrop? = null
	private var renderedConfig: Bitmap.Config? = null

	override fun onBind(data: ReaderPage) {
		super.onBind(data)
		pending.bind(data.id, data.chapterId, data.index)
	}

	override fun onRecycled() {
		baseDecodeJob?.cancel()
		baseDecodeJob = null
		renderedUri = null
		renderedCrop = null
		renderedConfig = null
		pending.clear()
		val toRecycle = baseBitmap
		baseBitmap = null
		super.onRecycled()
		if (toRecycle != null && !toRecycle.isRecycled) {
			toRecycle.recycle()
		}
	}

	init {
		bindingInfo.progressBar.setVisibilityAfterHide(View.GONE)
		binding.ssiv.isEagerLoadingEnabled = !context.isLowRamDevice()
	}

	override fun displayStaticPage(state: PageState.Loaded) {
		binding.ssiv.isVisible = true
		val uri = (state.source as? ImageSource.Uri)?.uri
		val config = settings.bitmapConfig
		if (uri != null &&
			uri == renderedUri &&
			state.crop == renderedCrop &&
			config == renderedConfig &&
			binding.ssiv.isReady
		) {
			imagePage = boundData
			viewModel.onImageLoaded()
			onPageReady()
			return
		}
		loadStaticSource(
			source = state.source,
			crop = state.crop,
			cropRect = state.cropRect,
			previousCrop = state.previousCrop,
			isStillValid = { viewModel.state.value === state },
		)
	}

	override fun onReloadStaticPage(state: PageState.Shown) {
		binding.ssiv.isVisible = true
		renderedUri = null
		renderedCrop = null
		renderedConfig = null
		loadStaticSource(
			source = state.source,
			crop = state.crop,
			cropRect = state.cropRect,
			previousCrop = null,
			isStillValid = { viewModel.state.value === state },
		)
	}

	private fun loadStaticSource(
		source: ImageSource,
		crop: PageCrop,
		cropRect: Rect?,
		previousCrop: PageCrop?,
		isStillValid: () -> Boolean,
	) {
		baseDecodeJob?.cancel()
		val uri = (source as? ImageSource.Uri)?.uri
		if (uri == null) {
			settings.applyBitmapConfig(binding.ssiv)
			afterCrop = previousCrop?.takeIf { binding.ssiv.isReady }?.let { captureCropPosition(it, crop) }
			imagePage = boundData
			binding.ssiv.setImage(source)
			return
		}
		val config = settings.bitmapConfig
		val targetWidth = binding.ssiv.width.takeIf { it > 0 }
			?: context.resources.displayMetrics.widthPixels.coerceAtLeast(1)
		val appContext = context.applicationContext
		baseDecodeJob = lifecycleScope.launch(Dispatchers.Main) {
			val decoded = withContext(Dispatchers.IO) {
				decodeWebtoonBaseBitmap(appContext, uri, cropRect, targetWidth, config)
			}
			if (!isActive || !isStillValid() || boundData == null) {
				if (decoded != null && !decoded.isRecycled) {
					decoded.recycle()
				}
				return@launch
			}
			settings.applyBitmapConfig(binding.ssiv)
			afterCrop = previousCrop?.takeIf { binding.ssiv.isReady }?.let { captureCropPosition(it, crop) }
			imagePage = boundData
			renderedUri = uri
			renderedCrop = crop
			renderedConfig = config
			val oldBitmap = baseBitmap
			baseBitmap = decoded
			binding.ssiv.isVisible = true
			binding.ssiv.setImage(if (decoded != null) ImageSource.cachedBitmap(decoded) else source)
			if (oldBitmap != null && oldBitmap !== decoded && !oldBitmap.isRecycled) {
				binding.ssiv.post {
					if (!oldBitmap.isRecycled) {
						oldBitmap.recycle()
					}
				}
			}
		}
	}

	override fun captureCropPosition(old: PageCrop, next: PageCrop): () -> Unit {
		val scroll = getScrollY()
		val scale = ssiv.scale
		return { ssiv.scrollTo(old.scrollAfterCrop(scroll, scale, ssiv.minScale, next)) }
	}

	override fun applyShownSettings() {
		org.koitharu.kotatsu.reader.domain.ReaderCustomTint.applyToImage(binding.ssiv, settings.colorFilter) {
			binding.ssiv.colorFilter = it
		}
	}

	// A preview can trigger SSIV readiness while the actual page is still loading.
	private fun hasPageSource() = imagePage != null && imagePage == boundData

	override fun onPageReady() {
		applyShownSettings()
		if (!hasPageSource()) return
		with(binding.ssiv) {
			scrollTo(pending.take() ?: if (itemView.top < 0) (-itemView.top).coerceIn(0, getScrollRange()) else 0)
		}
	}

	fun readyScroll() = if (binding.ssiv.isReady && hasPageSource()) getScrollY() else null

	fun stateForSave(page: ReaderPage): ReaderState? {
		if (boundData != page) return null
		return pending.snapshot(page.id, page.chapterId, page.index, readyScroll())
	}

	fun getScrollY() = binding.ssiv.getScroll()

	fun restoreScroll(page: ReaderPage, state: ReaderState) {
		if (boundData != page) return
		pending.clear()
		if (binding.ssiv.isReady && hasPageSource()) {
			binding.ssiv.scrollTo(state.scroll)
		} else {
			pending.request(page.id, state)
		}
	}

	private companion object {

		const val MAX_BITMAP_DIMENSION = 4096

		fun decodeWebtoonBaseBitmap(
			context: Context,
			uri: Uri,
			cropRect: Rect?,
			targetWidth: Int,
			bitmapConfig: Bitmap.Config,
		): Bitmap? {
			if (targetWidth <= 0) return null
			return try {
				// Let SSIV's AVIF-capable decoder handle raw AVIF files.
				val isAvif = openUriStream(context, uri)?.use { stream ->
					val head = ByteArray(64)
					val read = stream.read(head)
					isAvifHeader(head, read)
				} ?: return null
				if (isAvif) return null

				val boundsOpts = BitmapFactory.Options().apply {
					inJustDecodeBounds = true
				}
				openUriStream(context, uri)?.use { stream ->
					BitmapFactory.decodeStream(stream, null, boundsOpts)
				}
				val origWidth = boundsOpts.outWidth
				val origHeight = boundsOpts.outHeight
				if (origWidth <= 0 || origHeight <= 0) return null

				val srcRect = cropRect?.takeIf {
					it.left >= 0 && it.top >= 0 &&
						it.right <= origWidth && it.bottom <= origHeight &&
						it.width() > 0 && it.height() > 0
				}
				val effectiveWidth = srcRect?.width() ?: origWidth
				val effectiveHeight = srcRect?.height() ?: origHeight
				if (effectiveWidth <= 0 || effectiveHeight <= 0) return null

				// Skip full-page single-bitmap rendering for ultra-tall strips that exceed GPU texture limits.
				val fittedHeight = (effectiveHeight.toLong() * targetWidth / effectiveWidth).toInt()
				if (fittedHeight > MAX_BITMAP_DIMENSION) return null

				var sampleSize = 1
				while (effectiveWidth / (sampleSize * 2) >= targetWidth) {
					sampleSize *= 2
				}
				while (effectiveWidth / sampleSize > MAX_BITMAP_DIMENSION ||
					effectiveHeight / sampleSize > MAX_BITMAP_DIMENSION
				) {
					sampleSize *= 2
				}

				val decodeOpts = BitmapFactory.Options().apply {
					inSampleSize = sampleSize
					inPreferredConfig = bitmapConfig
				}
				val bitmap = if (srcRect != null) {
					openUriStream(context, uri)?.use { stream ->
						val regionDecoder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
							BitmapRegionDecoder.newInstance(stream)
						} else {
							@Suppress("DEPRECATION")
							BitmapRegionDecoder.newInstance(stream, false)
						} ?: return null
						try {
							regionDecoder.decodeRegion(srcRect, decodeOpts)
						} finally {
							regionDecoder.recycle()
						}
					}
				} else {
					openUriStream(context, uri)?.use { stream ->
						BitmapFactory.decodeStream(stream, null, decodeOpts)
					}
				}
				if (bitmap != null && (bitmap.width > MAX_BITMAP_DIMENSION || bitmap.height > MAX_BITMAP_DIMENSION)) {
					bitmap.recycle()
					null
				} else {
					bitmap
				}
			} catch (_: OutOfMemoryError) {
				null
			} catch (_: Throwable) {
				null
			}
		}

		fun openUriStream(context: Context, uri: Uri): InputStream? = when {
			uri.isZipUri() -> {
				val zip = ZipFile(uri.schemeSpecificPart)
				val entry = zip.getEntry(uri.fragment)
				if (entry == null) {
					zip.close()
					null
				} else {
					val inner = zip.getInputStream(entry)
					object : InputStream() {
						override fun read(): Int = inner.read()
						override fun read(b: ByteArray, off: Int, len: Int): Int = inner.read(b, off, len)
						override fun close() {
							try {
								inner.close()
							} finally {
								zip.close()
							}
						}
					}
				}
			}
			uri.isFileUri() -> FileInputStream(uri.toFile())
			else -> context.contentResolver.openInputStream(uri)
		}
	}
}
