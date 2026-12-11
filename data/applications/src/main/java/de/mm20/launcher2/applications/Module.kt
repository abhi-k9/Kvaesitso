package de.mm20.launcher2.applications

import de.mm20.launcher2.preferences.ui.SearchUiSettings
import de.mm20.launcher2.search.SearchableDeserializer
import de.mm20.launcher2.search.Application
import de.mm20.launcher2.search.SearchableRepository
import org.koin.android.ext.koin.androidContext
import org.koin.core.qualifier.named
import org.koin.dsl.module

/**
 * Search resolves the repository by result type. Restoring a pinned app resolves its
 * deserializer by the domain stored in Room. Both paths reuse the installed-app snapshot.
 */
val applicationsModule = module {
    factory<SearchableRepository<Application>>(named<Application>()) { get<AppRepository>() }
    single<AppRepository> {
        AppRepositoryImpl(androidContext(), get(), get(), get(), get<SearchUiSettings>().keyboardLayout)
    }
    factory<SearchableDeserializer>(named(LauncherApp.Domain)) { LauncherAppDeserializer(androidContext(), get(), get()) }
}
