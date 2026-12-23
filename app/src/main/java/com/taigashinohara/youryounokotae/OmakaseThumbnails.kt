package com.taigashinohara.youryounokotae

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.util.Size
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException

/**
 * On-device thumbnails for the omakase sheet's content list (v0.7).
 *
 * Why this exists: the OS trash-confirmation dialog (MediaStore)
 * shows only two thumbnails plus "他N件" — its content cannot be
 * customized, so the real check has to happen in the app's own sheet
 * BEFORE that dialog (user's on-device feedback, 2026-12-02).
 *
 * Loading uses only the standard API — ContentResolver.loadThumbnail
 * (API 29+; minSdk is 30) — no image library. Loads run off the main
 * thread and results are cached, so even a 400+ item list only ever
 * decodes the rows actually on screen (the adapter asks per bind).
 * Kinds loadThumbnail cannot serve (installers, some downloads)
 * fail soft: the row keeps its kind-icon placeholder, never a blank.
 */
class ThumbnailLoader(private val resolver: ContentResolver) {

    private val cache = object : LruCache<String, Bitmap>(computeCacheKb()) {
        override fun sizeOf(key: String, value: Bitmap): Int =
            (value.byteCount / 1024).coerceAtLeast(1)
    }
    /** URIs whose thumbnail decode already failed (e.g., APKs, docs). */
    private val failedUris = ConcurrentHashMap.newKeySet<String>()
    /** Coalesces concurrent requests for the same URI while scrolling. */
    private val inFlight = HashMap<String, MutableList<(Bitmap?) -> Unit>>()
    private val executor = Executors.newFixedThreadPool(2)
    private val mainHandler = Handler(Looper.getMainLooper())
    @Volatile
    private var isShutdown = false

    /**
     * Delivers the thumbnail for [uriString] to [onReady] on the main
     * thread, or null when this kind has no thumbnail (the caller then
     * keeps its placeholder). Cached results return synchronously.
     */
    fun load(uriString: String, sizePx: Int, onReady: (Bitmap?) -> Unit) {
        cache.get(uriString)?.let { onReady(it); return }
        if (failedUris.contains(uriString)) {
            onReady(null)
            return
        }
        if (isShutdown) return
        val shouldDispatch = synchronized(inFlight) {
            val waiters = inFlight[uriString]
            if (waiters != null) {
                waiters.add(onReady)
                false
            } else {
                inFlight[uriString] = mutableListOf(onReady)
                true
            }
        }
        if (!shouldDispatch) return
        try {
            executor.execute {
                val bmp = try {
                    resolver.loadThumbnail(Uri.parse(uriString), Size(sizePx, sizePx), null)
                } catch (e: Exception) {
                    null
                }
                if (bmp != null) {
                    cache.put(uriString, bmp)
                } else {
                    if (failedUris.size >= MAX_FAILED_CACHE) failedUris.clear()
                    failedUris.add(uriString)
                }
                val callbacks = synchronized(inFlight) { inFlight.remove(uriString) }
                if (!isShutdown && !callbacks.isNullOrEmpty()) {
                    mainHandler.post {
                        if (!isShutdown) {
                            for (cb in callbacks) cb(bmp)
                        }
                    }
                }
            }
        } catch (_: RejectedExecutionException) {
            synchronized(inFlight) { inFlight.remove(uriString) }
        }
    }

    /** Stops background thumbnail decoding and releases cached bitmaps. */
    fun shutdown() {
        isShutdown = true
        synchronized(inFlight) { inFlight.clear() }
        executor.shutdownNow()
        cache.evictAll()
        failedUris.clear()
    }

    companion object {
        private const val MIN_CACHE_KB = 2 * 1024
        private const val MAX_CACHE_KB = 16 * 1024
        private const val MAX_FAILED_CACHE = 4096

        private fun computeCacheKb(): Int {
            val maxHeapKb = (Runtime.getRuntime().maxMemory() / 1024L).toInt()
            return (maxHeapKb / 16).coerceIn(MIN_CACHE_KB, MAX_CACHE_KB)
        }
    }
}

/** Fallback glyph per kind, shown until (or unless) a real thumbnail
 *  arrives — a row is never blank. */
