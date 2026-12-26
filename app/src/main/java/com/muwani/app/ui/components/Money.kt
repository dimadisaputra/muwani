package com.muwani.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.NumberFormat
import java.util.Currency

/** Currencies whose ISO minor unit is effectively unused in daily life. */
private val PracticallyWholeCurrencies = setOf("IDR", "HUF", "TWD", "PKR", "LKR", "UZS")

class MoneyFormatter(currencyCode: String) {
    val currency: Currency = runCatching { Currency.getInstance(currencyCode) }.getOrElse { Currency.getInstance("USD") }
    val fractionDigits: Int =
        if (currency.currencyCode in PracticallyWholeCurrencies) 0 else currency.defaultFractionDigits.coerceAtLeast(0)
    val symbol: String = currency.symbol

    private val format = (NumberFormat.getCurrencyInstance() as DecimalFormat).apply {
        currency = this@MoneyFormatter.currency
        maximumFractionDigits = fractionDigits
        minimumFractionDigits = fractionDigits
        roundingMode = RoundingMode.HALF_UP
    }

    /** [minor] is in hundredths. */
    fun format(minor: Long): String = format.format(BigDecimal.valueOf(minor, 2))

    /** Plain amount, with the app's minus sign when negative. */
    fun formatBalance(minor: Long): String = if (minor < 0) "−" + format(-minor) else format(minor)

    fun formatSigned(minor: Long): String = when {
        minor > 0 -> "+" + format(minor)
        minor < 0 -> "−" + format(-minor)
        else -> format(0)
    }

    /** Raw editable text for an amount, using '.' as decimal separator. */
    fun toRaw(minor: Long): String {
        if (minor == 0L) return ""
        return BigDecimal.valueOf(minor, 2).setScale(fractionDigits, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
    }
}

@Composable
fun rememberMoneyFormatter(currencyCode: String) = remember(currencyCode) { MoneyFormatter(currencyCode) }

object AmountInput {
    const val MAX_INT_DIGITS = 12

    /**
     * Sanitizes keyboard input into a raw amount: digits plus at most one '.'.
     * Both ',' and '.' are accepted as decimal separators since keyboards differ by locale.
     */
    fun sanitize(input: String, fractionDigits: Int): String {
        val intPart = StringBuilder()
        val frac = StringBuilder()
        var seenDot = false
        for (ch in input) {
            when {
                ch.isDigit() -> if (seenDot) {
                    if (frac.length < fractionDigits) frac.append(ch)
                } else if (intPart.length < MAX_INT_DIGITS) {
                    intPart.append(ch)
                }
                (ch == '.' || ch == ',') && fractionDigits > 0 && !seenDot -> seenDot = true
            }
        }
        var int = intPart.toString().trimStart('0')
        if (int.isEmpty() && (intPart.isNotEmpty() || seenDot)) int = "0"
        return if (seenDot) "$int.$frac" else int
    }

    /** Converts raw text to hundredths, or null if empty/invalid. */
    fun toMinor(raw: String): Long? {
        if (raw.isEmpty() || raw == "0.") return null
        return runCatching { BigDecimal(raw).movePointRight(2).setScale(0, RoundingMode.DOWN).longValueExact() }.getOrNull()
    }
}

/** Shows grouping separators (e.g. 1,250,000.50) while the underlying text stays raw. */
class GroupingTransformation(
    private val symbols: DecimalFormatSymbols = DecimalFormatSymbols.getInstance(),
) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        val dot = raw.indexOf('.')
        val intPart = if (dot >= 0) raw.substring(0, dot) else raw
        val out = StringBuilder()
        val isOrig = ArrayList<Boolean>(raw.length + 4)
        val origToTrans = IntArray(raw.length + 1)
        val n = intPart.length
        for (i in raw.indices) {
            if (i in 1 until n && (n - i) % 3 == 0) { out.append(symbols.groupingSeparator); isOrig.add(false) }
            origToTrans[i] = out.length
            out.append(if (raw[i] == '.') symbols.decimalSeparator else raw[i]); isOrig.add(true)
        }
        origToTrans[raw.length] = out.length
        val transToOrig = IntArray(out.length + 1)
        for (t in 0 until out.length) transToOrig[t + 1] = transToOrig[t] + if (isOrig[t]) 1 else 0
        return TransformedText(
            AnnotatedString(out.toString()),
            object : OffsetMapping {
                override fun originalToTransformed(offset: Int) = origToTrans[offset.coerceIn(0, raw.length)]
                override fun transformedToOriginal(offset: Int) = transToOrig[offset.coerceIn(0, out.length)]
            },
        )
    }
}
