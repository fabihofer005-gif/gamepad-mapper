package io.github.sds100.keymapper.base.padmapper

import android.content.Context
import android.os.SystemClock
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Standby beim Laden: Hängt das Handy am Kabel und wird nichts gedrückt, kommt nach einer
 * Weile eine große Uhr mit Akkustand – dahinter laufen die Titelbilder deiner Spiele als Diashow.
 */
object Standby {
    /** Zeitpunkt der letzten Eingabe (Taste, Stick, Berührung) */
    @Volatile
    var lastInput = SystemClock.uptimeMillis()

    fun touch() {
        lastInput = SystemClock.uptimeMillis()
    }

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences("library", Context.MODE_PRIVATE)

    fun enabled(ctx: Context) = prefs(ctx).getBoolean("standby", true)

    /** Minuten ohne Eingabe bis zum Standby */
    fun minutes(ctx: Context) = prefs(ctx).getInt("standbyMin", 2)

    fun set(ctx: Context, on: Boolean, min: Int) {
        prefs(ctx).edit().putBoolean("standby", on).putInt("standbyMin", min).apply()
    }

    val STEPS = listOf(1, 2, 5, 10)
}

@Composable
fun StandbyScreen(pkgs: List<String>, onWake: () -> Unit) {
    val ctx = LocalContext.current
    // Titelbilder der eigenen Spiele laden
    LaunchedEffect(pkgs) { pkgs.forEach { HeroArt.load(ctx, it) } }
    val heroes = pkgs.mapNotNull { HeroArt.images[it] }
    var idx by remember { mutableIntStateOf(0) }
    LaunchedEffect(heroes.size) {
        while (true) {
            delay(9000)
            if (heroes.size > 1) idx = (idx + 1) % heroes.size
        }
    }
    var now by remember { mutableStateOf(Date()) }
    var bat by remember { mutableStateOf(DeviceStatus.battery(ctx)) }
    // Uhr wandert langsam (schont OLED-Bildschirme)
    var shift by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            now = Date()
            bat = DeviceStatus.battery(ctx)
            delay(15_000)
            shift = (shift + 1) % 8
        }
    }
    val inf = rememberInfiniteTransition(label = "standby")
    val zoom by inf.animateFloat(1f, 1.1f, infiniteRepeatable(tween(18000, easing = LinearEasing), RepeatMode.Reverse), label = "kb")
    val glow by inf.animateFloat(0.55f, 1f, infiniteRepeatable(tween(2200), RepeatMode.Reverse), label = "glow")
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onWake),
    ) {
        Crossfade(targetState = heroes.getOrNull(idx), animationSpec = tween(2500), label = "slides") { img ->
            if (img != null) {
                Image(
                    img,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = zoom
                            scaleY = zoom
                            alpha = 0.45f
                        },
                )
            }
        }
        Box(
            Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.2f), Color.Black.copy(alpha = 0.75f)))),
        )
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val dx = listOf(0, 18, 36, 18, 0, -18, -36, -18)[shift]
            val dy = listOf(0, -10, 0, 10, 0, -10, 0, 10)[shift]
            val big = if (maxHeight < 500.dp) 86.sp else 128.sp
            Column(
                Modifier
                    .align(Alignment.BottomStart)
                    .offset(x = (48 + dx).dp, y = (-56 + dy).dp),
            ) {
                Text(
                    SimpleDateFormat("HH:mm", Locale.getDefault()).format(now),
                    color = Color.White,
                    fontSize = big,
                    fontWeight = FontWeight.ExtraLight,
                )
                Text(
                    SimpleDateFormat(if (Lang.en) "EEEE, MMMM d" else "EEEE, d. MMMM", if (Lang.en) Locale.ENGLISH else Locale.GERMAN).format(now),
                    color = Color.White.copy(alpha = 0.75f),
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Light,
                )
                Spacer(Modifier.height(18.dp))
                bat?.let { b ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.BatteryChargingFull,
                            contentDescription = null,
                            tint = Color(0xFF7CE0B0).copy(alpha = glow),
                            modifier = Modifier
                                .size(24.dp)
                                .graphicsLayer { rotationZ = 90f },
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "${b.percent} %" + if (b.charging) tr("  ·  lädt", "  ·  charging") else "",
                            color = Color.White.copy(alpha = 0.85f),
                            fontSize = 17.sp,
                        )
                    }
                }
            }
            Text(
                tr("Beliebige Taste drücken", "Press any button"),
                color = Color.White.copy(alpha = 0.35f * glow),
                fontSize = 13.sp,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = (-40).dp, y = (-40).dp),
            )
        }
    }
}
