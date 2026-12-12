package de.mm20.launcher2.calendar

import android.content.Context
import android.database.ContentObserver
import android.util.Log
import de.mm20.launcher2.calendar.providers.AndroidCalendarProvider
import de.mm20.launcher2.calendar.providers.CalendarList
import de.mm20.launcher2.calendar.providers.CalendarProvider
import de.mm20.launcher2.calendar.providers.PluginCalendarProvider
import de.mm20.launcher2.calendar.providers.TasksCalendarEvent
import de.mm20.launcher2.calendar.providers.TasksCalendarProvider
import de.mm20.launcher2.permissions.PermissionGroup
import de.mm20.launcher2.permissions.PermissionsManager
import de.mm20.launcher2.plugin.PluginRepository
import de.mm20.launcher2.plugin.PluginType
import de.mm20.launcher2.plugin.queryProviders
import de.mm20.launcher2.plugin.selectedProviders
import de.mm20.launcher2.preferences.search.CalendarSearchSettings
import de.mm20.launcher2.search.CalendarEvent
import de.mm20.launcher2.search.SearchableRepository
import de.mm20.launcher2.tasks.TasksApp
import kotlin.time.Duration.Companion.days
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toPersistentList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

interface CalendarRepository : SearchableRepository<CalendarEvent> {
    fun findMany(
        from: Long = System.currentTimeMillis(),
        to: Long = from + 14 * 24 * 60 * 60 * 1000L,
        excludeCalendars: List<String> = emptyList(),
        excludeAllDayEvents: Boolean = false,
        /**
         * Also return open tasks that were due before [from]
         */
        includeOverdueTasks: Boolean = false,
        /**
         * Also return open tasks without a due date
         */
        includeUndatedTasks: Boolean = false,
    ): Flow<ImmutableList<CalendarEvent>>

    fun getCalendars(providerId: String? = null): Flow<List<CalendarList>>

    /**
     * Whether [event] is a task that can be completed (or reopened) from the launcher
     */
    fun canChangeCompletion(event: CalendarEvent): Boolean

    suspend fun setTaskCompleted(event: CalendarEvent, completed: Boolean): TaskChangeResult
}

