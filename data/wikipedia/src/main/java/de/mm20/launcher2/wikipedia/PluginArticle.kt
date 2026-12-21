package de.mm20.launcher2.wikipedia

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.core.net.toUri
import androidx.core.text.htmlEncode
import de.mm20.launcher2.icons.ColorLayer
import de.mm20.launcher2.icons.StaticLauncherIcon
import de.mm20.launcher2.icons.VectorLayer
import de.mm20.launcher2.ktx.tryStartActivity
import de.mm20.launcher2.plugin.PluginRepository
import de.mm20.launcher2.plugin.PluginType
import de.mm20.launcher2.search.Article
import de.mm20.launcher2.search.SavableSearchable
import de.mm20.launcher2.search.SearchableDeserializer
import de.mm20.launcher2.search.SearchableSerializer
import kotlinx.coroutines.flow.first
import org.json.JSONObject

internal data class PluginArticle(
    val authority: String,
    val id: String,
    override val label: String,
    val excerpt: String,
    override val sourceName: String,
    override val sourceUrl: String,
    override val labelOverride: String? = null,
) : Article {
    override val domain = Domain
    override val key = "$Domain://$authority:$id"
    override val text: String get() = excerpt.htmlEncode()
    override val imageUrl: String? = null
    override val canShare = true
    override fun overrideLabel(label: String) = copy(labelOverride = label)

    override fun getPlaceholderIcon(context: Context) = StaticLauncherIcon(
        foregroundLayer = VectorLayer(de.mm20.launcher2.base.R.drawable.article_24px),
        backgroundLayer = ColorLayer(),
    )

    override fun launch(context: Context, options: Bundle?) =
        context.tryStartActivity(Intent(Intent.ACTION_VIEW, sourceUrl.toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), options)

    override fun share(context: Context) {
        val intent = Intent(Intent.ACTION_SEND).setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, "$label\n\n$excerpt\n\n$sourceName")
        context.tryStartActivity(Intent.createChooser(intent, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    override fun getSerializer() = Serializer

    companion object {
        const val Domain = "plugin.article"
    }

    object Serializer : SearchableSerializer {
        override val typePrefix = Domain
        override fun serialize(searchable: SavableSearchable): String {
            val article = searchable as PluginArticle
            return JSONObject().put("authority", article.authority).put("id", article.id).toString()
        }
    }
}

internal class PluginArticleDeserializer(
    private val context: Context,
    private val plugins: PluginRepository,
) : SearchableDeserializer {
    override suspend fun deserialize(serialized: String): Article? {
        val json = JSONObject(serialized)
        val authority = json.getString("authority")
        val plugin = plugins.get(authority).first() ?: return null
        check(plugin.enabled && plugin.type == PluginType.ArticleSearch) { "Article provider unavailable" }
        return ArticlePluginApi(context, authority).get(json.getString("id")).getOrThrow()
    }
}
