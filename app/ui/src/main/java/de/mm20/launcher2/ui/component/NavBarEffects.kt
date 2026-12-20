package de.mm20.launcher2.ui.component

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun NavBarEffects(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    var intensity by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()

    DisposableEffect(context) {
        var pendingUpdate: Job? = null

        suspend fun update(intent: Intent?, retryOnZeroCurrent: Boolean = false) {
            if (intent == null) return
            val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, -1) != 0
            val charging = plugged &&
                    (status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL)
            if (charging) {
                val bm = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
                val current = bm.getLongProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
                if (current <= 0) {
                    intensity = 5
                    //Workaround for delayed current updates
                    if (retryOnZeroCurrent) {
                        delay(1000)
                        update(intent)
                    }
                    return
                }
                // Limit the visual density even when a battery driver reports an outlier.
                intensity = (current / 100000f).roundToInt().coerceIn(1, 100)
            } else {
                intensity = 0
            }
        }

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                // A disconnect supersedes a delayed current reading from the previous broadcast.
                pendingUpdate?.cancel()
                pendingUpdate = scope.launch {
                    update(intent, true)
                }
            }
        }

        val intentFilter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)

        val intent = context.registerReceiver(receiver, intentFilter)
        pendingUpdate = scope.launch {
            update(intent, true)
        }

        onDispose {
            pendingUpdate?.cancel()
            context.unregisterReceiver(receiver)
        }
    }

    val density = LocalDensity.current.density
    val bubbles = remember(intensity, density) { Array(intensity) { Bubble() } }
    var frame by remember { mutableIntStateOf(0) }
    LaunchedEffect(bubbles) {
        if (bubbles.isEmpty()) return@LaunchedEffect
        while (isActive) {
            withInfiniteAnimationFrameMillis {
                for (bubble in bubbles) {
                    if (bubble.lifetime <= 0) {
                        bubble.posX = (Math.random() * 48 - 24).toFloat() * density
                        bubble.posY = 0f
                        bubble.deltaX = (Math.random() - 0.5).toFloat() * density
                        bubble.deltaY = Math.random().toFloat() * 3f * density
                        bubble.radius = (Math.random() * 2 + 2).toFloat() * density
                        bubble.lifetime = (Math.random() * 80 + 40).toInt()
                    } else {
                        bubble.posX += bubble.deltaX
                        bubble.posY += bubble.deltaY
                        bubble.lifetime--
                    }
                }
                frame++
            }
        }
    }

    Canvas(modifier = modifier) {
        // The frame read invalidates the draw phase. Particle storage lives for the animation.
        frame
        for (bubble in bubbles) {
            val x = size.width / 2 + bubble.posX
            val y = size.height - bubble.posY
            drawCircle(
                color = Color.White,
                radius = bubble.radius,
                alpha = bubble.lifetime / 255f,
                center = Offset(x, y)
            )
        }
    }
}

private class Bubble(
    var posX: Float = 0f,
    var posY: Float = 0f,
    var deltaX: Float = 0f,
    var deltaY: Float = 0f,
    var radius: Float = 0f,
    var lifetime: Int = 0,
)
