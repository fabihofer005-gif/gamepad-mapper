package io.github.sds100.keymapper.base.padmapper

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Build
import android.provider.Settings
import android.view.KeyEvent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BrightnessMedium
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.MusicOff
import androidx.compose.material.icons.rounded.Photo
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date
import kotlin.math.max
import kotlin.math.roundToInt

// =====================================================================
//  1) Großes Spielbild im Hintergrund (PS5)
// =====================================================================

@Composable
fun HeroBackdrop(pkg: String?, base: Color) {
    val ctx = LocalContext.current
    LaunchedEffect(pkg, GameUpdates.data.value) { if (pkg != null) HeroArt.load(ctx, pkg) }
    val img = pkg?.let { HeroArt.images[it] }
    // langsamer Zoom wie auf der PS5
    val inf = rememberInfiniteTransition(label = "hero")
    val zoom by inf.animateFloat(1f, 1.07f, infiniteRepeatable(tween(24000, easing = LinearEasing), RepeatMode.Reverse), label = "heroZoom")
    Crossfade(targetState = img, animationSpec = tween(900), label = "heroFade") { bmp ->
        if (bmp == null) return@Crossfade
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
            // Hoch oder quadratisch (Fold offen, Handy hochkant): Bild nur oben im Seitenverhältnis des Titelbilds,
            // sonst würde es extrem hineingezoomt
            val screen = androidx.compose.ui.platform.LocalConfiguration.current
            val tall = screen.screenHeightDp > screen.screenWidthDp * 0.7f
            val imgH = if (tall) maxHeight * 0.6f else maxHeight
            // Das Bild ist halb durchsichtig: deckende Fläche dahinter, damit Wellen, Punkte oder Neon nicht durchscheinen
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(imgH)
                    .background(
                        if (tall) Brush.verticalGradient(0f to base, 0.8f to base, 1f to base.copy(alpha = 0f)) else Brush.verticalGradient(listOf(base, base)),
                    ),
            )
            Image(
                bmp,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alignment = if (tall) Alignment.Center else Alignment.TopEnd,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(imgH)
                    .graphicsLayer {
                        scaleX = zoom
                        scaleY = zoom
                        alpha = 0.62f
                        compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen
                    }
                    // unten weich ausblenden, damit es in den Hintergrund übergeht
                    .drawWithContent {
                        drawContent()
                        if (tall) {
                            drawRect(
                                Brush.verticalGradient(listOf(Color.Black, Color.Black, Color.Transparent), startY = size.height * 0.45f, endY = size.height),
                                blendMode = androidx.compose.ui.graphics.BlendMode.DstIn,
                            )
                        }
                    },
            )
            // abdunkeln: links und unten, damit Kacheln und Text gut lesbar bleiben
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Brush.horizontalGradient(listOf(Color.Black.copy(alpha = 0.78f), Color.Black.copy(alpha = 0.25f), Color.Transparent))),
            )
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.35f), Color.Transparent, Color.Black.copy(alpha = 0.85f)))),
            )
        }
    }
}

// =====================================================================
//  2) Trophäen: Popup und Liste
// =====================================================================

