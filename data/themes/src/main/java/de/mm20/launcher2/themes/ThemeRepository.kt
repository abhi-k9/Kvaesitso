package de.mm20.launcher2.themes

import androidx.room3.withWriteTransaction
import android.content.Context
import de.mm20.launcher2.backup.Backupable
import de.mm20.launcher2.database.AppDatabase
import de.mm20.launcher2.database.entities.ColorsEntity
import de.mm20.launcher2.database.entities.ShapesEntity
import de.mm20.launcher2.database.entities.TransparenciesEntity
import de.mm20.launcher2.database.entities.TypographyEntity
import de.mm20.launcher2.serialization.Json
import de.mm20.launcher2.themes.colors.ColorsRepository
import de.mm20.launcher2.themes.shapes.ShapesRepository
import de.mm20.launcher2.themes.transparencies.TransparenciesRepository
import de.mm20.launcher2.themes.typography.FontManager
import de.mm20.launcher2.themes.typography.TypographyRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Stores the four independently selectable parts of a theme. Backups include imported font
 * files along with the typography definitions that refer to them.
 */
class ThemeRepository(
    private val context: Context,
    private val database: AppDatabase,
) : Backupable {
    val colors = ColorsRepository(context, database)
    val shapes = ShapesRepository(context, database)
    val transparencies = TransparenciesRepository(context, database)
    val typographies = TypographyRepository(context, database)


    override suspend fun backup(toDir: File) = withContext(Dispatchers.IO) {
        val dao = database.themeDao()

        val colors = dao.getAllColors().first()
        val colorsFile = File(toDir, "colors.0000")
        colorsFile.bufferedWriter().use {
            it.write(Json.Lenient.encodeToString(colors))
        }

        val shapes = dao.getAllShapes().first()
        val shapesFile = File(toDir, "shapes.0000")
        shapesFile.bufferedWriter().use {
            it.write(Json.Lenient.encodeToString(shapes))
        }

        val transparencies = dao.getAllTransparencies().first()
        val transparenciesFile = File(toDir, "transparencies.0000")
        transparenciesFile.bufferedWriter().use {
            it.write(Json.Lenient.encodeToString(transparencies))
        }

        val typographies = dao.getAllTypographies().first()
        val typographiesFile = File(toDir, "typographies.0000")
        typographiesFile.bufferedWriter().use {
            it.write(Json.Lenient.encodeToString(typographies))
        }

        // Imported fonts, which the typographies can use
        val fontsDir = File(context.filesDir, FontManager.CustomFontsDir)
        for (font in fontsDir.listFiles().orEmpty()) {
            if (!font.isFile) continue
            font.copyTo(File(toDir, "$FontFilePrefix${font.name}"), overwrite = true)
        }
    }

    override suspend fun restore(fromDir: File) = withContext(Dispatchers.IO) {
        // Imported fonts are added to the ones that are there. Older backups don't have any.
        val fontsDir = File(context.filesDir, FontManager.CustomFontsDir)
        val fontFiles = fromDir.listFiles { _, name -> name.startsWith(FontFilePrefix) }.orEmpty()
        for (file in fontFiles) {
            val name = file.name.removePrefix(FontFilePrefix)
            if (name != File(name).name ||
                name.substringAfterLast('.', "").lowercase() !in FontManager.FontExtensions
            ) continue
            fontsDir.mkdirs()
            file.copyTo(File(fontsDir, name), overwrite = true)
        }

        // Each theme collection is optional in older archives. Preserve any absent collection.
        val dao = database.themeDao()
        val files = checkNotNull(fromDir.listFiles()).sortedBy { it.name }
        database.withWriteTransaction {
            val colors = files.filter { it.name.startsWith("colors.") }
            if (colors.isNotEmpty()) {
                dao.deleteAllColors()
                for (page in colors) {
                    dao.insertAllColors(Json.Lenient.decodeFromString<List<ColorsEntity>>(page.readText()))
                }
            }
            val shapes = files.filter { it.name.startsWith("shapes.") }
            if (shapes.isNotEmpty()) {
                dao.deleteAllShapes()
                for (page in shapes) {
                    dao.insertAllShapes(Json.Lenient.decodeFromString<List<ShapesEntity>>(page.readText()))
                }
            }
            val transparencies = files.filter { it.name.startsWith("transparencies.") }
            if (transparencies.isNotEmpty()) {
                dao.deleteAllTransparencies()
                for (page in transparencies) {
                    dao.insertAllTransparencies(Json.Lenient.decodeFromString<List<TransparenciesEntity>>(page.readText()))
                }
            }
            val typographies = files.filter { it.name.startsWith("typographies.") }
            if (typographies.isNotEmpty()) {
                dao.deleteAllTypographies()
                for (page in typographies) {
                    dao.insertAllTypographies(Json.Lenient.decodeFromString<List<TypographyEntity>>(page.readText()))
                }
            }
        }
    }

    companion object {
        private const val FontFilePrefix = "font."
    }
}
