package de.mm20.launcher2.plugin.contracts

object ArticlePluginContract {
    object ArticleColumns : Columns() {
        val Id = column<String>("id")
        val Title = column<String>("title")
        val Excerpt = column<String>("excerpt")
        val Source = column<String>("source")
        val Uri = column<String>("uri")
    }
}
