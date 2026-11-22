package com.muwani.app

import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import com.muwani.app.data.ThemeMode
import com.muwani.app.data.TxType
import com.muwani.app.data.Txn
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel7)
class ScreenshotTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val c = ApplicationProvider.getApplicationContext<MuwaniApp>().container

    @Before fun seed() = runBlocking {
        Locale.setDefault(Locale.US)
        c.settings.setCurrency("USD")
        c.settings.setDynamicColor(false)
        val cats = c.categories.all().associateBy { it.name + it.type }
        fun at(daysAgo: Long, hour: Int) =
            LocalDate.now().minusDays(daysAgo).atTime(hour, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val today = LocalDate.now().dayOfMonth.toLong() - 1
        fun d(n: Long) = minOf(n, today) // keep everything inside the current month
        listOf(
            Txn(amount = 1250, type = TxType.EXPENSE, categoryId = cats["Food & DrinkEXPENSE"]!!.id, note = "Ramen with Sam", timestamp = at(0, 13)),
            Txn(amount = 4580, type = TxType.EXPENSE, categoryId = cats["GroceriesEXPENSE"]!!.id, note = "Weekly groceries", timestamp = at(0, 9)),
            Txn(amount = 1800, type = TxType.EXPENSE, categoryId = cats["TransportEXPENSE"]!!.id, note = "", timestamp = at(d(1), 18)),
            Txn(amount = 6999, type = TxType.EXPENSE, categoryId = cats["ShoppingEXPENSE"]!!.id, note = "Sneakers", timestamp = at(d(1), 12)),
            Txn(amount = 320000, type = TxType.INCOME, categoryId = cats["SalaryINCOME"]!!.id, note = "November salary", timestamp = at(d(2), 9)),
            Txn(amount = 12000, type = TxType.EXPENSE, categoryId = cats["BillsEXPENSE"]!!.id, note = "Electricity", timestamp = at(d(3), 10)),
            Txn(amount = 1599, type = TxType.EXPENSE, categoryId = cats["EntertainmentEXPENSE"]!!.id, note = "Streaming", timestamp = at(d(3), 20)),
        ).forEach { c.txns.upsert(it) }
    }

    private fun launch() = ActivityScenario.launch(MainActivity::class.java).also {
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Ramen with Sam").fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun flow_light() {
        launch()
        compose.onRoot().captureRoboImage("screenshots/1_home.png")
        compose.onNodeWithText("Insights").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Spent").fetchSemanticsNodes().isNotEmpty() }
        compose.mainClock.advanceTimeBy(1_000)
        compose.onRoot().captureRoboImage("screenshots/2_insights.png")
        compose.onNodeWithText("Home").performClick()
        compose.onNodeWithText("Add", useUnmergedTree = true).performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("New transaction").fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(hasText("0") and androidx.compose.ui.test.hasSetTextAction()).performTextInput("1234.5")
        compose.onNodeWithText("Groceries").performClick()
        compose.onRoot().captureRoboImage("screenshots/3_add.png")
        compose.onNodeWithText("Save").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Total balance").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Settings").performClick()
        compose.onRoot().captureRoboImage("screenshots/4_settings.png")
    }

    @Test fun home_dark() {
        runBlocking { c.settings.setTheme(ThemeMode.DARK) }
        launch()
        compose.onRoot().captureRoboImage("screenshots/5_home_dark.png")
    }
}
