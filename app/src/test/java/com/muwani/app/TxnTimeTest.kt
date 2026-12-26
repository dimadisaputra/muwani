package com.muwani.app

import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import com.muwani.app.data.Txn
import com.muwani.app.data.Account
import com.muwani.app.data.AccountKind
import com.muwani.app.data.TxType
import com.muwani.app.ui.edit.EditViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.abs

/** A picked time of day survives save, and an unpicked one falls back to now. */
@RunWith(RobolectricTestRunner::class)
@OptIn(ExperimentalCoroutinesApi::class)
class TxnTimeTest {
    private val c = ApplicationProvider.getApplicationContext<MuwaniApp>().container

    // viewModelScope -> Dispatchers.Main, which has no looper drain while runBlocking blocks it.
    @Before fun mainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun resetMain() = Dispatchers.resetMain()

    private suspend fun newest(): Txn = withTimeout(5_000) {
        var rows = c.txns.all()
        while (rows.isEmpty()) {
            delay(20)
            rows = c.txns.all()
        }
        rows.last()
    }

    @Test fun saved_row_keeps_picked_time() = runBlocking {
        c.txns.clear()
        val vm = EditViewModel(c, SavedStateHandle())
        vm.form.first { it.loaded }

        vm.setAmount("12.50")
        vm.setDate(LocalDate.of(2026, 12, 10))
        vm.setTime(LocalTime.of(14, 30))
        vm.save {}

        val row = newest()
        assertEquals(
            LocalDate.of(2026, 12, 10).atTime(14, 30).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(),
            row.timestamp,
        )
        assertEquals(1250L, row.amount)
    }

    @Test fun new_entry_starts_on_the_last_used_account() = runBlocking {
        c.accounts.upsert(Account(name = "Visa", kind = AccountKind.CREDIT_CARD))
        val visa = c.accounts.all().first { it.name == "Visa" }.id
        c.txns.upsert(Txn(amount = 1, type = TxType.EXPENSE, categoryId = null, note = "", timestamp = 1, accountId = 1))
        c.txns.upsert(Txn(amount = 1, type = TxType.EXPENSE, categoryId = null, note = "", timestamp = 0, accountId = visa))
        // Paying a debt is not a choice of everyday account.
        c.txns.upsert(Txn(amount = 1, type = TxType.TRANSFER, categoryId = null, note = "", timestamp = 2, accountId = 1, toAccountId = visa))
        assertEquals(visa, c.txns.lastUsedAccountId())
    }

    @Test fun unpicked_time_falls_back_to_now() = runBlocking {
        c.txns.clear()
        val vm = EditViewModel(c, SavedStateHandle())
        vm.form.first { it.loaded }

        vm.setAmount("3.00")
        vm.save {}

        val saved = Instant.ofEpochMilli(newest().timestamp).atZone(ZoneId.systemDefault()).toLocalTime()
        val diff = abs(saved.toSecondOfDay() - LocalTime.now().toSecondOfDay())
        assertTrue("saved=$saved", diff <= 120)
    }
}
