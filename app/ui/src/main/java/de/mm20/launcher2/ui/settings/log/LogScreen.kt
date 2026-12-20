package de.mm20.launcher2.ui.settings.log

import android.os.Process
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavKey
import de.mm20.launcher2.ktx.shareGeneratedFile
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.component.preferences.PreferenceScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import java.io.IOException
import java.util.regex.Pattern

@Serializable
data object LogRoute: NavKey

@Composable
fun LogScreen() {
    var lines by remember { mutableStateOf(emptyList<LogcatLine>()) }
    val listState = rememberLazyListState()

    LaunchedEffect(Unit) {
        val process = try {
            ProcessBuilder("/system/bin/logcat", "-v", "time", "--pid=" + Process.myPid(), "-T", "2000").start()
        } catch (_: IOException) {
            return@LaunchedEffect
        }
        try {
            // Closing the process in the parent unblocks readLine when the screen is dismissed.
            launch(Dispatchers.IO) {
                try {
                    process.inputStream.bufferedReader().use { input ->
                        while (isActive) {
                            val batch = ArrayList<LogcatLine>()
                            do {
                                val line = input.readLine() ?: break
                                batch += parseLogLine(line)
                            } while (batch.size < 64 && input.ready())
                            if (batch.isEmpty()) break
                            withContext(Dispatchers.Main) {
                                lines = appendLogLines(lines, batch)
                            }
                        }
                    }
                } catch (_: IOException) {
                    // Android may close the stream before we leave the log screen.
                }
            }.join()
        } finally {
            process.destroy()
        }
    }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    PreferenceScreen(
        title = stringResource(id = R.string.preference_logs),
        topBarActions = {
            IconButton(onClick = {
                scope.launch {
                    // Share only the lines visible in this session, never a fresh device-wide dump.
                    val snapshot = lines
                    context.shareGeneratedFile("kvaesitso-log.txt", "text/plain") { file ->
                        file.bufferedWriter().use { out ->
                            for (line in snapshot) out.appendLine(line.text)
                        }
                    }
                }
            }) {
                Icon(painterResource(R.drawable.share_24px), contentDescription = null)
            }
        },
        verticalArrangement = Arrangement.spacedBy(2.dp),
        lazyColumnState = listState,
    ) {
        itemsIndexed(lines) { i, it ->
            val xs = MaterialTheme.shapes.extraSmall
            val md = MaterialTheme.shapes.medium
            val shape = xs.copy(
                topStart = if (i == 0) md.topStart else xs.topStart,
                topEnd = if (i == 0) md.topEnd else xs.topEnd,
                bottomStart = if (i == lines.lastIndex) md.bottomStart else xs.bottomStart,
                bottomEnd = if (i == lines.lastIndex) md.bottomEnd else xs.bottomEnd,
            )

            if (it is RawLogcatLine) {
                Text(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface, shape)
                        .padding(16.dp),
                    text = it.text,
                    style = MaterialTheme.typography.bodySmall
                )
            } else if (it is FormattedLogcatLine) {
                val contentColor = when (it.level) {
                    "E" -> MaterialTheme.colorScheme.error
                    "W" -> MaterialTheme.colorScheme.primary
                    "D" -> MaterialTheme.colorScheme.onSurfaceVariant
                    else -> MaterialTheme.colorScheme.onSurface
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface, shape)
                        .padding(16.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            painterResource(
                                when (it.level) {
                                    "E" -> R.drawable.error_20px
                                    "W" -> R.drawable.warning_20px
                                    "D" -> R.drawable.bug_report_20px
                                    else -> R.drawable.info_20px
                                },
                            ),
                            null,
                            tint = contentColor,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            modifier = Modifier.padding(start = 8.dp),
                            text = it.timestamp + " • " + it.tag,
                            style = MaterialTheme.typography.labelSmall,
                            color = contentColor
                        )
                    }
                    Text(
                        modifier = Modifier.padding(top = 8.dp),
                        text = it.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}

private const val MaxLogLines = 2_000
private val logPattern = Pattern.compile(
    """^(\d{2}-\d{2} \d{2}:\d{2}:\d{2}\.\d{3})\s+(\w)/(.+?)\(\s*\d+\): (.*)$"""
)

internal fun parseLogLine(text: String): LogcatLine {
    val match = logPattern.matcher(text)
    if (!match.matches()) return RawLogcatLine(text)
    return FormattedLogcatLine(
        text, match.group(2).orEmpty(), match.group(1).orEmpty(),
        match.group(3).orEmpty(), match.group(4).orEmpty(),
    )
}

internal fun appendLogLines(previous: List<LogcatLine>, batch: List<LogcatLine>): List<LogcatLine> =
    if (batch.size >= MaxLogLines) batch.takeLast(MaxLogLines)
    else previous.takeLast(MaxLogLines - batch.size) + batch

internal sealed interface LogcatLine {
    val text: String
}

internal data class FormattedLogcatLine(
    override val text: String,
    val level: String,
    val timestamp: String,
    val tag: String,
    val message: String,
) : LogcatLine

internal data class RawLogcatLine(override val text: String) : LogcatLine
