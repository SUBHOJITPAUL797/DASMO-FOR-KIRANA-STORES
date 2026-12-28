package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.util.Locale

enum class ProductUnitType(val label: String) {
    PACK("Pack / Unit"),
    LOOSE("Loose (kg / g / ₹)");

    companion object {
        fun fromRaw(raw: String?): ProductUnitType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: PACK
    }
}

enum class PaymentMethod(val label: String) {
    UPI("UPI QR"),
    CASH("Cash"),
    UDHAAR("Udhaar (Due)");

    companion object {
        fun fromRaw(raw: String?): PaymentMethod =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: CASH
    }
}

enum class LooseEntryMode(val shortLabel: String, val unitSuffix: String) {
    KILOGRAM("Kilogram", "kg"),
    GRAM("Gram", "g"),
    RUPEES("Rupees", "₹")
}

enum class AuditEventType(val label: String) {
    BILL_CREATED("Bill"),
    PRODUCT_CREATED("Added Item"),
    PRODUCT_UPDATED("Updated Item"),
    PRODUCT_DELETED("Deleted Item"),
    DISCOUNT_APPLIED("Bargain"),
    STICKERS_PRINTED("Stickers"),
    PROFILE_UPDATED("Settings"),
    SESSION_SYNC("Account Sync"),
    UDHAAR_SETTLED("Khata Settled"),
    BILL_REFUNDED("Refund / Void"),
    PRODUCT_RESTORED("Restored Item");

    companion object {
        fun fromRaw(raw: String?): AuditEventType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: SESSION_SYNC
    }
}

data class CustomerKhataSummary(
    val customerName: String,
    val totalDue: Double,
    val pendingBills: List<Bill>
) {
    val billCount: Int get() = pendingBills.size
}

data class ParkedCartTicket(
    val id: String,
    val customerLabel: String,
    val items: List<CartItem>,
    val negotiatedTotal: Double?,
    val parkedAtMillis: Long
) {
    val totalAmount: Double
        get() = negotiatedTotal ?: items.sumOf { it.lineSubtotal }
}

enum class StickerWeightPreset(
    val chipLabel: String,
    val weightKg: Double?,
    val codeSuffix: String
) {
    OPEN_SHELF("Shelf Label", null, ""),
    PACK_250G("250g Bag", 0.25, "250G"),
    PACK_500G("500g Bag", 0.50, "500G"),
    PACK_1KG("1 kg Bag", 1.0, "1KG"),
    PACK_2KG("2 kg Bag", 2.0, "2KG")
}

data class StickerPrintSelection(
    val product: Product,
    val copies: Int = 4,
    val preset: StickerWeightPreset = StickerWeightPreset.OPEN_SHELF
) {
    val effectivePreset: StickerWeightPreset
        get() = if (product.parsedUnitType == ProductUnitType.LOOSE) preset else StickerWeightPreset.OPEN_SHELF

    val encodedBarcode: String
        get() {
            val base = product.barcode.trim().ifBlank { "KF-ITEM" }
            val suffix = effectivePreset.codeSuffix
            return if (suffix.isBlank()) base else "$base@$suffix"
        }

    val stickerPrice: Double
        get() {
            val w = effectivePreset.weightKg
            return if (w != null && product.parsedUnitType == ProductUnitType.LOOSE) {
                product.sellingPrice * w
            } else {
                product.sellingPrice
            }
        }

    val stickerSubtitle: String
        get() = when {
            product.parsedUnitType != ProductUnitType.LOOSE -> "Packaged • 1 pack"
            effectivePreset.weightKg == null -> "Loose Shelf Label • Weigh at counter"
            else -> "Pre-Pack ${effectivePreset.chipLabel} • ₹/kg ${String.format(Locale.US, "%.0f", product.sellingPrice)}"
        }
}

enum class StickerSizePreset(
    val shortLabel: String,
    val description: String,
    val defaultWidthMm: Int,
    val defaultHeightMm: Int,
    val defaultColumns: Int
) {
    SMALL_38X25("38×25 mm", "Small Tag (3/row)", 38, 25, 3),
    STANDARD_50X25("50×25 mm", "Thermal Standard (2/row)", 50, 25, 2),
    MEDIUM_50X38("50×38 mm", "Kirana Pouch (2/row)", 50, 38, 2),
    LARGE_75X50("75×50 mm", "Sack / Crate Label (2/row)", 75, 50, 2),
    WIDE_90X45("90×45 mm", "Big Rack Banner (1/row)", 90, 45, 1),
    CUSTOM("Custom mm", "Manual Width × Height", 55, 35, 2)
}

