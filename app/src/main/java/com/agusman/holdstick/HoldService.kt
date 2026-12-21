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
    private var marker: View? = null
    private var toggleBtn: Button? = null
    private var radiusLabel: TextView? = null

    private var holding = false        // pengguna ingin menahan
    private var chainActive = false    // rantai sentuhan masih berjalan
    private var lastStroke: StrokeDescription? = null
    private var endX = 0f
    private var endY = 0f
    private var radiusDp = 100

    private val segMs = 400L

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    override fun onServiceConnected() {
        super.onServiceConnected()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        buildMarker()
        buildPanel()
    }

    private fun buildMarker() {
        val size = dp(64)
        val tv = TextView(this).apply {
            text = "J"
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            textSize = 20f
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(0xAAFF5722.toInt())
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
        lp.x = dp(90)
        lp.y = (resources.displayMetrics.heightPixels * 0.6f).toInt()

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
        marker = tv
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
        val minus = Button(this).apply {
            isAllCaps = false
            text = "−"
            minWidth = 0
            minimumWidth = 0
            setOnClickListener { changeRadius(-10) }
        }
        val label = TextView(this).apply {
            setTextColor(Color.WHITE)
            text = "Jarak $radiusDp"
            setPadding(dp(8), 0, dp(8), 0)
        }
        val plus = Button(this).apply {
            isAllCaps = false
            text = "+"
            minWidth = 0
            minimumWidth = 0
            setOnClickListener { changeRadius(10) }
        }
        row.addView(toggle)
        row.addView(minus)
        row.addView(label)
        row.addView(plus)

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
        radiusLabel = label
    }

    private fun changeRadius(delta: Int) {
        radiusDp = (radiusDp + delta).coerceIn(30, 300)
        radiusLabel?.text = "Jarak $radiusDp"
    }

    private fun refreshUi() {
        toggleBtn?.text = if (holding) "■ Stop" else "▶ Mulai"
    }

    private fun toggle() {
        if (holding) {
            holding = false   // rantai akan mengirim sentuhan terakhir (lepas)
            refreshUi()
            return
        }
        if (chainActive) return
        startHold()
    }

    private fun startHold() {
        val m = marker ?: return
        val loc = IntArray(2)
        m.getLocationOnScreen(loc)
        val cx = loc[0] + m.width / 2f
        val cy = loc[1] + m.height / 2f
        val r = radiusDp * resources.displayMetrics.density
        val d = r / 1.4142f
        endX = cx - d   // kiri
        endY = cy - d   // atas

        val path = Path().apply {
            moveTo(cx, cy)
            lineTo(endX, endY)
        }
        val first = StrokeDescription(path, 0, 300, true)
        lastStroke = first
        holding = true
        chainActive = true
        refreshUi()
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
                } else {
                    next()
                }
            }

            override fun onCancelled(gestureDescription: GestureDescription?) {
                resetState()
            }
        }, null)
        if (!ok) resetState()
    }

    private fun resetState() {
        holding = false
        chainActive = false
        lastStroke = null
        refreshUi()
    }

    private fun removeViews() {
        if (!::wm.isInitialized) return
        try { panel?.let { wm.removeView(it) } } catch (_: Exception) {}
        try { marker?.let { wm.removeView(it) } } catch (_: Exception) {}
        panel = null
        marker = null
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
