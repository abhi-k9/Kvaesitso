package de.mm20.launcher2.badges.providers

import android.content.Context
import de.mm20.launcher2.ktx.getDrawableOrNull
import de.mm20.launcher2.badges.Badge
import de.mm20.launcher2.badges.BadgeIcon
import de.mm20.launcher2.badges.MutableBadge
import de.mm20.launcher2.search.File
import de.mm20.launcher2.search.Searchable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

class CloudBadgeProvider(
    private val context: Context
) : BadgeProvider {
    override fun getBadge(searchable: Searchable): Flow<Badge?> {
        val iconResId = (searchable as? File)?.providerIconRes ?: return flowOf(null)
        val icon = context.resources.getDrawableOrNull(iconResId, context.theme) ?: return flowOf(null)
        return flowOf(MutableBadge(icon = BadgeIcon(icon)))
    }
}
