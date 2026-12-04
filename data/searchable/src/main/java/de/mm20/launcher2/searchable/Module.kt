package de.mm20.launcher2.searchable

import de.mm20.launcher2.backup.Backupable
import de.mm20.launcher2.profiles.Profile
import de.mm20.launcher2.profiles.ProfileManager
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import org.koin.android.ext.koin.androidContext
import org.koin.core.qualifier.named
import org.koin.dsl.module

val searchableModule = module {
    factory<SavableSearchableRepository> {
        val privateSpace = get<ProfileManager>().profileStates
            .map { it[Profile.Type.Private]?.locked }
            .distinctUntilChanged()
        SavableSearchableRepositoryImpl(get(), get(), privateSpace)
    }
    factory<Backupable>(named<SavableSearchableRepository>()) { get<SavableSearchableRepository>() }
    single<LearnedSearchRepository> { LearnedSearchRepositoryImpl(androidContext(), get(), get()) }
}