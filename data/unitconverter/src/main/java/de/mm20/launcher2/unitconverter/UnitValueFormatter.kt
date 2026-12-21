package de.mm20.launcher2.unitconverter

import android.content.Context
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.abs

/** Reuse the formatters for one result group. DecimalFormat is mutable and cannot be shared across queries. */
internal class UnitValueFormatter(locale: Locale) {
    private val symbols = DecimalFormatSymbols.getInstance(locale)
    private val decimal = DecimalFormat("#.###", symbols)
    private val scientific by lazy(LazyThreadSafetyMode.NONE) { DecimalFormat("#.###E0", symbols) }

    fun format(value: Double): String {
        val magnitude = abs(value)
        val formatter = if (magnitude > 1e5 || (magnitude > 0 && magnitude < 1e-3)) scientific else decimal
        return formatter.format(value)
    }

    fun result(context: Context, unit: MeasureUnit, value: Double) =
        UnitValue(value, unit.symbol, unit.formatName(context, value), format(value))
}
