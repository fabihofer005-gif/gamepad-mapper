package io.github.sds100.keymapper.base.padmapper

import android.app.AlertDialog
import android.content.Context
import android.text.InputType
import android.view.KeyEvent
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import kotlinx.coroutines.delay

// =====================================================================
//  Bereich „Social → Twitch“: Reihen mit Streams, Kanälen, Clips
// =====================================================================

val TWITCH_NAV = TwitchNav()

class TwitchNav {
    var row by mutableIntStateOf(0)
    var sel by mutableIntStateOf(0)
    var page by mutableStateOf<TwPage?>(null)

    /** Aktion, die ein zweites A braucht (Abmelden, Stream beenden) */
    var ask by mutableStateOf<String?>(null)
    private var homeRow = 0
    private var homeSel = 0

    fun rows(): List<Pair<String, List<TwItem>>> {
        page?.let { return it.rows }
        val live = Twitch.streams.map { it.login }.toSet()
        val channels = Twitch.channels.map {
            if (it.login in live) TwItem(it.kind, it.id, it.login, it.name, image = it.image, live = true) else it
        }.sortedByDescending { it.live }
        val actions = listOfNotNull(
            action("search", tr("Kanal suchen", "Search channel")),
            TwitchPip.channel?.let { action("pip", tr("Spiel-Fenster aus", "Game window off") + " (${it.name})") },
            if (Live.on) action("end", if (ask == "end") trk("Nochmal A: beenden", "Press A again: end") else trk("Eigenen Stream beenden", "End your stream")) else null,
            action("logout", if (ask == "logout") trk("Nochmal A: abmelden", "Press A again: sign out") else trk("Abmelden", "Sign out") + " (${Twitch.user})"),
        )
        return listOf(
            tr("Jetzt live", "Live now") to Twitch.streams,
            tr("Kanäle, denen du folgst", "Channels you follow") to channels,
            tr("Gerade beliebt", "Popular right now") to Twitch.popular,
            tr("Mehr", "More") to actions,
        ).filter { it.second.isNotEmpty() }
    }

    private fun action(id: String, text: String) = TwItem(TwKind.ACTION, id, "", text)

    private fun show(p: TwPage) {
        if (page == null) {
            homeRow = row
            homeSel = sel
        }
        page = p
        row = 0
        sel = 0
    }

    fun back() {
        page = null
        row = homeRow
        sel = homeSel
    }

    fun open(ctx: Context, item: TwItem, watch: (TwItem) -> Unit) {
        when (item.kind) {
            TwKind.LIVE, TwKind.CLIP, TwKind.VIDEO -> watch(item)
            TwKind.CHANNEL -> show(Twitch.openChannel(ctx, item))
            TwKind.ACTION -> when {
                item.id == "search" -> search(ctx)
                item.id == "pip" -> TwitchPip.stop()
                ask != item.id -> ask = item.id
                else -> {
                    ask = null
                    if (item.id == "end") Live.stop() else Twitch.logout(ctx)
                }
            }
        }
    }

    fun search(ctx: Context) {
        val input = EditText(ctx).apply {
            hint = tr("Name des Kanals", "Channel name")
            inputType = InputType.TYPE_CLASS_TEXT
            imeOptions = EditorInfo.IME_ACTION_SEARCH
        }
        try {
            val dlg = AlertDialog.Builder(ctx, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle(tr("Twitch durchsuchen", "Search Twitch"))
                .setView(input)
                .setPositiveButton(tr("Suchen", "Search")) { _, _ ->
                    val q = input.text.toString().trim().take(60)
                    if (q.isNotEmpty()) show(Twitch.search(ctx, q))
                }
                .setNegativeButton(tr("Abbrechen", "Cancel"), null)
                .create()
            input.setOnEditorActionListener { _, _, _ ->
                dlg.getButton(AlertDialog.BUTTON_POSITIVE)?.performClick()
                true
            }
            dlg.window?.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)
            dlg.show()
            input.requestFocus()
        } catch (_: Exception) {
        }
    }