enum class TaskChangeResult {
    Changed,
    /**
     * The permission to change tasks hasn't been granted
     */
    NoPermission,
    /**
     * The task can't be changed from the launcher, e.g. because the Tasks app is too old
     */
    NotSupported,
    Failed,
}

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
internal class CalendarRepositoryImpl(
    private val context: Context,
    private val permissionsManager: PermissionsManager,
    private val pluginRepository: PluginRepository,
    private val settings: CalendarSearchSettings,
) : CalendarRepository {

    override fun search(query: String, allowNetwork: Boolean): Flow<ImmutableList<CalendarEvent>> {
        if (query.isBlank() || query.length < 2) {
            return flowOf(persistentListOf())
        }

        val hasCalendarPermission = permissionsManager.hasPermission(PermissionGroup.Calendar)
        val hasTasksPermission = permissionsManager.hasPermission(PermissionGroup.Tasks)
        val providerIds = pluginRepository.selectedProviders(
            PluginType.Calendar, settings.providers, "local", "tasks.org"
        )
        val excludedCalendars = settings.excludedCalendars.distinctUntilChanged()

        return combine(
            hasCalendarPermission,
            hasTasksPermission,
            providerIds,
            excludedCalendars,
            tasksChanges(),
        ) { calPerm, taskPerm, providerIds, excludedCalendars, _ ->
            val providers = providerIds.mapNotNull {
                when (it) {
                    "local" -> if (calPerm) AndroidCalendarProvider(context) else null
                    // Open tasks are found whenever they are due, or if they have no due date
                    "tasks.org" -> if (taskPerm) {
                        TasksCalendarProvider(context, includeOverdue = true, includeUndated = true)
                    } else null
                    else -> PluginCalendarProvider(context, it)
                }
            }

            val now = System.currentTimeMillis()
            queryCalendarEvents(
                query = query,
                excludeAllDayEvents = false,
                excludeCalendars = excludedCalendars.toList(),
                providers = providers,
                intervalStart = now,
                intervalEnd = now + 730.days.inWholeMilliseconds,
                allowNetwork = allowNetwork,
            )
        }.flatMapLatest { it }
    }

    override fun findMany(
        from: Long,
        to: Long,
        excludeCalendars: List<String>,
        excludeAllDayEvents: Boolean,
        includeOverdueTasks: Boolean,
        includeUndatedTasks: Boolean,
    ): Flow<ImmutableList<CalendarEvent>> {
        val hasCalendarPermission = permissionsManager.hasPermission(PermissionGroup.Calendar)
        val hasTasksPermission = permissionsManager.hasPermission(PermissionGroup.Tasks)
        val plugins = pluginRepository.findMany(
            type = PluginType.Calendar,
            enabled = true,
        )
        return combine(
            hasCalendarPermission,
            hasTasksPermission,
            plugins,
            tasksChanges(),
        ) { calPerm, taskPerm, plugins, _ ->
            val providers = buildList {
                if (calPerm) add(AndroidCalendarProvider(context))
                if (taskPerm) add(
                    TasksCalendarProvider(
                        context,
                        includeOverdue = includeOverdueTasks,
                        includeUndated = includeUndatedTasks,
                    )
                )
                addAll(
                    plugins.map {
                        PluginCalendarProvider(context, it.authority)
                    }
                )
            }

            queryCalendarEvents(
                query = null,
                intervalStart = from,
                intervalEnd = to,
                excludeAllDayEvents = excludeAllDayEvents,
                excludeCalendars = excludeCalendars,
                providers = providers,
                allowNetwork = false,
            ).debounce(500)
        }.flatMapLatest { it }
    }

    /**
     * Emits once, and again whenever a task changes in the Tasks app. Only versions of Tasks that
     * can change tasks for other apps tell about changes; for older versions, this emits once.
     */
    private fun tasksChanges(): Flow<Unit> {
        return permissionsManager.hasPermission(PermissionGroup.Tasks).flatMapLatest { granted ->
            if (!granted || !TasksApp.hasApi(context)) return@flatMapLatest flowOf(Unit)
            callbackFlow {
                val observer = object : ContentObserver(null) {
                    override fun onChange(selfChange: Boolean) {
                        trySend(Unit)
                    }
                }
                try {
                    context.contentResolver.registerContentObserver(TasksApp.ApiUri, true, observer)
                } catch (e: SecurityException) {
                    Log.e("CalendarRepository", "Couldn't watch the Tasks app for changes", e)
                }
                send(Unit)
                awaitClose { context.contentResolver.unregisterContentObserver(observer) }
            }.conflate()
        }
    }

    override fun canChangeCompletion(event: CalendarEvent): Boolean {
        return event is TasksCalendarEvent
    }

    override suspend fun setTaskCompleted(
        event: CalendarEvent,
        completed: Boolean
    ): TaskChangeResult {
        if (event !is TasksCalendarEvent) return TaskChangeResult.NotSupported
        return withContext(Dispatchers.IO) {
            when {
                !TasksApp.hasApi(context) -> TaskChangeResult.NotSupported
                !permissionsManager.checkPermissionOnce(PermissionGroup.TasksWrite) -> TaskChangeResult.NoPermission
                TasksApp.setCompleted(context, event.id, completed) -> TaskChangeResult.Changed
                else -> TaskChangeResult.Failed
            }
        }
    }

    private fun queryCalendarEvents(
        query: String?,
        intervalStart: Long,
        intervalEnd: Long,
        excludeAllDayEvents: Boolean = false,
        excludeCalendars: List<String> = emptyList(),
        allowNetwork: Boolean = false,
        providers: List<CalendarProvider>,
    ): Flow<ImmutableList<CalendarEvent>> = providers.queryProviders { provider ->
        provider.search(
            query,
            from = intervalStart,
            to = intervalEnd,
            excludedCalendars = excludeCalendars.mapNotNull { key ->
                // Only split the namespace. A provider-local ID can contain colons.
                val prefix = provider.namespace + ":"
                if (key.startsWith(prefix)) key.removePrefix(prefix) else null
            },
            excludeAllDayEvents = excludeAllDayEvents,
            allowNetwork = allowNetwork,
        )
    }.map { it.toPersistentList() }

    override fun getCalendars(providerId: String?): Flow<List<CalendarList>> {
        val hasCalendarPermission = permissionsManager.hasPermission(PermissionGroup.Calendar)
        val hasTaskPermission = permissionsManager.hasPermission(PermissionGroup.Tasks)

        val providers: Flow<List<CalendarProvider>> = if (providerId != null) {
            when (providerId) {
                "local" -> hasCalendarPermission.map {
                    if (it) listOf(
                        AndroidCalendarProvider(
                            context
                        )
                    ) else emptyList()
                }

                "tasks.org" -> hasTaskPermission.map { if (it) listOf(TasksCalendarProvider(context)) else emptyList() }
                else -> pluginRepository.get(providerId).map {
                    if (it?.enabled == true && it.type == PluginType.Calendar) listOf(
                        PluginCalendarProvider(
                            context,
                            providerId
                        )
                    ) else emptyList()
                }
            }
        } else {
            val plugins = pluginRepository.findMany(
                type = PluginType.Calendar,
                enabled = true,
            )
            combine(
                hasCalendarPermission,
                hasTaskPermission,
                plugins
            ) { calPerm, tasksPerm, plugins ->
                buildList {
                    if (calPerm) add(AndroidCalendarProvider(context))
                    if (tasksPerm) add(TasksCalendarProvider(context))
                    addAll(plugins.map { PluginCalendarProvider(context, it.authority) })
                }
            }
        }

        return providers.flatMapLatest { sources ->
            sources.queryProviders { it.getCalendarLists() }
        }
    }
}
