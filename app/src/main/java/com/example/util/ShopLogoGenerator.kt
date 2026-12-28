package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import com.example.R
import com.example.data.model.ShopProfile
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

enum class LogoBadgeShape(val label: String) {
    ROUNDED_SHIELD("Rounded Shield"),
    CIRCLE_SEAL("Circle Seal"),
    ROYAL_CREST("Royal Crest"),
    FESTIVE_STARBURST("Starburst"),
    HEXAGON_PRO("Hexagon"),
    MODERN_PILL("Modern Pill")
}

enum class LogoColorPalette(
    val label: String,
    val primaryColor: Int,
    val secondaryColor: Int,
    val accentColor: Int,
    val textColor: Int
) {
    SAFFRON_ROYAL(
        label = "Saffron Gold",
        primaryColor = Color.rgb(252, 128, 25),
        secondaryColor = Color.rgb(228, 99, 0),
        accentColor = Color.rgb(255, 241, 214),
        textColor = Color.WHITE
    ),
    EMERALD_FRESH(
        label = "Emerald Mart",
        primaryColor = Color.rgb(12, 131, 31),
        secondaryColor = Color.rgb(7, 94, 21),
        accentColor = Color.rgb(220, 252, 231),
        textColor = Color.WHITE
    ),
    ROYAL_INDIGO(
        label = "Royal Indigo",
        primaryColor = Color.rgb(30, 58, 138),
        secondaryColor = Color.rgb(17, 24, 39),
        accentColor = Color.rgb(254, 240, 138),
        textColor = Color.WHITE
    ),
    CRIMSON_BAZAAR(
        label = "Bazaar Red",
        primaryColor = Color.rgb(185, 28, 28),
        secondaryColor = Color.rgb(127, 29, 29),
        accentColor = Color.rgb(254, 243, 199),
        textColor = Color.WHITE
    ),
    CHARCOAL_GOLD(
        label = "Luxury Gold",
        primaryColor = Color.rgb(24, 24, 27),
        secondaryColor = Color.rgb(39, 39, 42),
        accentColor = Color.rgb(250, 204, 21),
        textColor = Color.rgb(250, 204, 21)
    ),
    TEAL_MODERN(
        label = "Modern Teal",
        primaryColor = Color.rgb(13, 148, 136),
        secondaryColor = Color.rgb(15, 118, 110),
        accentColor = Color.rgb(204, 251, 241),
        textColor = Color.WHITE
    )
}

enum class LogoCenterMotif(val label: String) {
    KIRANA_BASKET("Kirana Basket"),
    STOREFRONT("Shop Awning"),
    WEIGH_SCALE("Weigh Scale"),
    LEAF_ORGANIC("Fresh Leaf"),
    CROWN_NUMBER_ONE("#1 Crown"),
    MONOGRAM_ONLY("Bold Initials"),
    UPLOADED_PHOTO("Custom Photo")
}

enum class LogoBorderStyle(val label: String) {
    DOUBLE_RING("Double Ring"),
    GOLD_ACCENT("Accent Frame"),
    DASHED_STAMP("Stamp Stitch"),
    CLEAN_MINIMAL("Minimal")
}

data class ShopLogoConfig(
    val shape: LogoBadgeShape = LogoBadgeShape.ROUNDED_SHIELD,
    val palette: LogoColorPalette = LogoColorPalette.SAFFRON_ROYAL,
    val motif: LogoCenterMotif = LogoCenterMotif.KIRANA_BASKET,
    val borderStyle: LogoBorderStyle = LogoBorderStyle.DOUBLE_RING,
    val monogramText: String = "",
    val ribbonTagline: String = "PURE & TRUSTED",
    val showShopBanner: Boolean = true,
    val removePhotoBg: Boolean = true,
    val bgRemovalTolerance: Int = 42,
    val removeInnerWhiteHoles: Boolean = false,
    val photoZoomScale: Float = 1.0f,
    val showBadgeBackgroundBehindPhoto: Boolean = true
)

object ShopLogoGenerator {

    private const val PREFS_LOGO_STUDIO = "kiranaflow_logo_studio_prefs"
    private const val CUSTOM_LOGO_FILENAME = "shop_custom_logo.png"
    private const val RAW_UPLOAD_FILENAME = "shop_uploaded_raw.png"

