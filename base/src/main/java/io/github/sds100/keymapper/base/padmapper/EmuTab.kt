package io.github.sds100.keymapper.base.padmapper

import android.content.Context
import android.view.KeyEvent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.max

const val EMU_COLS = 6

/** Auswahl bleibt erhalten, solange PadMapper läuft */
val EMU_NAV = EmuNav()

/** Auswahl im Emulator-Reiter: Reihe 0 = Konsolenleiste, Reihe 1 = Spiele */
class EmuNav {
    var row by mutableIntStateOf(0)
    var sys by mutableIntStateOf(0)
    var game by mutableIntStateOf(0)
    var msg by mutableStateOf<String?>(null)

    fun systems() = EmuLibrary.systemsWithGames()

    fun currentSystem(): EmuSystem? = systems().getOrNull(sys)

    fun currentGames(): List<Rom> = currentSystem()?.let { EmuLibrary.romsOf(it.id) } ?: emptyList()

    /** true = Taste verarbeitet. B, L1/R1 usw. bleiben beim Hauptmenü. */
    fun onKey(ctx: Context, code: Int, pickFolder: () -> Unit, openStore: (String) -> Unit): Boolean {
        val noFolder = EmuLibrary.folder == null
        val sy = systems()
        if (noFolder || sy.isEmpty()) {
            return when (code) {
                KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_BUTTON_Y -> {
                    SoundFx.confirm()
                    pickFolder()
                    true
                }
                else -> code in setOf(KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_BUTTON_X)
            }
        }
        sys = sys.coerceIn(0, sy.size - 1)
        val games = currentGames()
        when (code) {
            KeyEvent.KEYCODE_DPAD_LEFT -> if (row == 0) {
                if (sys > 0) {
                    sys--
                    game = 0
                    SoundFx.move()
                } else {
                    Haptics.bump()
                }
            } else if (game % EMU_COLS > 0) {
                game--
                SoundFx.move()
            } else {
                Haptics.bump()
            }
            KeyEvent.KEYCODE_DPAD_RIGHT -> if (row == 0) {
                if (sys < sy.size - 1) {
                    sys++
                    game = 0
                    SoundFx.move()
                } else {
                    Haptics.bump()
                }
            } else if (game % EMU_COLS < EMU_COLS - 1 && game < games.size - 1) {
                game++
                SoundFx.move()
            } else {
                Haptics.bump()
            }
            KeyEvent.KEYCODE_DPAD_UP -> if (row == 1) {
                if (game >= EMU_COLS) game -= EMU_COLS else row = 0
                SoundFx.move()
            }
            KeyEvent.KEYCODE_DPAD_DOWN -> if (row == 0) {
                if (games.isNotEmpty()) {
                    row = 1
                    game = game.coerceIn(0, games.size - 1)
                    SoundFx.move()
                }
            } else if (game + EMU_COLS < games.size) {
                game += EMU_COLS
                SoundFx.move()
            } else if (game / EMU_COLS < (games.size - 1) / EMU_COLS) {
                game = games.size - 1
                SoundFx.move()
            } else {
                Haptics.bump()
            }
            KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                if (row == 0) {
                    if (games.isNotEmpty()) {
                        row = 1
                        SoundFx.move()
                    }
                } else {
                    val r = games.getOrNull(game) ?: return true
                    val s = currentSystem() ?: return true
                    val e = EmuLibrary.emuFor(s)
                    if (!EmuLibrary.isInstalled(e)) {
                        SoundFx.confirm()
                        val st = e.store
                        if (st != null) {
                            openStore("https://play.google.com/store/apps/details?id=$st")
                        } else {
                            msg = tr("${e.name} ist nicht installiert", "${e.name} is not installed")
                        }
                    } else {
                        SoundFx.confirm()
                        Haptics.launch()
                        if (!EmuLibrary.launch(ctx, r)) msg = tr("Start fehlgeschlagen", "Launch failed")
                    }
                }
            }
            KeyEvent.KEYCODE_BUTTON_X -> {
                currentSystem()?.let {
                    EmuLibrary.cycleEmu(ctx, it)
                    SoundFx.move()
                }
            }
            KeyEvent.KEYCODE_BUTTON_Y -> {
                SoundFx.confirm()
                pickFolder()
            }
            else -> return false
        }
        return true
    }
}