fun kindIconRes(category: CandidateCategory): Int = when (category) {
    CandidateCategory.INSTALLER -> R.drawable.ic_kind_installer
    CandidateCategory.SCREENSHOT -> R.drawable.ic_kind_screenshot
    CandidateCategory.LARGE_PHOTO,
    CandidateCategory.MESSENGER_MEDIA -> R.drawable.ic_kind_image
    CandidateCategory.LARGE_VIDEO,
    CandidateCategory.SCREEN_RECORDING -> R.drawable.ic_kind_video
    CandidateCategory.OLD_DOWNLOAD -> R.drawable.ic_kind_download
    CandidateCategory.DUPLICATE -> R.drawable.ic_kind_duplicate
    CandidateCategory.DOCUMENT -> R.drawable.ic_kind_document
    CandidateCategory.ARCHIVE -> R.drawable.ic_kind_archive
    CandidateCategory.OTHER_FILE,
    CandidateCategory.LEFTOVER -> R.drawable.ic_kind_file
}

/**
 * The omakase content list: one row per target — thumbnail, name,
 * size — inside a RecyclerView, so rows are created only for the
 * visible window and thumbnails load lazily per bind. All targets
 * are in the adapter's data (see CandidateLogic.omakaseRows); the
 * user can scroll through every single one.
 */
class OmakaseAdapter(
    private val context: Context,
    val rows: List<CandidateLogic.OmakaseRow>,
    private val loader: ThumbnailLoader,
) : RecyclerView.Adapter<OmakaseAdapter.RowHolder>() {

    class RowHolder(view: View) : RecyclerView.ViewHolder(view) {
        val thumb: ImageView = view.findViewById(ID_THUMB)
        val name: TextView = view.findViewById(ID_NAME)
        val size: TextView = view.findViewById(ID_SIZE)
    }

    private val iconTint: Int =
        androidx.core.content.ContextCompat.getColor(context, R.color.luggage_line)
    private val thumbPx: Int = dp(THUMB_DP)

    private fun dp(v: Int): Int = (v * context.resources.displayMetrics.density).toInt()

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RowHolder {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(6), 0, dp(6))
            layoutParams = RecyclerView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        val thumb = ImageView(context).apply {
            id = ID_THUMB
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = dp(13).toFloat()
                setColor(androidx.core.content.ContextCompat.getColor(context, R.color.luggage))
            }
            clipToOutline = true
            contentDescription = null
        }
        row.addView(thumb, LinearLayout.LayoutParams(thumbPx, thumbPx))
        val texts = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), 0, 0, 0)
        }
        val name = TextView(context).apply {
            id = ID_NAME
            setTextAppearance(R.style.TextAppearance_Youryou_BodyLarge)
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        }
        val size = TextView(context).apply {
            id = ID_SIZE
            setTextAppearance(R.style.TextAppearance_Youryou_BodyMediumVariant)
        }
        texts.addView(name)
        texts.addView(size)
        row.addView(
            texts,
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f),
        )
        return RowHolder(row)
    }

    override fun onBindViewHolder(holder: RowHolder, position: Int) {
        val row = rows[position]
        holder.name.text = row.name
        holder.size.text = CandidateLogic.formatSize(row.sizeBytes)
        // Placeholder first: the kind icon on a filled luggage tile
        // (everything in this list can be freed). If a thumbnail
        // arrives and this holder still shows the same item, swap it
        // in untinted; recycled holders are protected by the tag.
        val thumb = holder.thumb
        thumb.tag = row.uriString
        thumb.scaleType = ImageView.ScaleType.CENTER
        thumb.setImageResource(kindIconRes(row.category))
        thumb.setColorFilter(iconTint)
        loader.load(row.uriString, thumbPx) { bmp ->
            if (bmp != null && thumb.tag == row.uriString) {
                thumb.clearColorFilter()
                thumb.scaleType = ImageView.ScaleType.CENTER_CROP
                thumb.setImageBitmap(bmp)
            }
        }
    }

    override fun getItemCount(): Int = rows.size

    companion object {
        const val ID_THUMB = 3001
        const val ID_NAME = 3002
        const val ID_SIZE = 3003
        const val THUMB_DP = 48
        /** Visible window height cap for the list inside the sheet. */
        const val MAX_LIST_HEIGHT_DP = 336
        const val ROW_HEIGHT_DP = 60

        /** The list's height: one row per item, capped so the sheet's
         *  total and actions stay reachable above it. */
        fun listHeightDp(itemCount: Int): Int =
            minOf(itemCount * ROW_HEIGHT_DP, MAX_LIST_HEIGHT_DP)
    }
}
