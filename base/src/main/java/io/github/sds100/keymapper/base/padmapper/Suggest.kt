package io.github.sds100.keymapper.base.padmapper

import android.content.Context
import android.view.KeyEvent
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.sqrt
import kotlin.random.Random

/** „Was soll ich spielen?“ – je länger ein Spiel liegt, desto eher wird es vorgeschlagen */
class SuggestPanel(private val ctx: Context, private val games: List<Game>, private val play: (String) -> Unit) : Panel() {
    class Game(val pkg: String, val label: String, val icon: ImageBitmap)

    private val shown = ArrayList<String>()
    private var pick by mutableStateOf(next())

    private fun days(pkg: String): Long? = PlayTime.lastPlayed(ctx, pkg).takeIf { it > 0 }?.let { (System.currentTimeMillis() - it) / 86_400_000L }

    private fun next(): Game? {
        // Erst wenn alle dran waren, darf sich etwas wiederholen
        if (games.all { it.pkg in shown }) shown.clear()
        val pool = games.filter { it.pkg !in shown }
        val weight = pool.map { g ->
            val w = sqrt(((days(g.pkg) ?: 30L).coerceAtMost(90L) + 0.2).toDouble())
            if (GameLibrary.isFav(ctx, g.pkg)) w * 1.5 else w
        }
        var r = Random.nextDouble() * weight.sum()
        val g = pool.getOrNull(weight.indexOfFirst {
            r -= it
            r <= 0
        }.coerceAtLeast(0)) ?: return null
        shown += g.pkg
        return g
    }

    private fun start() {
        val g = pick ?: return
        SoundFx.confirm()
        Panels.close()
        play(g.pkg)
    }

    private fun other() {
        pick = next()
        SoundFx.move()
    }

    override fun key(code: Int, repeat: Int): Boolean {
        if (repeat > 0) return true
        when (code) {
            KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> start()
            KeyEvent.KEYCODE_BUTTON_X, KeyEvent.KEYCODE_BUTTON_THUMBL, KeyEvent.KEYCODE_DPAD_RIGHT -> other()
            else -> return false
        }
        return true
    }

    @Composable
    override fun Content(accent: Color) {
        PanelCard(tr("Was soll ich spielen?", "What should I play?"), trk("A Spielen   X Anderes   B Schließen", "A Play   X Another   B Close")) {
            val g = pick
            if (g == null) {
                Text(tr("Noch keine Spiele in der Liste.", "No games in the list yet."), color = Color.White.copy(alpha = 0.7f), fontSize = 15.sp)
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(g.icon, contentDescription = null, modifier = Modifier.size(96.dp).clip(RoundedCornerShape(22.dp)))
                    Spacer(Modifier.width(20.dp))
                    Column {
                        Text(g.label, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Medium, maxLines = 2)
                        val d = days(g.pkg)
                        Text(
                            when {
                                d == null -> tr("Noch nie gespielt – wird Zeit!", "Never played – it's about time!")
                                d <= 0 -> tr("Läuft gerade gut, einfach weiterspielen.", "You're on a roll, just keep going.")
                                d == 1L -> tr("Zuletzt gestern gespielt.", "Last played yesterday.")
                                else -> tr("Seit $d Tagen nicht gespielt.", "Not played for $d days.")
                            },
                            color = accent, fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp),
                        )
                        BatteryModel.text(ctx, g.pkg)?.let {
                            Text(tr("Akku reicht $it", "Battery lasts $it"), color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp))
                        }
                    }
                }
                PanelButtons {
                    PanelButton(tr("Anderes", "Another"), false) { other() }
                    PanelButton(tr("Spielen", "Play"), true) { start() }
                }
            }
        }
    }
}