    /** true = Taste verarbeitet; L1/R1, L2/R2 (und B auf der Startseite) laufen im Hauptmenü weiter */
    fun onKey(ctx: Context, code: Int, openUrl: (String) -> Unit, watch: (TwItem) -> Unit): Boolean {
        val confirm = code == KeyEvent.KEYCODE_BUTTON_A || code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER
        val own = confirm || code in Keys.DPADS || code in OWN
        if (!confirm) ask = null
        if (!Twitch.loggedIn) {
            if (confirm) {
                SoundFx.confirm()
                Twitch.login(ctx, openUrl = openUrl)
            } else if (code == KeyEvent.KEYCODE_BUTTON_X && Twitch.code != null) {
                SoundFx.back()
                Twitch.cancelLogin()
            }
            return own
        }
        if (code == KeyEvent.KEYCODE_BUTTON_B && page != null) {
            SoundFx.back()
            back()
            return true
        }
        if (code == KeyEvent.KEYCODE_BUTTON_Y) {
            SoundFx.confirm()
            search(ctx)
            return true
        }
        if (code == KeyEvent.KEYCODE_BUTTON_START) {
            SoundFx.confirm()
            Twitch.refresh(ctx)
            return true
        }
        val rows = rows()
        if (rows.isEmpty()) return own
        val r = row.coerceIn(0, rows.size - 1)
        val list = rows[r].second
        val i = sel.coerceIn(0, list.size - 1)
        when {
            confirm -> {
                SoundFx.confirm()
                open(ctx, list[i], watch)
            }
            code == KeyEvent.KEYCODE_BUTTON_X -> if (list[i].kind != TwKind.ACTION) {
                SoundFx.confirm()
                openUrl(list[i].link)
            }
            code == KeyEvent.KEYCODE_DPAD_LEFT -> move(r, i - 1, i > 0)
            code == KeyEvent.KEYCODE_DPAD_RIGHT -> move(r, i + 1, i < list.size - 1)
            code == KeyEvent.KEYCODE_DPAD_UP -> move(r - 1, 0, r > 0)
            code == KeyEvent.KEYCODE_DPAD_DOWN -> move(r + 1, 0, r < rows.size - 1)
            else -> return false
        }
        return true
    }

    private fun move(r: Int, i: Int, ok: Boolean) {
        if (!ok) {
            Haptics.bump()
            return
        }
        row = r
        sel = i
        SoundFx.move()
    }

    private companion object {
        val OWN = setOf(KeyEvent.KEYCODE_BUTTON_X, KeyEvent.KEYCODE_BUTTON_Y, KeyEvent.KEYCODE_BUTTON_START)
    }
}

