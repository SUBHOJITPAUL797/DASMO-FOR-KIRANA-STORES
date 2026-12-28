package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.print.pdf.PrintedPdfDocument
import androidx.core.content.FileProvider
import com.example.data.model.Bill
import com.example.data.model.ParsedScanBarcode
import com.example.data.model.PaymentMethod
import com.example.data.model.Product
import com.example.data.model.ProductUnitType
import com.example.data.model.ShopProfile
import com.example.data.model.StickerPrintSelection
import com.example.data.model.StickerSizeConfig
import com.example.data.model.StickerWeightPreset
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatWriter
import com.google.zxing.qrcode.QRCodeWriter
import android.widget.Toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil

object BarcodeAndReceiptUtils {

    private val inrLocale = Locale.forLanguageTag("en-IN")

    fun formatRupees(amount: Double): String {
        val formatter = NumberFormat.getNumberInstance(inrLocale).apply {
            minimumFractionDigits = if (abs(amount - amount.toLong()) < 0.005) 0 else 2
            maximumFractionDigits = 2
        }
        val prefix = if (amount < 0) "-₹" else "₹"
        return "$prefix${formatter.format(abs(amount))}"
    }

    fun formatSignedRupees(amount: Double): String {
        val formatter = NumberFormat.getNumberInstance(inrLocale).apply {
            minimumFractionDigits = if (abs(amount - amount.toLong()) < 0.005) 0 else 2
            maximumFractionDigits = 2
        }
        val prefix = if (amount < 0) "-₹" else "+₹"
        return "$prefix${formatter.format(abs(amount))}"
    }

    fun formatDateTime(date: Date): String =
        SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(date)

    fun buildUpiUri(upiId: String, shopName: String, amount: Double, billNumber: String): String {
        val rawVpa = upiId.trim()
        val validVpa = if (rawVpa.contains("@") && !rawVpa.contains(" ")) rawVpa else "merchant@upi"
        val cleanVpa = Uri.encode(validVpa)
        val cleanName = Uri.encode(shopName.trim().ifBlank { "KiranaFlow Store" })
        val safeAmt = if (amount.isFinite() && amount >= 0.0) amount else 0.0
        val formattedAmt = String.format(Locale.US, "%.2f", safeAmt)
        val note = Uri.encode("Bill ${billNumber.trim()}")
        return "upi://pay?pa=$cleanVpa&pn=$cleanName&am=$formattedAmt&cu=INR&tn=$note"
    }

    private const val MAX_RECEIPT_BITMAP_HEIGHT = 4096

