package com.agusman.holdstick

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.accessibilityservice.GestureDescription.StrokeDescription
import android.content.Intent
import android.graphics.Color
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.sqrt

/**
 * Bingkai oranye mengelilingi analog game (dengan lubang di tengah).
 * Anda menyentuh/menggeser jari di bingkai itu seperti menggeser analog.
 * Layanan ini meneruskan arahnya ke game lewat sentuhan buatan dari pusat
 * lubang, dan TETAP menahan posisinya walau jari Anda sudah diangkat.
 * Lubang di tengah dibiarkan kosong supaya sentuhan buatan sampai ke game.
 */
class HoldService : AccessibilityService() {

    private lateinit var wm: WindowManager
    private var panel: View? = null
    private var statusText: TextView? = null
    private val strips = ArrayList<View>()
    private val stripLps = ArrayList<WindowManager.LayoutParams>()
    private var handle: View? = null
    private var handleLp: WindowManager.LayoutParams? = null

    private var frameX = 0
    private var frameY = 0
    private var half = 0

    private var chainActive = false
    private var releasing = false
    private var lastStroke: StrokeDescription? = null
    private var curX = 0f
    private var curY = 0f
    private var targetX = 0f
    private var targetY = 0f
    private var segCount = 0
    private var wantHold = false
    private var userTouching = false
    private val handler = Handler(Looper.getMainLooper())
    private val restartRunnable = Runnable { tryStart() }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
    private fun holePx(): Int = dp(48)

    override fun onServiceConnected() {
        super.onServiceConnected()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        val w = resources.displayMetrics.widthPixels
        val h = resources.displayMetrics.heightPixels
        half = dp(90)
        frameX = ((w * 0.128f).toInt() - half).coerceAtLeast(0)
        frameY = ((h * 0.635f).toInt() - half).coerceAtLeast(0)
        buildFrame()
        buildHandle()
        buildPanel()
        layoutFrame()
    }

