package de.mm20.launcher2.ui.settings.colorscheme

import android.content.Context
import de.mm20.launcher2.ktx.shareGeneratedFile
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.mm20.launcher2.preferences.ui.UiSettings
import de.mm20.launcher2.themes.ThemeRepository
import de.mm20.launcher2.themes.colors.Colors
import de.mm20.launcher2.themes.toLegacyJson
import de.mm20.launcher2.ui.R
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import java.util.UUID

class ColorSchemesSettingsScreenVM : ViewModel(), KoinComponent {

    private val themeRepository: ThemeRepository by inject()
    private val uiSettings: UiSettings by inject()

    val selectedColors = uiSettings.colorsId
    val colors: Flow<List<Colors>> = themeRepository.colors.getAll()

    fun getTheme(id: UUID): Flow<Colors?> {
        return themeRepository.colors.get(id)
    }

    fun updateTheme(colors: Colors) {
        themeRepository.colors.update(colors)
    }

    fun selectTheme(colors: Colors) {
        uiSettings.setColorsId(colors.id)
    }

    fun duplicate(colors: Colors) {
        themeRepository.colors.create(colors.copy(id = UUID.randomUUID()))
    }

    fun delete(colors: Colors) {
        themeRepository.colors.delete(colors)
    }

    fun exportTheme(context: Context, colors: Colors) {
        viewModelScope.launch {
            context.shareGeneratedFile("${colors.name}.kvtheme", "application/json") {
                it.writeText(colors.toLegacyJson())
            }
        }
    }

    fun createNew(context: Context): UUID {
        val uuid = UUID.randomUUID()
        themeRepository.colors.create(
            Colors(
                id = uuid,
                name = context.getString(R.string.new_theme_name)
            )
        )
        return uuid
    }
}