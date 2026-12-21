package de.mm20.launcher2.unitconverter.converters

import android.content.Context
import de.mm20.launcher2.search.data.UnitConverter
import de.mm20.launcher2.unitconverter.MeasureUnit
import kotlin.math.roundToInt

/**
 * A converter for units that can be converted into each other by simple multiplication with a constant factor
 */
internal abstract class SimpleFactorConverter: Converter {
    open val standardUnits: List<MeasureUnitWithFactor> = emptyList()

    /**
     * Returns true if a symbol is a valid unit of this converter
     */
    override suspend fun isValidUnit(symbol: String): Boolean {
        return standardUnits.any { it.symbol == symbol }
    }

    override suspend fun convert(
        context: Context,
        fromUnit: String,
        value: Double,
        toUnit: String?,
    ): UnitConverter = convertUnits(context, standardUnits, fromUnit, value, toUnit) { from, to ->
        value * (to.factor / from.factor)
    }

    override suspend fun getSupportedUnits(): List<MeasureUnit> {
        return standardUnits
    }
}


data class MeasureUnitWithFactor(
    val factor: Double,
    override val symbol: String,
    val nameResource: Int
): MeasureUnit {
    override fun formatName(context: Context, value: Double): String {
        return context.resources.getQuantityString(nameResource, value.roundToInt())
    }
}
