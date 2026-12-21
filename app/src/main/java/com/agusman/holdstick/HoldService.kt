package com.agusman.holdstick

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.accessibilityservice.GestureDescription.StrokeDescription
import android.content.Intent
import android.graphics.Color
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class HoldService : AccessibilityService() {

    private lateinit var wm: WindowManager
    private var panel: View? = null
    private var cView: TextView? = null   // titik awal (pusat analog)
    private var tView: TextView? = null   // titik tujuan (arah)
    private var cLp: WindowManager.LayoutParams? = null
    private var tLp: WindowManager.LayoutParams? = null
    private var toggleBtn: Button? = null
    private var statusText: TextView? = null

    private var holding = false        // pengguna ingin menahan
    private var chainActive = false    // rantai sentuhan masih berjalan
    private var lastStroke: StrokeDescription? = null
    private var endX = 0f
    private var endY = 0f
    private var segDone = 0

    private val segMs = 400L

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    override fun onServiceConnected() {
        super.onServiceConnected()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        val w = resources.displayMetrics.widthPixels
        val h = resources.displayMetrics.heightPixels
        // posisi awal: dekat analog kiri bawah, tujuan di kiri atasnya
        val cSize = dp(56)
        val tSize = dp(44)
        val cx = (w * 0.128f).toInt()
        val cy = (h * 0.635f).toInt()
        val (cv, cl) = buildMarker("C", cSize, 0xAAFF5722.toInt(), cx - cSize / 2, cy - cSize / 2)
        val (tv, tl) = buildMarker("T", tSize, 0xAA2196F3.toInt(), cx - dp(70) - tSize / 2, cy - dp(70) - tSize / 2)
        cView = cv; cLp = cl
        tView = tv; tLp = tl
        buildPanel()
    }

    private fun buildMarker(
        label: String, size: Int, color: Int, x: Int, y: Int
    ): Pair<TextView, WindowManager.LayoutParams> {
        val tv = TextView(this).apply {
            text = label
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            textSize = 16f
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(color)
                setStroke(dp(3), Color.WHITE)
            }
        }
        val lp = WindowManager.LayoutParams(
            size, size,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        )
        lp.gravity = Gravity.TOP or Gravity.START
        lp.x = x
        lp.y = y

        var downX = 0f
        var downY = 0f
        var startX = 0
        var startY = 0
        tv.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = e.rawX
                    downY = e.rawY
                    startX = lp.x
                    startY = lp.y
                }
                MotionEvent.ACTION_MOVE -> {
                    lp.x = startX + (e.rawX - downX).toInt()
                    lp.y = startY + (e.rawY - downY).toInt()
                    wm.updateViewLayout(tv, lp)
                }
            }
            true
        }
        wm.addView(tv, lp)
        return Pair(tv, lp)
    }

    // Saat menahan, penanda dibuat "tembus sentuh" supaya sentuhan otomatis
    // jatuh ke game, bukan ke penanda ini.
    private fun setMarkersTouchable(touchable: Boolean) {
        val flags = if (touchable) {
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        } else {
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        }
        val c = cView
        val cl = cLp
        if (c != null && cl != null) {
            cl.flags = flags
            try { wm.updateViewLayout(c, cl) } catch (_: Exception) {}
        }
        val t = tView
        val tl = tLp
        if (t != null && tl != null) {
            tl.flags = flags
            try { wm.updateViewLayout(t, tl) } catch (_: Exception) {}
        }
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
        val toggle = Button(this).apply {
            isAllCaps = false
            text = "▶ Mulai"
            setOnClickListener { toggle() }
        }
        val status = TextView(this).apply {
            setTextColor(Color.WHITE)
            text = "Geser C ke pusat analog, T ke arah tujuan"
            textSize = 12f
            setPadding(dp(8), 0, dp(4), 0)
        }
        row.addView(toggle)
        row.addView(status)

        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        )
        lp.gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
        lp.y = dp(24)
        wm.addView(row, lp)

        panel = row
        toggleBtn = toggle
        statusText = status
    }

    private fun refreshUi() {
        toggleBtn?.text = if (holding) "■ Stop" else "▶ Mulai"
    }

    private fun setStatus(s: String) {
        statusText?.text = s
    }

    private fun toggle() {
        if (holding) {
            holding = false   // rantai akan mengirim sentuhan terakhir (lepas)
            refreshUi()
            setStatus("Melepas...")
            return
        }
        if (chainActive) return
        startHold()
    }

    private fun center(v: View): Pair<Float, Float> {
        val loc = IntArray(2)
        v.getLocationOnScreen(loc)
        return Pair(loc[0] + v.width / 2f, loc[1] + v.height / 2f)
    }

    private fun startHold() {
        val c = cView ?: return
        val t = tView ?: return
        val (cx, cy) = center(c)
        val (tx, ty) = center(t)
        endX = tx
        endY = ty

        val path = Path().apply {
            moveTo(cx, cy)
            lineTo(endX, endY)
        }
        val first = StrokeDescription(path, 0, 300, true)
        lastStroke = first
        holding = true
        chainActive = true
        segDone = 0
        setMarkersTouchable(false)
        refreshUi()
        setStatus("Menahan...")
        send(first, false)
    }

    private fun next() {
        val prev = lastStroke ?: return
        val cont = holding
        val path = Path().apply { moveTo(endX, endY) }
        val s = prev.continueStroke(path, 0, if (cont) segMs else 30L, cont)
        lastStroke = s
        send(s, !cont)
    }

    private fun send(stroke: StrokeDescription, final: Boolean) {
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        val ok = dispatchGesture(gesture, object : GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription?) {
                if (final) {
                    chainActive = false
                    lastStroke = null
                    setMarkersTouchable(true)
                    setStatus("Berhenti")
                } else {
                    segDone++
                    if (segDone % 5 == 0) setStatus("Menahan... ($segDone)")
                    next()
                }
            }

            override fun onCancelled(gestureDescription: GestureDescription?) {
                resetState("Dibatalkan sistem")
            }
        }, null)
        if (!ok) resetState("Gagal mengirim sentuhan")
    }

    private fun resetState(msg: String) {
        holding = false
        chainActive = false
        lastStroke = null
        setMarkersTouchable(true)
        refreshUi()
        setStatus(msg)
    }

    private fun removeViews() {
        if (!::wm.isInitialized) return
        try { panel?.let { wm.removeView(it) } } catch (_: Exception) {}
        try { cView?.let { wm.removeView(it) } } catch (_: Exception) {}
        try { tView?.let { wm.removeView(it) } } catch (_: Exception) {}
        panel = null
        cView = null
        tView = null
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}

    override fun onInterrupt() {
        holding = false
    }

    override fun onUnbind(intent: Intent?): Boolean {
        holding = false
        removeViews()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        removeViews()
        super.onDestroy()
    }
}
