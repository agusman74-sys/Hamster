package id.agusman.hamster

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    private val reqOverlay = 11
    private val reqCapture = 12
    private val reqNotif = 13
    private lateinit var statusView: TextView

    override fun onResume() {
        super.onResume()
        val on = HamsterClickService.instance != null
        statusView.text = if (on) "Layanan Auto klik: AKTIF" else "Layanan Auto klik: belum aktif"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = (20 * resources.displayMetrics.density).toInt()
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad * 2, pad, pad)
            setBackgroundColor(Color.parseColor("#FCECD6"))
        }
        fun text(s: String, size: Float, bold: Boolean = false, color: String = "#5A3D2B") = TextView(this).apply {
            text = s; textSize = size; setTextColor(Color.parseColor(color))
            if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
            setPadding(0, 0, 0, pad / 2)
        }
        fun button(s: String, onClick: () -> Unit) = Button(this).apply {
            text = s; isAllCaps = false; setOnClickListener { onClick() }
        }
        col.addView(text("🐹 Hamster Overlay", 26f, true))
        col.addView(text(
            "Gelembung melayang di atas game. Ketuk saat papan masih kosong, lalu hamster muncul tepat di kotak yang benar. " +
                "Semua diproses di HP.", 15f
        ))
        col.addView(button("1. Izinkan tampil di atas aplikasi lain") { askOverlay() })
        col.addView(button("2. Mulai overlay") { start() })
        col.addView(text("\nAuto klik (opsional)", 16f, true))
        col.addView(text(
            "Kalau aktif, setelah hamster ditemukan aplikasi langsung mengetuk tiap kotak 2 kali, jadi tidak perlu menyentuh layar. " +
                "Perlu mengaktifkan layanan Aksesibilitas 'Hamster Overlay (Auto klik)'.", 14f, false, "#9A7B62"
        ))
        val sw = Switch(this).apply {
            text = "Auto klik hamster"
            isChecked = getSharedPreferences("hamster", MODE_PRIVATE).getBoolean("auto", true)
            setOnCheckedChangeListener { _, on -> getSharedPreferences("hamster", MODE_PRIVATE).edit().putBoolean("auto", on).apply() }
        }
        col.addView(sw)
        statusView = text("", 14f, true, "#D9822B")
        col.addView(statusView)
        col.addView(button("3. Aktifkan layanan Auto klik") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        })
        col.addView(text(
            "\nCara pakai:\n• Tekan Mulai, setujui izin rekam layar.\n• Buka game sampai papan terlihat penuh.\n" +
                "• Ketuk gelembung 🐹 untuk menampilkan hamster, ketuk lagi untuk menyembunyikan.\n" +
                "• Gelembung bisa digeser. Untuk berhenti, tekan 'Berhenti' di notifikasi.\n\n" +
                "Android 13+: kalau layanan Auto klik abu-abu/ditolak, buka Info Aplikasi Hamster Overlay → menu ⋮ → 'Izinkan setelan terbatas', lalu aktifkan lagi.\n\n" +
                "Catatan: kalau game memblokir tangkap layar, hasilnya layar hitam dan papan tidak terbaca.", 14f, false, "#9A7B62"
        ))
        setContentView(ScrollView(this).apply { addView(col) })
    }

    private fun askOverlay() {
        if (Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Izin overlay sudah aktif", Toast.LENGTH_SHORT).show()
        } else {
            startActivityForResult(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")), reqOverlay
            )
        }
    }

    private fun start() {
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Aktifkan dulu izin tampil di atas aplikasi lain", Toast.LENGTH_LONG).show()
            askOverlay(); return
        }
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), reqNotif); return
        }
        val mpm = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        startActivityForResult(mpm.createScreenCaptureIntent(), reqCapture)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == reqNotif) start() // lanjut walau notifikasi ditolak
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == reqCapture) {
            if (resultCode == RESULT_OK && data != null) {
                val i = Intent(this, OverlayService::class.java)
                    .putExtra(OverlayService.EXTRA_CODE, resultCode)
                    .putExtra(OverlayService.EXTRA_DATA, data)
                startForegroundService(i)
                Toast.makeText(this, "Overlay aktif. Buka game lalu ketuk gelembung 🐹", Toast.LENGTH_LONG).show()
                moveTaskToBack(true)
            } else {
                Toast.makeText(this, "Izin rekam layar dibatalkan", Toast.LENGTH_SHORT).show()
            }
        }
    }
}
