package io.github.sds100.keymapper.base.padmapper

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.Executors
import kotlin.math.roundToInt

/**
 * Akku, Hitze, Netz und Internet-Ping fürs Schnellmenü und das Overlay.
 * Alles ohne zusätzliche Berechtigung; der Ping misst nur, wie schnell eine Verbindung
 * ins Internet (Cloudflare 1.1.1.1) zustande kommt – den Ping zum Spielserver kennt nur das Spiel.
 */
object DeviceStatus {
    class Battery(val percent: Int, val charging: Boolean, val tempC: Float)

    fun battery(ctx: Context): Battery? {
        val i = try {
            ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        } catch (_: Exception) {
            null
        } ?: return null
        val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
        if (level < 0) return null
        val status = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        val temp = i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10f
        return Battery((level * 100f / scale).roundToInt(), charging, temp)
    }

    /** Steckt ein Ladekabel – auch wenn der Akku gerade nicht geladen wird (voll, Bypass) */
    fun plugged(ctx: Context): Boolean = try {
        (ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0
    } catch (_: Exception) {
        false
    }

    /** 0 = normal … 6 = Abschaltung (PowerManager.THERMAL_STATUS_*) */
    fun thermal(ctx: Context): Int {
        if (Build.VERSION.SDK_INT < 29) return 0
        return try {
            ctx.getSystemService(PowerManager::class.java)?.currentThermalStatus ?: 0
        } catch (_: Exception) {
            0
        }
    }

    fun thermalText(s: Int): String = when {
        s <= 0 -> tr("normal", "normal")
        s == 1 -> tr("warm", "warm")
        s == 2 -> tr("warm", "warm")
        s == 3 -> tr("heiß – drosselt", "hot – throttling")
        else -> tr("sehr heiß!", "very hot!")
    }

    /** "WLAN ▂▄▆█" / "Mobil ▂▄" / "offline" */
    fun network(ctx: Context): String {
        return try {
            val cm = ctx.getSystemService(ConnectivityManager::class.java) ?: return "?"
            val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return tr("offline", "offline")
            val type = when {
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "WLAN"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> tr("Mobil", "Mobile")
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "LAN"
                else -> tr("Netz", "Net")
            }
            if (Build.VERSION.SDK_INT >= 29 && caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
                val rssi = caps.signalStrength
                if (rssi != NetworkCapabilities.SIGNAL_STRENGTH_UNSPECIFIED) {
                    val bars = when {
                        rssi >= -55 -> 4
                        rssi >= -67 -> 3
                        rssi >= -75 -> 2
                        else -> 1
                    }
                    return "$type " + "▂▄▆█".take(bars)
                }
            }
            type
        } catch (_: Exception) {
            "?"
        }
    }

    // ---- Internet-Ping (im Hintergrund) ----
    private val pinger = Executors.newSingleThreadExecutor { r -> Thread(r, "padmapper-ping").apply { isDaemon = true } }

    @Volatile
    var pingMs: Int = -1
        private set

    /** Die letzten fünf Messungen, -1 = keine Antwort */
    @Volatile
    private var pings: List<Int> = emptyList()

    @Volatile
    private var pinging = false

    /** "Ping 24 ms", mit ⚠ wenn das Netz gerade hakt (Aussetzer oder starke Schwankung) */
    fun pingText(): String {
        val p = pings
        if (p.isEmpty()) return ""
        val good = p.filter { it >= 0 }
        if (good.isEmpty()) return tr("⚠ keine Antwort", "⚠ no response")
        val shaky = good.size < p.size || good.max() - good.min() > 80 || pingMs > 150
        return (if (shaky) "⚠ " else "") + "Ping $pingMs ms"
    }

    fun refreshPing() {
        if (pinging) return
        pinging = true
        pinger.execute {
            val ms = try {
                val t0 = SystemClock.elapsedRealtimeNanos()
                Socket().use { it.connect(InetSocketAddress("1.1.1.1", 443), 1500) }
                ((SystemClock.elapsedRealtimeNanos() - t0) / 1_000_000L).toInt()
            } catch (_: Exception) {
                -1
            }
            pings = (pings + ms).takeLast(5)
            pingMs = pings.filter { it >= 0 }.sorted().let { if (it.isEmpty()) -1 else it[it.size / 2] }
            pinging = false
        }
    }

    fun duration(ms: Long): String {
        val min = ms / 60_000L
        return if (min < 60) "$min Min" else tr("${min / 60} Std ${min % 60} Min", "${min / 60} h ${min % 60} min")
    }
}
