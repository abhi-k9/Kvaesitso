package de.mm20.launcher2.ui.launcher.widgets.calendar

import androidx.compose.runtime.mutableIntStateOf
import android.content.Context
import android.content.Intent
import android.provider.CalendarContract
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.mm20.launcher2.calendar.CalendarRepository
import de.mm20.launcher2.ktx.tryStartActivity
import de.mm20.launcher2.permissions.PermissionGroup
import de.mm20.launcher2.permissions.PermissionsManager
import de.mm20.launcher2.search.CalendarEvent
import de.mm20.launcher2.searchable.PinnedLevel
import de.mm20.launcher2.searchable.SavableSearchableRepository
import de.mm20.launcher2.searchable.VisibilityLevel
import de.mm20.launcher2.services.favorites.FavoritesService
import de.mm20.launcher2.widgets.CalendarWidget
import de.mm20.launcher2.widgets.CalendarWidgetConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.stateIn
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import java.lang.Integer.min
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.max

class CalendarWidgetVM : ViewModel(), KoinComponent {

    private val calendarRepository: CalendarRepository by inject()
    private val favoritesService: FavoritesService by inject()
    private val searchableRepository: SavableSearchableRepository by inject()

    private val widgetConfig = MutableStateFlow(CalendarWidgetConfig())

    val calendarEvents = mutableStateOf<List<CalendarEvent>>(emptyList())
    val pinnedCalendarEvents =
        favoritesService.getFavorites(
            includeTypes = listOf("calendar", "tasks.org", "plugin.calendar"),
            minPinnedLevel = PinnedLevel.AutomaticallySorted,
        ).stateIn(viewModelScope, SharingStarted.WhileSubscribed(), emptyList())
    val nextEvents = mutableStateOf<List<CalendarEvent>>(emptyList())
    /**
     * Open tasks without a due date, shown on today's page
     */
    val undatedTasks = mutableStateOf<List<CalendarEvent>>(emptyList())
    var availableDates = listOf(LocalDate.now())