    private fun overlayParams(): WindowManager.LayoutParams {
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        )
        lp.gravity = Gravity.TOP or Gravity.START
        return lp
    }

    private fun buildFrame() {
        for (i in 0 until 4) {
            val v = View(this).apply {
                setBackgroundColor(0x55FF5722)
                setOnTouchListener { _, e ->
                    when (e.actionMasked) {
                        MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> steerTo(e.rawX, e.rawY)
                        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> fingerUp()
                    }
                    true
                }
            }
            val lp = overlayParams()
            wm.addView(v, lp)
            strips.add(v)
            stripLps.add(lp)
        }
    }

    private fun setStrip(i: Int, x: Int, y: Int, w: Int, h: Int) {
        val lp = stripLps[i]
        lp.x = x
        lp.y = y
        lp.width = w
        lp.height = h
        try { wm.updateViewLayout(strips[i], lp) } catch (_: Exception) {}
    }

    private fun layoutFrame() {
        val h0 = holePx()
        val s = half * 2
        val band = half - h0 / 2
        setStrip(0, frameX, frameY, s, band)
        setStrip(1, frameX, frameY + s - band, s, band)
        setStrip(2, frameX, frameY + band, band, h0)
        setStrip(3, frameX + s - band, frameY + band, band, h0)
        val hl = handleLp
        val hv = handle
        if (hl != null && hv != null) {
            hl.x = frameX + s + dp(8)
            hl.y = frameY + half - dp(24)
            try { wm.updateViewLayout(hv, hl) } catch (_: Exception) {}
        }
    }

    private fun buildHandle() {
        val size = dp(48)
        val tv = TextView(this).apply {
            text = "✥"
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            textSize = 22f
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(0xCC2196F3.toInt())
                setStroke(dp(2), Color.WHITE)
            }
        }
        val lp = overlayParams()
        lp.width = size
        lp.height = size
        var downX = 0f
        var downY = 0f
        var startX = 0
        var startY = 0
        tv.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = e.rawX
                    downY = e.rawY
                    startX = frameX
                    startY = frameY
                }
                MotionEvent.ACTION_MOVE -> {
                    frameX = startX + (e.rawX - downX).toInt()
                    frameY = startY + (e.rawY - downY).toInt()
                    layoutFrame()
                }
            }
            true
        }
        wm.addView(tv, lp)
        handle = tv
        handleLp = lp
    }

    private fun buildPanel() {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(4), dp(8), dp(4))
            background = GradientDrawable().apply {
                setColor(0xCC222222.toInt())
                cornerRadius = dp(16).toFloat()
            }
        }
        val release = Button(this).apply {
            isAllCaps = false
            text = "Lepas"
            setOnClickListener { release() }
        }
        val minus = Button(this).apply {
            isAllCaps = false
            text = "−"
            minWidth = 0
            minimumWidth = 0
            setOnClickListener { resize(-dp(10)) }
        }
        val plus = Button(this).apply {
            isAllCaps = false
            text = "+"
            minWidth = 0
            minimumWidth = 0
            setOnClickListener { resize(dp(10)) }
        }
        val status = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 12f
            text = "Geser ✥ agar lubang pas di pusat analog"
            setPadding(dp(8), 0, dp(4), 0)
        }
        row.addView(release)
        row.addView(minus)
        row.addView(plus)
        row.addView(status)

        val lp = overlayParams()
        lp.gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
        lp.y = dp(24)
        wm.addView(row, lp)
        panel = row
        statusText = status
    }

    private fun resize(delta: Int) {
        val cx = frameX + half
        val cy = frameY + half
        half = (half + delta).coerceIn(holePx() / 2 + dp(20), dp(220))
        frameX = cx - half
        frameY = cy - half
        layoutFrame()
    }

    private fun setStatus(s: String) {
        statusText?.text = s
    }

    private fun centerXY(): Pair<Float, Float> {
        val loc = IntArray(2)
        strips[0].getLocationOnScreen(loc)
        return Pair(loc[0] + half.toFloat(), loc[1] + half.toFloat())
    }

    // Jari Anda menyentuh/menggeser di bingkai: hanya catat arahnya.
    // (Android membatalkan sentuhan buatan bila ada sentuhan asli, jadi
    // penahanan baru dimulai setelah jari diangkat.)
    private fun steerTo(fx: Float, fy: Float) {
        userTouching = true
        handler.removeCallbacks(restartRunnable)
        if (releasing) return
        val (cx, cy) = centerXY()
        var vx = fx - cx
        var vy = fy - cy
        val len = sqrt(vx * vx + vy * vy)
        val maxLen = half.toFloat()
        if (len > maxLen && len > 0f) {
            vx = vx / len * maxLen
            vy = vy / len * maxLen
        }
        targetX = cx + vx
        targetY = cy + vy
        setStatus("Arahkan, lalu angkat jari")
    }

    private fun fingerUp() {
        userTouching = false
        if (releasing) return
        wantHold = true
        handler.removeCallbacks(restartRunnable)
        handler.postDelayed(restartRunnable, 120)
    }

    private fun tryStart() {
        if (!wantHold || chainActive || userTouching || releasing) return
        val (cx, cy) = centerXY()
        startChain(cx, cy)
    }

    private fun startChain(cx: Float, cy: Float) {
        val path = Path().apply {
            moveTo(cx, cy)
            lineTo(targetX, targetY)
        }
        val first = StrokeDescription(path, 0, 100, true)
        lastStroke = first
        curX = targetX
        curY = targetY
        chainActive = true
        releasing = false
        segCount = 0
        setStatus("Menahan...")
        send(first, false)
    }

    private fun next() {
        val prev = lastStroke ?: return
        val cont = !releasing
        val moving = cont && (targetX != curX || targetY != curY)
        val path = Path().apply {
            moveTo(curX, curY)
            if (moving) lineTo(targetX, targetY)
        }
        val dur = if (!cont) 30L else if (moving) 60L else 200L
        val s = prev.continueStroke(path, 0, dur, cont)
        if (moving) {
            curX = targetX
            curY = targetY
        }
        lastStroke = s
        send(s, !cont)
    }

    private fun send(stroke: StrokeDescription, final: Boolean) {
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        val ok = dispatchGesture(gesture, object : GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription?) {
                if (final) {
                    chainActive = false
                    releasing = false
                    lastStroke = null
                    setStatus("Dilepas")
                } else {
                    segCount++
                    if (segCount % 10 == 0) setStatus("Menahan... ($segCount)")
                    next()
                }
            }

            override fun onCancelled(gestureDescription: GestureDescription?) {
                chainActive = false
                lastStroke = null
                if (wantHold && !releasing) {
                    // Terputus (biasanya karena ada sentuhan asli). Sambung lagi.
                    setStatus("Terputus, menyambung ulang...")
                    handler.removeCallbacks(restartRunnable)
                    handler.postDelayed(restartRunnable, 300)
                } else {
                    releasing = false
                    wantHold = false
                    setStatus("Dilepas")
                }
            }
        }, null)
        if (!ok) {
            chainActive = false
            lastStroke = null
            wantHold = false
            releasing = false
            setStatus("Gagal mengirim sentuhan")
        }
    }

    private fun release() {
        wantHold = false
        handler.removeCallbacks(restartRunnable)
        if (chainActive) {
            releasing = true
            setStatus("Melepas...")
        } else {
            setStatus("Dilepas")
        }
    }

    private fun removeViews() {
        handler.removeCallbacks(restartRunnable)
        if (!::wm.isInitialized) return
        try { panel?.let { wm.removeView(it) } } catch (_: Exception) {}
        try { handle?.let { wm.removeView(it) } } catch (_: Exception) {}
        for (v in strips) {
            try { wm.removeView(v) } catch (_: Exception) {}
        }
        strips.clear()
        stripLps.clear()
        panel = null
        handle = null
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}

    override fun onInterrupt() {
        wantHold = false
        if (chainActive) releasing = true
    }

    override fun onUnbind(intent: Intent?): Boolean {
        wantHold = false
        releasing = true
        removeViews()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        removeViews()
        super.onDestroy()
    }
}
