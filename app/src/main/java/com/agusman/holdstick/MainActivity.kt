package com.agusman.holdstick

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = (20 * resources.displayMetrics.density).toInt()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }

        val help = TextView(this).apply {
            textSize = 16f
            text = "Hold Stick\n\n" +
                "Cara pakai:\n" +
                "1. Tekan tombol di bawah, cari \"Hold Stick\", lalu aktifkan.\n" +
                "   (Android 13+: jika ditolak, buka Info Aplikasi > menu ⋮ > Izinkan setelan terbatas, lalu ulangi.)\n" +
                "2. Buka game Anda. Akan muncul bingkai oranye (dengan lubang di tengah), tombol biru ✥, dan panel kecil di atas layar.\n" +
                "3. Geser ✥ sampai LUBANG bingkai tepat di pusat analog game. Tombol − dan + mengatur besar bingkai.\n" +
                "4. Arahkan analog dengan menggeser jari di BINGKAI oranye (bukan di lubangnya), seperti menggeser analog. Analog di game akan mengikuti.\n" +
                "5. Angkat jari: sekitar 0,1 detik kemudian posisi analog ditahan. Selama jari Anda menyentuh layar, penahanan sengaja berhenti sebentar (aturan Android), lalu menyambung lagi otomatis.\n" +
                "6. Ganti arah: sentuh/geser bingkai lagi. Lepas total: tekan \"Lepas\".\n\n" +
                "Untuk menutup: matikan Hold Stick di Pengaturan Aksesibilitas."
        }
        root.addView(help)

        val b1 = Button(this).apply {
            text = "Buka Pengaturan Aksesibilitas"
            setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        }
        root.addView(b1)

        val b2 = Button(this).apply {
            text = "Info Aplikasi (izinkan setelan terbatas)"
            setOnClickListener {
                startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
                )
            }
        }
        root.addView(b2)

        setContentView(root)
    }
}