    fun hasSavedLogoConfig(context: Context, userId: String): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_LOGO_STUDIO, Context.MODE_PRIVATE)
        return prefs.contains("shape_$userId")
    }

    fun loadLogoConfig(context: Context, userId: String = "default"): ShopLogoConfig {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_LOGO_STUDIO, Context.MODE_PRIVATE)
        val shapeName = prefs.getString("shape_$userId", null) ?: prefs.getString("shape_latest", null)
        val paletteName = prefs.getString("palette_$userId", null) ?: prefs.getString("palette_latest", null)
        val motifName = prefs.getString("motif_$userId", null) ?: prefs.getString("motif_latest", null)
        val borderName = prefs.getString("border_$userId", null) ?: prefs.getString("border_latest", null)
        val monogram = prefs.getString("monogram_$userId", null) ?: prefs.getString("monogram_latest", "") ?: ""
        val ribbon = prefs.getString("ribbon_$userId", null) ?: prefs.getString("ribbon_latest", "PURE & TRUSTED") ?: "PURE & TRUSTED"
        val showBanner = prefs.getBoolean("show_banner_$userId", prefs.getBoolean("show_banner_latest", true))
        val removeBg = prefs.getBoolean("remove_bg_$userId", prefs.getBoolean("remove_bg_latest", true))
        val tolerance = prefs.getInt("tolerance_$userId", prefs.getInt("tolerance_latest", 42))
        val innerHoles = prefs.getBoolean("inner_holes_$userId", prefs.getBoolean("inner_holes_latest", false))
        val zoom = prefs.getFloat("zoom_$userId", prefs.getFloat("zoom_latest", 1.0f))
        val badgeBehind = prefs.getBoolean("badge_behind_$userId", prefs.getBoolean("badge_behind_latest", true))

        return ShopLogoConfig(
            shape = LogoBadgeShape.entries.firstOrNull { it.name == shapeName } ?: LogoBadgeShape.ROUNDED_SHIELD,
            palette = LogoColorPalette.entries.firstOrNull { it.name == paletteName } ?: LogoColorPalette.SAFFRON_ROYAL,
            motif = LogoCenterMotif.entries.firstOrNull { it.name == motifName } ?: LogoCenterMotif.KIRANA_BASKET,
            borderStyle = LogoBorderStyle.entries.firstOrNull { it.name == borderName } ?: LogoBorderStyle.DOUBLE_RING,
            monogramText = monogram,
            ribbonTagline = ribbon,
            showShopBanner = showBanner,
            removePhotoBg = removeBg,
            bgRemovalTolerance = tolerance.coerceIn(8, 120),
            removeInnerWhiteHoles = innerHoles,
            photoZoomScale = zoom.coerceIn(0.65f, 1.55f),
            showBadgeBackgroundBehindPhoto = badgeBehind
        )
    }

    fun saveLogoConfig(context: Context, userId: String = "default", config: ShopLogoConfig) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_LOGO_STUDIO, Context.MODE_PRIVATE)
        prefs.edit()
            .putString("shape_$userId", config.shape.name)
            .putString("palette_$userId", config.palette.name)
            .putString("motif_$userId", config.motif.name)
            .putString("border_$userId", config.borderStyle.name)
            .putString("monogram_$userId", config.monogramText.take(6))
            .putString("ribbon_$userId", config.ribbonTagline.take(24))
            .putBoolean("show_banner_$userId", config.showShopBanner)
            .putBoolean("remove_bg_$userId", config.removePhotoBg)
            .putInt("tolerance_$userId", config.bgRemovalTolerance)
            .putBoolean("inner_holes_$userId", config.removeInnerWhiteHoles)
            .putFloat("zoom_$userId", config.photoZoomScale)
            .putBoolean("badge_behind_$userId", config.showBadgeBackgroundBehindPhoto)
            .putString("shape_latest", config.shape.name)
            .putString("palette_latest", config.palette.name)
            .putString("motif_latest", config.motif.name)
            .putString("border_latest", config.borderStyle.name)
            .putString("monogram_latest", config.monogramText.take(6))
            .putString("ribbon_latest", config.ribbonTagline.take(24))
            .putBoolean("show_banner_latest", config.showShopBanner)
            .putBoolean("remove_bg_latest", config.removePhotoBg)
            .putInt("tolerance_latest", config.bgRemovalTolerance)
            .putBoolean("inner_holes_latest", config.removeInnerWhiteHoles)
            .putFloat("zoom_latest", config.photoZoomScale)
            .putBoolean("badge_behind_latest", config.showBadgeBackgroundBehindPhoto)
            .apply()
    }

    fun saveUploadedRawLogo(context: Context, sourceUri: Uri): Bitmap? = try {
        val raw = decodeSampledBitmapFromUri(context, sourceUri, maxDim = 1024) ?: return null
        val scaled = scaleBitmapDown(raw, 520)
        if (scaled !== raw && !raw.isRecycled) {
            raw.recycle()
        }
        val file = File(context.filesDir, RAW_UPLOAD_FILENAME)
        FileOutputStream(file).use { out ->
            scaled.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        scaled
    } catch (_: OutOfMemoryError) {
        null
    } catch (_: Exception) {
        null
    }

    private fun computeInSampleSize(rawWidth: Int, rawHeight: Int, maxDim: Int): Int {
        var inSampleSize = 1
        val largest = max(rawWidth, rawHeight)
        while ((largest / inSampleSize) > maxDim * 2) {
            inSampleSize *= 2
        }
        return inSampleSize.coerceAtLeast(1)
    }

    private fun decodeSampledBitmapFromUri(context: Context, uri: Uri, maxDim: Int): Bitmap? {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { input ->
            BitmapFactory.decodeStream(input, null, boundsOpts)
        } ?: return null
        if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return null
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = computeInSampleSize(boundsOpts.outWidth, boundsOpts.outHeight, maxDim)
        }
        return context.contentResolver.openInputStream(uri)?.use { input ->
            BitmapFactory.decodeStream(input, null, decodeOpts)
        }
    }

    private fun decodeSampledBitmapFromBytes(bytes: ByteArray, maxDim: Int): Bitmap? {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, boundsOpts)
        if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return null
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = computeInSampleSize(boundsOpts.outWidth, boundsOpts.outHeight, maxDim)
        }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
    }

    fun loadUploadedRawLogo(context: Context): Bitmap? = try {
        val file = File(context.filesDir, RAW_UPLOAD_FILENAME)
        if (file.exists()) BitmapFactory.decodeFile(file.absolutePath) else null
    } catch (_: Exception) {
        null
    }

    fun saveFinalCustomLogoBitmap(context: Context, bitmap: Bitmap): Boolean = try {
        val file = File(context.filesDir, CUSTOM_LOGO_FILENAME)
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        val prefs = context.applicationContext.getSharedPreferences(PREFS_LOGO_STUDIO, Context.MODE_PRIVATE)
        prefs.edit().putBoolean("has_custom_logo", true).putLong("logo_updated_at", System.currentTimeMillis()).apply()
        true
    } catch (_: Exception) {
        false
    }

    fun clearCustomLogo(context: Context) {
        runCatching { File(context.filesDir, CUSTOM_LOGO_FILENAME).delete() }
        runCatching { File(context.filesDir, RAW_UPLOAD_FILENAME).delete() }
        val prefs = context.applicationContext.getSharedPreferences(PREFS_LOGO_STUDIO, Context.MODE_PRIVATE)
        prefs.edit().putBoolean("has_custom_logo", false).putLong("logo_updated_at", System.currentTimeMillis()).apply()
    }

    fun hasSavedCustomLogo(context: Context): Boolean {
        val file = File(context.filesDir, CUSTOM_LOGO_FILENAME)
        return file.exists() && file.length() > 0L
    }

    fun exportCustomLogoPngBytes(context: Context): ByteArray? = try {
        val file = File(context.filesDir, CUSTOM_LOGO_FILENAME)
        if (file.exists() && file.length() > 0L && file.length() <= 2 * 1024 * 1024) {
            file.readBytes()
        } else null
    } catch (_: Exception) {
        null
    }

    fun importCustomLogoPngBytes(context: Context, bytes: ByteArray): Boolean = try {
        if (bytes.isEmpty() || bytes.size > 2 * 1024 * 1024) return false
        val decoded = decodeSampledBitmapFromBytes(bytes, maxDim = 640) ?: return false
        try {
            saveFinalCustomLogoBitmap(context, decoded)
        } finally {
            if (!decoded.isRecycled) decoded.recycle()
        }
    } catch (_: OutOfMemoryError) {
        false
    } catch (_: Exception) {
        false
    }

    fun exportRawUploadedLogoPngBytes(context: Context): ByteArray? = try {
        val file = File(context.filesDir, RAW_UPLOAD_FILENAME)
        if (file.exists() && file.length() > 0L && file.length() <= 2 * 1024 * 1024) {
            file.readBytes()
        } else null
    } catch (_: Exception) {
        null
    }

    fun importRawUploadedLogoPngBytes(context: Context, bytes: ByteArray): Boolean = try {
        if (bytes.isEmpty() || bytes.size > 2 * 1024 * 1024) return false
        val decoded = decodeSampledBitmapFromBytes(bytes, maxDim = 640) ?: return false
        val scaled = scaleBitmapDown(decoded, 520)
        try {
            val file = File(context.filesDir, RAW_UPLOAD_FILENAME)
            FileOutputStream(file).use { out ->
                scaled.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            true
        } finally {
            if (scaled !== decoded && !scaled.isRecycled) scaled.recycle()
            if (!decoded.isRecycled) decoded.recycle()
        }
    } catch (_: OutOfMemoryError) {
        false
    } catch (_: Exception) {
        false
    }

    fun clearLogoDataForUser(context: Context, userId: String?) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_LOGO_STUDIO, Context.MODE_PRIVATE)
        val keysForUser = if (!userId.isNullOrBlank()) {
            listOf(
                "shape_$userId",
                "palette_$userId",
                "motif_$userId",
                "border_$userId",
                "monogram_$userId",
                "ribbon_$userId",
                "show_banner_$userId",
                "remove_bg_$userId",
                "tolerance_$userId",
                "inner_holes_$userId",
                "zoom_$userId",
                "badge_behind_$userId"
            )
        } else emptyList()

        val editor = prefs.edit()
        keysForUser.forEach { editor.remove(it) }
        val hasOtherSavedProfiles = prefs.all.keys.any { key ->
            key.startsWith("shape_") && key != "shape_latest" && key != "shape_$userId"
        }
        if (userId.isNullOrBlank() || !hasOtherSavedProfiles) {
            editor.clear()
            runCatching { File(context.filesDir, CUSTOM_LOGO_FILENAME).delete() }
            runCatching { File(context.filesDir, RAW_UPLOAD_FILENAME).delete() }
        }
        editor.apply()
    }

    fun loadActiveShopOrAppLogoBitmap(context: Context, shop: ShopProfile?): Bitmap? {
        val customFile = File(context.filesDir, CUSTOM_LOGO_FILENAME)
        if (customFile.exists() && customFile.length() > 0L) {
            runCatching { BitmapFactory.decodeFile(customFile.absolutePath) }.getOrNull()?.let { return it }
        }
        // Fallback to official Dasmo KiranaFlow app icon foreground
        return runCatching {
            BitmapFactory.decodeResource(context.resources, R.drawable.app_icon_fg)
        }.getOrNull() ?: renderCustomLogoBitmap(
            shopName = shop?.shopName ?: "KiranaFlow Store",
            config = ShopLogoConfig(),
            uploadedPhoto = null,
            sizePx = 280
        )
    }

    /**
     * Smart edge flood-fill + optional inner-background remover with alpha feathering.
     * Samples the 4 corners and perimeter pixels to detect the background color, then removes
     * connected background regions cleanly without eating into the central logo subject.
     */
    fun removeBackgroundSmart(
        source: Bitmap,
        tolerance: Int = 42,
        removeInnerMatches: Boolean = false
    ): Bitmap {
        val w = source.width
        val h = source.height
        if (w <= 4 || h <= 4) return source

        val srcPixels = IntArray(w * h)
        source.getPixels(srcPixels, 0, w, 0, 0, w, h)

        // Sample corner pixels to determine dominant background color
        val cornerSamples = listOf(
            srcPixels[0],
            srcPixels[w - 1],
            srcPixels[(h - 1) * w],
            srcPixels[(h - 1) * w + (w - 1)],
            srcPixels[w / 2],
            srcPixels[(h - 1) * w + w / 2],
            srcPixels[(h / 2) * w],
            srcPixels[(h / 2) * w + (w - 1)]
        )

        var sumR = 0
        var sumG = 0
        var sumB = 0
        var count = 0
        cornerSamples.forEach { px ->
            if (Color.alpha(px) > 40) {
                sumR += Color.red(px)
                sumG += Color.green(px)
                sumB += Color.blue(px)
                count++
            }
        }
        if (count == 0) return source
        val bgR = sumR / count
        val bgG = sumG / count
        val bgB = sumB / count

        val maxDist = (tolerance.coerceIn(8, 130) * 1.95f)
        val featherDist = maxDist * 1.28f

        fun colorDistance(px: Int): Float {
            val r = Color.red(px) - bgR
            val g = Color.green(px) - bgG
            val b = Color.blue(px) - bgB
            return sqrt((r * r + g * g + b * b).toFloat())
        }

        val outPixels = srcPixels.copyOf()

        if (removeInnerMatches) {
            for (i in outPixels.indices) {
                val px = outPixels[i]
                val a = Color.alpha(px)
                if (a == 0) continue
                val dist = colorDistance(px)
                if (dist <= maxDist) {
                    outPixels[i] = Color.TRANSPARENT
                } else if (dist < featherDist) {
                    val ratio = ((dist - maxDist) / (featherDist - maxDist)).coerceIn(0f, 1f)
                    val newAlpha = (a * ratio).toInt().coerceIn(0, 255)
                    outPixels[i] = Color.argb(newAlpha, Color.red(px), Color.green(px), Color.blue(px))
                }
            }
        } else {
            // BFS flood-fill from all 4 borders so internal white/colored details inside the logo stay intact
            val visited = BooleanArray(w * h)
            val queue = IntArray(w * h)
            var head = 0
            var tail = 0

            fun enqueueIfBg(x: Int, y: Int) {
                val idx = y * w + x
                if (visited[idx]) return
                visited[idx] = true
                val px = outPixels[idx]
                if (Color.alpha(px) < 20 || colorDistance(px) <= maxDist) {
                    queue[tail++] = idx
                }
            }

            for (x in 0 until w) {
                enqueueIfBg(x, 0)
                enqueueIfBg(x, h - 1)
            }
            for (y in 0 until h) {
                enqueueIfBg(0, y)
                enqueueIfBg(w - 1, y)
            }

            while (head < tail) {
                val idx = queue[head++]
                outPixels[idx] = Color.TRANSPARENT
                val x = idx % w
                val y = idx / w

                if (x > 0) enqueueIfBg(x - 1, y)
                if (x < w - 1) enqueueIfBg(x + 1, y)
                if (y > 0) enqueueIfBg(x, y - 1)
                if (y < h - 1) enqueueIfBg(x, y + 1)
            }

            // Soften 1-pixel halo around removed boundary
            for (y in 1 until h - 1) {
                for (x in 1 until w - 1) {
                    val idx = y * w + x
                    val px = outPixels[idx]
                    val a = Color.alpha(px)
                    if (a == 0) continue
                    val touchesTransparent =
                        outPixels[idx - 1] == Color.TRANSPARENT ||
                            outPixels[idx + 1] == Color.TRANSPARENT ||
                            outPixels[idx - w] == Color.TRANSPARENT ||
                            outPixels[idx + w] == Color.TRANSPARENT
                    if (touchesTransparent) {
                        val dist = colorDistance(px)
                        if (dist < featherDist) {
                            val ratio = ((dist - maxDist * 0.65f) / (featherDist - maxDist * 0.65f)).coerceIn(0.18f, 0.85f)
                            outPixels[idx] = Color.argb(
                                (a * ratio).toInt(),
                                Color.red(px),
                                Color.green(px),
                                Color.blue(px)
                            )
                        }
                    }
                }
            }
        }

        val result = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        result.setPixels(outPixels, 0, w, 0, 0, w, h)
        return result
    }

    fun renderCustomLogoBitmap(
        shopName: String,
        config: ShopLogoConfig,
        uploadedPhoto: Bitmap? = null,
        sizePx: Int = 380
    ): Bitmap {
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val cx = sizePx / 2f
        val cy = sizePx / 2f
        val radius = sizePx * 0.43f

        val palette = config.palette
        val showBgBadge = config.motif != LogoCenterMotif.UPLOADED_PHOTO || config.showBadgeBackgroundBehindPhoto

        if (showBgBadge) {
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                shader = LinearGradient(
                    0f,
                    0f,
                    sizePx.toFloat(),
                    sizePx.toFloat(),
                    palette.primaryColor,
                    palette.secondaryColor,
                    Shader.TileMode.CLAMP
                )
            }
            val shapePath = buildBadgePath(config.shape, cx, cy, radius)
            canvas.drawPath(shapePath, bgPaint)

            // Decorative Border Style
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                color = palette.accentColor
                strokeWidth = sizePx * 0.022f
            }
            when (config.borderStyle) {
                LogoBorderStyle.DOUBLE_RING -> {
                    canvas.drawPath(shapePath, borderPaint)
                    val innerPath = buildBadgePath(config.shape, cx, cy, radius * 0.89f)
                    borderPaint.strokeWidth = sizePx * 0.01f
                    borderPaint.alpha = 190
                    canvas.drawPath(innerPath, borderPaint)
                }
                LogoBorderStyle.GOLD_ACCENT -> {
                    borderPaint.strokeWidth = sizePx * 0.032f
                    canvas.drawPath(shapePath, borderPaint)
                }
                LogoBorderStyle.DASHED_STAMP -> {
                    borderPaint.pathEffect = android.graphics.DashPathEffect(
                        floatArrayOf(sizePx * 0.035f, sizePx * 0.02f),
                        0f
                    )
                    val innerPath = buildBadgePath(config.shape, cx, cy, radius * 0.91f)
                    canvas.drawPath(innerPath, borderPaint)
                }
                LogoBorderStyle.CLEAN_MINIMAL -> Unit
            }
        }

        // Top Curved/Centered Shop Name Header inside Badge
        val cleanShop = shopName.trim().ifBlank { "KIRANA STORE" }.uppercase(Locale.ROOT)
        if (config.showShopBanner && showBgBadge) {
            val topHeaderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = palette.accentColor
                textSize = sizePx * 0.055f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText(cleanShop.take(18), cx, cy - radius * 0.56f, topHeaderPaint)
        }

        // Center Motif or Uploaded Photo (with Background Removal)
        val centerY = if (config.ribbonTagline.isNotBlank() && showBgBadge) cy - sizePx * 0.02f else cy + sizePx * 0.02f
        if (config.motif == LogoCenterMotif.UPLOADED_PHOTO && uploadedPhoto != null) {
            val processed = if (config.removePhotoBg) {
                removeBackgroundSmart(
                    source = uploadedPhoto,
                    tolerance = config.bgRemovalTolerance,
                    removeInnerMatches = config.removeInnerWhiteHoles
                )
            } else {
                uploadedPhoto
            }
            val baseTargetSize = sizePx * (if (showBgBadge) 0.56f else 0.84f) * config.photoZoomScale
            val aspect = processed.width.toFloat() / processed.height.coerceAtLeast(1).toFloat()
            val drawW = if (aspect >= 1f) baseTargetSize else baseTargetSize * aspect
            val drawH = if (aspect >= 1f) baseTargetSize / aspect else baseTargetSize
            val dst = RectF(
                cx - drawW / 2f,
                centerY - drawH / 2f,
                cx + drawW / 2f,
                centerY + drawH / 2f
            )
            try {
                canvas.drawBitmap(processed, null, dst, Paint(Paint.FILTER_BITMAP_FLAG))
            } finally {
                if (processed !== uploadedPhoto && !processed.isRecycled) {
                    processed.recycle()
                }
            }
        } else {
            drawCenterMotif(
                canvas = canvas,
                motif = config.motif,
                cx = cx,
                cy = centerY,
                sizePx = sizePx,
                shopName = cleanShop,
                monogramOverride = config.monogramText,
                palette = palette
            )
        }

        // Bottom Ribbon Banner with Tagline
        val tagline = config.ribbonTagline.trim().uppercase(Locale.ROOT)
        if (tagline.isNotBlank() && showBgBadge) {
            val ribbonW = radius * 1.58f
            val ribbonH = sizePx * 0.135f
            val ribbonTop = cy + radius * 0.48f
            val ribbonRect = RectF(cx - ribbonW / 2f, ribbonTop, cx + ribbonW / 2f, ribbonTop + ribbonH)

            val ribbonBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = palette.accentColor
            }
            val ribbonStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = sizePx * 0.012f
                color = palette.secondaryColor
            }
            canvas.drawRoundRect(ribbonRect, ribbonH / 2f, ribbonH / 2f, ribbonBgPaint)
            canvas.drawRoundRect(ribbonRect, ribbonH / 2f, ribbonH / 2f, ribbonStrokePaint)

            val ribbonTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = palette.secondaryColor
                textSize = sizePx * 0.056f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            val textY = ribbonRect.centerY() - (ribbonTextPaint.descent() + ribbonTextPaint.ascent()) / 2f
            canvas.drawText(tagline.take(20), cx, textY, ribbonTextPaint)
        }

        return bmp
    }

    private fun buildBadgePath(
        shape: LogoBadgeShape,
        cx: Float,
        cy: Float,
        radius: Float
    ): Path {
        val path = Path()
        when (shape) {
            LogoBadgeShape.CIRCLE_SEAL -> {
                path.addCircle(cx, cy, radius, Path.Direction.CW)
            }
            LogoBadgeShape.ROUNDED_SHIELD -> {
                val rect = RectF(cx - radius, cy - radius, cx + radius, cy + radius)
                path.addRoundRect(rect, radius * 0.44f, radius * 0.44f, Path.Direction.CW)
            }
            LogoBadgeShape.MODERN_PILL -> {
                val rect = RectF(cx - radius * 1.04f, cy - radius * 0.88f, cx + radius * 1.04f, cy + radius * 0.88f)
                path.addRoundRect(rect, radius * 0.65f, radius * 0.65f, Path.Direction.CW)
            }
            LogoBadgeShape.HEXAGON_PRO -> {
                for (i in 0 until 6) {
                    val angle = Math.toRadians((60.0 * i) - 30.0)
                    val x = cx + (radius * cos(angle)).toFloat()
                    val y = cy + (radius * sin(angle)).toFloat()
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                path.close()
            }
            LogoBadgeShape.FESTIVE_STARBURST -> {
                val points = 24
                val innerR = radius * 0.88f
                for (i in 0 until points) {
                    val r = if (i % 2 == 0) radius else innerR
                    val angle = Math.toRadians((360.0 / points) * i - 90.0)
                    val x = cx + (r * cos(angle)).toFloat()
                    val y = cy + (r * sin(angle)).toFloat()
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                path.close()
            }
            LogoBadgeShape.ROYAL_CREST -> {
                val top = cy - radius * 0.94f
                val left = cx - radius * 0.88f
                val right = cx + radius * 0.88f
                val midY = cy + radius * 0.16f
                val bottom = cy + radius * 1.02f
                path.moveTo(cx, top)
                path.lineTo(right, cy - radius * 0.66f)
                path.lineTo(right, midY)
                path.quadTo(right, cy + radius * 0.72f, cx, bottom)
                path.quadTo(left, cy + radius * 0.72f, left, midY)
                path.lineTo(left, cy - radius * 0.66f)
                path.close()
            }
        }
        return path
    }

    private fun drawCenterMotif(
        canvas: Canvas,
        motif: LogoCenterMotif,
        cx: Float,
        cy: Float,
        sizePx: Float,
        shopName: String,
        monogramOverride: String,
        palette: LogoColorPalette
    ) {
        constructorHelper(
            canvas = canvas,
            motif = motif,
            cx = cx,
            cy = cy,
            sizePx = sizePx,
            shopName = shopName,
            monogramOverride = monogramOverride,
            palette = palette
        )
    }

    private fun drawCenterMotif(
        canvas: Canvas,
        motif: LogoCenterMotif,
        cx: Float,
        cy: Float,
        sizePx: Int,
        shopName: String,
        monogramOverride: String,
        palette: LogoColorPalette
    ) {
        drawCenterMotif(
            canvas = canvas,
            motif = motif,
            cx = cx,
            cy = cy,
            sizePx = sizePx.toFloat(),
            shopName = shopName,
            monogramOverride = monogramOverride,
            palette = palette
        )
    }

    private fun constructorHelper(
        canvas: Canvas,
        motif: LogoCenterMotif,
        cx: Float,
        cy: Float,
        sizePx: Float,
        shopName: String,
        monogramOverride: String,
        palette: LogoColorPalette
    ) {
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = sizePx * 0.032f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            color = palette.textColor
        }
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = palette.textColor
        }

        val monogram = monogramOverride.trim().ifBlank {
            extractShopInitials(shopName)
        }.uppercase(Locale.ROOT).take(3)

        when (motif) {
            LogoCenterMotif.KIRANA_BASKET -> {
                val w = sizePx * 0.34f
                val h = sizePx * 0.22f
                val topY = cy - h * 0.15f
                val bottomY = topY + h
                val basketPath = Path().apply {
                    moveTo(cx - w / 2f, topY)
                    lineTo(cx + w / 2f, topY)
                    lineTo(cx + w * 0.38f, bottomY)
                    lineTo(cx - w * 0.38f, bottomY)
                    close()
                }
                canvas.drawPath(basketPath, strokePaint)
                // Handle arch
                val handleRect = RectF(cx - w * 0.25f, topY - h * 0.72f, cx + w * 0.25f, topY + h * 0.2f)
                canvas.drawArc(handleRect, 180f, 180f, false, strokePaint)
                // Barcode bars inside basket
                val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = sizePx * 0.018f
                    color = palette.accentColor
                }
                for (i in -2..2) {
                    val bx = cx + i * (w * 0.13f)
                    canvas.drawLine(bx, topY + h * 0.25f, bx, bottomY - h * 0.22f, barPaint)
                }
            }

            LogoCenterMotif.STOREFRONT -> {
                val w = sizePx * 0.34f
                val h = sizePx * 0.26f
                val left = cx - w / 2f
                val right = cx + w / 2f
                val top = cy - h / 2f
                val bottom = cy + h / 2f
                // Roof awning
                val roofPath = Path().apply {
                    moveTo(left - w * 0.06f, top + h * 0.35f)
                    lineTo(left + w * 0.08f, top)
                    lineTo(right - w * 0.08f, top)
                    lineTo(right + w * 0.06f, top + h * 0.35f)
                    close()
                }
                canvas.drawPath(roofPath, strokePaint)
                // Store body
                canvas.drawRect(left + w * 0.08f, top + h * 0.35f, right - w * 0.08f, bottom, strokePaint)
                // Door
                canvas.drawRect(cx - w * 0.12f, top + h * 0.58f, cx + w * 0.12f, bottom, fillPaint)
            }

            LogoCenterMotif.WEIGH_SCALE -> {
                val r = sizePx * 0.15f
                canvas.drawCircle(cx, cy + r * 0.2f, r, strokePaint)
                // Needle
                canvas.drawLine(cx, cy + r * 0.2f, cx + r * 0.52f, cy - r * 0.32f, strokePaint)
                // Top weighing pan
                canvas.drawLine(cx - r * 0.95f, cy - r * 1.05f, cx + r * 0.95f, cy - r * 1.05f, strokePaint)
                canvas.drawLine(cx, cy - r * 1.05f, cx, cy - r * 0.8f, strokePaint)
            }

            LogoCenterMotif.LEAF_ORGANIC -> {
                val r = sizePx * 0.18f
                val leafPath = Path().apply {
                    moveTo(cx - r, cy + r * 0.7f)
                    quadTo(cx - r * 0.9f, cy - r * 0.95f, cx + r, cy - r * 0.85f)
                    quadTo(cx + r * 0.85f, cy + r * 0.9f, cx - r, cy + r * 0.7f)
                    close()
                }
                canvas.drawPath(leafPath, strokePaint)
                canvas.drawLine(cx - r * 0.85f, cy + r * 0.58f, cx + r * 0.65f, cy - r * 0.55f, strokePaint)
            }

            LogoCenterMotif.CROWN_NUMBER_ONE -> {
                val w = sizePx * 0.34f
                val h = sizePx * 0.20f
                val left = cx - w / 2f
                val right = cx + w / 2f
                val top = cy - h * 0.6f
                val bottom = cy + h * 0.45f
                val crown = Path().apply {
                    moveTo(left, bottom)
                    lineTo(left, top + h * 0.25f)
                    lineTo(cx - w * 0.22f, cy)
                    lineTo(cx, top)
                    lineTo(cx + w * 0.22f, cy)
                    lineTo(right, top + h * 0.25f)
                    lineTo(right, bottom)
                    close()
                }
                canvas.drawPath(crown, strokePaint)
            }

            LogoCenterMotif.MONOGRAM_ONLY,
            LogoCenterMotif.UPLOADED_PHOTO -> {
                val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = palette.textColor
                    textSize = if (monogram.length >= 3) sizePx * 0.21f else sizePx * 0.26f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    textAlign = Paint.Align.CENTER
                }
                val textY = cy - (textPaint.descent() + textPaint.ascent()) / 2f
                canvas.drawText(monogram, cx, textY, textPaint)
            }
        }

        // Draw subtle monogram badge below icon if not MONOGRAM_ONLY
        if (motif != LogoCenterMotif.MONOGRAM_ONLY && motif != LogoCenterMotif.UPLOADED_PHOTO && monogram.isNotBlank()) {
            val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = palette.accentColor
                textSize = sizePx * 0.068f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText(monogram, cx, cy + sizePx * 0.205f, subPaint)
        }
    }

    fun extractShopInitials(shopName: String): String {
        val words = shopName.trim()
            .replace("'", "")
            .replace("’", "")
            .replace(Regex("[^A-Za-z0-9 ]"), " ")
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() }
        if (words.isEmpty()) return "KF"
        return if (words.size == 1) {
            words[0].take(2).uppercase(Locale.ROOT)
        } else {
            (words[0].take(1) + words[1].take(1)).uppercase(Locale.ROOT)
        }
    }

    private fun scaleBitmapDown(bitmap: Bitmap, maxDim: Int): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        val biggest = max(w, h)
        if (biggest <= maxDim) return bitmap
        val ratio = maxDim.toFloat() / biggest.toFloat()
        val newW = (w * ratio).toInt().coerceAtLeast(1)
        val newH = (h * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, newW, newH, true)
    }
}