    fun generateQrBitmap(content: String, sizePx: Int = 520): Bitmap? = try {
        val hints = mapOf(EncodeHintType.MARGIN to 1)
        val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
        val pixels = IntArray(sizePx * sizePx)
        for (y in 0 until sizePx) {
            val rowOffset = y * sizePx
            for (x in 0 until sizePx) {
                pixels[rowOffset + x] = if (matrix[x, y]) Color.BLACK else Color.WHITE
            }
        }
        Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, sizePx, 0, 0, sizePx, sizePx)
        }
    } catch (_: OutOfMemoryError) {
        null
    } catch (_: Exception) {
        null
    }

    fun generateCode128Bitmap(content: String, widthPx: Int = 640, heightPx: Int = 180): Bitmap? = try {
        val safeContent = content.trim().ifBlank { "KF-0001" }
        val hints = mapOf(EncodeHintType.MARGIN to 4)
        val matrix = MultiFormatWriter().encode(safeContent, BarcodeFormat.CODE_128, widthPx, heightPx, hints)
        val pixels = IntArray(widthPx * heightPx)
        for (y in 0 until heightPx) {
            val rowOffset = y * widthPx
            for (x in 0 until widthPx) {
                pixels[rowOffset + x] = if (matrix[x, y]) Color.BLACK else Color.WHITE
            }
        }
        Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, widthPx, 0, 0, widthPx, heightPx)
        }
    } catch (_: OutOfMemoryError) {
        null
    } catch (_: Exception) {
        null
    }

    fun generateInternalBarcode(productName: String): String {
        val prefix = productName.uppercase(Locale.ROOT)
            .replace(Regex("[^A-Z0-9]"), "")
            .take(4)
            .ifBlank { "ITEM" }
        val suffix = (1000..9999).random()
        return "KF-$prefix-$suffix"
    }

    fun parseEncodedBarcode(rawCode: String): ParsedScanBarcode {
        val trimmed = rawCode.trim()
        val atIdx = trimmed.lastIndexOf('@')
        if (atIdx <= 0 || atIdx >= trimmed.lastIndex) {
            return ParsedScanBarcode(baseBarcode = trimmed, encodedWeightKg = null)
        }
        val base = trimmed.substring(0, atIdx).trim()
        val suffix = trimmed.substring(atIdx + 1).trim().uppercase(Locale.ROOT)
        val weightKg: Double? = when {
            suffix.endsWith("KG") -> suffix.removeSuffix("KG").toDoubleOrNull()?.takeIf { it > 0.0 }
            suffix.endsWith("G") -> suffix.removeSuffix("G").toDoubleOrNull()?.let { it / 1000.0 }?.takeIf { it > 0.0 }
            else -> null
        }
        return if (weightKg != null) {
            ParsedScanBarcode(baseBarcode = base, encodedWeightKg = weightKg)
        } else {
            ParsedScanBarcode(baseBarcode = trimmed, encodedWeightKg = null)
        }
    }

    fun resolveEffectiveShopProfile(
        context: Context?,
        shop: ShopProfile?,
        userId: String = ""
    ): ShopProfile {
        val local = if (context != null) {
            com.example.data.repository.KiranaRepository.loadLocalProfile(
                context = context,
                userId = userId.ifBlank { shop?.userId.orEmpty() }
            )
        } else null

        if (shop != null) {
            val isDefaultPlaceholder = shop.shopName.isBlank() ||
                shop.shopName == "KiranaFlow Store" ||
                shop.shopName == "My Kirana Store"
            val resolvedName = when {
                !isDefaultPlaceholder -> shop.shopName.trim()
                local != null && local.shopName.isNotBlank() && local.shopName != "My Kirana Store" -> local.shopName.trim()
                shop.shopName.isNotBlank() -> shop.shopName.trim()
                local != null && local.shopName.isNotBlank() -> local.shopName.trim()
                else -> "My Kirana Store"
            }
            return shop.copy(
                shopName = resolvedName,
                ownerName = shop.ownerName.ifBlank { local?.ownerName.orEmpty() },
                upiId = shop.upiId.ifBlank { local?.upiId.orEmpty() },
                phone = shop.phone.ifBlank { local?.phone.orEmpty() }
            )
        }
        return local ?: ShopProfile(
            userId = userId,
            shopName = "My Kirana Store",
            ownerName = "Shopkeeper"
        )
    }

    fun buildWhatsAppBillText(
        bill: Bill,
        shop: ShopProfile?,
        context: Context? = null
    ): String {
        val effectiveShop = resolveEffectiveShopProfile(context, shop, bill.userId)
        val shopName = effectiveShop.shopName.ifBlank { "My Kirana Store" }
        val dateText = formatDateTime(bill.createdAt?.toDate() ?: Date())
        val sb = StringBuilder()
        sb.appendLine("🏪 *$shopName*")
        if (effectiveShop.ownerName.isNotBlank() && !effectiveShop.ownerName.equals("Shopkeeper", ignoreCase = true)) {
            sb.appendLine("Prop: ${effectiveShop.ownerName}")
        }
        if (effectiveShop.phone.isNotBlank()) {
            sb.appendLine("Ph: ${effectiveShop.phone}")
        }
        sb.appendLine("Bill #${bill.billNumber} • $dateText")
        if (bill.customerName.isNotBlank()) {
            sb.appendLine("Customer: ${bill.customerName}")
        }
        sb.appendLine("--------------------------------")
        bill.parsedItems().forEach { item ->
            sb.appendLine("• ${item.name} (${item.quantityLabel}) — ${formatRupees(item.discountedLineTotal)}")
        }
        sb.appendLine("--------------------------------")
        if (bill.discountAmount > 0.01) {
            sb.appendLine("Subtotal: ${formatRupees(bill.subtotal)}")
            sb.appendLine("Discount Saved: -${formatRupees(bill.discountAmount)}")
        }
        if (bill.parsedPaymentMethod == PaymentMethod.UDHAAR) {
            sb.appendLine("*TOTAL DUE (UDHAAR / KHATA): ${formatRupees(bill.finalTotal)}*")
            if (effectiveShop.upiId.isNotBlank()) {
                sb.appendLine("Pay easily via UPI ID: *${effectiveShop.upiId}*")
            }
            sb.appendLine("Kindly settle at your convenience. Thank you!")
        } else {
            sb.appendLine("*Final Paid (${bill.parsedPaymentMethod.label}): ${formatRupees(bill.finalTotal)}*")
            if (effectiveShop.upiId.isNotBlank()) {
                sb.appendLine("Merchant UPI: ${effectiveShop.upiId}")
            }
            sb.appendLine("Thank you for shopping at *$shopName*!")
        }
        sb.appendLine("--------------------------------")
        sb.appendLine("✨ *Bill Generated with Dasmo KiranaFlow App*")
        sb.appendLine("_Smart Kirana POS • Barcode & Instant UPI Billing_")
        return sb.toString()
    }

    private fun findInstalledWhatsAppPackage(context: Context): String? {
        val pm = context.packageManager
        return listOf("com.whatsapp", "com.whatsapp.w4b").firstOrNull { pkg ->
            try {
                pm.getPackageInfo(pkg, 0)
                true
            } catch (_: Exception) {
                false
            }
        }
    }

    fun sharePlainTextToWhatsApp(
        context: Context,
        text: String,
        chooserTitle: String = "Send via WhatsApp"
    ) {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        val waPkg = findInstalledWhatsAppPackage(context)
        if (waPkg != null) {
            sendIntent.setPackage(waPkg)
            try {
                context.startActivity(sendIntent)
                return
            } catch (_: Exception) {
                sendIntent.setPackage(null)
            }
        }
        try {
            context.startActivity(Intent.createChooser(sendIntent, chooserTitle))
        } catch (_: Exception) {
            Toast.makeText(context, "No compatible sharing app found on this device.", Toast.LENGTH_SHORT).show()
        }
    }

    suspend fun shareBillReceiptAsync(
        context: Context,
        bill: Bill,
        shop: ShopProfile?,
        preferWhatsApp: Boolean = true
    ) {
        val effectiveShop = resolveEffectiveShopProfile(context, shop, bill.userId)
        val text = buildWhatsAppBillText(bill, effectiveShop, context)
        val imageUri = withContext(Dispatchers.IO) {
            val receiptBitmap = renderReceiptBitmap(context, bill, effectiveShop) ?: return@withContext null
            try {
                saveBitmapToCache(
                    context,
                    "receipts",
                    "bill_${bill.billNumber}_${System.currentTimeMillis()}.png",
                    receiptBitmap
                )
            } finally {
                receiptBitmap.recycle()
            }
        }
        launchReceiptShareIntent(context, effectiveShop, bill, text, imageUri, preferWhatsApp)
    }

    fun shareBillReceipt(context: Context, bill: Bill, shop: ShopProfile?, preferWhatsApp: Boolean = true) {
        val effectiveShop = resolveEffectiveShopProfile(context, shop, bill.userId)
        val text = buildWhatsAppBillText(bill, effectiveShop, context)
        val receiptBitmap = renderReceiptBitmap(context, bill, effectiveShop)
        val imageUri = receiptBitmap?.let { bmp ->
            try {
                saveBitmapToCache(
                    context,
                    "receipts",
                    "bill_${bill.billNumber}_${System.currentTimeMillis()}.png",
                    bmp
                )
            } finally {
                bmp.recycle()
            }
        }
        launchReceiptShareIntent(context, effectiveShop, bill, text, imageUri, preferWhatsApp)
    }

    private fun launchReceiptShareIntent(
        context: Context,
        effectiveShop: ShopProfile,
        bill: Bill,
        text: String,
        imageUri: Uri?,
        preferWhatsApp: Boolean
    ) {
        val baseIntent = Intent(Intent.ACTION_SEND).apply {
            putExtra(Intent.EXTRA_TEXT, text)
            putExtra(Intent.EXTRA_TITLE, "${effectiveShop.shopName} • Bill #${bill.billNumber}")
            if (imageUri != null) {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, imageUri)
                clipData = android.content.ClipData.newRawUri(
                    "${effectiveShop.shopName} Bill",
                    imageUri
                )
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } else {
                type = "text/plain"
            }
        }

        if (preferWhatsApp) {
            val waPkg = findInstalledWhatsAppPackage(context)
            if (waPkg != null) {
                baseIntent.setPackage(waPkg)
                try {
                    context.startActivity(baseIntent)
                    return
                } catch (_: Exception) {
                    baseIntent.setPackage(null)
                }
            }
        }

        try {
            val chooser = Intent.createChooser(baseIntent, "Share Bill Receipt (${effectiveShop.shopName})")
            context.startActivity(chooser)
        } catch (_: Exception) {
            Toast.makeText(context, "Could not open share menu on this device.", Toast.LENGTH_SHORT).show()
        }
    }

    suspend fun shareBarcodeLabelAsync(
        context: Context,
        product: Product,
        shopName: String,
        preset: StickerWeightPreset = StickerWeightPreset.OPEN_SHELF,
        sizeConfig: StickerSizeConfig = StickerSizeConfig()
    ) {
        val resolvedShopName = resolveEffectiveShopProfile(
            context = context,
            shop = ShopProfile(shopName = shopName),
            userId = product.userId
        ).shopName
        val selection = StickerPrintSelection(product = product, copies = 1, preset = preset)
        val uri = withContext(Dispatchers.IO) {
            val labelBmp = renderSingleStickerBitmap(selection, resolvedShopName, sizeConfig) ?: return@withContext null
            val safeCode = selection.encodedBarcode.replace(Regex("[^A-Za-z0-9_-]"), "_")
            try {
                saveBitmapToCache(
                    context,
                    "labels",
                    "label_${safeCode}_${sizeConfig.safeWidthMm}x${sizeConfig.safeHeightMm}.png",
                    labelBmp
                )
            } finally {
                labelBmp.recycle()
            }
        } ?: run {
            Toast.makeText(context, "Could not render barcode label image.", Toast.LENGTH_SHORT).show()
            return
        }
        launchLabelShareIntent(
            context = context,
            uri = uri,
            text = "*$resolvedShopName* • ${product.name} (${selection.stickerSubtitle} • ${selection.encodedBarcode}) — ${formatRupees(selection.stickerPrice)}\n_Generated with Dasmo KiranaFlow App_",
            chooserTitle = "Share Barcode Sticker"
        )
    }

    fun shareBarcodeLabel(
        context: Context,
        product: Product,
        shopName: String,
        preset: StickerWeightPreset = StickerWeightPreset.OPEN_SHELF,
        sizeConfig: StickerSizeConfig = StickerSizeConfig()
    ) {
        val resolvedShopName = resolveEffectiveShopProfile(
            context = context,
            shop = ShopProfile(shopName = shopName),
            userId = product.userId
        ).shopName
        val selection = StickerPrintSelection(product = product, copies = 1, preset = preset)
        val labelBmp = renderSingleStickerBitmap(selection, resolvedShopName, sizeConfig) ?: return
        val safeCode = selection.encodedBarcode.replace(Regex("[^A-Za-z0-9_-]"), "_")
        val uri = try {
            saveBitmapToCache(context, "labels", "label_${safeCode}_${sizeConfig.safeWidthMm}x${sizeConfig.safeHeightMm}.png", labelBmp)
        } finally {
            labelBmp.recycle()
        } ?: return
        launchLabelShareIntent(
            context = context,
            uri = uri,
            text = "*$resolvedShopName* • ${product.name} (${selection.stickerSubtitle} • ${selection.encodedBarcode}) — ${formatRupees(selection.stickerPrice)}\n_Generated with Dasmo KiranaFlow App_",
            chooserTitle = "Share Barcode Sticker"
        )
    }

    private fun launchLabelShareIntent(
        context: Context,
        uri: Uri,
        text: String,
        chooserTitle: String
    ) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, text)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            context.startActivity(Intent.createChooser(intent, chooserTitle))
        } catch (_: Exception) {
            Toast.makeText(context, "No compatible sharing app found on this device.", Toast.LENGTH_SHORT).show()
        }
    }

    fun printBarcodeLabelSheet(
        context: Context,
        product: Product,
        shopName: String,
        copies: Int = 8,
        preset: StickerWeightPreset = StickerWeightPreset.OPEN_SHELF,
        sizeConfig: StickerSizeConfig = StickerSizeConfig()
    ) {
        val resolvedShopName = resolveEffectiveShopProfile(
            context = context,
            shop = ShopProfile(shopName = shopName),
            userId = product.userId
        ).shopName
        printMultiBarcodeSheet(
            context = context,
            selections = listOf(StickerPrintSelection(product = product, copies = copies.coerceIn(1, 48), preset = preset)),
            shopName = resolvedShopName,
            sizeConfig = sizeConfig
        )
    }

    fun printMultiBarcodeSheet(
        context: Context,
        selections: List<StickerPrintSelection>,
        shopName: String,
        sizeConfig: StickerSizeConfig = StickerSizeConfig()
    ) {
        val resolvedShopName = resolveEffectiveShopProfile(
            context = context,
            shop = ShopProfile(shopName = shopName)
        ).shopName
        val expandedStickers = selections
            .filter { it.copies > 0 }
            .flatMap { sel -> List(sel.copies) { sel } }
        if (expandedStickers.isEmpty()) return

        val perPage = sizeConfig.stickersPerPage
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
        val totalPages = ceil(expandedStickers.size / perPage.toDouble()).toInt().coerceAtLeast(1)
        val jobName = "Dasmo_KiranaFlow_Stickers_${sizeConfig.safeWidthMm}x${sizeConfig.safeHeightMm}mm_${expandedStickers.size}"

        val adapter = object : PrintDocumentAdapter() {
            private var pdfDocument: PrintedPdfDocument? = null

            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback,
                extras: android.os.Bundle?
            ) {
                pdfDocument = PrintedPdfDocument(context, newAttributes)
                if (cancellationSignal?.isCanceled == true) {
                    callback.onLayoutCancelled()
                    return
                }
                val info = PrintDocumentInfo.Builder("$jobName.pdf")
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .setPageCount(totalPages)
                    .build()
                callback.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>?,
                destination: ParcelFileDescriptor,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback
            ) {
                val doc = pdfDocument ?: return
                val bitmapCache = mutableMapOf<String, Bitmap?>()

                try {
                    for (pageIndex in 0 until totalPages) {
                        if (cancellationSignal?.isCanceled == true) {
                            callback.onWriteCancelled()
                            return
                        }
                        val page = doc.startPage(pageIndex)
                        val startIdx = pageIndex * perPage
                        val endIdx = minOf(startIdx + perPage, expandedStickers.size)
                        val pageItems = expandedStickers.subList(startIdx, endIdx)

                        drawStickerGridToCanvas(
                            canvas = page.canvas,
                            pageWidth = page.info.pageWidth.toFloat(),
                            pageHeight = page.info.pageHeight.toFloat(),
                            stickers = pageItems,
                            shopName = resolvedShopName,
                            sizeConfig = sizeConfig,
                            bitmapCache = bitmapCache,
                            scale = 1.0f
                        )
                        doc.finishPage(page)
                    }

                    FileOutputStream(destination.fileDescriptor).use { out ->
                        doc.writeTo(out)
                    }
                    callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback.onWriteFailed(e.message)
                } finally {
                    bitmapCache.values.forEach { bmp ->
                        if (bmp != null && !bmp.isRecycled) bmp.recycle()
                    }
                    bitmapCache.clear()
                    doc.close()
                    pdfDocument = null
                }
            }
        }
        printManager.print(jobName, adapter, PrintAttributes.Builder().build())
    }

    suspend fun shareMultiBarcodeSheetPreviewAsync(
        context: Context,
        selections: List<StickerPrintSelection>,
        shopName: String,
        sizeConfig: StickerSizeConfig = StickerSizeConfig()
    ) {
        val resolvedShopName = resolveEffectiveShopProfile(
            context = context,
            shop = ShopProfile(shopName = shopName)
        ).shopName
        val perPage = sizeConfig.stickersPerPage
        val expandedStickers = selections
            .filter { it.copies > 0 }
            .flatMap { sel -> List(sel.copies) { sel } }
            .take(perPage)
        if (expandedStickers.isEmpty()) return

        val uri = withContext(Dispatchers.IO) {
            renderAndSaveMultiStickerSheet(context, expandedStickers, resolvedShopName, sizeConfig)
        } ?: run {
            Toast.makeText(context, "Could not render sticker sheet image.", Toast.LENGTH_SHORT).show()
            return
        }

        val summaryText = selections.filter { it.copies > 0 }
            .joinToString("\n") { "• ${it.product.name} (${it.effectivePreset.chipLabel}) x${it.copies} — ${it.encodedBarcode}" }
        launchLabelShareIntent(
            context = context,
            uri = uri,
            text = "*$resolvedShopName* • Printable Barcode Sticker Sheet (${sizeConfig.safeWidthMm}×${sizeConfig.safeHeightMm}mm • ${sizeConfig.safeColumns} col):\n$summaryText\n\n_Generated with Dasmo KiranaFlow App_",
            chooserTitle = "Share Sticker Sheet"
        )
    }

    fun shareMultiBarcodeSheetPreview(
        context: Context,
        selections: List<StickerPrintSelection>,
        shopName: String,
        sizeConfig: StickerSizeConfig = StickerSizeConfig()
    ) {
        val resolvedShopName = resolveEffectiveShopProfile(
            context = context,
            shop = ShopProfile(shopName = shopName)
        ).shopName
        val perPage = sizeConfig.stickersPerPage
        val expandedStickers = selections
            .filter { it.copies > 0 }
            .flatMap { sel -> List(sel.copies) { sel } }
            .take(perPage)
        if (expandedStickers.isEmpty()) return

        val uri = renderAndSaveMultiStickerSheet(context, expandedStickers, resolvedShopName, sizeConfig) ?: return
        val summaryText = selections.filter { it.copies > 0 }
            .joinToString("\n") { "• ${it.product.name} (${it.effectivePreset.chipLabel}) x${it.copies} — ${it.encodedBarcode}" }
        launchLabelShareIntent(
            context = context,
            uri = uri,
            text = "*$resolvedShopName* • Printable Barcode Sticker Sheet (${sizeConfig.safeWidthMm}×${sizeConfig.safeHeightMm}mm • ${sizeConfig.safeColumns} col):\n$summaryText\n\n_Generated with Dasmo KiranaFlow App_",
            chooserTitle = "Share Sticker Sheet"
        )
    }

    private fun renderAndSaveMultiStickerSheet(
        context: Context,
        expandedStickers: List<StickerPrintSelection>,
        resolvedShopName: String,
        sizeConfig: StickerSizeConfig
    ): Uri? {
        val cols = sizeConfig.safeColumns
        val width = 1160
        val rowsNeeded = ceil(expandedStickers.size / cols.toDouble()).toInt().coerceAtLeast(1)
        val cellHeightPx = ((width / cols) / sizeConfig.aspectRatio).toInt().coerceIn(210, 460)
        val height = (110 + (rowsNeeded * (cellHeightPx + 24))).coerceAtMost(MAX_RECEIPT_BITMAP_HEIGHT)
        val bitmapCache = mutableMapOf<String, Bitmap?>()
        val bmp = try {
            Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        } catch (_: OutOfMemoryError) {
            return null
        }
        return try {
            val canvas = Canvas(bmp)
            canvas.drawColor(Color.WHITE)
            drawStickerGridToCanvas(
                canvas = canvas,
                pageWidth = width.toFloat(),
                pageHeight = height.toFloat(),
                stickers = expandedStickers,
                shopName = resolvedShopName,
                sizeConfig = sizeConfig,
                bitmapCache = bitmapCache,
                scale = 1.85f
            )
            saveBitmapToCache(
                context,
                "labels",
                "sticker_sheet_${sizeConfig.safeWidthMm}x${sizeConfig.safeHeightMm}mm_${System.currentTimeMillis()}.png",
                bmp
            )
        } finally {
            bitmapCache.values.forEach { cached ->
                if (cached != null && !cached.isRecycled) cached.recycle()
            }
            bitmapCache.clear()
            if (!bmp.isRecycled) bmp.recycle()
        }
    }

    private fun drawStickerGridToCanvas(
        canvas: Canvas,
        pageWidth: Float,
        pageHeight: Float,
        stickers: List<StickerPrintSelection>,
        shopName: String,
        sizeConfig: StickerSizeConfig,
        bitmapCache: MutableMap<String, Bitmap?>,
        scale: Float
    ) {
        val fScale = sizeConfig.fontScale.coerceIn(0.75f, 1.35f) * scale
        val borderPaint = Paint().apply {
            style = Paint.Style.STROKE
            color = Color.DKGRAY
            strokeWidth = 1.2f * scale
            pathEffect = DashPathEffect(floatArrayOf(6f * scale, 4f * scale), 0f)
        }
        val shopPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.DKGRAY
            textSize = 9.0f * fScale
            typeface = Typeface.DEFAULT_BOLD
        }
        val sizeBadgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.GRAY
            textSize = 8.0f * scale
            textAlign = Paint.Align.RIGHT
        }
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 13.0f * fScale
            typeface = Typeface.DEFAULT_BOLD
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(12, 131, 31)
            textSize = 9.5f * fScale
            typeface = Typeface.DEFAULT_BOLD
        }
        val pricePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(228, 99, 0)
            textSize = 12.5f * fScale
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.RIGHT
        }
        val monoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 9.0f * fScale
            typeface = Typeface.MONOSPACE
            textAlign = Paint.Align.CENTER
        }

        val cols = sizeConfig.safeColumns
        val margin = 20f * scale
        val cellGap = 8f * scale
        val cellW = (pageWidth - margin * 2 - cellGap * (cols - 1)) / cols
        val rowsMax = sizeConfig.rowsPerPage
        val idealCellH = (cellW / sizeConfig.aspectRatio).coerceIn(95f * scale, 220f * scale)
        val maxPageCellH = ((pageHeight - margin * 2) / rowsMax.toFloat()) - cellGap
        val cellH = minOf(idealCellH, maxPageCellH).coerceAtLeast(90f * scale)

        stickers.forEachIndexed { idx, sel ->
            val r = idx / cols
            val c = idx % cols
            if (r >= rowsMax) return@forEachIndexed

            val left = margin + c * (cellW + cellGap)
            val top = margin + r * (cellH + cellGap)
            val right = left + cellW
            val bottom = top + cellH

            canvas.drawRoundRect(
                RectF(left, top, right, bottom),
                8f * scale,
                8f * scale,
                borderPaint
            )

            val pad = 9f * scale
            var cursorY = top + 14f * scale
            val maxChars = (18 / cols.coerceAtLeast(1) + 10).coerceIn(12, 26)

            if (sizeConfig.showShopName) {
                canvas.drawText(shopName.take(maxChars), left + pad, cursorY, shopPaint)
                canvas.drawText("${sizeConfig.safeWidthMm}×${sizeConfig.safeHeightMm}mm", right - pad, cursorY, sizeBadgePaint)
                cursorY += 16f * fScale
            } else {
                cursorY += 4f * fScale
            }

            if (sizeConfig.showPrice) {
                val priceLabel = if (sel.product.parsedUnitType == ProductUnitType.LOOSE && sel.effectivePreset.weightKg == null) {
                    "${formatRupees(sel.stickerPrice)}/kg"
                } else {
                    formatRupees(sel.stickerPrice)
                }
                canvas.drawText(priceLabel, right - pad, cursorY, pricePaint)
            }

            canvas.drawText(sel.product.name.take(maxChars - 2), left + pad, cursorY, titlePaint)
            cursorY += 13f * fScale
            canvas.drawText(sel.stickerSubtitle.take(maxChars + 10), left + pad, cursorY, subPaint)
            cursorY += 6f * scale

            val bmp = bitmapCache.getOrPut(sel.encodedBarcode) {
                generateCode128Bitmap(sel.encodedBarcode, 520, 140)
            }
            val codeBottomMargin = 19f * scale
            val availableBarcodeH = (bottom - codeBottomMargin - cursorY).coerceAtLeast(28f * scale)
            val scaledBarcodeH = (availableBarcodeH * sizeConfig.barcodeHeightScale.coerceIn(0.65f, 1.25f))
                .coerceAtMost(availableBarcodeH)

            if (bmp != null) {
                val destRect = RectF(
                    left + pad,
                    cursorY,
                    right - pad,
                    cursorY + scaledBarcodeH
                )
                canvas.drawBitmap(bmp, null, destRect, null)
            }

            canvas.drawText(
                sel.encodedBarcode,
                (left + right) / 2f,
                bottom - 7f * scale,
                monoPaint
            )
        }
    }

    private fun wrapTextToWidth(text: String, paint: Paint, maxWidth: Float): List<String> {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return listOf("")
        if (maxWidth <= 20f || paint.measureText(trimmed) <= maxWidth) return listOf(trimmed)
        val words = trimmed.split(Regex("\\s+"))
        val lines = mutableListOf<String>()
        var current = StringBuilder()
        for (word in words) {
            val candidate = if (current.isEmpty()) word else "$current $word"
            if (paint.measureText(candidate) <= maxWidth) {
                current = StringBuilder(candidate)
            } else {
                if (current.isNotEmpty()) {
                    lines.add(current.toString())
                    current = StringBuilder()
                }
                if (paint.measureText(word) <= maxWidth) {
                    current.append(word)
                } else {
                    // Break overly long single token
                    var chunk = StringBuilder()
                    for (ch in word) {
                        if (paint.measureText("$chunk$ch") <= maxWidth || chunk.isEmpty()) {
                            chunk.append(ch)
                        } else {
                            lines.add(chunk.toString())
                            chunk = StringBuilder().append(ch)
                        }
                    }
                    current = chunk
                }
            }
        }
        if (current.isNotEmpty()) lines.add(current.toString())
        return lines.ifEmpty { listOf(trimmed) }
    }

    private fun ellipsizeToWidth(text: String, paint: Paint, maxWidth: Float): String {
        if (maxWidth <= 20f || paint.measureText(text) <= maxWidth) return text
        val ellipsis = "…"
        val ellWidth = paint.measureText(ellipsis)
        var end = text.length
        while (end > 1 && paint.measureText(text.substring(0, end)) + ellWidth > maxWidth) {
            end--
        }
        return text.substring(0, end).trimEnd() + ellipsis
    }

    private data class ReceiptPageChunk(
        val items: List<com.example.data.model.BillLineItem>,
        val includeHeader: Boolean,
        val includeFooter: Boolean
    )

    private fun paginateReceiptItems(
        items: List<com.example.data.model.BillLineItem>,
        pageHeight: Float,
        headerHeight: Float,
        footerHeight: Float,
        rowHeight: Float,
        topBottomMargin: Float
    ): List<ReceiptPageChunk> {
        val usableHeight = (pageHeight - topBottomMargin).coerceAtLeast(180f)
        val chunks = mutableListOf<ReceiptPageChunk>()
        var cursor = 0
        var pageIndex = 0
        while (cursor < items.size || pageIndex == 0) {
            val isFirst = pageIndex == 0
            val availForRows = (usableHeight - (if (isFirst) headerHeight else 52f)).coerceAtLeast(rowHeight)
            val maxItemsHere = (availForRows / rowHeight).toInt().coerceAtLeast(1)
            val remaining = items.size - cursor
            val canFitFooter = remaining <= maxItemsHere &&
                (remaining * rowHeight + footerHeight <= availForRows)

            if (canFitFooter) {
                chunks.add(
                    ReceiptPageChunk(
                        items = items.subList(cursor, items.size),
                        includeHeader = isFirst,
                        includeFooter = true
                    )
                )
                cursor = items.size
                break
            } else if (remaining > 0) {
                val takeCount = minOf(remaining, maxItemsHere).coerceAtLeast(1)
                chunks.add(
                    ReceiptPageChunk(
                        items = items.subList(cursor, cursor + takeCount),
                        includeHeader = isFirst,
                        includeFooter = false
                    )
                )
                cursor += takeCount
                pageIndex++
            } else {
                // Only footer remains for a new final page
                chunks.add(
                    ReceiptPageChunk(
                        items = emptyList(),
                        includeHeader = false,
                        includeFooter = true
                    )
                )
                break
            }
        }
        return chunks
    }

    fun printThermalReceipt(context: Context, bill: Bill, shop: ShopProfile?) {
        val effectiveShop = resolveEffectiveShopProfile(context, shop, bill.userId)
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
        val jobName = "Bill_${bill.billNumber}"
        val adapter = object : PrintDocumentAdapter() {
            private var pdfDocument: PrintedPdfDocument? = null
            private var pageChunks: List<ReceiptPageChunk> = emptyList()

            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback,
                extras: android.os.Bundle?
            ) {
                val doc = PrintedPdfDocument(context, newAttributes)
                pdfDocument = doc
                if (cancellationSignal?.isCanceled == true) {
                    callback.onLayoutCancelled()
                    return
                }
                val pageWidthPt = ((newAttributes.mediaSize?.widthMils ?: 8268) / 1000f) * 72f
                val pageHeightPt = ((newAttributes.mediaSize?.heightMils ?: 11693) / 1000f) * 72f
                val items = bill.parsedItems()
                val headerEst = measureReceiptHeaderHeight(pageWidthPt, effectiveShop, scale = 1.0f)
                val footerEst = measureReceiptFooterHeight(bill, effectiveShop, scale = 1.0f)
                pageChunks = paginateReceiptItems(
                    items = items,
                    pageHeight = pageHeightPt,
                    headerHeight = headerEst,
                    footerHeight = footerEst,
                    rowHeight = 32f,
                    topBottomMargin = 48f
                )
                val info = PrintDocumentInfo.Builder("$jobName.pdf")
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .setPageCount(pageChunks.size.coerceAtLeast(1))
                    .build()
                callback.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>?,
                destination: ParcelFileDescriptor,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback
            ) {
                val doc = pdfDocument ?: return
                try {
                    pageChunks.forEachIndexed { idx, chunk ->
                        if (cancellationSignal?.isCanceled == true) {
                            callback.onWriteCancelled()
                            return
                        }
                        val page = doc.startPage(idx)
                        drawReceiptChunkToCanvas(
                            context = context,
                            canvas = page.canvas,
                            pageWidth = page.info.pageWidth.toFloat(),
                            bill = bill,
                            shop = effectiveShop,
                            itemsChunk = chunk.items,
                            includeHeader = chunk.includeHeader,
                            includeFooter = chunk.includeFooter,
                            pageNumber = idx + 1,
                            totalPages = pageChunks.size,
                            scale = 1.0f
                        )
                        doc.finishPage(page)
                    }
                    FileOutputStream(destination.fileDescriptor).use { out ->
                        doc.writeTo(out)
                    }
                    callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback.onWriteFailed(e.message)
                } finally {
                    doc.close()
                    pdfDocument = null
                }
            }
        }
        printManager.print(jobName, adapter, PrintAttributes.Builder().build())
    }

    private fun renderSingleStickerBitmap(
        selection: StickerPrintSelection,
        shopName: String,
        sizeConfig: StickerSizeConfig = StickerSizeConfig()
    ): Bitmap? {
        val barcodeBmp = generateCode128Bitmap(selection.encodedBarcode, 640, 180) ?: return null
        val width = (sizeConfig.safeWidthMm * 14).coerceIn(440, 1200)
        val height = (sizeConfig.safeHeightMm * 14).coerceIn(280, 960)
        val fScale = sizeConfig.fontScale.coerceIn(0.75f, 1.35f)

        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.WHITE)

        val border = Paint().apply {
            style = Paint.Style.STROKE
            strokeWidth = 4f
            color = Color.BLACK
        }
        canvas.drawRoundRect(RectF(12f, 12f, width - 12f, height - 12f), 20f, 20f, border)

        val shopPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.DKGRAY
            textSize = 22f * fScale
            typeface = Typeface.DEFAULT_BOLD
        }
        val sizePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.GRAY
            textSize = 18f
            textAlign = Paint.Align.RIGHT
        }
        val namePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 34f * fScale
            typeface = Typeface.DEFAULT_BOLD
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(12, 131, 31)
            textSize = 21f * fScale
            typeface = Typeface.DEFAULT_BOLD
        }
        val pricePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(228, 99, 0)
            textSize = 32f * fScale
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.RIGHT
        }
        val codePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 22f * fScale
            typeface = Typeface.MONOSPACE
            textAlign = Paint.Align.CENTER
        }

        var cursorY = 48f
        if (sizeConfig.showShopName) {
            canvas.drawText(shopName.take(28), 32f, cursorY, shopPaint)
            canvas.drawText("${sizeConfig.safeWidthMm}×${sizeConfig.safeHeightMm}mm", width - 32f, cursorY, sizePaint)
            cursorY += 42f * fScale
        } else {
            cursorY += 16f
        }

        if (sizeConfig.showPrice) {
            val priceLabel = if (selection.product.parsedUnitType == ProductUnitType.LOOSE && selection.effectivePreset.weightKg == null) {
                "${formatRupees(selection.stickerPrice)}/kg"
            } else {
                formatRupees(selection.stickerPrice)
            }
            canvas.drawText(priceLabel, width - 32f, cursorY, pricePaint)
        }

        canvas.drawText(selection.product.name.take(22), 32f, cursorY, namePaint)
        cursorY += 32f * fScale
        canvas.drawText(selection.stickerSubtitle, 32f, cursorY, subPaint)
        cursorY += 16f

        val maxBarcodeH = (height - 48f - cursorY).coerceAtLeast(70f)
        val barcodeH = (maxBarcodeH * sizeConfig.barcodeHeightScale.coerceIn(0.65f, 1.25f)).coerceAtMost(maxBarcodeH)
        try {
            canvas.drawBitmap(barcodeBmp, null, RectF(36f, cursorY, width - 36f, cursorY + barcodeH), null)
        } finally {
            if (!barcodeBmp.isRecycled) barcodeBmp.recycle()
        }
        canvas.drawText(selection.encodedBarcode, width / 2f, height - 22f, codePaint)
        return bmp
    }

    private fun measureReceiptHeaderHeight(pageWidth: Float, shop: ShopProfile, scale: Float): Float {
        val margin = 24f * scale
        val maxW = (pageWidth - margin * 2f).coerceAtLeast(100f)
        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 18.5f * scale
            typeface = Typeface.DEFAULT_BOLD
        }
        val shopName = shop.shopName.ifBlank { "My Kirana Store" }
        val wrappedLines = wrapTextToWidth(shopName, headerPaint, maxW).size
        var h = 22f * scale // top padding
        h += 18f * scale // top accent bar
        h += 68f * scale + 20f * scale // logo + gap
        h += wrappedLines * (21f * scale) // wrapped shop name
        if (shop.ownerName.isNotBlank() && !shop.ownerName.equals("Shopkeeper", ignoreCase = true)) {
            h += 14f * scale
        }
        if (shop.phone.isNotBlank()) h += 14f * scale
        h += 14f * scale * 2f // bill meta + customer line
        h += 18f * scale // divider gap
        return h
    }

    private fun measureReceiptFooterHeight(bill: Bill, shop: ShopProfile, scale: Float): Float {
        var h = 18f * scale // divider gap
        if (bill.discountAmount > 0.01) h += 32f * scale
        h += 24f * scale // total line
        if (shop.upiId.isNotBlank()) {
            h += 78f * scale + 28f * scale
        }
        h += 18f * scale // thank you line
        h += 48f * scale // company branding box
        h += 24f * scale // generous bottom padding
        return h
    }

    fun renderReceiptBitmap(
        context: Context?,
        bill: Bill,
        shop: ShopProfile?
    ): Bitmap? {
        val effectiveShop = resolveEffectiveShopProfile(context, shop, bill.userId)
        val items = bill.parsedItems()
        val width = 760
        val baseScale = 1.85f
        val estimatedFullHeight = measureReceiptHeaderHeight(width.toFloat(), effectiveShop, baseScale) +
            (items.size * 34f * baseScale) +
            measureReceiptFooterHeight(bill, effectiveShop, baseScale) +
            (28f * baseScale)
        // Scale down gracefully for very long bills so low-RAM phones never OOM
        val scale = if (estimatedFullHeight > MAX_RECEIPT_BITMAP_HEIGHT) {
            (baseScale * (MAX_RECEIPT_BITMAP_HEIGHT / estimatedFullHeight)).coerceAtLeast(0.65f)
        } else baseScale
        val dynamicHeight = ceil(
            measureReceiptHeaderHeight(width.toFloat(), effectiveShop, scale) +
                (items.size * 34f * scale) +
                measureReceiptFooterHeight(bill, effectiveShop, scale) +
                (28f * scale)
        ).toInt().coerceIn(680, MAX_RECEIPT_BITMAP_HEIGHT)
        val bmp = try {
            Bitmap.createBitmap(width, dynamicHeight, Bitmap.Config.ARGB_8888)
        } catch (_: OutOfMemoryError) {
            return null
        }
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.WHITE)
        drawReceiptChunkToCanvas(
            context = context,
            canvas = canvas,
            pageWidth = width.toFloat(),
            bill = bill,
            shop = effectiveShop,
            itemsChunk = items,
            includeHeader = true,
            includeFooter = true,
            pageNumber = 1,
            totalPages = 1,
            scale = scale
        )
        return bmp
    }

    private fun drawReceiptChunkToCanvas(
        context: Context?,
        canvas: Canvas,
        pageWidth: Float,
        bill: Bill,
        shop: ShopProfile?,
        itemsChunk: List<com.example.data.model.BillLineItem>,
        includeHeader: Boolean,
        includeFooter: Boolean,
        pageNumber: Int,
        totalPages: Int,
        scale: Float = 1.0f
    ) {
        val effectiveShop = resolveEffectiveShopProfile(context, shop, bill.userId)
        val margin = 24f * scale
        val contentWidth = (pageWidth - margin * 2f).coerceAtLeast(100f)
        val cx = pageWidth / 2f
        var y = 22f * scale

        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(17, 24, 39)
            textSize = 18.5f * scale
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }
        val centerSub = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(75, 85, 99)
            textSize = 11f * scale
            textAlign = Paint.Align.CENTER
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(17, 24, 39)
            textSize = 11.8f * scale
            typeface = Typeface.DEFAULT_BOLD
        }
        val subLeftPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(107, 114, 128)
            textSize = 10.2f * scale
            textAlign = Paint.Align.LEFT
        }
        val rightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(17, 24, 39)
            textSize = 11.8f * scale
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.RIGHT
        }
        val boldLeft = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(17, 24, 39)
            textSize = 14f * scale
            typeface = Typeface.DEFAULT_BOLD
        }
        val boldRight = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (bill.parsedPaymentMethod == PaymentMethod.UDHAAR) {
                Color.rgb(226, 55, 68)
            } else {
                Color.rgb(12, 131, 31)
            }
            textSize = 15f * scale
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.RIGHT
        }
        val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(209, 213, 219)
            strokeWidth = 1.2f * scale
            pathEffect = DashPathEffect(floatArrayOf(6f * scale, 4f * scale), 0f)
        }

        val shopName = effectiveShop.shopName.ifBlank { "My Kirana Store" }

        if (includeHeader) {
            // Top Saffron Accent Bar
            val topBarPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(255, 82, 0)
                style = Paint.Style.FILL
            }
            canvas.drawRoundRect(
                RectF(margin, y, pageWidth - margin, y + 6f * scale),
                3f * scale,
                3f * scale,
                topBarPaint
            )
            y += 18f * scale

            // Render Custom Shop Logo or Default Dasmo KiranaFlow App Logo
            val logoBitmap = if (context != null) {
                runCatching {
                    ShopLogoGenerator.loadActiveShopOrAppLogoBitmap(context, effectiveShop)
                }.getOrNull()
            } else null

            if (logoBitmap != null) {
                val logoSize = 68f * scale
                val logoRect = RectF(cx - logoSize / 2f, y, cx + logoSize / 2f, y + logoSize)
                try {
                    canvas.drawBitmap(logoBitmap, null, logoRect, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
                } finally {
                    if (!logoBitmap.isRecycled) logoBitmap.recycle()
                }
                y += logoSize + 20f * scale
            } else {
                y += 14f * scale
            }

            // Wrapped shop name so long names never overflow edges
            wrapTextToWidth(shopName, headerPaint, contentWidth).forEach { line ->
                canvas.drawText(line, cx, y, headerPaint)
                y += 20.5f * scale
            }

            if (effectiveShop.ownerName.isNotBlank() && !effectiveShop.ownerName.equals("Shopkeeper", ignoreCase = true)) {
                canvas.drawText(ellipsizeToWidth("Prop: ${effectiveShop.ownerName}", centerSub, contentWidth), cx, y, centerSub)
                y += 14f * scale
            }

            if (effectiveShop.phone.isNotBlank()) {
                canvas.drawText("Ph: ${effectiveShop.phone}", cx, y, centerSub)
                y += 14f * scale
            }

            canvas.drawText(
                "Bill #${bill.billNumber} • ${formatDateTime(bill.createdAt?.toDate() ?: Date())}",
                cx,
                y,
                centerSub
            )
            y += 14f * scale
            val custLine = "Customer: ${bill.customerName.ifBlank { "Walk-in Customer" }} (${bill.parsedPaymentMethod.label})"
            canvas.drawText(ellipsizeToWidth(custLine, centerSub, contentWidth), cx, y, centerSub)
            y += 14f * scale

            canvas.drawLine(margin, y, pageWidth - margin, y, dividerPaint)
            y += 18f * scale
        } else {
            // Continuation header for multi-page printouts
            canvas.drawText(
                ellipsizeToWidth("$shopName • Bill #${bill.billNumber} (Page $pageNumber/$totalPages)", centerSub, contentWidth),
                cx,
                y,
                centerSub
            )
            y += 14f * scale
            canvas.drawLine(margin, y, pageWidth - margin, y, dividerPaint)
            y += 18f * scale
        }

        itemsChunk.forEach { item ->
            val priceText = formatRupees(item.discountedLineTotal)
            val priceWidth = rightPaint.measureText(priceText)
            val maxNameWidth = (contentWidth - priceWidth - 14f * scale).coerceAtLeast(60f)
            val safeName = ellipsizeToWidth(item.name, bodyPaint, maxNameWidth)
            canvas.drawText(safeName, margin, y, bodyPaint)
            canvas.drawText(priceText, pageWidth - margin, y, rightPaint)
            y += 13.5f * scale
            canvas.drawText("  ${item.quantityLabel}", margin, y, subLeftPaint)
            y += 18.5f * scale
        }

        if (includeFooter) {
            canvas.drawLine(margin, y, pageWidth - margin, y, dividerPaint)
            y += 18f * scale

            if (bill.discountAmount > 0.01) {
                canvas.drawText("Subtotal", margin, y, subLeftPaint)
                canvas.drawText(formatRupees(bill.subtotal), pageWidth - margin, y, rightPaint)
                y += 15f * scale
                canvas.drawText("Negotiated Discount", margin, y, subLeftPaint)
                canvas.drawText("-${formatRupees(bill.discountAmount)}", pageWidth - margin, y, rightPaint)
                y += 17f * scale
            }

            val totalLabel = if (bill.parsedPaymentMethod == PaymentMethod.UDHAAR) {
                "TOTAL DUE (UDHAAR)"
            } else {
                "TOTAL PAID (${bill.parsedPaymentMethod.label.uppercase(Locale.ROOT)})"
            }
            val finalStr = formatRupees(bill.finalTotal)
            val safeTotalLabel = ellipsizeToWidth(
                totalLabel,
                boldLeft,
                (contentWidth - boldRight.measureText(finalStr) - 12f * scale).coerceAtLeast(80f)
            )
            canvas.drawText(safeTotalLabel, margin, y, boldLeft)
            canvas.drawText(finalStr, pageWidth - margin, y, boldRight)
            y += 22f * scale

            // Optional UPI QR on Receipt if Shop UPI ID is set
            if (effectiveShop.upiId.isNotBlank()) {
                val upiUri = buildUpiUri(
                    upiId = effectiveShop.upiId,
                    shopName = shopName,
                    amount = bill.finalTotal,
                    billNumber = bill.billNumber
                )
                val qrBmp = generateQrBitmap(upiUri, (86 * scale).toInt().coerceAtLeast(140))
                if (qrBmp != null) {
                    val qrSize = 78f * scale
                    val qrRect = RectF(cx - qrSize / 2f, y, cx + qrSize / 2f, y + qrSize)
                    canvas.drawBitmap(qrBmp, null, qrRect, null)
                    qrBmp.recycle()
                    y += qrSize + 12f * scale
                }
                canvas.drawText(ellipsizeToWidth("UPI ID: ${effectiveShop.upiId}", centerSub, contentWidth), cx, y, centerSub)
                y += 16f * scale
            }

            canvas.drawText(ellipsizeToWidth("Thank you for shopping at $shopName!", centerSub, contentWidth), cx, y, centerSub)
            y += 16f * scale

            // Official Company Branding Banner ("Bill Generated with Dasmo KiranaFlow App")
            val brandBoxTop = y
            val brandBoxBottom = y + 40f * scale
            val brandBoxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(255, 245, 237)
                style = Paint.Style.FILL
            }
            val brandBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(255, 82, 0)
                style = Paint.Style.STROKE
                strokeWidth = 1.2f * scale
            }
            val brandRect = RectF(margin, brandBoxTop, pageWidth - margin, brandBoxBottom)
            canvas.drawRoundRect(brandRect, 10f * scale, 10f * scale, brandBoxPaint)
            canvas.drawRoundRect(brandRect, 10f * scale, 10f * scale, brandBorderPaint)

            val brandTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(228, 70, 0)
                textSize = 10.5f * scale
                typeface = Typeface.DEFAULT_BOLD
                textAlign = Paint.Align.CENTER
            }
            val brandSubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(75, 85, 99)
                textSize = 8.8f * scale
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText(
                ellipsizeToWidth("★ BILL GENERATED WITH DASMO KIRANAFLOW APP ★", brandTitlePaint, contentWidth - 12f * scale),
                cx,
                brandBoxTop + 16f * scale,
                brandTitlePaint
            )
            canvas.drawText(
                ellipsizeToWidth("Smart Kirana POS • Instant Barcode Stickers & UPI Billing", brandSubPaint, contentWidth - 12f * scale),
                cx,
                brandBoxTop + 31f * scale,
                brandSubPaint
            )
        } else if (totalPages > 1) {
            canvas.drawText("Continued on page ${pageNumber + 1} of $totalPages…", cx, y + 6f * scale, centerSub)
        }
    }

    fun pruneOldCachedShareFiles(context: Context, maxAgeMillis: Long = 24L * 60L * 60L * 1000L) {
        val cutoff = System.currentTimeMillis() - maxAgeMillis
        runCatching {
            listOf("receipts", "labels").forEach { folder ->
                val dir = File(context.cacheDir, folder)
                if (dir.isDirectory) {
                    dir.listFiles()?.forEach { file ->
                        if (file.isFile && file.lastModified() < cutoff) {
                            file.delete()
                        }
                    }
                }
            }
        }
    }

    fun clearCachedShareFiles(context: Context) {
        listOf("receipts", "labels").forEach { folder ->
            File(context.cacheDir, folder).deleteRecursively()
        }
    }

    fun shareDayEndAuditReport(
        context: Context,
        bills: List<Bill>,
        products: List<Product>,
        shop: ShopProfile?
    ) {
        val effectiveShop = resolveEffectiveShopProfile(context, shop)
        val shopName = effectiveShop.shopName.ifBlank { "My Kirana Store" }
        val now = Date()
        val todayCal = Calendar.getInstance().apply { time = now }
        val todayBills = bills.filter { bill ->
            val d = bill.createdAt?.toDate() ?: return@filter false
            val cal = Calendar.getInstance().apply { time = d }
            cal.get(Calendar.YEAR) == todayCal.get(Calendar.YEAR) &&
                cal.get(Calendar.DAY_OF_YEAR) == todayCal.get(Calendar.DAY_OF_YEAR)
        }
        val todaySales = todayBills.sumOf { it.finalTotal }
        val todayProfit = todayBills.sumOf { it.netProfit }
        val todayDiscounts = todayBills.sumOf { it.discountAmount }
        val upiTotal = todayBills.filter { it.parsedPaymentMethod == PaymentMethod.UPI }.sumOf { it.finalTotal }
        val cashTotal = todayBills.filter { it.parsedPaymentMethod == PaymentMethod.CASH }.sumOf { it.finalTotal }
        val udhaarTotal = todayBills.filter { it.parsedPaymentMethod == PaymentMethod.UDHAAR }.sumOf { it.finalTotal }
        val allTimeUdhaar = bills.filter { it.parsedPaymentMethod == PaymentMethod.UDHAAR }.sumOf { it.finalTotal }
        val allTimeSales = bills.sumOf { it.finalTotal }
        val lowStock = products.filter { it.isLowStock }
        val dateLabel = SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(now)

        val report = buildString {
            appendLine("🏪 *$shopName — Day-End Profit & Audit Summary*")
            appendLine("Date: $dateLabel • Generated: ${formatDateTime(now)}")
            appendLine("--------------------------------")
            appendLine("*TODAY'S SUMMARY ($dateLabel)*")
            appendLine("Bills Today: ${todayBills.size}")
            appendLine("Sales Today: ${formatRupees(todaySales)}")
            appendLine("UPI Collected: ${formatRupees(upiTotal)}")
            appendLine("Cash Collected: ${formatRupees(cashTotal)}")
            if (udhaarTotal > 0.01) {
                appendLine("New Udhaar Today: ${formatRupees(udhaarTotal)}")
            }
            appendLine("Discounts Today: ${formatRupees(todayDiscounts)}")
            appendLine("*Net Profit Today: ${formatRupees(todayProfit)}*")
            if (bills.size > todayBills.size || allTimeUdhaar > udhaarTotal + 0.01) {
                appendLine("--------------------------------")
                appendLine("All-Time Sales (${bills.size} bills): ${formatRupees(allTimeSales)}")
                if (allTimeUdhaar > 0.01) {
                    appendLine("Total Pending Khata: ${formatRupees(allTimeUdhaar)}")
                }
            }
            if (lowStock.isNotEmpty()) {
                appendLine("--------------------------------")
                appendLine("Low Stock Alerts (${lowStock.size}):")
                lowStock.take(10).forEach { prod ->
                    val unit = if (prod.parsedUnitType == ProductUnitType.LOOSE) "kg" else "pcs"
                    appendLine("• ${prod.name}: ${prod.stockQty} $unit left")
                }
            }
            appendLine("--------------------------------")
            appendLine("✨ *Generated with Dasmo KiranaFlow App*")
        }

        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "$shopName Day-End Report ($dateLabel)")
            putExtra(Intent.EXTRA_TEXT, report)
        }
        try {
            context.startActivity(Intent.createChooser(intent, "Share Day-End Summary"))
        } catch (_: Exception) {
            Toast.makeText(context, "No compatible sharing app found on this device.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun saveBitmapToCache(context: Context, folder: String, fileName: String, bitmap: Bitmap): Uri? = try {
        val dir = File(context.cacheDir, folder).apply { mkdirs() }
        val file = File(dir, fileName)
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    } catch (_: Exception) {
        null
    }
}