@Composable
fun TrophyIcon(tier: Trophies.Tier, unlocked: Boolean, size: Int = 44) {
    Box(
        Modifier
            .size(size.dp)
            .clip(CircleShape)
            .background(
                if (unlocked) {
                    Brush.radialGradient(listOf(Color.White.copy(alpha = 0.9f), tier.color, tier.color.copy(alpha = 0.7f)))
                } else {
                    Brush.radialGradient(listOf(Color.White.copy(alpha = 0.12f), Color.White.copy(alpha = 0.06f)))
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Rounded.EmojiEvents,
            contentDescription = null,
            tint = if (unlocked) Color(0xCC1A1A1A) else Color.White.copy(alpha = 0.3f),
            modifier = Modifier.size((size * 0.55f).dp),
        )
    }
}

/** Popup oben rechts, wenn in PadDeck eine Trophäe freigeschaltet wird */
@Composable
fun BoxScope.TrophyToast() {
    val d = Trophies.popup.value
    LaunchedEffect(d) {
        if (d != null) {
            SoundFx.unlock()
            Haptics.bump()
            delay(4500)
            Trophies.popup.value = null
        }
    }
    AnimatedVisibility(
        visible = d != null,
        enter = fadeIn(tween(300)) + slideInVertically(tween(350)) { -it },
        exit = fadeOut(tween(300)) + slideOutVertically(tween(300)) { -it },
        modifier = Modifier
            .align(Alignment.TopEnd)
            .padding(top = 20.dp, end = 24.dp),
    ) {
        val t = d ?: Trophies.PLATIN
        Row(
            Modifier
                .clip(RoundedCornerShape(18.dp))
                .background(Color(0xF01C1F26))
                .border(1.dp, Color.White.copy(alpha = 0.3f), RoundedCornerShape(18.dp))
                .padding(start = 12.dp, end = 20.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TrophyIcon(t.tier, true, 40)
            Spacer(Modifier.width(12.dp))
            Column {
                Text(tr("Trophäe freigeschaltet · ", "Trophy unlocked · ") + tr(t.tier.de, t.tier.en), color = Color.White.copy(alpha = 0.6f), fontSize = 11.sp)
                Text(t.title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

class ScrollNav {
    var sel by mutableIntStateOf(0)
}

@Composable
fun TrophyList(nav: ScrollNav, accent: Color, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val unlocked = remember { Trophies.unlocked(ctx) }
    val stats = remember { Trophies.stats(ctx) }
    val all = remember { Trophies.all().sortedWith(compareBy({ it.id !in unlocked }, { -(unlocked[it.id] ?: 0L) })) }
    val ls = rememberLazyListState()
    LaunchedEffect(nav.sel) {
        try {
            ls.animateScrollToItem(max(0, nav.sel + 1 - 2))
        } catch (_: Exception) {
        }
    }
    Overlay(onClose) {
        Column(
            Modifier
                .widthIn(max = 760.dp)
                .fillMaxHeight(0.9f)
                .clip(RoundedCornerShape(28.dp))
                .background(Color(0xF4171A20))
                .padding(26.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TrophyIcon(Trophies.Tier.GOLD, true, 48)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(tr("Trophäen", "Trophies"), color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
                    Text("${unlocked.size} / ${all.size} · ${(unlocked.size * 100f / all.size).roundToInt()} %", color = Color.White.copy(alpha = 0.6f), fontSize = 14.sp)
                }
                for (tier in Trophies.Tier.entries) {
                    val n = all.count { it.tier == tier && it.id in unlocked }
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 12.dp)) {
                        TrophyIcon(tier, true, 22)
                        Spacer(Modifier.width(4.dp))
                        Text("$n", color = Color.White, fontSize = 14.sp)
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            LazyColumn(state = ls, verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                itemsIndexed(all) { i, t ->
                    val got = unlocked[t.id]
                    val p = if (got != null) 1f else if (t === Trophies.PLATIN) 0f else t.progress(stats)
                    val sel = i == nav.sel
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color.White.copy(alpha = if (sel) 0.14f else 0.05f))
                            .border(if (sel) 2.dp else 0.dp, if (sel) accent else Color.Transparent, RoundedCornerShape(16.dp))
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TrophyIcon(t.tier, got != null)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(t.title, color = if (got != null) Color.White else Color.White.copy(alpha = 0.75f), fontSize = 16.sp, fontWeight = FontWeight.Medium)
                            Text(t.desc, color = Color.White.copy(alpha = 0.55f), fontSize = 13.sp)
                            if (got == null && p > 0f) {
                                Spacer(Modifier.height(6.dp))
                                Box(
                                    Modifier
                                        .fillMaxWidth(0.6f)
                                        .height(5.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(Color.White.copy(alpha = 0.12f)),
                                ) {
                                    Box(
                                        Modifier
                                            .fillMaxWidth(p)
                                            .fillMaxHeight()
                                            .background(accent),
                                    )
                                }
                            }
                        }
                        Text(
                            if (got != null) DateFormat.getDateInstance(DateFormat.SHORT).format(Date(got)) else "${(p * 100).roundToInt()} %",
                            color = if (got != null) t.tier.color else Color.White.copy(alpha = 0.45f),
                            fontSize = 13.sp,
                        )
                    }
                }
            }
            Hint(trk("▲▼ blättern   B schließen", "▲▼ scroll   B close"))
        }
    }
}

// =====================================================================
//  3) Kontrollzentrum (Home-Taste im Menü)
// =====================================================================

class CcNav {
    var sel by mutableIntStateOf(0)
}

const val CC_VOLUME = 0
const val CC_BRIGHT = 1
const val CC_MUSIC = 2
const val CC_WIFI = 3
const val CC_BT = 4
const val CC_MEDIA = 5
const val CC_TROPHY = 6
const val CC_POWER = 7
const val CC_DISCORD = 8

/** Tasten im Kontrollzentrum; Rückgabe: Aktion für PadHome (Medien/Trophäen öffnen, schließen) */
object ControlCenter {
    const val NONE = 0
    const val CLOSE = 1
    const val OPEN_MEDIA = 2
    const val OPEN_TROPHIES = 3

    /** Helligkeit 10..100 % in PadDeck (und im Spiel); -1 = automatisch */
    var bright by mutableIntStateOf(-1)

    fun onKey(ctx: Context, nav: CcNav, code: Int): Int {
        when (code) {
            KeyEvent.KEYCODE_DPAD_LEFT -> if (nav.sel > 0) {
                nav.sel--
                SoundFx.move()
            } else {
                Haptics.bump()
            }
            KeyEvent.KEYCODE_DPAD_RIGHT -> if (nav.sel < (if (Discord.installed(ctx)) CC_DISCORD else CC_POWER)) {
                nav.sel++
                SoundFx.move()
            } else {
                Haptics.bump()
            }
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN -> {
                val d = if (code == KeyEvent.KEYCODE_DPAD_UP) 1 else -1
                when (nav.sel) {
                    CC_VOLUME -> stepVolume(ctx, d)
                    CC_BRIGHT -> stepBright(ctx, d)
                }
            }
            KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                SoundFx.confirm()
                return activate(ctx, nav.sel)
            }
            // Laufende Musik (Leiste oben im Kontrollzentrum)
            KeyEvent.KEYCODE_BUTTON_Y -> if (Music.track != null) Music.toggle()
            KeyEvent.KEYCODE_BUTTON_L1 -> Music.skip(-1)
            KeyEvent.KEYCODE_BUTTON_R1 -> Music.skip(1)
            KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BUTTON_MODE -> {
                SoundFx.back()
                return CLOSE
            }
        }
        return NONE
    }

    fun stepVolume(ctx: Context, d: Int) {
        val a = ctx.getSystemService(AudioManager::class.java) ?: return
        val mx = a.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val v = (a.getStreamVolume(AudioManager.STREAM_MUSIC) + d).coerceIn(0, mx)
        try {
            a.setStreamVolume(AudioManager.STREAM_MUSIC, v, 0)
        } catch (_: Exception) {
        }
        volTick.intValue++
        SoundFx.move()
    }

    val volTick = androidx.compose.runtime.mutableIntStateOf(0)

    fun stepBright(ctx: Context, d: Int) {
        val steps = listOf(-1, 10, 20, 30, 40, 50, 60, 70, 80, 90, 100)
        val i = steps.indexOf(bright).let { if (it < 0) 0 else it }
        bright = steps[(i + d).coerceIn(0, steps.size - 1)]
        GamepadMode.instance?.setBrightness(bright) ?: ctx.getSharedPreferences("library", Context.MODE_PRIVATE).edit().putInt("gameBright", bright).apply()
        SoundFx.move()
    }

    fun activate(ctx: Context, i: Int): Int {
        when (i) {
            // Lautstärke/Helligkeit: ▲▼ oder die Knöpfe − / + auf der Kachel
            CC_VOLUME, CC_BRIGHT -> {}
            CC_MUSIC -> {
                Ambient.set(ctx, !Ambient.on, Ambient.volume)
                // Ambient.on ist kein Compose-Zustand: Kachel sofort neu zeichnen
                volTick.intValue++
            }
            CC_WIFI -> open(ctx, if (Build.VERSION.SDK_INT >= 29) Settings.Panel.ACTION_WIFI else Settings.ACTION_WIFI_SETTINGS)
            CC_BT -> open(ctx, Settings.ACTION_BLUETOOTH_SETTINGS)
            CC_MEDIA -> return OPEN_MEDIA
            CC_DISCORD -> {
                Discord.open(ctx)
                return CLOSE
            }
            CC_TROPHY -> return OPEN_TROPHIES
            CC_POWER -> {
                if (GamepadMode.instance?.lockScreen() != true) open(ctx, Settings.ACTION_DISPLAY_SETTINGS)
                return CLOSE
            }
        }
        return NONE
    }

    private fun open(ctx: Context, action: String) {
        try {
            ctx.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {
        }
    }
}

@Composable
fun ControlCenterBar(nav: CcNav, accent: Color, visible: Boolean, onPick: (Int) -> Unit) {
    val ctx = LocalContext.current
    // Hintergrund leicht abdunkeln
    AnimatedVisibility(visible = visible, enter = fadeIn(tween(250)), exit = fadeOut(tween(250))) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.75f))))
                .clickable { onPick(-1) },
        )
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        AnimatedVisibility(
            visible = visible,
            enter = slideInVertically(tween(320, easing = FastOutSlowInEasing)) { it } + fadeIn(tween(250)),
            exit = slideOutVertically(tween(250)) { it } + fadeOut(tween(200)),
        ) {
            val vt = ControlCenter.volTick.intValue
            val audio = remember { ctx.getSystemService(AudioManager::class.java) }
            val volPct = remember(vt, visible) {
                val a = audio ?: return@remember 0
                (a.getStreamVolume(AudioManager.STREAM_MUSIC) * 100f / a.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)).roundToInt()
            }
            val bat = remember(visible) { DeviceStatus.battery(ctx) }
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                    .background(Color(0xF2181B21))
                    .padding(horizontal = 28.dp, vertical = 18.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(nowClockCc(), color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Light)
                    Spacer(Modifier.width(16.dp))
                    bat?.let {
                        Text(
                            "${it.percent} %" + if (it.charging) tr(" · lädt", " · charging") else "",
                            color = if (it.percent <= 15 && !it.charging) WarnAmber else Color.White.copy(alpha = 0.7f),
                            fontSize = 14.sp,
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    KeyHints(trk("◀▶ wählen   ▲▼ ändern   A ok   B schließen", "◀▶ select   ▲▼ adjust   A ok   B close"), skip = setOf(KeyEvent.KEYCODE_BUTTON_A))
                }
                Spacer(Modifier.height(14.dp))
                MusicStrip(accent)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    val items: List<Triple<ImageVector, String, String>> = listOfNotNull(
                        Triple(Icons.Rounded.VolumeUp, tr("Lautstärke", "Volume"), "$volPct %"),
                        Triple(Icons.Rounded.BrightnessMedium, tr("Helligkeit", "Brightness"), if (ControlCenter.bright < 0) "Auto" else "${ControlCenter.bright} %"),
                        Triple(if (Ambient.on) Icons.Rounded.MusicNote else Icons.Rounded.MusicOff, tr("Menümusik", "Menu music"), if (Ambient.on) tr("An", "On") else tr("Aus", "Off")),
                        Triple(Icons.Rounded.Wifi, "WLAN", ""),
                        Triple(Icons.Rounded.Bluetooth, "Bluetooth", ""),
                        Triple(Icons.Rounded.Photo, tr("Medien", "Media"), "${Media.list(ctx).size}"),
                        Triple(Icons.Rounded.EmojiEvents, tr("Trophäen", "Trophies"), "${Trophies.unlocked(ctx).size}/${Trophies.all().size}"),
                        Triple(Icons.Rounded.PowerSettingsNew, "Standby", ""),
                        if (remember { Discord.installed(ctx) }) Triple(Icons.Rounded.Forum, "Discord", "") else null,
                    )
                    items.forEachIndexed { i, (ic, label, value) ->
                        val sel = i == nav.sel
                        val sc by animateFloatAsState(if (sel) 1.08f else 1f, spring(dampingRatio = 0.55f, stiffness = 500f), label = "cc")
                        Column(
                            Modifier
                                .weight(1f)
                                .graphicsLayer {
                                    scaleX = sc
                                    scaleY = sc
                                }
                                .clip(RoundedCornerShape(18.dp))
                                .background(if (sel) accent.copy(alpha = 0.35f) else Color.White.copy(alpha = 0.07f))
                                .border(if (sel) 2.dp else 0.dp, if (sel) Color.White else Color.Transparent, RoundedCornerShape(18.dp))
                                .clickable {
                                    nav.sel = i
                                    onPick(i)
                                }
                                .padding(vertical = 14.dp, horizontal = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Icon(ic, contentDescription = null, tint = Color.White, modifier = Modifier.size(28.dp))
                            Spacer(Modifier.height(6.dp))
                            Text(label, color = Color.White, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (i == CC_VOLUME || i == CC_BRIGHT) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    for (d in intArrayOf(-1, 0, 1)) {
                                        if (d == 0) {
                                            Text(value, color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp, maxLines = 1, modifier = Modifier.padding(horizontal = 4.dp))
                                        } else {
                                            Text(
                                                if (d < 0) "−" else "+",
                                                color = Color.White,
                                                fontSize = 18.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier
                                                    .clip(CircleShape)
                                                    .clickable {
                                                        nav.sel = i
                                                        if (i == CC_VOLUME) ControlCenter.stepVolume(ctx, d) else ControlCenter.stepBright(ctx, d)
                                                    }
                                                    .padding(horizontal = 8.dp),
                                            )
                                        }
                                    }
                                }
                            } else if (value.isNotEmpty()) {
                                Text(value, color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun nowClockCc(): String = java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()).format(Date())

// =====================================================================
//  4) Medien (Screenshots)
// =====================================================================

class MediaNav {
    var sel by mutableIntStateOf(0)
    var viewing by mutableStateOf(false)
}

var MEDIA_COLS = 4

@Composable
fun MediaGallery(nav: MediaNav, accent: Color, shots: List<Media.Shot>, onClose: () -> Unit) {
    val ctx = LocalContext.current
    Overlay(onClose) {
        Column(
            Modifier
                .widthIn(max = 1100.dp)
                .fillMaxHeight(0.92f)
                .clip(RoundedCornerShape(28.dp))
                .background(Color(0xF4171A20))
                .padding(24.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Photo, contentDescription = null, tint = accent, modifier = Modifier.size(30.dp))
                Spacer(Modifier.width(12.dp))
                Text(tr("Medien", "Media"), color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text("${shots.size}", color = Color.White.copy(alpha = 0.6f), fontSize = 15.sp)
            }
            Spacer(Modifier.height(14.dp))
            if (shots.isEmpty()) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text(
                        tr(
                            "Noch keine Screenshots. Im Spiel: Home-Taste → „Screenshot“.",
                            "No screenshots yet. In a game: Home button → “Screenshot”.",
                        ),
                        color = Color.White.copy(alpha = 0.6f),
                        fontSize = 15.sp,
                    )
                }
            } else if (nav.viewing) {
                val s = shots.getOrNull(nav.sel)
                val img by produceState<ImageBitmap?>(null, s?.uri) {
                    value = if (s == null) null else withContext(Dispatchers.IO) { Media.full(ctx, s) }
                }
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .swipeX { InputMode.press(if (it > 0) KeyEvent.KEYCODE_DPAD_RIGHT else KeyEvent.KEYCODE_DPAD_LEFT) },
                    contentAlignment = Alignment.Center,
                ) {
                    img?.let { Image(it, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(16.dp))) }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    (s?.let { label(ctx, it.pkg) + " · " + DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(it.time)) } ?: "") +
                        "   ${nav.sel + 1}/${shots.size}",
                    color = Color.White.copy(alpha = 0.7f),
                    fontSize = 13.sp,
                )
            } else {
                val gs = rememberLazyGridState()
                LaunchedEffect(nav.sel) {
                    try {
                        gs.animateScrollToItem(max(0, nav.sel - MEDIA_COLS))
                    } catch (_: Exception) {
                    }
                }
                androidx.compose.foundation.layout.BoxWithConstraints(Modifier.weight(1f)) {
                MEDIA_COLS = (maxWidth / 230.dp).toInt().coerceIn(2, 5)
                LazyVerticalGrid(
                    columns = GridCells.Fixed(MEDIA_COLS),
                    state = gs,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(6.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    itemsIndexed(shots, key = { _, s -> s.uri.toString() }) { i, s ->
                        val sel = i == nav.sel
                        val th by produceState<ImageBitmap?>(null, s.uri) { value = withContext(Dispatchers.IO) { Media.thumb(ctx, s, 480) } }
                        val sc by animateFloatAsState(if (sel) 1.05f else 1f, spring(dampingRatio = 0.55f, stiffness = 500f), label = "shot")
                        Box(
                            Modifier
                                .aspectRatio(16f / 9f)
                                .graphicsLayer {
                                    scaleX = sc
                                    scaleY = sc
                                }
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color.White.copy(alpha = 0.06f))
                                .border(if (sel) 3.dp else 0.dp, if (sel) accent else Color.Transparent, RoundedCornerShape(12.dp))
                                .clickable {
                                    nav.sel = i
                                    nav.viewing = true
                                },
                        ) {
                            th?.let { Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
                        }
                    }
                }
            }
            }
            Hint(
                if (InputMode.touch && !nav.viewing) tr("B Schließen", "B Close")
                else if (nav.viewing) trk("◀▶ blättern   X teilen   B zurück", "◀▶ browse   X share   B back")
                else trk("A ansehen   X teilen   B schließen", "A view   X share   B close"),
            )
        }
    }
}

object MediaKeys {
    /** true = Galerie schließen */
    fun onKey(ctx: Context, nav: MediaNav, shots: List<Media.Shot>, code: Int): Boolean {
        val n = shots.size
        when (code) {
            KeyEvent.KEYCODE_BUTTON_B -> {
                SoundFx.back()
                if (nav.viewing) nav.viewing = false else return true
            }
            KeyEvent.KEYCODE_DPAD_LEFT -> if (nav.sel > 0 && (nav.viewing || nav.sel % MEDIA_COLS > 0)) {
                nav.sel--
                SoundFx.move()
            }
            KeyEvent.KEYCODE_DPAD_RIGHT -> if (nav.sel < n - 1 && (nav.viewing || nav.sel % MEDIA_COLS < MEDIA_COLS - 1)) {
                nav.sel++
                SoundFx.move()
            }
            KeyEvent.KEYCODE_DPAD_UP -> if (!nav.viewing && nav.sel >= MEDIA_COLS) {
                nav.sel -= MEDIA_COLS
                SoundFx.move()
            }
            KeyEvent.KEYCODE_DPAD_DOWN -> if (!nav.viewing && nav.sel + MEDIA_COLS < n) {
                nav.sel += MEDIA_COLS
                SoundFx.move()
            }
            KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> if (n > 0 && !nav.viewing) {
                SoundFx.confirm()
                nav.viewing = true
            }
            KeyEvent.KEYCODE_BUTTON_X -> shots.getOrNull(nav.sel)?.let { s ->
                SoundFx.confirm()
                try {
                    val i = Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, s.uri)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    ctx.startActivity(Intent.createChooser(i, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                } catch (_: Exception) {
                }
            }
        }
        return false
    }
}

private fun label(ctx: Context, pkg: String): String = try {
    ctx.packageManager.getApplicationLabel(ctx.packageManager.getApplicationInfo(pkg, 0)).toString()
} catch (_: Exception) {
    "PadDeck"
}

// =====================================================================
//  5) Spiel-Hub
// =====================================================================

@Composable
fun GameHub(pkg: String, name: String, icon: ImageBitmap?, accent: Color, nav: ScrollNav, onClose: () -> Unit) {
    val ctx = LocalContext.current
    LaunchedEffect(pkg) {
        HeroArt.load(ctx, pkg)
        GameUpdates.ensure(ctx, pkg)
    }
    val hero = HeroArt.images[pkg]
    val total = remember(pkg) { PlayTime.totalMs(ctx, pkg) }
    val last = remember(pkg) { PlayTime.lastPlayed(ctx, pkg) }
    val sessions = remember(pkg) { PlayTime.sessions(ctx, pkg) }
    val days = remember(pkg) { PlayTime.lastDays(ctx, pkg, 14) }
    val info = GameUpdates.infoFor(pkg)
    val news = remember(name) { GameUpdates.newsFor(name) }
    val ls = rememberLazyListState()
    LaunchedEffect(nav.sel) {
        try {
            ls.animateScrollToItem(nav.sel.coerceIn(0, 3))
        } catch (_: Exception) {
        }
    }
    Overlay(onClose) {
        Box(
            Modifier
                .fillMaxSize(0.94f)
                .clip(RoundedCornerShape(28.dp))
                .background(Color(0xF4141720)),
        ) {
            if (hero != null) {
                Image(
                    hero,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp)
                        .graphicsLayer { alpha = 0.7f },
                )
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(262.dp)
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xFF141720)))),
                )
            }
            LazyColumn(state = ls, contentPadding = PaddingValues(28.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                item {
                    Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.padding(top = if (hero != null) 130.dp else 0.dp)) {
                        icon?.let { Image(it, contentDescription = null, modifier = Modifier.size(88.dp).clip(RoundedCornerShape(22.dp))) }
                        Spacer(Modifier.width(18.dp))
                        Column(Modifier.weight(1f)) {
                            Text(name, color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.SemiBold, maxLines = 2)
                            Text(
                                tr("Gesamt ", "Total ") + PlayTime.fmt(total) + (if (last > 0) "   ·   " + tr("zuletzt ", "last ") + DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(last)) else ""),
                                color = Color.White.copy(alpha = 0.7f),
                                fontSize = 14.sp,
                            )
                        }
                        Text(
                            trk("A  Spielen", "A  Play"),
                            color = inkOn(accent),
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(accent)
                                .clickable { InputMode.press(KeyEvent.KEYCODE_BUTTON_A) }
                                .padding(horizontal = 22.dp, vertical = 11.dp),
                        )
                    }
                }
                item {
                    HubCard(tr("Letzte 14 Tage", "Last 14 days"), nav.sel == 1, accent) {
                        val mx = max(1L, days.maxOrNull() ?: 1L)
                        Canvas(Modifier.fillMaxWidth().height(90.dp)) {
                            val bw = size.width / days.size
                            days.forEachIndexed { i, v ->
                                val h = (v.toFloat() / mx) * (size.height - 6f)
                                drawRoundRect(
                                    if (i == days.size - 1) accent else Color.White.copy(alpha = 0.35f),
                                    Offset(i * bw + bw * 0.2f, size.height - max(3f, h)),
                                    Size(bw * 0.6f, max(3f, h)),
                                    CornerRadius(4f, 4f),
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            tr("${sessions.size} Sitzungen", "${sessions.size} sessions") +
                                (sessions.maxByOrNull { it.ms }?.let { "   ·   " + tr("längste ", "longest ") + PlayTime.fmt(it.ms) } ?: ""),
                            color = Color.White.copy(alpha = 0.65f),
                            fontSize = 13.sp,
                        )
                    }
                }
                item {
                    HubCard(tr("Neu im Spiel", "What's new"), nav.sel == 2, accent) {
                        val t = info?.text.orEmpty()
                        Text(
                            if (t.isBlank()) tr("Keine Update-Infos gefunden.", "No update info found.") else (info?.date?.let { if (it.isNotBlank()) "$it\n" else "" } ?: "") + t,
                            color = Color.White.copy(alpha = 0.8f),
                            fontSize = 14.sp,
                            lineHeight = 19.sp,
                        )
                    }
                }
                item {
                    HubCard("News", nav.sel == 3, accent) {
                        if (news.isEmpty()) {
                            Text(tr("Gerade keine News zu diesem Spiel.", "No news for this game right now."), color = Color.White.copy(alpha = 0.6f), fontSize = 14.sp)
                        } else {
                            news.take(4).forEach { n ->
                                Text("• " + n.title, color = Color.White.copy(alpha = 0.85f), fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(vertical = 3.dp))
                            }
                        }
                    }
                }
            }
            Box(Modifier.align(Alignment.BottomEnd).padding(18.dp)) {
                Hint(
                    if (InputMode.touch) tr("X Store-Seite   B Schließen", "X Store page   B Close")
                    else trk("A Spielen   X Store-Seite   ▲▼ blättern   B schließen", "A Play   X Store page   ▲▼ scroll   B close"),
                )
            }
        }
    }
}

