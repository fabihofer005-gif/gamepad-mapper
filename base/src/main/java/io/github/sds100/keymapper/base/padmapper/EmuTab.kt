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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.max
import kotlinx.coroutines.launch

/** Spalten passen sich der Bildschirmbreite an (wird beim Zeichnen gesetzt) */
var EMU_COLS = 6

/** Auswahl bleibt erhalten, solange PadDeck läuft */
val EMU_NAV = EmuNav()

/** Auswahl im Emulator-Reiter: Reihe 0 = Konsolenleiste, Reihe 1 = Spiele */
class EmuNav {
    /** Neu einlesen (von EmuTab gesetzt, braucht einen Coroutine-Scope) */
    var rescan: (() -> Unit)? = null
    var row by mutableIntStateOf(0)
    var sys by mutableIntStateOf(0)
    var game by mutableIntStateOf(0)
    var msg by mutableStateOf<String?>(null)

    fun systems() = EmuLibrary.systemsWithGames()

    fun currentSystem(): EmuSystem? = systems().getOrNull(sys)

    fun currentGames(): List<Rom> = currentSystem()?.let { EmuLibrary.romsOf(it.id) } ?: emptyList()

    /** true = Taste verarbeitet. B, L1/R1 usw. bleiben beim Hauptmenü. */
    /** Leerer Bildschirm: false = Ordner-Knopf, true = Emulator-Liste darunter */
    var listFocus by mutableStateOf(false)

