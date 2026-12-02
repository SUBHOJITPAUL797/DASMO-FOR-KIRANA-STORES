package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.CartItem
import com.example.data.model.Product
import com.example.data.model.ProductUnitType
import com.example.data.repository.KiranaRepository
import com.example.util.GitHubUpdateManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `read app name from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("KiranaFlow", appName)
    }

    @Test
    fun `bargain override distributes discount proportionally across items`() {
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
    fun `release json parsing and hidden update configuration work properly`() {
        assertEquals("SUBHOJITPAUL797/DASMO-FOR-KIRANA-STORES", GitHubUpdateManager.configuredRepoSlug())

        val sampleJson = """
            {
              "tag_name": "v1.4.0",
              "name": "KiranaFlow v1.4.0",
              "body": "Faster barcode scanner and UPI checkout",
              "published_at": "2026-12-02T10:00:00Z",
              "prerelease": false,
              "html_url": "https://github.com/example/repo/releases/tag/v1.4.0",
              "assets": [
                {
                  "name": "KiranaFlow-v1.4.0-release.apk",
                  "browser_download_url": "https://github.com/example/repo/releases/download/v1.4.0/KiranaFlow-v1.4.0-release.apk",
                  "size": 14850000,
                  "content_type": "application/vnd.android.package-archive",
                  "digest": "sha256:0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef"
                },
                {
                  "name": "KiranaFlow-v1.4.0-release.apk.sha256",
                  "browser_download_url": "https://github.com/example/repo/releases/download/v1.4.0/KiranaFlow-v1.4.0-release.apk.sha256",
                  "size": 96,
                  "content_type": "text/plain"
                }
              ]
            }
        """.trimIndent()

        val release = GitHubUpdateManager.parseReleaseJson(sampleJson)
        assertEquals("v1.4.0", release.tagName)
        assertEquals("1.4.0", release.cleanVersion)
        assertTrue(release.apkAsset?.isApk == true)
        assertEquals("14.2 MB", release.apkAsset?.formattedSize)
        assertEquals(
            "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef",
            release.apkAsset?.sha256Digest
        )
        assertTrue(release.checksumAssetUrl?.endsWith(".sha256") == true)
    }
}
