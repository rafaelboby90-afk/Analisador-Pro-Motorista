package br.com.analisadorpro.motorista

import android.app.*
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.view.*
import android.widget.*

class FloatingService : Service() {
    private lateinit var windowManager: WindowManager
    private var bubble: View? = null
    private var panel: View? = null
    private val channelId = "analisador_overlay"

    override fun onCreate() {
        super.onCreate()
        createNotification()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        showBubble()
    }

    private fun createNotification() {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(channelId, "Analisador Pro", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
        val notification = Notification.Builder(this, channelId)
            .setContentTitle("Analisador Pro Motorista")
            .setContentText("Bolha flutuante ativa")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .build()
        startForeground(7, notification)
    }

    private fun params(): WindowManager.LayoutParams {
        val type = if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                   else WindowManager.LayoutParams.TYPE_PHONE
        return WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            type, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.END; x = 24; y = 260 }
    }

    private fun showBubble() {
        val b = TextView(this).apply {
            text = "AP"; textSize = 17f; setTextColor(0xFFFFFFFF.toInt())
            gravity = Gravity.CENTER; setPadding(18, 14, 18, 14)
            setBackgroundResource(android.R.drawable.btn_default)
            setOnClickListener { togglePanel() }
        }
        bubble = b
        windowManager.addView(b, params())
    }

    private fun togglePanel() {
        if (panel != null) {
            windowManager.removeView(panel); panel = null; return
        }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(22, 18, 22, 18)
            setBackgroundColor(0xFFF4F6F8.toInt())
        }
        box.addView(TextView(this).apply { text = "Análise de corrida"; textSize = 18f })
        box.addView(TextView(this).apply {
            text = "Aguardando leitura da oferta…\n\nPerfil: seletivo\nAlvo: R$ 2,50/km\nMeta líquida: R$ 300/dia\n\nNesta versão, a recomendação é demonstrativa."
            textSize = 14f
        })
        box.addView(Button(this).apply { text = "Fechar"; setOnClickListener {
            windowManager.removeView(box); panel = null
        }})
        val p = params().apply {
            width = 300; height = WindowManager.LayoutParams.WRAP_CONTENT
            flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
            y = 340
        }
        panel = box
        windowManager.addView(box, p)
    }

    override fun onDestroy() {
        bubble?.let { windowManager.removeView(it) }
        panel?.let { windowManager.removeView(it) }
        super.onDestroy()
    }
    override fun onBind(intent: Intent?): IBinder? = null
}
