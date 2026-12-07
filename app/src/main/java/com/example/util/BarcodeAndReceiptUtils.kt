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
import java.io.File
import java.io.FileOutputStream
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil

object BarcodeAndReceiptUtils {

    private val inrLocale = Locale.forLanguageTag("en-IN")
    private const val STICKERS_PER_PAGE = 8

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
        val cleanVpa = upiId.trim().ifBlank { "merchant@upi" }
        val cleanName = Uri.encode(shopName.trim().ifBlank { "KiranaFlow Store" })
        val formattedAmt = String.format(Locale.US, "%.2f", amount.coerceAtLeast(0.0))
        val note = Uri.encode("Bill $billNumber")
        return "upi://pay?pa=$cleanVpa&pn=$cleanName&am=$formattedAmt&cu=INR&tn=$note"
    }

    fun generateQrBitmap(content: String, sizePx: Int = 520): Bitmap? = try {
        val hints = mapOf(EncodeHintType.MARGIN to 1)
        val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        for (x in 0 until sizePx) {
            for (y in 0 until sizePx) {
                bmp.setPixel(x, y, if (matrix[x, y]) Color.BLACK else Color.WHITE)
            }
        }
        bmp
    } catch (_: Exception) {
        null
    }

    fun generateCode128Bitmap(content: String, widthPx: Int = 640, heightPx: Int = 180): Bitmap? = try {
        val safeContent = content.trim().ifBlank { "KF-0001" }
        val hints = mapOf(EncodeHintType.MARGIN to 4)
        val matrix = MultiFormatWriter().encode(safeContent, BarcodeFormat.CODE_128, widthPx, heightPx, hints)
        val bmp = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        for (x in 0 until widthPx) {
            for (y in 0 until heightPx) {
                bmp.setPixel(x, y, if (matrix[x, y]) Color.BLACK else Color.WHITE)
            }
        }
        bmp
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

    fun buildWhatsAppBillText(bill: Bill, shop: ShopProfile?): String {
        val shopName = shop?.shopName?.ifBlank { "KiranaFlow Store" } ?: "KiranaFlow Store"
        val dateText = formatDateTime(bill.createdAt?.toDate() ?: Date())
        val sb = StringBuilder()
        sb.appendLine("*$shopName*")
        if (!shop?.phone.isNullOrBlank()) sb.appendLine("Ph: ${shop.phone}")
        sb.appendLine("Bill #${bill.billNumber} • $dateText")
        if (bill.customerName.isNotBlank()) sb.appendLine("Customer: ${bill.customerName}")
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
            if (!shop?.upiId.isNullOrBlank()) {
                sb.appendLine("Pay easily via UPI ID: *${shop.upiId}*")
            }
            sb.appendLine("Kindly settle at your convenience. Thank you!")
        } else {
            sb.appendLine("*Final Paid (${bill.parsedPaymentMethod.label}): ${formatRupees(bill.finalTotal)}*")
            sb.appendLine("Thank you for shopping with us!")
        }
        return sb.toString()
    }

    fun shareBillReceipt(context: Context, bill: Bill, shop: ShopProfile?, preferWhatsApp: Boolean = true) {
        val text = buildWhatsAppBillText(bill, shop)
        val receiptBitmap = renderReceiptBitmap(bill, shop)
        val imageUri = saveBitmapToCache(context, "receipts", "bill_${bill.billNumber}.png", receiptBitmap)

        val baseIntent = Intent(Intent.ACTION_SEND).apply {
            putExtra(Intent.EXTRA_TEXT, text)
            if (imageUri != null) {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, imageUri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } else {
                type = "text/plain"
            }
        }

        if (preferWhatsApp) {
            val pm = context.packageManager
            val waPkg = listOf("com.whatsapp", "com.whatsapp.w4b").firstOrNull { pkg ->
                try {
                    pm.getPackageInfo(pkg, 0)
                    true
                } catch (_: Exception) {
                    false
                }
            }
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

        val chooser = Intent.createChooser(baseIntent, "Share Bill Receipt")
        context.startActivity(chooser)
    }

    fun shareBarcodeLabel(
        context: Context,
        product: Product,
        shopName: String,
        preset: StickerWeightPreset = StickerWeightPreset.OPEN_SHELF,
        sizeConfig: StickerSizeConfig = StickerSizeConfig()
    ) {
        val selection = StickerPrintSelection(product = product, copies = 1, preset = preset)
        val labelBmp = renderSingleStickerBitmap(selection, shopName, sizeConfig) ?: return
        val safeCode = selection.encodedBarcode.replace(Regex("[^A-Za-z0-9_-]"), "_")
        val uri = saveBitmapToCache(context, "labels", "label_${safeCode}_${sizeConfig.safeWidthMm}x${sizeConfig.safeHeightMm}.png", labelBmp) ?: return
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(
                Intent.EXTRA_TEXT,
                "${product.name} • ${selection.stickerSubtitle} (${selection.encodedBarcode}) [${sizeConfig.safeWidthMm}×${sizeConfig.safeHeightMm}mm] — ${formatRupees(selection.stickerPrice)}"
            )
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share Barcode Sticker"))
    }

    fun printBarcodeLabelSheet(
        context: Context,
        product: Product,
        shopName: String,
        copies: Int = 8,
        preset: StickerWeightPreset = StickerWeightPreset.OPEN_SHELF,
        sizeConfig: StickerSizeConfig = StickerSizeConfig()
    ) {
        printMultiBarcodeSheet(
            context = context,
            selections = listOf(StickerPrintSelection(product = product, copies = copies.coerceIn(1, 48), preset = preset)),
            shopName = shopName,
            sizeConfig = sizeConfig
        )
    }

    fun printMultiBarcodeSheet(
        context: Context,
        selections: List<StickerPrintSelection>,
        shopName: String,
        sizeConfig: StickerSizeConfig = StickerSizeConfig()
    ) {
        val expandedStickers = selections
            .filter { it.copies > 0 }
            .flatMap { sel -> List(sel.copies) { sel } }
        if (expandedStickers.isEmpty()) return

        val perPage = sizeConfig.stickersPerPage
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
        val totalPages = ceil(expandedStickers.size / perPage.toDouble()).toInt().coerceAtLeast(1)
        val jobName = "KiranaFlow_Stickers_${sizeConfig.safeWidthMm}x${sizeConfig.safeHeightMm}mm_${expandedStickers.size}"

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

                for (pageIndex in 0 until totalPages) {
                    if (cancellationSignal?.isCanceled == true) {
                        doc.close()
                        pdfDocument = null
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
                        shopName = shopName,
                        sizeConfig = sizeConfig,
                        bitmapCache = bitmapCache,
                        scale = 1.0f
                    )
                    doc.finishPage(page)
                }

                try {
                    doc.writeTo(FileOutputStream(destination.fileDescriptor))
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

    fun shareMultiBarcodeSheetPreview(
        context: Context,
        selections: List<StickerPrintSelection>,
        shopName: String,
        sizeConfig: StickerSizeConfig = StickerSizeConfig()
    ) {
        val perPage = sizeConfig.stickersPerPage
        val expandedStickers = selections
            .filter { it.copies > 0 }
            .flatMap { sel -> List(sel.copies) { sel } }
            .take(perPage)
        if (expandedStickers.isEmpty()) return

        val cols = sizeConfig.safeColumns
        val width = 1160
        val rowsNeeded = ceil(expandedStickers.size / cols.toDouble()).toInt().coerceAtLeast(1)
        val cellHeightPx = ((width / cols) / sizeConfig.aspectRatio).toInt().coerceIn(210, 460)
        val height = 110 + (rowsNeeded * (cellHeightPx + 24))
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.WHITE)

        drawStickerGridToCanvas(
            canvas = canvas,
            pageWidth = width.toFloat(),
            pageHeight = height.toFloat(),
            stickers = expandedStickers,
            shopName = shopName,
            sizeConfig = sizeConfig,
            bitmapCache = mutableMapOf(),
            scale = 1.85f
        )

        val uri = saveBitmapToCache(
            context,
            "labels",
            "sticker_sheet_${sizeConfig.safeWidthMm}x${sizeConfig.safeHeightMm}mm_${System.currentTimeMillis()}.png",
            bmp
        ) ?: return

        val summaryText = selections.filter { it.copies > 0 }
            .joinToString("\n") { "• ${it.product.name} (${it.effectivePreset.chipLabel}) x${it.copies} — ${it.encodedBarcode}" }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(
                Intent.EXTRA_TEXT,
                "KiranaFlow Printable Barcode Sticker Sheet (${sizeConfig.safeWidthMm}×${sizeConfig.safeHeightMm}mm • ${sizeConfig.safeColumns} col):\n$summaryText"
            )
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share Sticker Sheet"))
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

    fun printThermalReceipt(context: Context, bill: Bill, shop: ShopProfile?) {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
        val jobName = "Bill_${bill.billNumber}"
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
                    .setPageCount(1)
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
                val page = doc.startPage(0)
                if (cancellationSignal?.isCanceled == true) {
                    doc.close()
                    pdfDocument = null
                    callback.onWriteCancelled()
                    return
                }

                drawReceiptToCanvas(page.canvas, page.info.pageWidth.toFloat(), bill, shop)
                doc.finishPage(page)

                try {
                    doc.writeTo(FileOutputStream(destination.fileDescriptor))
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
        canvas.drawBitmap(barcodeBmp, null, RectF(36f, cursorY, width - 36f, cursorY + barcodeH), null)
        canvas.drawText(selection.encodedBarcode, width / 2f, height - 22f, codePaint)
        return bmp
    }

    private fun renderReceiptBitmap(bill: Bill, shop: ShopProfile?): Bitmap {
        val items = bill.parsedItems()
        val width = 720
        val height = 520 + (items.size * 68)
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.WHITE)
        drawReceiptToCanvas(canvas, width.toFloat(), bill, shop, scale = 1.9f)
        return bmp
    }

    private fun drawReceiptToCanvas(
        canvas: Canvas,
        pageWidth: Float,
        bill: Bill,
        shop: ShopProfile?,
        scale: Float = 1.0f
    ) {
        val margin = 24f * scale
        var y = 36f * scale

        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 18f * scale
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }
        val centerSub = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.DKGRAY
            textSize = 11f * scale
            textAlign = Paint.Align.CENTER
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 11.5f * scale
        }
        val rightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 11.5f * scale
            textAlign = Paint.Align.RIGHT
        }
        val boldLeft = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 13.5f * scale
            typeface = Typeface.DEFAULT_BOLD
        }
        val boldRight = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 13.5f * scale
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.RIGHT
        }
        val dividerPaint = Paint().apply {
            color = Color.GRAY
            strokeWidth = 1f * scale
        }

        val cx = pageWidth / 2f
        val shopName = shop?.shopName?.ifBlank { "KiranaFlow Store" } ?: "KiranaFlow Store"
        canvas.drawText(shopName, cx, y, headerPaint)
        y += 18f * scale

        if (!shop?.phone.isNullOrBlank()) {
            canvas.drawText("Ph: ${shop.phone}", cx, y, centerSub)
            y += 15f * scale
        }
        canvas.drawText("Bill #${bill.billNumber} • ${formatDateTime(bill.createdAt?.toDate() ?: Date())}", cx, y, centerSub)
        y += 14f * scale
        canvas.drawText("Customer: ${bill.customerName} (${bill.parsedPaymentMethod.label})", cx, y, centerSub)
        y += 14f * scale

        canvas.drawLine(margin, y, pageWidth - margin, y, dividerPaint)
        y += 18f * scale

        bill.parsedItems().forEach { item ->
            canvas.drawText(item.name.take(28), margin, y, bodyPaint)
            canvas.drawText(formatRupees(item.discountedLineTotal), pageWidth - margin, y, rightPaint)
            y += 14f * scale
            canvas.drawText("  ${item.quantityLabel}", margin, y, centerSub.apply { textAlign = Paint.Align.LEFT })
            centerSub.textAlign = Paint.Align.CENTER
            y += 18f * scale
        }

        canvas.drawLine(margin, y, pageWidth - margin, y, dividerPaint)
        y += 20f * scale

        if (bill.discountAmount > 0.01) {
            canvas.drawText("Subtotal", margin, y, bodyPaint)
            canvas.drawText(formatRupees(bill.subtotal), pageWidth - margin, y, rightPaint)
            y += 16f * scale
            canvas.drawText("Negotiated Discount", margin, y, bodyPaint)
            canvas.drawText("-${formatRupees(bill.discountAmount)}", pageWidth - margin, y, rightPaint)
            y += 18f * scale
        }

        canvas.drawText("TOTAL PAID", margin, y, boldLeft)
        canvas.drawText(formatRupees(bill.finalTotal), pageWidth - margin, y, boldRight)
        y += 28f * scale
        canvas.drawText("Thank you! Visit again.", cx, y, centerSub)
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
        val shopName = shop?.shopName?.ifBlank { "KiranaFlow Store" } ?: "KiranaFlow Store"
        val totalSales = bills.sumOf { it.finalTotal }
        val totalProfit = bills.sumOf { it.netProfit }
        val totalDiscounts = bills.sumOf { it.discountAmount }
        val upiTotal = bills.filter { it.parsedPaymentMethod == PaymentMethod.UPI }.sumOf { it.finalTotal }
        val cashTotal = bills.filter { it.parsedPaymentMethod == PaymentMethod.CASH }.sumOf { it.finalTotal }
        val lowStock = products.filter { it.isLowStock }

        val report = buildString {
            appendLine("*$shopName — Audit & Profit Summary*")
            appendLine("Generated: ${formatDateTime(Date())}")
            appendLine("--------------------------------")
            appendLine("Total Bills: ${bills.size}")
            appendLine("Total Sales: ${formatRupees(totalSales)}")
            appendLine("UPI Collected: ${formatRupees(upiTotal)}")
            appendLine("Cash Collected: ${formatRupees(cashTotal)}")
            appendLine("Negotiated Discounts: ${formatRupees(totalDiscounts)}")
            appendLine("*Net Profit: ${formatRupees(totalProfit)}*")
            if (lowStock.isNotEmpty()) {
                appendLine("--------------------------------")
                appendLine("Low Stock Alerts (${lowStock.size}):")
                lowStock.take(10).forEach { prod ->
                    appendLine("• ${prod.name}: ${prod.stockQty} left")
                }
            }
        }

        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "$shopName Audit Report")
            putExtra(Intent.EXTRA_TEXT, report)
        }
        context.startActivity(Intent.createChooser(intent, "Share Audit Summary"))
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
