package id.agusman.hamster

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Toast
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.min

class OverlayService : Service() {

    companion object {
        const val EXTRA_CODE = "code"
        const val EXTRA_DATA = "data"
        const val ACTION_STOP = "id.agusman.hamster.STOP"
        private const val CHANNEL = "hamster_overlay"
    }

    private lateinit var wm: WindowManager
    private val main = Handler(Looper.getMainLooper())
    private var worker: HandlerThread? = null
    private var workerHandler: Handler? = null

    private var projection: MediaProjection? = null
    private var reader: ImageReader? = null
    private var display: VirtualDisplay? = null
    private var screenW = 0
    private var screenH = 0

    private var bubble: BubbleView? = null
    private var bubbleParams: WindowManager.LayoutParams? = null
    private var overlay: ResultView? = null

    private val lock = Any()
    private var latest: android.media.Image? = null   // frame terbaru (dipertahankan sampai dipakai)
    private var latestTime = 0L
    @Volatile private var busy = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) { stopSelf(); return START_NOT_STICKY }
        if (projection != null) return START_NOT_STICKY
        val code = intent?.getIntExtra(EXTRA_CODE, 0) ?: 0
        @Suppress("DEPRECATION")
        val data = intent?.getParcelableExtra<Intent>(EXTRA_DATA)
        if (data == null) { stopSelf(); return START_NOT_STICKY }

        startAsForeground()
        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val mpm = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        projection = mpm.getMediaProjection(code, data)
        if (projection == null) { stopSelf(); return START_NOT_STICKY }
        projection!!.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() { main.post { stopSelf() } }
        }, main)

        worker = HandlerThread("hamster-worker").also { it.start() }
        workerHandler = Handler(worker!!.looper)
        setupCapture()
        showBubble()
        return START_NOT_STICKY
    }

    private fun startAsForeground() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Hamster Overlay", NotificationManager.IMPORTANCE_LOW))
        val stop = PendingIntent.getService(
            this, 0, Intent(this, OverlayService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        @Suppress("DEPRECATION")
        val n = Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setContentTitle("Hamster Overlay aktif")
            .setContentText("Ketuk gelembung 🐹 di atas game")
            .setOngoing(true)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Berhenti", stop)
            .build()
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        } else {
            startForeground(1, n)
        }
    }

    private fun realSize(): Pair<Int, Int> {
        return if (Build.VERSION.SDK_INT >= 30) {
            val b = wm.currentWindowMetrics.bounds
            Pair(b.width(), b.height())
        } else {
            val m = android.util.DisplayMetrics()
            @Suppress("DEPRECATION") wm.defaultDisplay.getRealMetrics(m)
            Pair(m.widthPixels, m.heightPixels)
        }
    }

    private fun setupCapture() {
        val (w, h) = realSize()
        screenW = w; screenH = h
        val dpi = resources.displayMetrics.densityDpi
        val r = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 3)
        reader = r
        r.setOnImageAvailableListener({ rd ->
            val img = try { rd.acquireLatestImage() } catch (e: Exception) { null }
            if (img != null) {
                synchronized(lock) {
                    latest?.close()
                    latest = img
                    latestTime = SystemClock.uptimeMillis()
                }
            }
        }, workerHandler)
        display = projection!!.createVirtualDisplay(
            "hamster-capture", w, h, dpi, DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, r.surface, null, null
        )
    }

    private fun copyFrame(img: android.media.Image): Triple<IntArray, Int, Int> {
        val w = img.width; val h = img.height
        val plane = img.planes[0]
        val rs = plane.rowStride
        val ib = plane.buffer.order(ByteOrder.nativeOrder()).asIntBuffer()
        val px = IntArray(w * h)
        if (rs == w * 4) ib.get(px, 0, w * h)
        else for (y in 0 until h) { ib.position(y * rs / 4); ib.get(px, y * w, w) }
        return Triple(px, w, h)
    }

    /**
     * Ambil frame terbaru. Utamakan frame yang tiba sesudah ketukan (`since`); bila layar statis dan
     * tidak ada frame baru sampai `deadline`, pakai frame terakhir yang ada. null bila belum ada frame sama sekali.
     */
    private fun grabFrame(since: Long, deadline: Long): Triple<IntArray, Int, Int>? {
        while (true) {
            val now = SystemClock.uptimeMillis()
            synchronized(lock) {
                val img = latest
                if (img != null && (latestTime >= since || now >= deadline)) {
                    latest = null
                    try { return copyFrame(img) } finally { img.close() }
                }
            }
            if (now >= deadline + 1500) return null // belum pernah ada frame
            SystemClock.sleep(8)
        }
    }

    private fun runSolve() {
        val t0 = SystemClock.uptimeMillis()
        workerHandler?.post {
            try {
                // beri waktu ~2 frame agar gelembung benar-benar hilang dari layar, lalu ambil frame terbaru
                SystemClock.sleep(70)
                val frame = grabFrame(t0, t0 + 600)
                if (frame == null) { fail("Layar belum tertangkap. Tutup overlay dari notifikasi lalu Mulai lagi."); return@post }
                val out = Solver.analyze(frame.first, frame.second, frame.third, 0, true)
                val res = out.result
                when {
                    res == null -> fail(out.error ?: "Papan tidak terbaca")
                    res.solutions.isEmpty() -> fail("Tidak ada susunan yang cocok. Pastikan seluruh papan terlihat.")
                    else -> main.post { deliver(res, res.solutions[0]) }
                }
            } catch (e: Throwable) {
                fail("Gagal: ${e.message}")
            }
        }
    }

    private fun fail(msg: String) {
        busy = false
        main.post { restoreBubble(); toast(msg) }
    }

    private fun deliver(res: Solver.Result, sol: IntArray) {
        val prefs = getSharedPreferences("hamster", Context.MODE_PRIVATE)
        val clicker = HamsterClickService.instance
        if (prefs.getBoolean("auto", true) && clicker != null) {
            val pts = (0 until res.n).map { r ->
                val xs = res.xs[sol[r]]; val ys = res.ys[r]
                Pair((xs[0] + xs[1]) / 2f, (ys[0] + ys[1]) / 2f)
            }
            // gelembung disembunyikan dan tidak bisa disentuh selama mengetuk
            setBubbleTouchable(false)
            clicker.tapAll(pts, 2) { ok ->
                busy = false
                setBubbleTouchable(true)
                restoreBubble()
                if (!ok) toast("Auto klik terhenti. Coba lagi.")
            }
        } else {
            busy = false
            restoreBubble()
            showResult(res, sol)
            if (res.solutions.size > 1) toast("Ada lebih dari satu susunan, ditampilkan yang pertama")
        }
    }

    private fun setBubbleTouchable(on: Boolean) {
        val b = bubble ?: return
        val p = bubbleParams ?: return
        p.flags = if (on) p.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
        else p.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        runCatching { wm.updateViewLayout(b, p) }
    }

    // ---------- tampilan ----------

    private fun overlayType() = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY

    private fun showBubble() {
        val d = resources.displayMetrics.density
        val size = (56 * d).toInt()
        val lp = WindowManager.LayoutParams(
            size, size, overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.START; x = (12 * d).toInt(); y = (200 * d).toInt() }
        val v = BubbleView(this)
        bubble = v; bubbleParams = lp
        wm.addView(v, lp)
    }

    private fun restoreBubble() { bubble?.alpha = 1f }

    private fun onBubbleTap() {
        if (overlay != null) { removeResult(); return }
        if (busy) return
        busy = true
        bubble?.alpha = 0f   // sembunyikan gelembung agar tidak ikut tertangkap
        runSolve()
    }

    private fun showResult(res: Solver.Result, sol: IntArray) {
        removeResult()
        val lp = WindowManager.LayoutParams(
            screenW, screenH, overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START; x = 0; y = 0
            if (Build.VERSION.SDK_INT >= 30) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            } else if (Build.VERSION.SDK_INT >= 28) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        val v = ResultView(this, res, sol)
        overlay = v
        wm.addView(v, lp)
        // gelembung harus tetap di atas hasil: pasang ulang
        bubble?.let { b -> bubbleParams?.let { p -> runCatching { wm.removeView(b); wm.addView(b, p) } } }
    }

    private fun removeResult() {
        overlay?.let { runCatching { wm.removeView(it) } }
        overlay = null
    }

    private fun toast(s: String) = main.post { Toast.makeText(applicationContext, s, Toast.LENGTH_LONG).show() }

    override fun onDestroy() {
        removeResult()
        bubble?.let { runCatching { wm.removeView(it) } }
        bubble = null
        display?.release()
        synchronized(lock) { latest?.close(); latest = null }
        reader?.close()
        runCatching { projection?.stop() }
        projection = null
        worker?.quitSafely()
        super.onDestroy()
    }

    // ---------- view ----------

    private inner class BubbleView(ctx: Context) : View(ctx) {
        private val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F3A756") }
        private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; color = Color.WHITE; strokeWidth = 4f
        }
        private val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
        private var downX = 0f; private var downY = 0f; private var startX = 0; private var startY = 0
        private var moved = false

        override fun onDraw(c: Canvas) {
            val r = min(width, height) / 2f
            c.drawCircle(width / 2f, height / 2f, r - 3f, bg)
            c.drawCircle(width / 2f, height / 2f, r - 3f, ring)
            txt.textSize = r * 1.1f
            c.drawText("🐹", width / 2f, height / 2f + txt.textSize * 0.35f, txt)
        }

        override fun onTouchEvent(e: MotionEvent): Boolean {
            val p = bubbleParams ?: return false
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = e.rawX; downY = e.rawY; startX = p.x; startY = p.y; moved = false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - downX; val dy = e.rawY - downY
                    if (abs(dx) > 12 || abs(dy) > 12) moved = true
                    if (moved) {
                        p.x = startX + dx.toInt(); p.y = startY + dy.toInt()
                        wm.updateViewLayout(this, p)
                    }
                }
                MotionEvent.ACTION_UP -> if (!moved) onBubbleTap()
            }
            return true
        }
    }

    private inner class ResultView(ctx: Context, val res: Solver.Result, val sol: IntArray) : View(ctx) {
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(225, 255, 255, 255) }
        private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; color = Color.parseColor("#D9822B")
        }
        private val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }

        override fun onDraw(c: Canvas) {
            for (r in 0 until res.n) {
                val xs = res.xs[sol[r]]; val ys = res.ys[r]
                val cx = (xs[0] + xs[1]) / 2f; val cy = (ys[0] + ys[1]) / 2f
                val s = min(xs[1] - xs[0], ys[1] - ys[0]).toFloat()
                stroke.strokeWidth = s * 0.06f
                c.drawCircle(cx, cy, s * 0.46f, fill)
                c.drawCircle(cx, cy, s * 0.46f, stroke)
                txt.textSize = s * 0.62f
                c.drawText("🐹", cx, cy + s * 0.22f, txt)
            }
        }
    }
}
