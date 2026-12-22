package io.github.sds100.keymapper.base.padmapper

import android.view.KeyEvent
import android.view.MotionEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Ein Fenster über der Startseite mit eigener Tastensteuerung. Solange es offen ist, bekommt es alle Tasten. */
abstract class Panel {
    /** true = verarbeitet; sonst schließt B das Fenster */
    open fun key(code: Int, repeat: Int): Boolean = false

    /** Sticks und analoge Trigger; true = verarbeitet */
    open fun motion(e: MotionEvent): Boolean = false

    /** Zurück aus einer anderen App (z. B. den Android-Einstellungen) */
    open fun resumed() {}

    /** Beim Schließen (auch über die Zurück-Geste) */
    open fun closed() {}

    @Composable
    abstract fun Content(accent: Color)
}

object Panels {
    var top by mutableStateOf<Panel?>(null)
        private set

    fun open(p: Panel) {
        top?.closed()
        top = p
    }

    fun close() {
        top?.closed()
        top = null
    }

    /** true, wenn ein Fenster offen war (dann ist die Taste verbraucht) */
    fun key(code: Int, repeat: Int): Boolean {
        val p = top ?: return false
        if (!p.key(code, repeat) && (code == KeyEvent.KEYCODE_BUTTON_B || code == KeyEvent.KEYCODE_BUTTON_SELECT) && repeat == 0) {
            SoundFx.back()
            close()
        }
        return true
    }
}

/** Rahmen für alle Fenster: abgedunkelter Hintergrund, Karte, Titel, Tastenhinweis */
@Composable
fun PanelCard(title: String, hint: String = "", maxWidth: Dp = 560.dp, content: @Composable ColumnScope.() -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.72f))
            .clickable(remember { MutableInteractionSource() }, indication = null) { Panels.close() },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .padding(18.dp)
                .widthIn(max = maxWidth)
                .fillMaxWidth()
                .clip(RoundedCornerShape(26.dp))
                .background(Color(0xFF15171C))
                .clickable(remember { MutableInteractionSource() }, indication = null) {}
                .padding(24.dp),
        ) {
            if (title.isNotEmpty() || InputMode.touch) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(title, color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                    if (InputMode.touch) {
                        Text(
                            "✕",
                            color = Color.White.copy(alpha = 0.75f),
                            fontSize = 18.sp,
                            modifier = Modifier.clip(CircleShape).clickable { Panels.close() }.padding(horizontal = 16.dp, vertical = 10.dp),
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
            }
            content()
            // Bei Touch hat jedes Fenster eigene Knöpfe und oben ein ✕
            if (hint.isNotEmpty() && !InputMode.touch) {
                Text(PadStyle.hint(hint), color = Color.White.copy(alpha = 0.45f), fontSize = 12.sp, modifier = Modifier.padding(top = 14.dp))
            }
        }
    }
}

@Composable
fun PanelButton(text: String, active: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(CircleShape)
            .background(if (active) Color.White else Color.White.copy(alpha = 0.15f))
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 10.dp),
    ) {
        Text(text, color = if (active) Color(0xFF111111) else Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

@Composable
fun PanelButtons(content: @Composable () -> Unit) {
    Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) { content() }
}
