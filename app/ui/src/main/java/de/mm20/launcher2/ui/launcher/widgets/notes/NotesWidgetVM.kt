package de.mm20.launcher2.ui.launcher.widgets.notes

import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import android.net.Uri
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import de.mm20.launcher2.crashreporter.CrashReporter
import de.mm20.launcher2.ktx.readTextOrNull
import de.mm20.launcher2.services.widgets.WidgetsService
import de.mm20.launcher2.widgets.NotesWidget
import de.mm20.launcher2.widgets.NotesWidgetConfig
import de.mm20.launcher2.widgets.Widget
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.koin.core.component.KoinComponent
import org.koin.core.component.get

class NotesWidgetVM(
    private val widgetsService: WidgetsService,
) : ViewModel() {
    private val widget = MutableStateFlow<NotesWidget?>(null)

    val noteText = mutableStateOf(TextFieldValue(widget.value?.config?.storedText ?: ""))

    val linkedFileConflict = mutableStateOf(false)
    val linkedFileSavingState = mutableStateOf(LinkedFileSavingState.Saved)
    val linkedFileReadError = mutableStateOf(false)

    val isLastNoteWidget = widgetsService.countWidgets(NotesWidget.Type).map {
        it == 1
    }.shareIn(viewModelScope, SharingStarted.WhileSubscribed(), 1)

    fun updateWidget(context: Context, widget: NotesWidget) {
        val oldId = this.widget.value?.id
        val oldFileUri = this.widget.value?.config?.linkedFile
        this.widget.value = widget
        if (widget.id != oldId || oldFileUri != widget.config.linkedFile) {
            cancelPendingSync()
            val file = widget.config.linkedFile
            linkedFileConflict.value = false
            linkedFileReadError.value = false
            linkedFileSavingState.value = LinkedFileSavingState.Saved
            noteText.value = TextFieldValue(widget.config.storedText)
            if (file != null) reloadLinkedFile(context)
        }
    }

    fun onResume(context: Context) {
        val widget = widget.value ?: return
        if (widget.config.linkedFile != null) {
            reloadLinkedFile(context)
        }
    }

    private var readJob: Job? = null
    private var updateJob: Job? = null

    private fun cancelPendingSync() {
        readJob?.cancel()
        updateJob?.cancel()
    }

    private fun reloadLinkedFile(context: Context) {
        val widget = widget.value ?: return
        val config = widget.config
        val uri = config.linkedFile?.toUri() ?: return
        if (updateJob?.isActive == true || readJob?.isActive == true) return
        readJob = viewModelScope.launch {
            val fileText = try {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readTextOrNull(MaxLinkedNoteLength) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            linkedFileReadError.value = fileText == null
            linkedFileConflict.value = false
            when (noteSyncAction(config, fileText)) {
                NoteSyncAction.ReadError -> {
                    noteText.value = TextFieldValue(config.storedText)
                    if (config.lastSyncSuccessful) storeContent(config.copy(lastSyncSuccessful = false))
                }
                NoteSyncAction.Conflict -> {
                    linkedFileConflict.value = true
                    noteText.value = TextFieldValue(requireNotNull(fileText))
                }
                NoteSyncAction.WriteLocal -> setText(context, TextFieldValue(config.storedText))
                NoteSyncAction.AcceptFile -> {
                    // A read is not an edit. Writing it back can overwrite a later external edit.
                    val synced = config.copy(storedText = requireNotNull(fileText), lastSyncSuccessful = true)
                    if (synced != config) storeContent(synced)
                    else if (noteText.value.text != fileText) noteText.value = TextFieldValue(fileText)
                    linkedFileSavingState.value = LinkedFileSavingState.Saved
                }
            }
        }
    }

    fun setText(context: Context, text: TextFieldValue) {
        readJob?.cancel()
        noteText.value = text
        updateJob?.cancel()
        val widget = widget.value ?: return
        updateJob = viewModelScope.launch {
            delay(1000)
            val file = widget.config.linkedFile
            val success = if (file != null && !linkedFileReadError.value) {
                writeContentToFile(context, file.toUri(), text.text)
            } else false
            val updated = widget.copy(config = widget.config.copy(storedText = text.text, lastSyncSuccessful = success))
            this@NotesWidgetVM.widget.value = updated
            widgetsService.updateWidget(updated)
        }
    }

    fun exportNote(context: Context, uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val text = noteText.value.text
            try {
                val outputStream = context.contentResolver.openOutputStream(uri)
                outputStream?.use {
                    it.write(text.toByteArray())
                }
            } catch (e: Exception) {
                // Catch-all because the content resolver can throw all sorts of exceptions
                CrashReporter.logException(e)
            }
        }
    }

    fun dismissNote() {
        widgetsService.removeWidget(widget.value ?: return)
    }

    private val writeSemaphore = Semaphore(1)
    private suspend fun writeContentToFile(context: Context, uri: Uri, text: String): Boolean {
        return withContext(Dispatchers.IO) {
            // withPermit makes sure that the permit is also released if the write fails,
            // otherwise all subsequent writes would wait forever
            writeSemaphore.withPermit {
                try {
                    val output = checkNotNull(context.contentResolver.openOutputStream(uri, "wt"))
                    output.bufferedWriter().use { it.write(text) }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    linkedFileSavingState.value = LinkedFileSavingState.Error
                    return@withContext false
                }
                linkedFileSavingState.value = LinkedFileSavingState.Saved
                return@withContext true
            }
        }
    }

    fun resolveFileContentConflict(context: Context, strategy: LinkedFileConflictStrategy) {
        val widget = widget.value ?: return
        val linkedFile = widget.config.linkedFile ?: return
        when (strategy) {
            LinkedFileConflictStrategy.KeepLocal -> {
                val text = widget.config.storedText
                updateJob = viewModelScope.launch {
                    val success = writeContentToFile(context, linkedFile.toUri(), text)
                    noteText.value = TextFieldValue(text)
                    if (success) {
                        widgetsService.updateWidget(
                            widget.copy(
                                config = widget.config.copy(
                                    lastSyncSuccessful = true
                                )
                            )
                        )
                    }
                }
            }

            LinkedFileConflictStrategy.KeepFile -> {
                val text = noteText.value.text
                widgetsService.updateWidget(
                    widget.copy(
                        config = widget.config.copy(
                            lastSyncSuccessful = true,
                            storedText = text,
                        )
                    )
                )
            }

            LinkedFileConflictStrategy.Unlink -> {
                noteText.value = TextFieldValue(widget.config.storedText)
                unlinkFile(context)
            }
        }
        linkedFileConflict.value = false
    }

    fun unlinkFile(context: Context) {
        val widget = widget.value ?: return
        val text = if (linkedFileConflict.value) widget.config.storedText else noteText.value.text
        updateWidgetContent(widget.config.copy(storedText = text, linkedFile = null, lastSyncSuccessful = false))
        linkedFileSavingState.value = LinkedFileSavingState.Saved
        linkedFileReadError.value = false
        linkedFileConflict.value = false
        context.releaseNoteFile(widget.config.linkedFile)
    }

    fun dismissWidget(widget: Widget) {
        widgetsService.removeWidget(widget)
    }

    fun linkFile(context: Context, uri: Uri) {
        val widget = widget.value ?: return
        try {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
            if (widget.config.linkedFile == uri.toString()) {
                reloadLinkedFile(context)
                return
            }
            cancelPendingSync()
            context.releaseNoteFile(widget.config.linkedFile)
            widgetsService.updateWidget(
                widget.copy(
                    config = widget.config.copy(
                        storedText = noteText.value.text,
                        linkedFile = uri.toString(),
                        lastSyncSuccessful = false
                    )
                )
            )
        } catch (_: SecurityException) {
            linkedFileReadError.value = true
        }
    }

    fun updateWidgetContent(config: NotesWidgetConfig) {
        cancelPendingSync()
        storeContent(config)
    }

    private fun storeContent(config: NotesWidgetConfig) {
        val updatedWidget = widget.value?.copy(config = config) ?: return
        noteText.value = TextFieldValue(config.storedText)
        widget.value = updatedWidget
        widgetsService.updateWidget(updatedWidget)
    }


    companion object : KoinComponent {
        // The widget config is serialized into a single database row.
        private const val MaxLinkedNoteLength = 256 * 1024

        val Factory = viewModelFactory {
            initializer {
                NotesWidgetVM(get())
            }
        }
    }
}

enum class LinkedFileConflictStrategy {
    KeepLocal,
    KeepFile,
    Unlink,
}

enum class LinkedFileSavingState {
    Saved,
    Saving,
    Error,
}

internal enum class NoteSyncAction { ReadError, Conflict, WriteLocal, AcceptFile }

internal fun noteSyncAction(config: NotesWidgetConfig, fileText: String?): NoteSyncAction = when {
    fileText == null -> NoteSyncAction.ReadError
    config.lastSyncSuccessful || fileText == config.storedText || config.storedText.isEmpty() ->
        NoteSyncAction.AcceptFile
    fileText.isEmpty() -> NoteSyncAction.WriteLocal
    else -> NoteSyncAction.Conflict
}

internal fun Context.releaseNoteFile(file: String?) {
    if (file == null) return
    try {
        contentResolver.releasePersistableUriPermission(
            file.toUri(),
            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
        )
    } catch (_: SecurityException) {
        // The provider may already have revoked this grant.
    }
}
