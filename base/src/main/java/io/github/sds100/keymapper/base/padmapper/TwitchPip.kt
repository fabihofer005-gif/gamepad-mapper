package io.github.sds100.keymapper.base.padmapper

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.SystemClock
import android.view.Gravity
import android.view.MotionEvent
import android.view.ViewOutlineProvider
import android.view.WindowManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Kleines Twitch-Fenster über dem Spiel. Nimmt keine Berührungen an: Tipps (auch die von PadMapper)
 * gehen immer ans Spiel. Verschoben wird es über das Schnellmenü. Außerhalb eines Spiels,
 * bei ausgeschaltetem Bildschirm und während man selbst streamt, ist es weg.
 */
object TwitchPip {
    /** Fensterbreiten in dp; die erste ist für „nur Ton“ (kleinste Bildqualität) */
    private val WIDTHS = intArrayOf(84, 190, 280, 380)

    /** Der Player selbst wird immer in dieser Größe gezeichnet (Twitchs Mindestgröße) und dann verkleinert */
    private const val W = 534
    private const val H = 300

    var channel by mutableStateOf<TwItem?>(null)
        private set

    private var box: FrameLayout? = null
    private var web: WebView? = null
    private var shown = ""
    private var screen = 0 to 0

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("twitch_pip", Context.MODE_PRIVATE)

    fun size(ctx: Context) = prefs(ctx).getInt("size", 1).coerceIn(0, WIDTHS.size - 1)
    fun volume(ctx: Context) = prefs(ctx).getInt("vol", 50)

    fun sizeName(ctx: Context) = when {
        channel == null -> tr("Aus", "Off")
        size(ctx) == 0 -> tr("Mini (Ton)", "Mini (audio)")
        size(ctx) == 1 -> tr("Klein", "Small")
        size(ctx) == 2 -> tr("Mittel", "Medium")
        else -> tr("Groß", "Large")
    }

    fun start(ctx: Context, item: TwItem) {
        channel = item
        prefs(ctx).edit().putString("login", item.login).apply()
    }

    fun stop() {
        channel = null
    }

    /** Zuletzt geschauter Kanal, falls live, sonst der erste gefolgte. false = niemand live */
    fun startAny(ctx: Context): Boolean {
        val last = prefs(ctx).getString("login", null)
        val s = Twitch.streams.firstOrNull { it.login == last } ?: Twitch.streams.firstOrNull() ?: Twitch.popular.firstOrNull() ?: return false
        start(ctx, s)
        return true
    }

    /** Aus → Mini → Klein → Mittel → Groß */
    fun step(ctx: Context, d: Int): Boolean {
        if (channel == null) return if (d > 0) startAny(ctx) else true
        val n = size(ctx) + d
        if (n < 0) {
            stop()
        } else {
            prefs(ctx).edit().putInt("size", n.coerceAtMost(WIDTHS.size - 1)).apply()
            quality(ctx)
        }
        return true
    }

    fun nextChannel(ctx: Context, d: Int) {
        val l = Twitch.streams.ifEmpty { Twitch.popular }
        if (l.isEmpty()) return
        val i = l.indexOfFirst { it.login == channel?.login }
        start(ctx, l[if (i < 0) 0 else (i + d + l.size) % l.size])
    }

    fun stepVolume(ctx: Context, d: Int) {
        val v = (volume(ctx) + d * 10).coerceIn(0, 100)
        prefs(ctx).edit().putInt("vol", v).apply()
        web?.evaluateJavascript("vol(${v / 100f})", null)
    }

    private fun quality(ctx: Context) {
        web?.evaluateJavascript("qual(${size(ctx)})", null)
    }

    /** Position als Anteil des freien Platzes, damit sie nach dem Drehen/Aufklappen passt */
    fun move(ctx: Context, dx: Float, dy: Float) {
        val b = box ?: return
        val p = b.layoutParams as? WindowManager.LayoutParams ?: return
        val fw = (screen.first - p.width).coerceAtLeast(1)
        val fh = (screen.second - p.height).coerceAtLeast(1)
        prefs(ctx).edit()
            .putFloat("x", ((prefs(ctx).getFloat("x", 0.98f) * fw + dx) / fw).coerceIn(0f, 1f))
            .putFloat("y", ((prefs(ctx).getFloat("y", 0.03f) * fh + dy) / fh).coerceIn(0f, 1f))
            .apply()
    }

