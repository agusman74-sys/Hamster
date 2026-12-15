package id.agusman.hamster

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent

/** Layanan aksesibilitas yang hanya dipakai untuk mengetuk kotak hamster atas perintah pengguna. */
class HamsterClickService : AccessibilityService() {

    companion object {
        @Volatile var instance: HamsterClickService? = null
        private const val TAP_MS = 20L      // lama satu ketukan
        private const val SPACING_MS = 55L  // jarak antar ketukan
    }

    private val main = Handler(Looper.getMainLooper())

    override fun onServiceConnected() { instance = this }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}
    override fun onUnbind(intent: android.content.Intent?): Boolean { instance = null; return super.onUnbind(intent) }
    override fun onDestroy() { instance = null; super.onDestroy() }

    /** Ketuk tiap titik `repeat` kali berturut-turut. onDone(true) bila semua gerakan selesai. */
    fun tapAll(points: List<Pair<Float, Float>>, repeat: Int, onDone: (Boolean) -> Unit) {
        val taps = ArrayList<Pair<Float, Float>>()
        for (p in points) repeat(repeat) { taps.add(p) }
        val maxStrokes = GestureDescription.getMaxStrokeCount()
        fun chunk(from: Int) {
            if (from >= taps.size) { onDone(true); return }
            val to = minOf(taps.size, from + maxStrokes)
            val b = GestureDescription.Builder()
            for (i in from until to) {
                val path = Path().apply { moveTo(taps[i].first, taps[i].second) }
                b.addStroke(GestureDescription.StrokeDescription(path, (i - from) * SPACING_MS, TAP_MS))
            }
            val ok = dispatchGesture(b.build(), object : GestureResultCallback() {
                override fun onCompleted(g: GestureDescription?) { main.post { chunk(to) } }
                override fun onCancelled(g: GestureDescription?) { main.post { onDone(false) } }
            }, null)
            if (!ok) onDone(false)
        }
        chunk(0)
    }
}
