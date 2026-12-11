package de.mm20.launcher2.wikipedia

import de.mm20.launcher2.plugin.PluginRepository
import de.mm20.launcher2.plugin.PluginType
import de.mm20.launcher2.preferences.search.WikipediaSearchSettings
import de.mm20.launcher2.search.Article
import de.mm20.launcher2.search.SearchableDeserializer
import de.mm20.launcher2.search.SearchableRepository
import org.koin.android.ext.koin.androidContext
import org.koin.core.qualifier.named
import org.koin.dsl.module

val wikipediaModule = module {
    single<SearchableRepository<Article>>(named<Article>()) {
        val context = androidContext()
        val settings = get<WikipediaSearchSettings>()
        ArticleRepository(
            WikipediaRepository(context, settings),
            get<PluginRepository>().findMany(type = PluginType.ArticleSearch, enabled = true),
            settings.enabledPlugins,
        ) { authority, query, network -> ArticlePluginApi(context, authority).search(query, network) }
    }
    factory<SearchableDeserializer>(named(PluginArticle.Domain)) { PluginArticleDeserializer(androidContext(), get()) }
    factory<SearchableDeserializer>(named(Wikipedia.Domain)) { WikipediaDeserializer(androidContext()) }
}