package com.example

import com.example.data.model.AuditEventType
import com.example.data.model.CartItem
import com.example.data.model.Product
import com.example.data.model.ProductUnitType
import com.example.data.model.StickerPrintSelection
import com.example.data.model.StickerWeightPreset
import com.example.data.repository.KiranaRepository
import com.example.util.BarcodeAndReceiptUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {
    @Test
    fun addition_isCorrect() {
        assertEquals(4, 2 + 2)
    }

    @Test
    fun bargainOverride_distributesDiscountProportionallyAcrossItems() {
        val butter = Product(
            id = "p1",
            name = "Amul Butter",
            unitType = ProductUnitType.PACK.name,
            sellingPrice = 60.0,
            costPrice = 50.0
        )
        val dal = Product(
            id = "p2",
            name = "Toor Dal",
            unitType = ProductUnitType.LOOSE.name,
            sellingPrice = 100.0,
            costPrice = 80.0
        )
        val cart = listOf(
            CartItem("c1", butter, 1.0, "1 pack"),
            CartItem("c2", dal, 1.2, "1.20 kg (1200g)")
        )

        val summary = KiranaRepository.computeCartSummary(cart, negotiatedTotalOverride = 170.0)
        assertEquals(180.0, summary.subtotal, 0.01)
        assertEquals(10.0, summary.discountAmount, 0.01)
        assertEquals(170.0, summary.finalTotal, 0.01)
        assertEquals(146.0, summary.totalCost, 0.01)
        assertEquals(24.0, summary.netProfit, 0.01)
        assertEquals(170.0, summary.lines.sumOf { it.discountedTotal }, 0.01)
    }

    @Test
    fun auditEventType_and_lowStockFlag_workAsExpected() {
        assertEquals(AuditEventType.BILL_CREATED, AuditEventType.fromRaw("BILL_CREATED"))
        assertEquals(AuditEventType.DISCOUNT_APPLIED, AuditEventType.fromRaw("DISCOUNT_APPLIED"))
        assertEquals(AuditEventType.STICKERS_PRINTED, AuditEventType.fromRaw("STICKERS_PRINTED"))
        assertEquals(AuditEventType.SESSION_SYNC, AuditEventType.fromRaw("UNKNOWN_RAW"))

        val lowStock = Product(id = "p3", name = "Sugar", stockQty = 5.0)
        val healthyStock = Product(id = "p4", name = "Rice", stockQty = 12.0)
        assertTrue(lowStock.isLowStock)
        assertFalse(healthyStock.isLowStock)
    }

    @Test
    fun encodedBarcodeParsing_and_stickerPricing_workForLooseItems() {
        val parsed500g = BarcodeAndReceiptUtils.parseEncodedBarcode("KF-POTA-104@500G")
        assertEquals("KF-POTA-104", parsed500g.baseBarcode)
        assertEquals(0.5, parsed500g.encodedWeightKg!!, 0.0001)

        val parsed2kg = BarcodeAndReceiptUtils.parseEncodedBarcode("kf-pota-104@2kg")
        assertEquals("kf-pota-104", parsed2kg.baseBarcode)
        assertEquals(2.0, parsed2kg.encodedWeightKg!!, 0.0001)

        val parsedShelf = BarcodeAndReceiptUtils.parseEncodedBarcode("KF-POTA-104")
        assertEquals("KF-POTA-104", parsedShelf.baseBarcode)
        assertNull(parsedShelf.encodedWeightKg)

        val potatoes = Product(
            id = "p_potato",
            name = "Potatoes (Aloo)",
            barcode = "KF-POTA-104",
            unitType = ProductUnitType.LOOSE.name,
            sellingPrice = 35.0,
            costPrice = 26.0
        )
        val selection = StickerPrintSelection(
            product = potatoes,
            copies = 4,
            preset = StickerWeightPreset.PACK_500G
        )
        assertEquals("KF-POTA-104@500G", selection.encodedBarcode)
        assertEquals(17.50, selection.stickerPrice, 0.001)
    }

    @Test
    fun githubUpdater_comparesVersions_parsesReleases_and_validatesDownloadSafety() {
        assertEquals(
            "subhojitpaul/kiranaflow-pos",
            com.example.util.GitHubUpdateManager.normalizeRepoSlug("https://github.com/subhojitpaul/kiranaflow-pos/releases")
        )
        assertTrue(com.example.util.GitHubUpdateManager.isValidRepoSlug("subhojitpaul/kiranaflow-pos"))
        assertFalse(com.example.util.GitHubUpdateManager.isValidRepoSlug("invalid-slug-without-slash"))

        // Remote v1.2.0 > Local 1.0
        assertTrue(com.example.util.GitHubUpdateManager.compareVersions("v1.2.0", "1.0") > 0)
        // Remote v1.0.0 == Local 1.0
        assertEquals(0, com.example.util.GitHubUpdateManager.compareVersions("v1.0.0", "1.0"))
        // Remote v0.9.5 < Local 1.0
        assertTrue(com.example.util.GitHubUpdateManager.compareVersions("v0.9.5", "1.0") < 0)
        // Stable > prerelease, beta.2 > beta.1
        assertTrue(com.example.util.GitHubUpdateManager.compareVersions("v1.1.0", "1.1.0-beta.1") > 0)
        assertTrue(com.example.util.GitHubUpdateManager.compareVersions("v1.1.0-beta.2", "1.1.0-beta.1") > 0)

        assertEquals(
            "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef",
            com.example.util.GitHubUpdateManager.parseSha256Hex(
                "sha256:0123456789ABCDEF0123456789abcdef0123456789abcdef0123456789abcdef  KiranaFlow.apk"
            )
        )
        assertNull(com.example.util.GitHubUpdateManager.parseSha256Hex("not-a-hash"))

        assertTrue(
            com.example.util.GitHubUpdateManager.isSafeHttpsDownloadUrl(
                "https://objects.githubusercontent.com/github-production-release-asset/app.apk"
            )
        )
        assertFalse(
            com.example.util.GitHubUpdateManager.isSafeHttpsDownloadUrl(
                "http://github.com/example/repo/releases/download/v1.0.0/app.apk"
            )
        )
        assertFalse(
            com.example.util.GitHubUpdateManager.isSafeHttpsDownloadUrl(
                "https://evil-domain.example/app.apk"
            )
        )
        assertEquals(
            "KiranaFlow_v1.4.0.apk",
            com.example.util.GitHubUpdateManager.sanitizeApkFileName("KiranaFlow v1.4.0.apk")
        )
    }

    @Test
    fun stickerSizeConfig_and_formatSignedRupees_workCorrectly() {
        assertEquals("+₹18", BarcodeAndReceiptUtils.formatSignedRupees(18.0))
        assertEquals("-₹3", BarcodeAndReceiptUtils.formatSignedRupees(-3.0))

        val customSize = com.example.data.model.StickerSizeConfig(
            preset = com.example.data.model.StickerSizePreset.CUSTOM,
            widthMm = 65,
            heightMm = 40,
            columnsPerRow = 3
        )
        assertEquals(65, customSize.safeWidthMm)
        assertEquals(40, customSize.safeHeightMm)
        assertEquals(3, customSize.safeColumns)
        assertTrue(customSize.stickersPerPage >= 6)
    }

    @Test
    fun parkedCartTicket_and_udhaarPaymentMethod_workCorrectly() {
        assertEquals(com.example.data.model.PaymentMethod.UDHAAR, com.example.data.model.PaymentMethod.fromRaw("UDHAAR"))
        assertEquals(AuditEventType.UDHAAR_SETTLED, AuditEventType.fromRaw("UDHAAR_SETTLED"))

        val potato = Product(
            id = "p_potato",
            name = "Potatoes (Aloo)",
            unitType = ProductUnitType.LOOSE.name,
            sellingPrice = 40.0,
            costPrice = 30.0
        )
        val ticket = com.example.data.model.ParkedCartTicket(
            id = "parked_1",
            customerLabel = "Ramesh Sharma",
            items = listOf(CartItem("c1", potato, 1.5, "1.50 kg")),
            negotiatedTotal = 55.0,
            parkedAtMillis = 1000L
        )
        assertEquals(60.0, ticket.items.sumOf { it.lineSubtotal }, 0.01)
        assertEquals(55.0, ticket.totalAmount, 0.01)
    }

    @Test
    fun whatsAppBillText_and_shopLogoInitials_preserveExactShopNameAndDasmoBranding() {
        val customShop = com.example.data.model.ShopProfile(
            userId = "u1",
            shopName = "SUBHOJIT's Kirana Store",
            ownerName = "SUBHOJIT PAUL (BABAI)",
            upiId = "subhojitpaul@upi",
            phone = "8927408840"
        )
        val bill = com.example.data.model.Bill(
            id = "b1",
            userId = "u1",
            billNumber = "KF-4821",
            customerName = "Rohan Das",
            paymentMethod = com.example.data.model.PaymentMethod.UPI.name,
            subtotal = 150.0,
            discountAmount = 10.0,
            finalTotal = 140.0
        )

        val waText = BarcodeAndReceiptUtils.buildWhatsAppBillText(bill, customShop)
        assertTrue(waText.contains("SUBHOJIT's Kirana Store"))
        assertTrue(waText.contains("SUBHOJIT PAUL (BABAI)"))
        assertTrue(waText.contains("8927408840"))
        assertTrue(waText.contains("subhojitpaul@upi"))
        assertTrue(waText.contains("Bill Generated with Dasmo KiranaFlow App"))

        assertEquals("SK", com.example.util.ShopLogoGenerator.extractShopInitials("SUBHOJIT's Kirana Store"))
        assertEquals("DK", com.example.util.ShopLogoGenerator.extractShopInitials("Dasmo KiranaFlow"))
    }

    @Test
    fun updaterPrepareCleanUpdatesDirectory_clearsStaleFilesAndKeepsDirWritable() {
        val tempDir = java.nio.file.Files.createTempDirectory("kf_update_test").toFile()
        val updatesDir = java.io.File(tempDir, "updates")
        try {
            updatesDir.mkdirs()
            val staleFile = java.io.File(updatesDir, "old.apk.part").apply { writeText("stale") }
            assertTrue(staleFile.exists())

            val readyDir = com.example.util.GitHubUpdateManager.prepareCleanUpdatesDirectory(updatesDir)
            assertTrue(readyDir != null && readyDir.exists() && readyDir.isDirectory)
            assertFalse(staleFile.exists())

            val newPart = java.io.File(readyDir!!, "KiranaFlow-v1.0.4-release.apk.part")
            newPart.writeText("ok")
            assertTrue(newPart.exists())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun quickAddCostPrice_usesProvidedCostOrEstimates15PercentMargin() {
        assertEquals(85.0, com.example.ui.viewmodel.PosViewModel.resolveQuickAddCostPrice(100.0, null), 0.01)
        assertEquals(72.5, com.example.ui.viewmodel.PosViewModel.resolveQuickAddCostPrice(100.0, 72.5), 0.01)
        assertEquals(0.0, com.example.ui.viewmodel.PosViewModel.resolveQuickAddCostPrice(0.0, null), 0.01)
    }

    @Test
    fun computeNextBillNumber_isMonotonicAcrossGapsAndRefunds() {
        assertEquals("KF-1001" to 1001, KiranaRepository.computeNextBillNumber(emptyList(), 1000))
        assertEquals("KF-1006" to 1006, KiranaRepository.computeNextBillNumber(listOf("KF-1001", "KF-1005"), 1002))
        assertEquals("KF-1010" to 1010, KiranaRepository.computeNextBillNumber(listOf("KF-1001"), 1009))
    }

    @Test
    fun formatReleaseNotesForDisplay_stripsMarkdownAndCompareUrls() {
        val raw = """
            ## What's Changed
            - Faster barcode checkout
            **Improved** thermal receipt print quality
            **Full Changelog**: https://github.com/org/repo/compare/v1.0.3...v1.0.4
        """.trimIndent()
        val formatted = com.example.util.GitHubUpdateManager.formatReleaseNotesForDisplay(raw)
        assertTrue(formatted.contains("What's Changed"))
        assertTrue(formatted.contains("• Faster barcode checkout"))
        assertTrue(formatted.contains("Improved thermal receipt print quality"))
        assertFalse(formatted.contains("Full Changelog"))
        assertFalse(formatted.contains("https://"))

        val onlyChangelog = "**Full Changelog**: https://github.com/org/repo/compare/v1.0.3...v1.0.4"
        assertEquals(
            "Performance improvements, smoother billing flows, and stability updates.",
            com.example.util.GitHubUpdateManager.formatReleaseNotesForDisplay(onlyChangelog)
        )
    }

    @Test
    fun groupPendingUdhaarByCustomer_groupsCaseInsensitiveAndSortsByDue() {
        val bills = listOf(
            com.example.data.model.Bill(id = "1", customerName = "Ramesh", paymentMethod = "UDHAAR", finalTotal = 120.0),
            com.example.data.model.Bill(id = "2", customerName = "ramesh ", paymentMethod = "UDHAAR", finalTotal = 80.0),
            com.example.data.model.Bill(id = "3", customerName = "Sita", paymentMethod = "UDHAAR", finalTotal = 350.0),
            com.example.data.model.Bill(id = "4", customerName = "Mohan", paymentMethod = "CASH", finalTotal = 500.0),
            com.example.data.model.Bill(id = "5", customerName = "Raju", paymentMethod = "UPI", finalTotal = 250.0)
        )
        val grouped = com.example.ui.viewmodel.PosViewModel.groupPendingUdhaarByCustomer(bills)
        assertEquals(2, grouped.size)
        assertEquals("Sita", grouped[0].customerName)
        assertEquals(350.0, grouped[0].totalDue, 0.01)
        assertEquals(1, grouped[0].pendingBills.size)
        assertEquals("Ramesh", grouped[1].customerName)
        assertEquals(200.0, grouped[1].totalDue, 0.01)
        assertEquals(2, grouped[1].pendingBills.size)
    }

    @Test
    fun safeDoubleHelpers_rejectNaNInfinityAndNegatives() {
        assertEquals(0.0, KiranaRepository.safeNonNegativeDouble(Double.NaN), 0.001)
        assertEquals(0.0, KiranaRepository.safeNonNegativeDouble(Double.POSITIVE_INFINITY), 0.001)
        assertEquals(0.0, KiranaRepository.safeNonNegativeDouble(-25.5), 0.001)
        assertEquals(42.75, KiranaRepository.safeNonNegativeDouble(42.754), 0.001)
        assertEquals(-12.5, KiranaRepository.safeFiniteDouble(-12.5), 0.001)
        assertEquals(0.0, KiranaRepository.safeFiniteDouble(Double.NEGATIVE_INFINITY), 0.001)
    }

    @Test
    fun computeNextParkedTicketNumber_neverDuplicatesAfterDiscard() {
        assertEquals(1, KiranaRepository.computeNextParkedTicketNumber(emptyList(), 0))
        assertEquals(4, KiranaRepository.computeNextParkedTicketNumber(listOf("Hold Bill #2"), 3))
        assertEquals(6, KiranaRepository.computeNextParkedTicketNumber(listOf("Hold Bill #5", "Ramesh"), 2))
    }

    @Test
    fun khataReminderText_notesExtraBills_and_productRestoredEventParses() {
        assertEquals(AuditEventType.PRODUCT_RESTORED, AuditEventType.fromRaw("PRODUCT_RESTORED"))
        val bills = (1..7).map { idx ->
            com.example.data.model.Bill(
                id = "b$idx",
                billNumber = "KF-${1000 + idx}",
                customerName = "Rohan",
                paymentMethod = "UDHAAR",
                finalTotal = 50.0
            )
        }
        val summary = com.example.data.model.CustomerKhataSummary(
            customerName = "Rohan",
            totalDue = 350.0,
            pendingBills = bills
        )
        val text = com.example.ui.sheets.buildKhataReminderText(
            summary = summary,
            shopProfile = com.example.data.model.ShopProfile(shopName = "Dasmo Mart", upiId = "dasmo@upi")
        )
        assertTrue(text.contains("(+2 more)"))
        assertTrue(text.contains("Dasmo Mart"))
        assertTrue(text.contains("dasmo@upi"))
    }
}
