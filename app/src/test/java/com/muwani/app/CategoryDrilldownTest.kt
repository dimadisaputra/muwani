package com.muwani.app

import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.muwani.app.data.Account
import com.muwani.app.data.AccountKind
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

/** Tapping a category row in Insights, or an account card on Home, opens just its transactions. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel7)
class CategoryDrilldownTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val c = ApplicationProvider.getApplicationContext<MuwaniApp>().container

    @Before fun seed() = runBlocking {
        Locale.setDefault(Locale.US)
        c.settings.setCurrency("USD")
        c.settings.setDynamicColor(false)
        val cats = c.categories.all().associateBy { it.name + it.type }
        val today = LocalDate.now().dayOfMonth.toLong() - 1
        fun at(hour: Int) =
            LocalDate.now().minusDays(today).atTime(hour, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        listOf(
            Txn(amount = 1000, type = TxType.EXPENSE, categoryId = cats["GroceriesEXPENSE"]!!.id, note = "Weekly groceries", timestamp = at(13)),
            Txn(amount = 2500, type = TxType.EXPENSE, categoryId = cats["GroceriesEXPENSE"]!!.id, note = "Eggs and rice", timestamp = at(9)),
            Txn(amount = 400, type = TxType.EXPENSE, categoryId = cats["TransportEXPENSE"]!!.id, note = "Commute", timestamp = at(7)),
            Txn(amount = 700, type = TxType.EXPENSE, categoryId = null, note = "Mystery cash", timestamp = at(6)),
        ).forEach { c.txns.upsert(it) }
    }

    private fun launch() = ActivityScenario.launch(MainActivity::class.java).also {
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Insights").fetchSemanticsNodes().isNotEmpty() }
    }

    private fun openInsights() {
        compose.onNodeWithText("Insights").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Spent").fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun category_row_opens_only_that_category() {
        launch()
        openInsights()
        compose.onNodeWithText("Groceries").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Eggs and rice").fetchSemanticsNodes().isNotEmpty() }

        compose.onNodeWithText("Weekly groceries").assertExists()
        compose.onNodeWithText("$35.00").assertExists()
        compose.onNodeWithText("Commute").assertDoesNotExist()
        compose.onNodeWithText("Mystery cash").assertDoesNotExist()
    }

    @Test fun account_card_opens_that_accounts_whole_history() {
        runBlocking {
            c.accounts.upsert(Account(name = "Savings", kind = AccountKind.BANK, openingBalance = 10_000))
            val id = c.accounts.all().first { it.name == "Savings" }.id
            val lastYear = System.currentTimeMillis() - 400L * 24 * 3600 * 1000
            c.txns.upsert(Txn(amount = 1500, type = TxType.EXPENSE, categoryId = null, note = "Old rent", timestamp = lastYear, accountId = id))
        }
        launch()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Savings").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Savings").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Old rent").fetchSemanticsNodes().isNotEmpty() }

        compose.onNodeWithText("Bank · Balance").assertExists()
        compose.onNodeWithText("$85.00").assertExists()
        compose.onNodeWithText("Commute").assertDoesNotExist()
    }

    @Test fun uncategorized_row_opens_uncategorized_transactions() {
        launch()
        openInsights()
        compose.onNodeWithText("Uncategorized").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Mystery cash").fetchSemanticsNodes().isNotEmpty() }

        compose.onNodeWithText("$7.00").assertExists()
        compose.onNodeWithText("Weekly groceries").assertDoesNotExist()
    }
}
