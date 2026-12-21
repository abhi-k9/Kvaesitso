package de.mm20.launcher2.unitconverter.converters

import android.content.Context
import de.mm20.launcher2.search.data.UnitConverter
import de.mm20.launcher2.unitconverter.Dimension
import de.mm20.launcher2.unitconverter.MeasureUnit
import de.mm20.launcher2.unitconverter.UnitValueFormatter

interface Converter {
    val dimension: Dimension

    suspend fun isValidUnit(symbol: String): Boolean

    suspend fun convert(
        context: Context,
        fromUnit: String,
        value: Double,
        toUnit: String?
    ): UnitConverter

    suspend fun getSupportedUnits(): List<MeasureUnit>
}

internal inline fun <T : MeasureUnit> Converter.convertUnits(
    context: Context,
    units: List<T>,
    fromUnit: String,
    value: Double,
    toUnit: String?,
    convert: (T, T) -> Double,
): UnitConverter {
    val format = UnitValueFormatter(context.resources.configuration.locales[0])
    val from = units.first { it.symbol == fromUnit }
    val targets = if (toUnit == null) units.filterNot { it.symbol == fromUnit }
    else listOf(units.first { it.symbol == toUnit })
    val results = targets.map { format.result(context, it, convert(from, it)) }
    return UnitConverter(dimension, format.result(context, from, value), results)
}
