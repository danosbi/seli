package tech.bagaly.seli.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.Instant
import java.time.temporal.ChronoUnit

/**
 * L'heure courante d'un écran : relue chaque minute et à chaque retour au premier plan, et tout de suite quand l'heure,
 * la date ou le fuseau de la montre changent. Pour tout écran qui dépend du jour : laissé ouvert la nuit, « 7 jours »
 * gardait la veille comme « Aujourd'hui », et la question de la veille disait encore « demain » (revue du 11/12).
 */
@Composable
fun rememberNow(clock: () -> Instant = Instant::now): State<Instant> {
    val context = LocalContext.current
    val now = remember { mutableStateOf(clock()) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        // Seulement quand l'écran est visible (s'arrête si la montre revient au cadran).
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            now.value = clock()
            while (true) {
                val next = clock().truncatedTo(ChronoUnit.MINUTES).plusSeconds(60)
                delay(Duration.between(clock(), next).toMillis().coerceAtLeast(1_000))
                now.value = clock()
            }
        }
    }
    // Heure ou fuseau changés pendant que l'écran est ouvert (arrivée d'un voyage) : sans attendre la minute suivante
    // (essai du 01/12 sur emulator-5554).
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, intent: Intent?) {
                tech.bagaly.seli.DeviceZone.apply(intent)
                now.value = clock()
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
            addAction(Intent.ACTION_DATE_CHANGED)
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { context.unregisterReceiver(receiver) }
    }
    return now
}