    fun onKey(ctx: Context, code: Int, pickFolder: () -> Unit, openStore: (String) -> Unit, openEmu: (StoreEmu) -> Unit): Boolean {
        val noFolder = EmuLibrary.folder == null
        val sy = systems()
        if (code == KeyEvent.KEYCODE_BUTTON_START && !noFolder) {
            SoundFx.confirm()
            msg = tr("Wird neu eingelesen …", "Rescanning …")
            rescan?.invoke()
            return true
        }
        if (noFolder || sy.isEmpty()) {
            if (listFocus) {
                if (code == KeyEvent.KEYCODE_DPAD_UP && EMU_STORE_NAV.sel < STORE_COLS) {
                    listFocus = false
                    SoundFx.move()
                    return true
                }
                return EMU_STORE_NAV.onKey(code, openEmu) ||
                    code in setOf(KeyEvent.KEYCODE_BUTTON_X, KeyEvent.KEYCODE_BUTTON_Y)
            }
            return when (code) {
                KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_BUTTON_Y -> {
                    SoundFx.confirm()
                    pickFolder()
                    true
                }
                KeyEvent.KEYCODE_DPAD_DOWN -> {
                    listFocus = true
                    SoundFx.move()
                    true
                }
                else -> code in setOf(KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_BUTTON_X)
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
fun EmuTab(nav: EmuNav, accent: Color, onPickFolder: () -> Unit, onOpenStore: (StoreEmu) -> Unit) {
    val ctx = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    androidx.compose.runtime.DisposableEffect(Unit) {
        nav.rescan = { scope.launch { EmuLibrary.scan(ctx) } }
        onDispose { nav.rescan = null }
    }
    LaunchedEffect(EmuLibrary.folder) {
        EmuLibrary.refreshInstalled(ctx)
        if (EmuLibrary.folder != null) EmuLibrary.scan(ctx)
    }
    val systems = nav.systems()
    if (EmuLibrary.folder == null || (systems.isEmpty() && !EmuLibrary.scanning)) {
        EmuEmpty(nav, accent, scanned = EmuLibrary.folder != null, onPickFolder = onPickFolder, onOpenStore = onOpenStore)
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
        LazyRow(state = rowState, horizontalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp), modifier = Modifier.bleedX(12.dp)) {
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
                Text(trk("(nicht installiert – A öffnet den Store)", "(not installed – A opens the store)"), color = WarnAmber, fontSize = 13.sp)
            }
            if (sys.emus.size > 1) {
                Spacer(Modifier.width(10.dp))
                Text(
                    if (InputMode.touch) tr("wechseln", "switch") else trk("X wechseln", "X switch"),
                    color = Color.White.copy(alpha = if (InputMode.touch) 0.9f else 0.45f),
                    fontSize = 13.sp,
                    modifier = Modifier.clip(RoundedCornerShape(50)).clickable { InputMode.press(KeyEvent.KEYCODE_BUTTON_X) }.padding(horizontal = 8.dp, vertical = 6.dp),
                )
            }
            if (EmuLibrary.scanning) {
                Spacer(Modifier.width(12.dp))
                Text(tr("liest ein …", "scanning …"), color = Color.White.copy(alpha = 0.45f), fontSize = 13.sp)
            }
        }
        Text(
            tr(
                "Neue Spiele einfach in den passenden Unterordner legen (z. B. ROMs/${sys.folders.first()}) – Start liest neu ein.",
                "Just drop new games into the matching subfolder (e.g. ROMs/${sys.folders.first()}) – Start rescans.",
            ),
            color = Color.White.copy(alpha = 0.4f),
            fontSize = 12.sp,
            modifier = Modifier.padding(top = 2.dp),
        )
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
            androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
            EMU_COLS = (maxWidth / 140.dp).toInt().coerceIn(3, 8)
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
private fun EmuEmpty(nav: EmuNav, accent: Color, scanned: Boolean, onPickFolder: () -> Unit, onOpenStore: (StoreEmu) -> Unit) {
    val ls = rememberLazyListState()
    LaunchedEffect(nav.listFocus) {
        try {
            ls.animateScrollToItem(if (nav.listFocus) 1 else 0)
        } catch (_: Exception) {
        }
    }
    androidx.compose.foundation.lazy.LazyColumn(
        Modifier.fillMaxSize(),
        state = ls,
        contentPadding = PaddingValues(bottom = 90.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item {
        Column(
            Modifier
                .widthIn(max = 900.dp)
                .fillMaxWidth()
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
                        "Wähle deinen ROM-Ordner. PadDeck sortiert die Spiele nach Konsole, lädt Cover und startet sie direkt im passenden Emulator (RetroArch, DuckStation, PPSSPP, Dolphin, NetherSX2, melonDS, Azahar …). Am besten ein Unterordner pro Konsole, z. B. ROMs/psx, ROMs/gba.",
                        "Choose your ROM folder. PadDeck sorts the games by console, loads covers and launches them directly in the right emulator (RetroArch, DuckStation, PPSSPP, Dolphin, NetherSX2, melonDS, Azahar …). Best: one subfolder per console, e.g. ROMs/psx, ROMs/gba.",
                    )
                },
                color = Color.White.copy(alpha = 0.75f),
                fontSize = 15.sp,
                lineHeight = 21.sp,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                tr(
                    "Spiele und BIOS-Dateien liefert PadDeck nicht mit – nutze Sicherungen deiner eigenen Spiele.",
                    "PadDeck does not include games or BIOS files – use backups of games you own.",
                ),
                color = Color.White.copy(alpha = 0.5f),
                fontSize = 13.sp,
            )
            Spacer(Modifier.height(18.dp))
            val btnFocus = !nav.listFocus
            Row(
                Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .background(accent.copy(alpha = if (btnFocus) 0.4f else 0.18f))
                    .border(2.dp, if (btnFocus) Color.White else accent.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                    .clickable(onClick = onPickFolder)
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.FolderOpen, contentDescription = null, tint = Color.White)
                Spacer(Modifier.width(10.dp))
                Text(
                    if (scanned) trk("A  Anderen Ordner wählen", "A  Choose another folder") else trk("A  ROM-Ordner wählen", "A  Choose ROM folder"),
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
        }
        item {
            Spacer(Modifier.height(22.dp))
            Column(Modifier.widthIn(max = 900.dp).fillMaxWidth()) {
                Text(tr("Emulatoren", "Emulators"), color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                Text(
                    trk("A öffnet den Play Store – nach der Installation erkennt PadDeck den Emulator automatisch.", "A opens the Play Store – PadDeck detects the emulator automatically after installing."),
                    color = Color.White.copy(alpha = 0.55f),
                    fontSize = 13.sp,
                )
                Spacer(Modifier.height(12.dp))
                EmuGrid(EMU_STORE_NAV, accent, focused = nav.listFocus, onOpen = onOpenStore)
            }
        }
    }
}

// =====================================================================
//  Unterbereiche (Play Store ↔ Emulator) in Spiele und Store, L2/R2
// =====================================================================

object SubTabs {
    var games by mutableIntStateOf(0)
    var store by mutableIntStateOf(0)

    /** Medien: 0 = Screenshots, 1 = Musik */
    var media by mutableIntStateOf(0)

    /** Social: 0 = News, 1 = Twitch */
    var social by mutableIntStateOf(0)

    @Composable
    fun Pane(sub: Int, accent: Color, onSelect: (Int) -> Unit, first: String = "Play Store", second: String = "Emulator", content: @Composable (Int) -> Unit) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier
                    .guideSpot(Guide.SUB)
                    .clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.08f))
                    .padding(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SubLabel(PadStyle.text("L2"), first, sub == 0, accent) { onSelect(0) }
                SubLabel(PadStyle.text("R2"), second, sub == 1, accent) { onSelect(1) }
            }
            Spacer(Modifier.height(14.dp))
            AnimatedContent(
                targetState = sub,
                transitionSpec = {
                    val dir = if (targetState > initialState) 1 else -1
                    (fadeIn(tween(280, delayMillis = 40)) + slideInHorizontally(tween(340, easing = FastOutSlowInEasing)) { dir * it / 8 }) togetherWith
                        fadeOut(tween(160)) using androidx.compose.animation.SizeTransform(clip = false)
                },
                label = "subTab",
                modifier = Modifier.fillMaxSize(),
            ) { s -> content(s) }
        }
    }

    @Composable
    private fun SubLabel(key: String, text: String, active: Boolean, accent: Color, onClick: () -> Unit) {
        val ink = if (active && accent.luminance() > 0.55f) Color(0xFF14161C) else Color.White
        val bg by animateFloatAsState(if (active) 1f else 0f, tween(220), label = "subBg")
        Row(
            Modifier
                .clip(RoundedCornerShape(50))
                .background(accent.copy(alpha = 0.85f * bg))
                .clickable(onClick = onClick)
                .padding(horizontal = if (InputMode.touch) 22.dp else 16.dp, vertical = if (InputMode.touch) 11.dp else 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!InputMode.touch) Text(
                key,
                color = ink.copy(alpha = if (active) 0.9f else 0.45f),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(RoundedCornerShape(5.dp))
                    .background(ink.copy(alpha = 0.15f))
                    .padding(horizontal = 5.dp, vertical = 1.dp),
            )
            if (!InputMode.touch) Spacer(Modifier.width(8.dp))
            Text(text, color = ink.copy(alpha = if (active) 1f else 0.6f), fontSize = 15.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal)
        }
    }
}

// =====================================================================
//  Emulator-Store: Emulatoren holen (Play Store bzw. offizielle Seite)
// =====================================================================

class StoreEmu(
    val name: String,
    val systems: String,
    val pkgs: List<String>,
    val play: String?,
    val url: String? = null,
    val recommended: String? = null,
    val note: String? = null,
)

fun storeEmus() = listOf(
    StoreEmu(
        "RetroArch", "GB · GBC · GBA · NES · SNES · Mega Drive · SMS · GG · Saturn · Arcade",
        listOf("com.retroarch.aarch64", "com.retroarch", "com.retroarch.ra32"), "com.retroarch.aarch64",
        recommended = tr("Retro-Konsolen", "Retro consoles"),
    ),
    StoreEmu("DuckStation", "PlayStation", listOf("com.github.stenzek.duckstation"), "com.github.stenzek.duckstation", recommended = "PS1"),
    StoreEmu(
        "NetherSX2", "PlayStation 2", listOf("xyz.aethersx2.android"), null,
        recommended = "PS2",
    ),
    StoreEmu("PPSSPP", "PlayStation Portable", listOf("org.ppsspp.ppsspp", "org.ppsspp.ppssppgold"), "org.ppsspp.ppsspp", recommended = "PSP"),
    StoreEmu(
        "Mupen64Plus FZ", "Nintendo 64",
        listOf("org.mupen64plusae.v3.fzurita", "org.mupen64plusae.v3.fzurita.pro"), "org.mupen64plusae.v3.fzurita",
        recommended = "N64",
    ),
    StoreEmu("melonDS", "Nintendo DS", listOf("me.magnum.melonds"), "me.magnum.melonds", recommended = "DS"),
    StoreEmu(
        "Azahar", "Nintendo 3DS",
        listOf("io.github.lime3ds.android", "org.azahar_emu.azahar", "org.citra.citra_emu"), "io.github.lime3ds.android",
        recommended = "3DS",
    ),
    StoreEmu("Dolphin", "GameCube · Wii", listOf("org.dolphinemu.dolphinemu"), "org.dolphinemu.dolphinemu", recommended = "GC & Wii"),
    StoreEmu("Redream", "Dreamcast", listOf("io.recompiled.redream"), "io.recompiled.redream", recommended = "Dreamcast"),
    StoreEmu("Flycast", "Dreamcast", listOf("com.flycast.emulator"), "com.flycast.emulator"),
    StoreEmu("My Boy!", "Game Boy Advance", listOf("com.fastemulator.gba"), "com.fastemulator.gba", note = tr("Kostenpflichtig", "Paid")),
)

var STORE_COLS = 4

val EMU_STORE_NAV = EmuStoreNav()

class EmuStoreNav {
    var sel by mutableIntStateOf(0)

    fun onKey(code: Int, open: (StoreEmu) -> Unit): Boolean {
        val n = storeEmus().size
        when (code) {
            KeyEvent.KEYCODE_DPAD_LEFT -> if (sel % STORE_COLS > 0) move(sel - 1) else Haptics.bump()
            KeyEvent.KEYCODE_DPAD_RIGHT -> if (sel % STORE_COLS < STORE_COLS - 1 && sel < n - 1) move(sel + 1) else Haptics.bump()
            KeyEvent.KEYCODE_DPAD_UP -> if (sel >= STORE_COLS) move(sel - STORE_COLS) else Haptics.bump()
            KeyEvent.KEYCODE_DPAD_DOWN -> when {
                sel + STORE_COLS < n -> move(sel + STORE_COLS)
                sel / STORE_COLS < (n - 1) / STORE_COLS -> move(n - 1)
                else -> Haptics.bump()
            }
            KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> storeEmus().getOrNull(sel)?.let(open)
            KeyEvent.KEYCODE_BUTTON_X, KeyEvent.KEYCODE_BUTTON_Y -> {}
            else -> return false
        }
        return true
    }

    private fun move(i: Int) {
        sel = i
        SoundFx.move()
    }
}

@Composable
fun EmuGrid(nav: EmuStoreNav, accent: Color, focused: Boolean, onOpen: (StoreEmu) -> Unit) {
    val ctx = LocalContext.current
    val pm = ctx.packageManager
    val list = storeEmus()
    // echte Icons installierter Emulatoren
    val icons = androidx.compose.runtime.remember(EmuLibrary.installed) {
        list.associate { e ->
            e.name to e.pkgs.firstNotNullOfOrNull { p ->
                try {
                    val d = pm.getApplicationIcon(p)
                    val b = android.graphics.Bitmap.createBitmap(96, 96, android.graphics.Bitmap.Config.ARGB_8888)
                    d.setBounds(0, 0, 96, 96)
                    d.draw(android.graphics.Canvas(b))
                    b.asImageBitmap()
                } catch (_: Exception) {
                    null
                }
            }
        }
    }
    LaunchedEffect(Unit) { EmuLibrary.refreshInstalled(ctx) }
    androidx.compose.foundation.layout.BoxWithConstraints {
    STORE_COLS = (maxWidth / 210.dp).toInt().coerceIn(2, 5)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        list.chunked(STORE_COLS).forEachIndexed { ri, rowItems ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                rowItems.forEachIndexed { ci, e ->
                    val i = ri * STORE_COLS + ci
                    val sel = focused && i == nav.sel
                    val inst = e.pkgs.any { it in EmuLibrary.installed }
                    val sc by animateFloatAsState(if (sel) 1.05f else 1f, spring(dampingRatio = 0.55f, stiffness = 500f), label = "emuCard")
                    Column(
                        Modifier
                            .weight(1f)
                            .graphicsLayer {
                                scaleX = sc
                                scaleY = sc
                            }
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color.White.copy(alpha = if (sel) 0.16f else 0.07f))
                            .border(if (sel) 2.dp else 0.dp, if (sel) accent else Color.Transparent, RoundedCornerShape(18.dp))
                            .clickable {
                                nav.sel = i
                                onOpen(e)
                            }
                            .padding(14.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val ic = icons[e.name]
                            if (ic != null) {
                                Image(ic, contentDescription = null, modifier = Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)))
                            } else {
                                Box(
                                    Modifier
                                        .size(36.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(accent.copy(alpha = 0.3f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Rounded.SportsEsports, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                                }
                            }
                            Spacer(Modifier.width(10.dp))
                            Text(
                                e.name,
                                color = Color.White,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            when {
                                inst -> tr("Installiert ✓", "Installed ✓")
                                e.play != null -> tr("Im Play Store", "On Play Store")
                                else -> tr("Nicht im Play Store", "Not on Play Store")
                            },
                            color = if (inst) Color(0xFF7CE0B0) else Color.White.copy(alpha = 0.55f),
                            fontSize = 12.sp,
                            maxLines = 1,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(e.systems, color = Color.White.copy(alpha = 0.75f), fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 16.sp)
                        if (e.recommended != null || e.note != null) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                e.recommended?.let { tr("Empfohlen: ", "Best for: ") + it } ?: e.note.orEmpty(),
                                color = Color.White,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (e.recommended != null) accent.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.12f))
                                    .padding(horizontal = 7.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
                // Reihe auffüllen, damit Karten gleich breit bleiben
                repeat(STORE_COLS - rowItems.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}
}
