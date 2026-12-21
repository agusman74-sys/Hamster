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
                "2. Buka game Anda. Akan muncul bulatan oranye \"C\", bulatan biru \"T\", dan panel kecil di atas layar.\n" +
                "3. Geser \"C\" tepat ke pusat analog game.\n" +
                "4. Geser \"T\" ke arah yang Anda mau (misalnya kiri atas dari C). Makin jauh T dari C, makin penuh analog ditarik.\n" +
                "5. Tekan \"▶ Mulai\". Analog akan ditarik dari C ke T dan ditahan.\n" +
                "6. Tekan \"■ Stop\" untuk melepas. Untuk mengganti arah, Stop dulu, geser T, lalu Mulai lagi.\n\n" +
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