@Composable
private fun HubCard(title: String, sel: Boolean, accent: Color, content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Color.White.copy(alpha = if (sel) 0.1f else 0.05f))
            .border(if (sel) 2.dp else 0.dp, if (sel) accent else Color.Transparent, RoundedCornerShape(20.dp))
            .padding(18.dp),
    ) {
        Text(title, color = accent, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(8.dp))
        content()
    }
}

// =====================================================================
//  gemeinsam
// =====================================================================

@Composable
private fun Overlay(onClose: () -> Unit, content: @Composable () -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.6f))
            .clickable(onClick = onClose),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.clickable(enabled = false) {}) { content() }
    }
}

@Composable
private fun Hint(text: String) {
    KeyHints(text, Modifier.padding(top = 10.dp))
}

// =====================================================================
//  Medien-Reiter: Ordner pro Spiel → Screenshots → Großansicht
// =====================================================================

class MediaTabNav {
    /** null = Ordner-Übersicht, "" = alle, sonst Paketname */
    var folder by mutableStateOf<String?>(null)
    var folderSel by mutableIntStateOf(0)
    var sel by mutableIntStateOf(0)
    var viewing by mutableStateOf(false)
    var version by mutableIntStateOf(0)
}

val MEDIA_NAV = MediaTabNav()