    private val permissionsManager: PermissionsManager by inject()
    val hasPermission = permissionsManager.hasPermission(PermissionGroup.Calendar)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), null)

    private var showRunningPastDayEvents = false
    private var showRunningTasks = false
    private var showOverdueTasks = true
    val hiddenPastEvents = mutableIntStateOf(0)
    val hiddenRunningTasks = mutableIntStateOf(0)

    val selectedDate = mutableStateOf(LocalDate.now())

    fun updateWidget(widget: CalendarWidget) {
        widgetConfig.value = widget.config
    }

    private var upcomingEvents: List<CalendarEvent> = emptyList()
        set(value) {
            field = value
            val now = System.currentTimeMillis()
            val dates = value.flatMap {
                val end = it.endTime
                // Overdue tasks and tasks without a due date are shown on today's page
                if (end == null || it.isOverdue(now)) return@flatMap listOf(LocalDate.now())
                val startDate =
                    it.startTime?.let {
                        Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDate()
                    }
                val endDate =
                    Instant.ofEpochMilli(end).atZone(ZoneId.systemDefault()).toLocalDate()
                return@flatMap listOfNotNull(
                    startDate,
                    endDate
                )
            }.union(listOf(LocalDate.now()))
                .distinct()
                .sorted()
            availableDates = dates
            val date = selectedDate.value?.takeIf { dates.contains(it) } ?: LocalDate.now()
            selectDate(date)
        }


    fun nextDay() {
        val dates = availableDates
        val date = selectedDate.value ?: return
        val currentIndex = dates.indexOf(date)
        val index = min(currentIndex + 1, dates.lastIndex)
        selectDate(dates[index])
    }

    fun previousDay() {
        val dates = availableDates
        val date = selectedDate.value ?: return
        val currentIndex = dates.indexOf(date)
        val index = max(currentIndex - 1, 0)
        selectDate(dates[index])
    }

    fun selectDate(date: LocalDate) {
        val dates = availableDates
        showRunningPastDayEvents = false
        showRunningTasks = false
        if (dates.contains(date)) {
            selectedDate.value = date
            updateEvents()
        }
    }

    fun showAllEvents() {
        showRunningPastDayEvents = true
        updateEvents()
    }

    fun showAllTasks() {
        showRunningTasks = true
        updateEvents()
    }

    fun createEvent(context: Context) {
        val intent = Intent(Intent.ACTION_EDIT)
        intent.data = CalendarContract.Events.CONTENT_URI
        val zone = ZoneId.systemDefault()
        val beginTime = selectedDate.value.atTime(12, 0).atZone(zone).toInstant().toEpochMilli()
        val endTime = selectedDate.value.atTime(13, 0).atZone(zone).toInstant().toEpochMilli()
        intent.putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, beginTime)
        intent.putExtra(CalendarContract.EXTRA_EVENT_END_TIME, endTime)
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.tryStartActivity(intent)
    }

    fun openCalendarApp(context: Context) {
        val startMillis = selectedDate.value.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        openCalendarAt(context, startMillis)
    }

    private fun updateEvents() {
        val date = selectedDate.value ?: return
        val now = System.currentTimeMillis()
        // Use the zone instead of the current offset, the selected date may be on the other
        // side of a DST transition
        val zone = ZoneId.systemDefault()
        val dayStart = max(now, date.atStartOfDay(zone).toInstant().toEpochMilli())
        val dayEnd = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val isToday = date == LocalDate.now()
        var events = upcomingEvents.filter {
            val end = it.endTime ?: return@filter false
            if (it.isOverdue(now)) return@filter isToday && showOverdueTasks
            if (it.isTask && it.isCompleted == true) {
                end >= dayStart && end < dayEnd
            } else {
                end >= dayStart && (it.startTime ?: 0L) < dayEnd
            }
        }
        undatedTasks.value = if (isToday) upcomingEvents.filter { it.endTime == null } else emptyList()

        val startOfDay = date.atStartOfDay(zone).toInstant().toEpochMilli()
        val startOfNextDay = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()

        if (!showRunningPastDayEvents) {
            val totalCount = events.size


            events = events.filter {
                ((it.startTime != null && it.startTime!! >= startOfDay) ||
                        (it.endTime ?: 0L) < startOfNextDay) || it.isTask
            }

            val hiddenCount = totalCount - events.size
            hiddenPastEvents.intValue = hiddenCount
        } else {
            hiddenPastEvents.intValue = 0
        }
        if (!showRunningTasks) {
            val totalCount = events.size

            events = events.filter {
                ((it.startTime != null && it.startTime!! >= startOfDay) ||
                        (it.endTime ?: 0L) < startOfNextDay) || !it.isTask
            }

            val hiddenCount = totalCount - events.size
            hiddenRunningTasks.intValue = hiddenCount
        } else {
            hiddenRunningTasks.intValue = 0
        }

        calendarEvents.value = events
        val e = this.upcomingEvents
        if (events.isEmpty() && e.isNotEmpty()) {
            nextEvents.value = listOfNotNull(
                e.filter { it.endTime != null }
                    .sortedBy { if (it.isTask) it.endTime!! else (it.startTime ?: 0L) }
                    .find { now < if (it.isTask) it.endTime!! else (it.startTime ?: 0L) }
            )
        } else {
            nextEvents.value = emptyList()
        }
    }

    suspend fun onActive() {
        selectDate(LocalDate.now())
        widgetConfig.collectLatest { config ->
            showOverdueTasks = config.overdueTasks
            calendarRepository.findMany(
                from = System.currentTimeMillis(),
                to = System.currentTimeMillis() + 14 * 24 * 60 * 60 * 1000L,
                excludeAllDayEvents = !config.allDayEvents,
                excludeCalendars = config.excludedCalendarIds
                    ?: config.legacyExcludedCalendarIds?.map { "local:$it" } ?: emptyList(),
                includeOverdueTasks = config.overdueTasks,
                includeUndatedTasks = config.undatedTasks,
            ).collectLatest { events ->
                searchableRepository.getKeys(
                    includeTypes = listOf("calendar", "tasks.org", "plugin.calendar"),
                    maxVisibility = VisibilityLevel.SearchOnly,
                    limit = 9999,
                ).collectLatest { hidden ->
                    upcomingEvents = events
                        .filter {
                            !hidden.contains(it.key) && !(!config.completedTasks && it.isCompleted == true)
                        }.sortedBy { it.startTime ?: it.endTime ?: Long.MAX_VALUE }
                }
            }

        }
    }

    private fun CalendarEvent.isOverdue(now: Long): Boolean {
        val end = endTime ?: return false
        return isTask && isCompleted != true && end < now
    }

    fun requestCalendarPermission(context: AppCompatActivity) {
        permissionsManager.requestPermission(context, PermissionGroup.Calendar)
    }
}
