package io.github.sds100.keymapper.base.padmapper

import android.view.KeyEvent
import android.view.MotionEvent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView

/** Treffer der Suche: Spiel, Store-Spiel, ROM oder Einstellung */
class Hit(val title: String, val kind: String, val icon: ImageBitmap?, val run: () -> Unit)

/** Suche über alles, getippt mit der Controller-Tastatur (eingebaut, braucht keine Einrichtung) */
class SearchPanel(private val find: (String) -> List<Hit>) : Panel() {
    private var query by mutableStateOf("")
    private var cursor = 0
    private var sel by mutableIntStateOf(0)
    private var inHits by mutableStateOf(false)
    private var hits: List<Hit> = emptyList()
    private var keys: PadKeysView? = null

    private fun set(q: String, at: Int) {
        query = q.take(40)
        cursor = at.coerceIn(0, query.length)
        sel = 0
    }

    private val target = object : TypeTarget {
        override fun insert(text: String) = set(query.take(cursor) + text + query.drop(cursor), cursor + text.length)
        override fun backspace() {
            if (cursor > 0) set(query.take(cursor - 1) + query.drop(cursor), cursor - 1)
        }
        override fun moveCursor(d: Int) {
            cursor = (cursor + d).coerceIn(0, query.length)
        }
        override fun enter() = go(sel)
        override fun close() {
            SoundFx.back()
            Panels.close()
        }
        override fun before() = query.take(cursor)
        override fun replace(n: Int, text: String) = set(query.take(cursor - n) + text.trimEnd() + query.drop(cursor), cursor - n + text.trimEnd().length)
        override val secret = false
        override val enterLabel get() = tr("Öffnen", "Open")
        override val switchKeyboard: (() -> Unit)? = null
        override fun leaveUp(): Boolean {
            if (hits.isEmpty()) return false
            inHits = true
            SoundFx.move()
            return true
        }
    }

    private fun go(i: Int) {
        val h = hits.getOrNull(i) ?: return
        SoundFx.confirm()
        Panels.close()
        h.run()
    }

    override fun key(code: Int, repeat: Int): Boolean {
        if (inHits) {
            when (code) {
                KeyEvent.KEYCODE_DPAD_LEFT -> if (sel > 0) {
                    sel--
                    SoundFx.move()
                }
                KeyEvent.KEYCODE_DPAD_RIGHT -> if (sel < hits.size - 1) {
                    sel++
                    SoundFx.move()
                }
                KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_BUTTON_START -> if (repeat == 0) go(sel)
                KeyEvent.KEYCODE_DPAD_DOWN -> {
                    inHits = false
                    SoundFx.move()
                }
                KeyEvent.KEYCODE_BUTTON_B -> target.close()
                KeyEvent.KEYCODE_DPAD_UP -> {}
                else -> {
                    inHits = false
                    keys?.onPad(code, repeat)
                }
            }
            return true
        }
        return keys?.onPad(code, repeat) == true
    }

    override fun motion(e: MotionEvent): Boolean = !inHits && keys?.onStick(e) == true

    @Composable
    override fun Content(accent: Color) {
        val found = remember(query) { find(query.trim()) }
        hits = found
        val st = rememberLazyListState()
        LaunchedEffect(sel, query) { if (found.isNotEmpty()) st.animateScrollToItem((sel - 1).coerceAtLeast(0)) }
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.82f))
                .clickable(remember { MutableInteractionSource() }, indication = null) { Panels.close() },
        ) {
            Column(Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(top = 26.dp)) {
                Row(Modifier.padding(horizontal = 32.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Search, contentDescription = null, tint = accent, modifier = Modifier.size(28.dp))
                    Spacer(Modifier.width(14.dp))
                    Text(
                        query.ifEmpty { tr("Spiele, Store, ROMs, Einstellungen …", "Games, store, ROMs, settings …") },
                        color = Color.White.copy(alpha = if (query.isEmpty()) 0.45f else 1f),
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Light,
                        maxLines = 1,
                    )
                }
                if (found.isEmpty()) {
                    Text(tr("Nichts gefunden", "Nothing found"), color = Color.White.copy(alpha = 0.5f), fontSize = 15.sp, modifier = Modifier.padding(32.dp))
                }
                LazyRow(
                    state = st,
                    contentPadding = PaddingValues(horizontal = 32.dp, vertical = 18.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    itemsIndexed(found) { i, h ->
                        val on = i == sel
                        Column(
                            Modifier
                                .width(124.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(Color.White.copy(alpha = if (on && inHits) 0.2f else 0.08f))
                                .border(2.dp, if (on) accent.copy(alpha = if (inHits) 1f else 0.4f) else Color.Transparent, RoundedCornerShape(18.dp))
                                .clickable { go(i) }
                                .padding(12.dp),
                        ) {
                            if (h.icon != null) {
                                Image(h.icon, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(64.dp).clip(RoundedCornerShape(14.dp)))
                            } else {
                                Box(Modifier.size(64.dp).clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = 0.1f)), contentAlignment = Alignment.Center) {
                                    Icon(Icons.Rounded.Settings, contentDescription = null, tint = Color.White.copy(alpha = 0.7f))
                                }
                            }
                            Text(h.title, color = Color.White, fontSize = 13.sp, maxLines = 2, minLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
                            Text(h.kind, color = Color.White.copy(alpha = 0.5f), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            AndroidView(
                factory = { c -> PadKeysView(c, target).also { keys = it } },
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
            )
        }
    }
}
