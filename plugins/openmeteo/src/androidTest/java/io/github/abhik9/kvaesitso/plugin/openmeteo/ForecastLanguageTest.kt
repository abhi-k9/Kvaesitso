package io.github.abhik9.kvaesitso.plugin.openmeteo

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ForecastLanguageTest {
    @Test fun conditionsUseTheLaunchersLanguage() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val rain = conditionText(63)
        assertEquals("Regen", context.forForecastLanguage("de").getString(rain))
        assertEquals("Lluvia", context.forForecastLanguage("es").getString(rain))
        assertEquals("Rain", context.forForecastLanguage("en").getString(rain))
        assertEquals(context.getString(rain), context.forForecastLanguage(null).getString(rain))
    }
}