    /** Fenster an den gewünschten Zustand anpassen (regelmäßig und nach jeder Änderung aufgerufen) */
    fun update(ctx: Context, wm: WindowManager?, visible: Boolean, sw: Int, sh: Int, lp: (Int, Int) -> WindowManager.LayoutParams) {
        val c = channel
        if (wm == null || c == null || !visible) {
            remove(wm)
            return
        }
        screen = sw to sh
        val w = minOf(ctx.dp(WIDTHS[size(ctx)]), sw * 2 / 3)
        val h = w * H / W
        val x = (prefs(ctx).getFloat("x", 0.98f) * (sw - w)).toInt().coerceAtLeast(0)
        val y = (prefs(ctx).getFloat("y", 0.03f) * (sh - h)).toInt().coerceAtLeast(0)
        val b = box
        if (b == null) {
            val nb = FrameLayout(ctx).apply {
                background = GradientDrawable().apply {
                    cornerRadius = ctx.dp(10).toFloat()
                    setColor(Color.BLACK)
                }
                outlineProvider = ViewOutlineProvider.BACKGROUND
                clipToOutline = true
            }
            val p = lp(w, h)
            p.gravity = Gravity.TOP or Gravity.START
            p.x = x
            p.y = y
            // Ohne Hardware-Beschleunigung zeigt eine WebView kein Video
            p.flags = p.flags or WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
            try {
                wm.addView(nb, p)
            } catch (_: Exception) {
                return
            }
            box = nb
        } else {
            val p = b.layoutParams as WindowManager.LayoutParams
            if (p.width != w || p.height != h || p.x != x || p.y != y) {
                p.width = w
                p.height = h
                p.x = x
                p.y = y
                try {
                    wm.updateViewLayout(b, p)
                } catch (_: Exception) {
                }
            }
        }
        if (shown != c.login) load(ctx, c.login)
        web?.let {
            val s = w.toFloat() / ctx.dp(W)
            it.pivotX = 0f
            it.pivotY = 0f
            it.scaleX = s
            it.scaleY = s
        }
    }

    private fun remove(wm: WindowManager?) {
        val b = box ?: return
        box = null
        dropWeb(b)
        try {
            wm?.removeView(b)
        } catch (_: Exception) {
        }
    }

    private fun dropWeb(b: FrameLayout) {
        val v = web ?: return
        web = null
        shown = ""
        try {
            b.removeView(v)
            v.loadUrl("about:blank")
            v.destroy()
        } catch (_: Exception) {
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun load(ctx: Context, login: String) {
        val b = box ?: return
        dropWeb(b)
        if (!Twitch.LOGIN.matches(login)) return
        val host = ctx.packageName
        val html = """
            <!DOCTYPE html><html><head><meta name="viewport" content="width=device-width,initial-scale=1">
            <style>html,body,#p{margin:0;width:100%;height:100%;background:#000;overflow:hidden}</style></head>
            <body><div id="p"></div><script src="https://player.twitch.tv/js/embed/v1.js"></script>
            <script>
            var started=false,v=${volume(ctx) / 100f},s=${size(ctx)};
            var pl=new Twitch.Player('p',{channel:'$login',width:'100%',height:'100%',parent:['$host'],autoplay:true,muted:false});
            function vol(x){v=x;pl.setMuted(x<=0);pl.setVolume(x);}
            function qual(n){
              s=n;if(!started)return;
              var q=pl.getQualities().map(function(a){return a.group||a;});
              var want=n==0?['160p30','160p','360p30','360p']:n<3?['480p30','480p','360p30','360p']:[];
              for(var i=0;i<want.length;i++){if(q.indexOf(want[i])>=0){pl.setQuality(want[i]);return;}}
              pl.setQuality('auto');
            }
            pl.addEventListener(Twitch.Player.READY,function(){vol(v);});
            pl.addEventListener(Twitch.Player.PLAYING,function(){if(!started){started=true;vol(v);qual(s);}});
            </script></body></html>
        """.trimIndent()
        val v = WebView(ctx).apply {
            setBackgroundColor(Color.BLACK)
            settings.javaScriptEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.domStorageEnabled = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            webChromeClient = WebChromeClient()
            webViewClient = object : WebViewClient() {
                // Im Fenster gibt es nichts zu öffnen
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = request.isForMainFrame
            }
            loadDataWithBaseURL("https://$host/", html, "text/html", "utf-8", null)
        }
        b.addView(v, FrameLayout.LayoutParams(ctx.dp(W), ctx.dp(H), Gravity.TOP or Gravity.START))
        web = v
        shown = login
        // Startet der Player nicht von selbst, einmal in seine Mitte tippen
        v.postDelayed({
            if (web === v) {
                v.evaluateJavascript("started") { r ->
                    if (web === v && r != "true") {
                        val t = SystemClock.uptimeMillis()
                        for ((action, at) in listOf(MotionEvent.ACTION_DOWN to t, MotionEvent.ACTION_UP to t + 40)) {
                            val m = MotionEvent.obtain(t, at, action, v.width / 2f, v.height / 2f, 0)
                            v.dispatchTouchEvent(m)
                            m.recycle()
                        }
                    }
                }
            }
        }, 7000L)
    }
}