@Composable
fun TwitchTab(nav: TwitchNav, accent: Color, onOpenUrl: (String) -> Unit, onWatch: (TwItem) -> Unit) {
    val ctx = LocalContext.current
    LaunchedEffect(Unit) { Twitch.init(ctx) }
    LaunchedEffect(Twitch.loggedIn) {
        while (Twitch.loggedIn) {
            if (PadHomeVisible.now && TwitchHost.watching == null) Twitch.load(ctx.applicationContext)
            delay(60_000)
        }
    }
    if (!Twitch.loggedIn) {
        TwitchLogin(onOpenUrl)
        return
    }
    val page = nav.page
    val rows = nav.rows()
    val row = nav.row.coerceIn(0, maxOf(0, rows.size - 1))
    Column(Modifier.fillMaxSize()) {
        if (page != null) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 10.dp)) {
                Text(
                    "‹",
                    color = Color.White,
                    fontSize = 28.sp,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable {
                            SoundFx.back()
                            nav.back()
                        }
                        .padding(horizontal = 14.dp),
                )
                page.channel?.let {
                    Box(Modifier.size(44.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.1f))) { Picture(it.image) }
                    Spacer(Modifier.width(12.dp))
                }
                Text(page.title, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Twitch.error?.let { Text(it, color = WarnAmber, fontSize = 13.sp, modifier = Modifier.padding(bottom = 6.dp)) }
        if (page == null && Twitch.loadedOnce && Twitch.streams.isEmpty()) {
            Text(
                tr("Gerade ist niemand live, dem du folgst.", "Nobody you follow is live right now."),
                color = Color.White.copy(alpha = 0.55f),
                fontSize = 14.sp,
                modifier = Modifier.padding(bottom = 10.dp),
            )
        }
        if (page != null && rows.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(bottom = 60.dp), contentAlignment = Alignment.Center) {
                Text(
                    if (page.loading) tr("Wird geladen …", "Loading …") else tr("Hier gibt es nichts zu sehen.", "Nothing to see here."),
                    color = Color.White.copy(alpha = 0.65f),
                    fontSize = 16.sp,
                )
            }
            return@Column
        }
        val outer = rememberLazyListState()
        LaunchedEffect(row, page) {
            try {
                outer.animateScrollToItem(row)
            } catch (_: Exception) {
            }
        }
        LazyColumn(
            state = outer,
            verticalArrangement = Arrangement.spacedBy(22.dp),
            contentPadding = PaddingValues(bottom = 120.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            itemsIndexed(rows, key = { _, r -> r.first }) { ri, (title, list) ->
                Column {
                    Text(title, color = Color.White.copy(alpha = if (ri == row) 1f else 0.6f), fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(10.dp))
                    val st = rememberLazyListState()
                    val cur = if (ri == row) nav.sel.coerceIn(0, maxOf(0, list.size - 1)) else -1
                    LaunchedEffect(cur) {
                        if (cur >= 0) {
                            try {
                                st.animateScrollToItem(maxOf(0, cur - 1))
                            } catch (_: Exception) {
                            }
                        }
                    }
                    LazyRow(state = st, horizontalArrangement = Arrangement.spacedBy(16.dp), contentPadding = PaddingValues(start = 12.dp, end = 52.dp, top = 6.dp, bottom = 6.dp), modifier = Modifier.bleedX(12.dp)) {
                        itemsIndexed(list) { i, item ->
                            val click = {
                                nav.row = ri
                                nav.sel = i
                                SoundFx.confirm()
                                nav.open(ctx, item, onWatch)
                            }
                            when (item.kind) {
                                TwKind.CHANNEL -> ChannelTile(item, i == cur, accent, click)
                                TwKind.ACTION -> ActionTile(item, i == cur, nav.ask == item.id, click)
                                else -> VideoTile(item, i == cur, accent, click)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Picture(url: String) {
    val img = Twitch.images[url]
    LaunchedEffect(url, img == null) { if (img == null) Twitch.loadImage(url) }
    if (img != null) Image(img, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
}

@Composable
private fun scale(focused: Boolean): Float {
    val sc by animateFloatAsState(if (focused) 1.05f else 1f, spring(dampingRatio = 0.55f, stiffness = 500f), label = "tw")
    return sc
}

@Composable
private fun BoxScope.Badge(text: String, color: Color, at: Alignment) {
    Text(
        text,
        color = Color.White,
        fontSize = 11.sp,
        fontWeight = FontWeight.Medium,
        modifier = Modifier
            .align(at)
            .padding(7.dp)
            .clip(RoundedCornerShape(5.dp))
            .background(color)
            .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

private val LiveRed = Color(0xFFE0263C)

@Composable
private fun VideoTile(s: TwItem, focused: Boolean, accent: Color, onClick: () -> Unit) {
    val sc = scale(focused)
    val shape = RoundedCornerShape(14.dp)
    Column(
        Modifier
            .width(250.dp)
            .graphicsLayer {
                scaleX = sc
                scaleY = sc
            }
            .clickable(onClick = onClick),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(shape)
                .background(Color.White.copy(alpha = 0.08f))
                .border(if (focused) 2.5.dp else 0.dp, if (focused) accent else Color.Transparent, shape),
        ) {
            Picture(s.image)
            if (s.live) Badge("LIVE", LiveRed, Alignment.TopStart)
            if (s.badge.isNotBlank()) Badge(s.badge.trim(), Color.Black.copy(alpha = 0.7f), Alignment.BottomStart)
        }
        Spacer(Modifier.height(7.dp))
        Text(s.name, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (s.title.isNotEmpty()) Text(s.title, color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(s.sub, color = Color.White.copy(alpha = 0.5f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun ChannelTile(s: TwItem, focused: Boolean, accent: Color, onClick: () -> Unit) {
    val sc = scale(focused)
    Column(
        Modifier
            .width(104.dp)
            .graphicsLayer {
                scaleX = sc
                scaleY = sc
            }
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box {
            Box(
                Modifier
                    .size(88.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.1f))
                    .border(3.dp, if (focused) accent else if (s.live) LiveRed else Color.Transparent, CircleShape),
            ) { Picture(s.image) }
            if (s.live) Badge("LIVE", LiveRed, Alignment.BottomCenter)
        }
        Spacer(Modifier.height(6.dp))
        Text(
            s.name,
            color = Color.White.copy(alpha = if (focused) 1f else 0.75f),
            fontSize = 13.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun ActionTile(s: TwItem, focused: Boolean, ask: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Text(
        s.name,
        color = if (ask) WarnAmber else Color.White,
        fontSize = 14.sp,
        modifier = Modifier
            .clip(shape)
            .background(Color.White.copy(alpha = if (focused) 0.2f else 0.08f))
            .border(1.5.dp, if (focused) Color.White.copy(alpha = 0.8f) else Color.Transparent, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 11.dp),
    )
}
