package de.mm20.launcher2.ui.settings.backup

import android.net.Uri
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.mm20.launcher2.backup.BackupManager
import de.mm20.launcher2.backup.BackupResult
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

class CreateBackupSheetVM : ViewModel(), KoinComponent {

    private val backupManager: BackupManager by inject()

    val state = mutableStateOf(CreateBackupState.Ready)

    fun reset() {
        state.value = CreateBackupState.Ready
    }

    fun createBackup(uri: Uri) {
        viewModelScope.launch {
            state.value = CreateBackupState.BackingUp
            state.value = when (backupManager.backup(uri)) {
                BackupResult.Complete -> CreateBackupState.BackedUp
                BackupResult.Partial -> CreateBackupState.Partial
                BackupResult.Failed -> CreateBackupState.Failed
            }
        }
    }
}

enum class CreateBackupState {
    Ready,
    BackingUp,
    Partial,
    BackedUp,
    Failed,
}