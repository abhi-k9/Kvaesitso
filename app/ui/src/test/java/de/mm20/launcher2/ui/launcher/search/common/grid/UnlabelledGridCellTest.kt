package de.mm20.launcher2.ui.launcher.search.common.grid

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class UnlabelledGridCellTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun narrowColumnsReserveThePaddedIconHeightAndWideCellsStaySquare() {
        compose.setContent {
            Column {
                Box(Modifier.width(44.dp).testTag("narrow").unlabelledGridCell(64.dp))
                Box(Modifier.width(96.dp).testTag("wide").unlabelledGridCell(64.dp))
            }
        }
        compose.onNodeWithTag("narrow").assertWidthIsEqualTo(44.dp).assertHeightIsEqualTo(72.dp)
        compose.onNodeWithTag("wide").assertWidthIsEqualTo(96.dp).assertHeightIsEqualTo(96.dp)
    }
}