/** Ordner: "" (alle) zuerst, dann Spiele nach neuestem Bild */
fun mediaFolders(shots: List<Media.Shot>): List<Pair<String, List<Media.Shot>>> {
    if (shots.isEmpty()) return emptyList()
    val byGame = shots.groupBy { it.pkg }.toList().sortedByDescending { (_, l) -> l.maxOf { it.time } }
    return listOf("" to shots) + byGame
}

object MediaTabKeys {
    /** true = Taste verarbeitet */
    fun onKey(ctx: Context, nav: MediaTabNav, code: Int): Boolean {
        val shots = Media.list(ctx)
        val folders = mediaFolders(shots)
        val cur = nav.folder
        if (cur == null) {
            val n = folders.size
            val cols = MEDIA_COLS
            when (code) {
                KeyEvent.KEYCODE_DPAD_LEFT -> if (nav.folderSel % cols > 0) move { nav.folderSel-- }
                KeyEvent.KEYCODE_DPAD_RIGHT -> if (nav.folderSel % cols < cols - 1 && nav.folderSel < n - 1) move { nav.folderSel++ }
                KeyEvent.KEYCODE_DPAD_UP -> if (nav.folderSel >= cols) move { nav.folderSel -= cols }
                KeyEvent.KEYCODE_DPAD_DOWN -> if (nav.folderSel + cols < n) move { nav.folderSel += cols }
                KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> folders.getOrNull(nav.folderSel)?.let {
                    SoundFx.confirm()
                    nav.folder = it.first
                    nav.sel = 0
                    nav.viewing = false
                }
                KeyEvent.KEYCODE_BUTTON_X, KeyEvent.KEYCODE_BUTTON_Y -> {}
                else -> return false
            }
            return true
        }
        val list = folders.firstOrNull { it.first == cur }?.second ?: emptyList()
        if (code == KeyEvent.KEYCODE_BUTTON_B) {
            SoundFx.back()
            if (nav.viewing) nav.viewing = false else nav.folder = null
            return true
        }
        // gleiche Steuerung wie die Galerie
        val tmp = MediaNav()
        tmp.sel = nav.sel
        tmp.viewing = nav.viewing
        MediaKeys.onKey(ctx, tmp, list, code)
        nav.sel = tmp.sel
        nav.viewing = tmp.viewing
        return code in setOf(
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_BUTTON_X, KeyEvent.KEYCODE_BUTTON_Y,
        )
    }