data class StickerSizeConfig(
    val preset: StickerSizePreset = StickerSizePreset.MEDIUM_50X38,
    val widthMm: Int = StickerSizePreset.MEDIUM_50X38.defaultWidthMm,
    val heightMm: Int = StickerSizePreset.MEDIUM_50X38.defaultHeightMm,
    val columnsPerRow: Int = StickerSizePreset.MEDIUM_50X38.defaultColumns,
    val barcodeHeightScale: Float = 1.0f,
    val fontScale: Float = 1.0f,
    val showShopName: Boolean = true,
    val showPrice: Boolean = true
) {
    val safeWidthMm: Int
        get() = widthMm.coerceIn(25, 100)

    val safeHeightMm: Int
        get() = heightMm.coerceIn(18, 75)

    val safeColumns: Int
        get() = columnsPerRow.coerceIn(1, 4)

    val aspectRatio: Float
        get() = safeWidthMm.toFloat() / safeHeightMm.toFloat()

    val rowsPerPage: Int
        get() = (255 / (safeHeightMm + 4)).coerceIn(2, 9)

    val stickersPerPage: Int
        get() = (safeColumns * rowsPerPage).coerceAtLeast(1)

    val summaryLabel: String
        get() = "${safeWidthMm}mm × ${safeHeightMm}mm • $safeColumns col ($stickersPerPage/page)"
}

data class ParsedScanBarcode(
    val baseBarcode: String,
    val encodedWeightKg: Double?
)

@Keep
@IgnoreExtraProperties
data class ShopProfile(
    val userId: String = "",
    val shopName: String = "My Kirana Store",
    val ownerName: String = "Shopkeeper",
    val upiId: String = "",
    val phone: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Product(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val category: String = "General",
    val barcode: String = "",
    val unitType: String = ProductUnitType.PACK.name,
    val sellingPrice: Double = 0.0,
    val costPrice: Double = 0.0,
    val stockQty: Double = 0.0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedUnitType: ProductUnitType
        get() = ProductUnitType.fromRaw(unitType)

    val marginPerUnit: Double
        get() = sellingPrice - costPrice

    val isLowStock: Boolean
        get() = stockQty <= 5.0
}

data class BillLineItem(
    val productId: String = "",
    val name: String = "",
    val unitType: String = ProductUnitType.PACK.name,
    val quantityLabel: String = "",
    val quantityUnits: Double = 0.0,
    val unitPrice: Double = 0.0,
    val costPrice: Double = 0.0,
    val originalLineTotal: Double = 0.0,
    val discountedLineTotal: Double = 0.0,
    val lineProfit: Double = 0.0
) {
    fun toMap(): Map<String, Any> = mapOf(
        "productId" to productId,
        "name" to name,
        "unitType" to unitType,
        "quantityLabel" to quantityLabel,
        "quantityUnits" to quantityUnits,
        "unitPrice" to unitPrice,
        "costPrice" to costPrice,
        "originalLineTotal" to originalLineTotal,
        "discountedLineTotal" to discountedLineTotal,
        "lineProfit" to lineProfit
    )

    companion object {
        fun fromMap(data: Map<String, Any?>): BillLineItem = BillLineItem(
            productId = data["productId"] as? String ?: "",
            name = data["name"] as? String ?: "Item",
            unitType = data["unitType"] as? String ?: ProductUnitType.PACK.name,
            quantityLabel = data["quantityLabel"] as? String ?: "",
            quantityUnits = (data["quantityUnits"] as? Number)?.toDouble() ?: 0.0,
            unitPrice = (data["unitPrice"] as? Number)?.toDouble() ?: 0.0,
            costPrice = (data["costPrice"] as? Number)?.toDouble() ?: 0.0,
            originalLineTotal = (data["originalLineTotal"] as? Number)?.toDouble() ?: 0.0,
            discountedLineTotal = (data["discountedLineTotal"] as? Number)?.toDouble() ?: 0.0,
            lineProfit = (data["lineProfit"] as? Number)?.toDouble() ?: 0.0
        )
    }
}

@Keep
@IgnoreExtraProperties
data class Bill(
    @DocumentId val id: String = "",
    val userId: String = "",
    val billNumber: String = "",
    val customerName: String = "Walk-in Customer",
    val paymentMethod: String = PaymentMethod.CASH.name,
    val subtotal: Double = 0.0,
    val discountAmount: Double = 0.0,
    val finalTotal: Double = 0.0,
    val totalCost: Double = 0.0,
    val netProfit: Double = 0.0,
    val itemCount: Long = 0L,
    val items: List<Map<String, Any?>> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    val parsedPaymentMethod: PaymentMethod
        get() = PaymentMethod.fromRaw(paymentMethod)

    fun parsedItems(): List<BillLineItem> = items.map { BillLineItem.fromMap(it) }
}

@Keep
@IgnoreExtraProperties
data class AuditLog(
    @DocumentId val id: String = "",
    val userId: String = "",
    val eventType: String = AuditEventType.SESSION_SYNC.name,
    val title: String = "",
    val details: String = "",
    val amount: Double = 0.0,
    val refId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    val parsedEventType: AuditEventType
        get() = AuditEventType.fromRaw(eventType)
}

data class CartItem(
    val cartKey: String,
    val product: Product,
    val quantityUnits: Double,
    val quantityLabel: String
) {
    val lineSubtotal: Double
        get() = quantityUnits * product.sellingPrice

    val lineCost: Double
        get() = quantityUnits * product.costPrice
}

data class AdjustedCartLine(
    val cartItem: CartItem,
    val originalTotal: Double,
    val discountedTotal: Double,
    val lineProfit: Double
)

data class CartSummary(
    val lines: List<AdjustedCartLine>,
    val subtotal: Double,
    val discountAmount: Double,
    val finalTotal: Double,
    val totalCost: Double,
    val netProfit: Double
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
