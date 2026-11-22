package com.muwani.app

import androidx.compose.ui.text.AnnotatedString
import com.muwani.app.ui.components.AmountInput
import com.muwani.app.ui.components.GroupingTransformation
import com.muwani.app.ui.components.MoneyFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.text.DecimalFormatSymbols
import java.util.Locale

class MoneyTest {
    @Test fun sanitize_basic() {
        assertEquals("12.5", AmountInput.sanitize("12.5", 2))
        assertEquals("12.5", AmountInput.sanitize("12,5", 2))
        assertEquals("12.34", AmountInput.sanitize("12.345", 2))
        assertEquals("1234", AmountInput.sanitize("1.234", 0)) // no decimals for IDR-like
        assertEquals("0.5", AmountInput.sanitize(".5", 2))
        assertEquals("5", AmountInput.sanitize("05", 2))
        assertEquals("0", AmountInput.sanitize("000", 2))
        assertEquals("0.", AmountInput.sanitize("0.", 2))
        assertEquals("12.3", AmountInput.sanitize("1a2.3.4", 1))
        assertEquals("", AmountInput.sanitize("", 2))
        assertEquals(12, AmountInput.sanitize("9".repeat(20), 2).length)
    }

    @Test fun toMinor() {
        assertEquals(1250L, AmountInput.toMinor("12.5"))
        assertEquals(1234L, AmountInput.toMinor("12.34"))
        assertEquals(1250000_00L, AmountInput.toMinor("1250000"))
        assertNull(AmountInput.toMinor(""))
        assertNull(AmountInput.toMinor("0."))
        assertEquals(0L, AmountInput.toMinor("0"))
        assertEquals(99999999999900L, AmountInput.toMinor("999999999999"))
    }

    @Test fun grouping_en() {
        val t = GroupingTransformation(DecimalFormatSymbols(Locale.US))
        val out = t.filter(AnnotatedString("1234567.5"))
        assertEquals("1,234,567.5", out.text.text)
        val m = out.offsetMapping
        assertEquals(0, m.originalToTransformed(0))
        assertEquals(2, m.originalToTransformed(1)) // cursor after "1" sits after "1,"
        assertEquals(3, m.originalToTransformed(2)) // after "1,2"
        assertEquals(1, m.transformedToOriginal(1)) // between "1" and ","
        assertEquals(11, m.originalToTransformed(9))
        // every transformed offset maps back into range and round-trips
        for (o in 0..9) assertEquals(o, m.transformedToOriginal(m.originalToTransformed(o)))
        for (tOff in 0..out.text.length) assert(m.transformedToOriginal(tOff) in 0..9)
    }

    @Test fun grouping_id() {
        val t = GroupingTransformation(DecimalFormatSymbols(Locale.forLanguageTag("id-ID")))
        assertEquals("12.500", t.filter(AnnotatedString("12500")).text.text)
        assertEquals("100", t.filter(AnnotatedString("100")).text.text)
        assertEquals("", t.filter(AnnotatedString("")).text.text)
    }

    @Test fun formatter_idr_has_no_decimals() {
        Locale.setDefault(Locale.forLanguageTag("id-ID"))
        val f = MoneyFormatter("IDR")
        assertEquals(0, f.fractionDigits)
        assertEquals("Rp12.500", f.format(1250000).replace(" ", ""))
        assertEquals("12500", f.toRaw(1250000))
        Locale.setDefault(Locale.US)
        val usd = MoneyFormatter("USD")
        assertEquals("$12.50", usd.format(1250))
        assertEquals("+$12.50", usd.formatSigned(1250))
        assertEquals("−$12.50", usd.formatSigned(-1250))
        assertEquals("12.5", usd.toRaw(1250))
    }
}
