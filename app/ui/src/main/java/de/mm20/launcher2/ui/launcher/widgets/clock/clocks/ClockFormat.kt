package de.mm20.launcher2.ui.launcher.widgets.clock.clocks

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import java.text.SimpleDateFormat
import java.util.TimeZone

/** Keep mutable formatters local to a clock, and refresh them when travelling or changing language. */
@Composable
internal fun rememberClockFormat(pattern: String): SimpleDateFormat {
    val locale = LocalConfiguration.current.locales[0]
    val zone = TimeZone.getDefault()
    return remember(pattern, locale, zone) {
        SimpleDateFormat(pattern, locale).apply { timeZone = zone }
    }
}
