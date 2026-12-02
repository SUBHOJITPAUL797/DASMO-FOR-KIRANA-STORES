package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.CartItem
import com.example.data.model.Product
import com.example.data.model.ProductUnitType
import com.example.data.repository.KiranaRepository
import org.junit.Assert.assertEquals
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
}
