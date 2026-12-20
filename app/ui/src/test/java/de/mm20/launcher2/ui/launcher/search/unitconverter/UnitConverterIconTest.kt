package de.mm20.launcher2.ui.launcher.search.unitconverter

import de.mm20.launcher2.unitconverter.Dimension
import org.junit.Assert.assertTrue
import org.junit.Test

class UnitConverterIconTest {
    @Test
    fun allDimensionsHaveAnIconInSearchAndSettings() {
        for (dimension in Dimension.entries) {
            assertTrue(dimension.name, getDimensionIcon(dimension) != 0)
        }
    }
}