    private inline fun move(f: () -> Unit) {
        f()
        SoundFx.move()
    }
}

@Composable
fun MediaTab(nav: MediaTabNav, accent: Color, icons: Map<String, ImageBitmap>) {
    val ctx = LocalContext.current
    val shots = remember(nav.version, nav.folder, nav.viewing) { Media.list(ctx) }
    val folders = mediaFolders(shots)
    if (shots.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Rounded.Photo, contentDescription = null, tint = accent, modifier = Modifier.size(56.dp))
                Spacer(Modifier.height(14.dp))
                Text(tr("Noch keine Screenshots", "No screenshots yet"), color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(6.dp))
                Text(if (InputMode.touch) tr("Im Spiel: 🎮 → Screenshot", "In a game: 🎮 → Screenshot") else tr("Im Spiel: Home-Taste → Screenshot", "In a game: Home button → Screenshot"), color = Color.White.copy(alpha = 0.55f), fontSize = 15.sp)
            }
        }
        return
    }
    val cur = nav.folder
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
        MEDIA_COLS = (maxWidth / 230.dp).toInt().coerceIn(2, 5)
        if (cur == null) {
            // Ordner pro Spiel
            val gs = rememberLazyGridState()
            LaunchedEffect(nav.folderSel) {
                try {
                    gs.animateScrollToItem(max(0, nav.folderSel - MEDIA_COLS))
                } catch (_: Exception) {
                }
            }
            LazyVerticalGrid(
                columns = GridCells.Fixed(MEDIA_COLS),
                state = gs,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
                contentPadding = PaddingValues(start = 4.dp, end = 4.dp, top = 6.dp, bottom = 90.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                itemsIndexed(folders, key = { _, f -> f.first }) { i, (pkg, list) ->
                    val sel = i == nav.folderSel
                    val cover = list.first()
                    val th by produceState<ImageBitmap?>(null, cover.uri) { value = withContext(Dispatchers.IO) { Media.thumb(ctx, cover, 480) } }
                    val sc by animateFloatAsState(if (sel) 1.05f else 1f, spring(dampingRatio = 0.55f, stiffness = 500f), label = "folder")
                    Column(
                        Modifier
                            .graphicsLayer {
                                scaleX = sc
                                scaleY = sc
                            }
                            .clickable {
                                nav.folderSel = i
                                nav.folder = pkg
                                nav.sel = 0
                            },
                    ) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .aspectRatio(16f / 9f)
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color.White.copy(alpha = 0.06f))
                                .border(if (sel) 3.dp else 0.dp, if (sel) accent else Color.Transparent, RoundedCornerShape(16.dp)),
                        ) {
                            th?.let { Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
                            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.6f)))))
                            Row(
                                Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                val ic = icons[pkg]
                                if (ic != null) {
                                    Image(ic, contentDescription = null, modifier = Modifier.size(28.dp).clip(RoundedCornerShape(8.dp)))
                                    Spacer(Modifier.width(8.dp))
                                }
                                Text("${list.size}", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            if (pkg.isEmpty()) tr("Alle", "All") else label(ctx, pkg),
                            color = if (sel) Color.White else Color.White.copy(alpha = 0.8f),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        } else {
            val list = folders.firstOrNull { it.first == cur }?.second ?: emptyList()
            Column(Modifier.fillMaxSize()) {
                Text(
                    (if (cur.isEmpty()) tr("Alle", "All") else label(ctx, cur)) + "  ·  ${list.size}",
                    color = Color.White,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(12.dp))
                if (nav.viewing) {
                    val s = list.getOrNull(nav.sel)
                    val img by produceState<ImageBitmap?>(null, s?.uri) { value = if (s == null) null else withContext(Dispatchers.IO) { Media.full(ctx, s) } }
                    Box(Modifier.weight(1f).fillMaxWidth().padding(bottom = 60.dp), contentAlignment = Alignment.Center) {
                        img?.let { Image(it, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(16.dp))) }
                    }
                } else {
                    val gs = rememberLazyGridState()
                    LaunchedEffect(nav.sel) {
                        try {
                            gs.animateScrollToItem(max(0, nav.sel - MEDIA_COLS))
                        } catch (_: Exception) {
                        }
                    }
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(MEDIA_COLS),
                        state = gs,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 90.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        itemsIndexed(list, key = { _, s -> s.uri.toString() }) { i, s ->
                            val sel = i == nav.sel
                            val th by produceState<ImageBitmap?>(null, s.uri) { value = withContext(Dispatchers.IO) { Media.thumb(ctx, s, 480) } }
                            val sc by animateFloatAsState(if (sel) 1.05f else 1f, spring(dampingRatio = 0.55f, stiffness = 500f), label = "shotTab")
                            Box(
                                Modifier
                                    .aspectRatio(16f / 9f)
                                    .graphicsLayer {
                                        scaleX = sc
                                        scaleY = sc
                                    }
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color.White.copy(alpha = 0.06f))
                                    .border(if (sel) 3.dp else 0.dp, if (sel) accent else Color.Transparent, RoundedCornerShape(12.dp))
                                    .clickable {
                                        nav.sel = i
                                        nav.viewing = true
                                    },
                            ) {
                                th?.let { Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
                            }
                        }
                    }
                }
            }
        }
    }
}