@Composable
fun EmuTab(nav: EmuNav, accent: Color, onPickFolder: () -> Unit) {
    val ctx = LocalContext.current
    LaunchedEffect(EmuLibrary.folder) {
        EmuLibrary.refreshInstalled(ctx)
        if (EmuLibrary.folder != null) EmuLibrary.scan(ctx)
    }
    val systems = nav.systems()
    if (EmuLibrary.folder == null || (systems.isEmpty() && !EmuLibrary.scanning)) {
        EmuEmpty(accent, scanned = EmuLibrary.folder != null, onPickFolder = onPickFolder)
        return
    }
    if (systems.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(tr("Spiele werden eingelesen …", "Scanning games …"), color = Color.White.copy(alpha = 0.7f), fontSize = 18.sp)
        }
        return
    }
    val sIdx = nav.sys.coerceIn(0, systems.size - 1)
    val sys = systems[sIdx]
    Column(Modifier.fillMaxSize()) {
        // Konsolenleiste
        val rowState = rememberLazyListState()
        LaunchedEffect(sIdx) {
            try {
                rowState.animateScrollToItem(max(0, sIdx - 2))
            } catch (_: Exception) {
            }
        }
        LazyRow(state = rowState, horizontalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(vertical = 6.dp)) {
            itemsIndexed(systems) { i, s ->
                val sel = i == sIdx
                val focused = sel && nav.row == 0
                val sc by animateFloatAsState(if (focused) 1.08f else 1f, spring(dampingRatio = 0.55f, stiffness = 500f), label = "sysChip")
                Column(
                    Modifier
                        .graphicsLayer {
                            scaleX = sc
                            scaleY = sc
                        }
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (sel) s.color.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.08f))
                        .border(if (focused) 2.dp else 0.dp, if (focused) Color.White else Color.Transparent, RoundedCornerShape(16.dp))
                        .clickable {
                            nav.sys = i
                            nav.game = 0
                            nav.row = 0
                        }
                        .padding(horizontal = 18.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(s.short, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Text("${EmuLibrary.romsOf(s.id).size}", color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        // Info-Zeile: Konsole und Emulator
        val emu = EmuLibrary.emuFor(sys)
        val inst = EmuLibrary.isInstalled(emu)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(sys.name, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.width(14.dp))
            Text(
                tr("Emulator: ", "Emulator: ") + emu.name,
                color = if (inst) Color.White.copy(alpha = 0.7f) else WarnAmber,
                fontSize = 14.sp,
            )
            if (!inst) {
                Spacer(Modifier.width(8.dp))
                Text(tr("(nicht installiert – A öffnet den Store)", "(not installed – A opens the store)"), color = WarnAmber, fontSize = 13.sp)
            }
            if (sys.emus.size > 1) {
                Spacer(Modifier.width(10.dp))
                Text(tr("X wechseln", "X switch"), color = Color.White.copy(alpha = 0.45f), fontSize = 13.sp)
            }
            if (EmuLibrary.scanning) {
                Spacer(Modifier.width(12.dp))
                Text(tr("liest ein …", "scanning …"), color = Color.White.copy(alpha = 0.45f), fontSize = 13.sp)
            }
        }
        nav.msg?.let {
            LaunchedEffect(it) {
                kotlinx.coroutines.delay(3000)
                nav.msg = null
            }
            Text(it, color = WarnAmber, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
        }
        Spacer(Modifier.height(10.dp))
        // Spiele der Konsole – gleitet beim Wechseln der Konsole
        AnimatedContent(
            targetState = sys.id,
            transitionSpec = {
                (fadeIn(tween(260, delayMillis = 40)) + slideInHorizontally(tween(320, easing = FastOutSlowInEasing)) { it / 10 }) togetherWith fadeOut(tween(150))
            },
            label = "emuGames",
            modifier = Modifier.fillMaxSize(),
        ) { id ->
            val games = EmuLibrary.romsOf(id)
            val s = EMU_SYSTEMS.first { it.id == id }
            val grid = rememberLazyGridState()
            LaunchedEffect(nav.game, nav.row) {
                if (nav.row == 1) {
                    try {
                        grid.animateScrollToItem(max(0, nav.game - EMU_COLS))
                    } catch (_: Exception) {
                    }
                }
            }
            LazyVerticalGrid(
                columns = GridCells.Fixed(EMU_COLS),
                state = grid,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                contentPadding = PaddingValues(bottom = 90.dp, top = 6.dp, start = 6.dp, end = 6.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                itemsIndexed(games, key = { _, r -> r.docId }) { i, r ->
                    val sel = nav.row == 1 && i == nav.game
                    EmuGameTile(r, s, sel, accent) {
                        nav.row = 1
                        nav.game = i
                    }
                }
            }
        }
    }
}

@Composable
private fun EmuGameTile(r: Rom, s: EmuSystem, sel: Boolean, accent: Color, onClick: () -> Unit) {
    val ctx = LocalContext.current
    LaunchedEffect(r.docId) { EmuLibrary.loadCover(ctx, r) }
    val cover = EmuLibrary.coverOf(r)
    val sc by animateFloatAsState(if (sel) 1.07f else 1f, spring(dampingRatio = 0.55f, stiffness = 500f), label = "emuTile")
    val bw by animateDpAsState(if (sel) 3.dp else 0.dp, tween(180), label = "emuBorder")
    Column(
        Modifier
            .graphicsLayer {
                scaleX = sc
                scaleY = sc
            }
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(0.78f)
                .clip(RoundedCornerShape(14.dp))
                .background(Color.White.copy(alpha = 0.07f))
                .border(bw, accent, RoundedCornerShape(14.dp)),
            contentAlignment = Alignment.Center,
        ) {
            if (cover != null) {
                Image(cover, contentDescription = r.title, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().padding(6.dp))
            } else {
                // Platzhalter in der Farbe der Konsole
                Column(
                    Modifier
                        .fillMaxSize()
                        .background(s.color.copy(alpha = 0.35f))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(s.short, color = Color.White.copy(alpha = 0.55f), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        r.title,
                        color = Color.White,
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                        lineHeight = 17.sp,
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            r.title,
            color = if (sel) Color.White else Color.White.copy(alpha = 0.75f),
            fontSize = 13.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun EmuEmpty(accent: Color, scanned: Boolean, onPickFolder: () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            Modifier
                .widthIn(max = 720.dp)
                .clip(RoundedCornerShape(26.dp))
                .background(Color.White.copy(alpha = 0.07f))
                .padding(28.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.SportsEsports, contentDescription = null, tint = accent, modifier = Modifier.size(34.dp))
                Spacer(Modifier.width(12.dp))
                Text(tr("Emulator-Bibliothek", "Emulator library"), color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(12.dp))
            Text(
                if (scanned) {
                    tr(
                        "Im gewählten Ordner wurden keine Spiele gefunden. Lege für jede Konsole einen Unterordner an, z. B. psx, ps2, psp, n64, nds, 3ds, gc, wii, gba, snes, nes, megadrive.",
                        "No games found in the chosen folder. Create a subfolder per console, e.g. psx, ps2, psp, n64, nds, 3ds, gc, wii, gba, snes, nes, megadrive.",
                    )
                } else {
                    tr(
                        "Wähle deinen ROM-Ordner. PadMapper sortiert die Spiele nach Konsole, lädt Cover und startet sie direkt im passenden Emulator (RetroArch, DuckStation, PPSSPP, Dolphin, NetherSX2, melonDS, Azahar …). Am besten ein Unterordner pro Konsole, z. B. ROMs/psx, ROMs/gba.",
                        "Choose your ROM folder. PadMapper sorts the games by console, loads covers and launches them directly in the right emulator (RetroArch, DuckStation, PPSSPP, Dolphin, NetherSX2, melonDS, Azahar …). Best: one subfolder per console, e.g. ROMs/psx, ROMs/gba.",
                    )
                },
                color = Color.White.copy(alpha = 0.75f),
                fontSize = 15.sp,
                lineHeight = 21.sp,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                tr(
                    "Spiele und BIOS-Dateien liefert PadMapper nicht mit – nutze Sicherungen deiner eigenen Spiele.",
                    "PadMapper does not include games or BIOS files – use backups of games you own.",
                ),
                color = Color.White.copy(alpha = 0.5f),
                fontSize = 13.sp,
            )
            Spacer(Modifier.height(18.dp))
            Row(
                Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .background(accent.copy(alpha = 0.25f))
                    .border(2.dp, accent, RoundedCornerShape(16.dp))
                    .clickable(onClick = onPickFolder)
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.FolderOpen, contentDescription = null, tint = Color.White)
                Spacer(Modifier.width(10.dp))
                Text(
                    if (scanned) tr("A  Anderen Ordner wählen", "A  Choose another folder") else tr("A  ROM-Ordner wählen", "A  Choose ROM folder"),
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
            val inst = EMU_SYSTEMS.flatMap { it.emus }.distinctBy { it.name }.filter { EmuLibrary.isInstalled(it) }
            Spacer(Modifier.height(16.dp))
            Text(
                if (inst.isEmpty()) {
                    tr("Noch kein Emulator installiert.", "No emulator installed yet.")
                } else {
                    tr("Gefunden: ", "Found: ") + inst.joinToString(", ") { it.name }
                },
                color = Color.White.copy(alpha = 0.55f),
                fontSize = 13.sp,
            )
        }
    }
}
