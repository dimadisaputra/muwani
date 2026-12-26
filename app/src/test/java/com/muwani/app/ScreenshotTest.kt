package com.muwani.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.muwani.app.data.Account
import com.muwani.app.data.AccountKind
import com.muwani.app.data.Category
import com.muwani.app.data.ThemeMode
import com.muwani.app.data.TxType
import com.muwani.app.data.Txn
import com.muwani.app.ui.components.MoneyFormatter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@OptIn(ExperimentalRoborazziApi::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel7)
class ScreenshotTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val c = ApplicationProvider.getApplicationContext<MuwaniApp>().container

    @Before fun seed() = runBlocking {
        Locale.setDefault(Locale.US)
        c.settings.setCurrency("USD")
        c.settings.setDynamicColor(false)
        c.settings.setTheme(ThemeMode.LIGHT) // settings outlive a test, so reset the dark ones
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
        ).forEach { c.txns.upsert(it.copy(accountId = 1)) }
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
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Add a note").fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(hasText("0") and hasSetTextAction()).performTextInput("1234.5")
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

    /** Totals in the hundreds of billions must be fully visible on Home, never clipped. */
    @Test fun huge_amounts_stay_readable() {
        runBlocking {
            c.settings.setCurrency("IDR")
            val now = System.currentTimeMillis()
            c.txns.upsert(Txn(amount = 98_765_432_100_000, type = TxType.INCOME, categoryId = null, note = "", timestamp = now, accountId = 1))
            c.txns.upsert(Txn(amount = 87_654_321_000_000, type = TxType.EXPENSE, categoryId = null, note = "", timestamp = now, accountId = 1))
            c.accounts.upsert(Account(name = "Visa", kind = AccountKind.CREDIT_CARD, openingBalance = 250_000_000_00))
        }
        launch()
        val money = MoneyFormatter("IDR")
        val txns = runBlocking { c.txns.all() }
        for (type in TxType.categorized) {
            val text = money.format(txns.filter { it.type == type }.sumOf { it.amount })
            val layouts = mutableListOf<TextLayoutResult>()
            compose.onNodeWithText(text, useUnmergedTree = true)
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            assertFalse("$type clipped: $text", layouts.single().hasVisualOverflow)
        }
        captureScreenRoboImage("screenshots/6_home_huge.png")
    }

    @Test fun edit_form_and_time_picker() {
        launch()
        compose.onNodeWithText("Add", useUnmergedTree = true).performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Add a note").fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(hasText("0") and hasSetTextAction()).performTextInput("12.5")
        compose.onNodeWithContentDescription("Increase quantity").performClick()
        compose.onNodeWithContentDescription("Increase quantity").performClick()
        compose.onNodeWithText("× 3 = $37.50").assertExists()
        captureScreenRoboImage("screenshots/7_quantity.png")
        compose.onNodeWithText("Today").performClick()
        compose.waitForIdle()
        captureScreenRoboImage("screenshots/13_date.png")
        compose.onNodeWithText("Now").performClick()
        compose.waitForIdle()
        captureScreenRoboImage("screenshots/8_time_picker.png")
        compose.onAllNodesWithText("OK").onLast().performClick() // the time dialog, on top of the date dialog
        compose.onNodeWithText("Now").assertDoesNotExist()
        captureScreenRoboImage("screenshots/17_date_time_set.png")
        compose.onNodeWithText("OK").performClick()
        compose.onNodeWithText("Today, ", substring = true).assertExists()
    }

    /** A narrow phone, minus its system bars: nothing cut off, and every detail visible without scrolling. */
    @Test
    @Config(qualifiers = "w368dp-h728dp-xhdpi")
    fun add_form_fits_a_narrow_phone() {
        runBlocking {
            c.settings.setCurrency("IDR")
            c.settings.setTheme(ThemeMode.DARK)
            c.categories.upsert(Category(name = "Laundry", type = TxType.EXPENSE, icon = "clothes", color = 0xFF7986CB, position = 7))
            c.accounts.upsert(Account(name = "SPayLater", kind = AccountKind.PAYLATER))
            val id = c.accounts.all().first { it.name == "SPayLater" }.id
            c.txns.upsert(Txn(amount = 100, type = TxType.EXPENSE, categoryId = null, note = "", timestamp = 0, accountId = id))
        }
        launch()
        compose.onNodeWithText("Add", useUnmergedTree = true).performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("SPayLater").fetchSemanticsNodes().isNotEmpty() }
        compose.mainClock.advanceTimeBy(1_000)
        captureScreenRoboImage("screenshots/14_add_narrow.png")
        compose.onNodeWithText("Add a note").assertIsDisplayed()
        val layouts = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText("Entertainment", useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        assertFalse(layouts.single().isLineEllipsized(0))
        compose.onNodeWithText("SPayLater").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Cash").fetchSemanticsNodes().isNotEmpty() }
        compose.mainClock.advanceTimeBy(1_000)
        captureScreenRoboImage("screenshots/15_account_menu.png")
    }

    /** The bottom bar sliding away must not move the screen that replaces a tab. */
    @Test fun add_button_stays_put_while_accounts_opens() {
        launch()
        compose.onNodeWithText("Settings").performClick()
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText("Accounts").performClick()
        val tops = mutableSetOf<Float>()
        repeat(90) {
            compose.mainClock.advanceTimeByFrame()
            compose.onAllNodesWithContentDescription("Add account").fetchSemanticsNodes().forEach { tops += it.positionInRoot.y }
        }
        assertEquals("positions: $tops", 1, tops.size)
    }

    @Test fun currency_dialog_opens_at_the_current_one() {
        launch()
        compose.onNodeWithText("Settings").performClick()
        compose.waitForIdle()
        // A dialog with a text field never idles under Robolectric, so step the clock by hand.
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText("Currency").performClick()
        repeat(30) {
            compose.mainClock.advanceTimeByFrame()
            ShadowLooper.idleMainLooper(16, TimeUnit.MILLISECONDS) // lets the dialog's own window lay out
        }
        captureScreenRoboImage("screenshots/16_currency.png")
        compose.onNodeWithText("USD · $").assertIsDisplayed()
    }

    @Test fun categories_and_accounts() {
        runBlocking { c.accounts.upsert(Account(name = "Visa", kind = AccountKind.CREDIT_CARD, openingBalance = 25_000, dueDay = 5)) }
        launch()
        compose.onNodeWithText("Settings").performClick()
        compose.onNodeWithText("Categories").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Groceries").fetchSemanticsNodes().isNotEmpty() }
        captureScreenRoboImage("screenshots/9_categories.png")
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("Accounts").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Visa").fetchSemanticsNodes().isNotEmpty() }
        captureScreenRoboImage("screenshots/10_accounts.png")
        // Not opening the edit dialog here: Robolectric never idles while a dialog with a text field is open.
    }

    @Test fun paying_a_card_moves_the_money_only_then() {
        val visa = runBlocking {
            c.accounts.upsert(Account(name = "Visa", kind = AccountKind.CREDIT_CARD))
            val id = c.accounts.all().first { it.name == "Visa" }.id
            c.txns.upsert(Txn(amount = 5_000, type = TxType.EXPENSE, categoryId = null, note = "Headphones", timestamp = System.currentTimeMillis(), accountId = id))
            id
        }
        fun shown(text: String) = compose.waitUntil(5_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
        launch()
        // 3200.00 salary minus 282.28 paid in cash; the 50.00 on the card isn't gone yet. Shown as total and on the Cash card.
        compose.waitUntil(5_000) { compose.onAllNodesWithText("$2,917.72").fetchSemanticsNodes().size == 2 }
        compose.onNodeWithText("Visa · Debt").performClick()
        shown("Pay debt")
        captureScreenRoboImage("screenshots/11_account.png")
        compose.onNodeWithText("Pay debt").performClick()
        shown("Pay from")
        captureScreenRoboImage("screenshots/12_pay_debt.png")
        // Details sit low, right above the button, for the thumb.
        val note = compose.onNodeWithText("Add a note").fetchSemanticsNode().boundsInRoot
        val save = compose.onNodeWithText("Save").fetchSemanticsNode().boundsInRoot
        assertTrue("gap ${save.top - note.bottom}", with(compose.density) { (save.top - note.bottom).toDp() } < 48.dp)
        compose.onNodeWithText("Save").performClick()
        shown("Payment to Visa")
        compose.onNodeWithText("Pay debt").assertDoesNotExist()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("$2,867.72").fetchSemanticsNodes().size == 2 }
        compose.onNodeWithText("$332.28").assertExists() // expense counts the purchase once, not the payment
        val payment = runBlocking { c.txns.all() }.single { it.type == TxType.TRANSFER }
        assertEquals(listOf(5_000L, 1L, visa), listOf(payment.amount, payment.accountId, payment.toAccountId))
    }

    @Test fun dragging_the_handle_reorders_categories() {
        fun order() = runBlocking { c.categories.observeAll().first() }.filter { it.type == TxType.EXPENSE }.map { it.name }
        assertEquals(listOf("Food & Drink", "Groceries", "Transport"), order().take(3))
        launch()
        compose.onNodeWithText("Settings").performClick()
        compose.onNodeWithText("Categories").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Groceries").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Food & Drink").performTouchInput {
            down(Offset(right - 40.dp.toPx(), centerY))
            repeat(12) { moveBy(Offset(0f, height * 1.2f / 12), delayMillis = 50) }
            advanceEventTime(300)
            up()
        }
        compose.waitUntil(5_000) { order().first() == "Groceries" }
        assertEquals(listOf("Groceries", "Food & Drink", "Transport"), order().take(3))
    }
}
