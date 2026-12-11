package de.mm20.launcher2.data

import de.mm20.launcher2.ktx.isAtLeastApiLevel
import de.mm20.launcher2.search.StringNormalizer
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.module

/**
 * Choose the normalizer available on this Android version. Search caches normalized labels by
 * normalizer ID, so a change to the normalization rules also needs a distinct ID.
 */
val i18nDataModule = module {
    single<StringNormalizer> {
        if (isAtLeastApiLevel(29)) IcuStringNormalizer(androidContext(), get())
        else CompatStringNormalizer()
    }
}