package br.com.analisadorpro.motorista

import android.app.*
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.view.Gravity
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import java.util.Locale

class FloatingService : Service() {
    companion object {
        const val ACTION_OFFER_TEXT = "br.com.analisadorpro.motorista.OFFER_TEXT"
        const val EXTRA_OFFER_TEXT = "offer_text"
    }
    private lateinit var windowManager: WindowManager
    private var bubble: TextView? = null
    private var panel: LinearLayout? = null
    private var resultText: TextView? = null
    private val channelId = "analisador_overlay"
    private var lastPanelMessage = "Aguardando oferta da Uber ou 99 pela Acessibilidade..."

    override fun onCreate() {
        super.onCreate()
        createNotification()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        showBubble()
    }
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_OFFER_TEXT) {
            val raw = intent.getStringExtra(EXTRA_OFFER_TEXT).orEmpty()
            val parsed = analyzeOffer(raw)
            updatePanel(if (parsed.isNotBlank()) parsed else raw.take(1200).ifBlank { "Evento recebido sem texto legível." })
        } else updatePanel("Leitura por Acessibilidade pronta. Abra Uber ou 99 e aguarde uma oferta.")
        return START_STICKY
    }
    private fun createNotification() {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(channelId, "Analisador Pro", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
        val notification = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, channelId)
            .setContentTitle("Analisador Pro Motorista").setContentText("Leitura de ofertas por acessibilidade")
            .setSmallIcon(android.R.drawable.ic_dialog_info).build()
        else Notification.Builder(this).setContentTitle("Analisador Pro Motorista").setContentText("Leitura de ofertas ativa")
            .setSmallIcon(android.R.drawable.ic_dialog_info).build()
        if (Build.VERSION.SDK_INT >= 29) startForeground(7, notification, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        else startForeground(7, notification)
    }
    private fun analyzeOffer(raw: String): String {
        val text = raw.replace(Regex("\\s+"), " ")
        val money = Regex("R\\$\\s*([0-9]{1,4}(?:[.,][0-9]{1,2})?)", RegexOption.IGNORE_CASE)
            .findAll(text).mapNotNull { it.groupValues[1].replace(".", "").replace(",", ".").toDoubleOrNull() }.firstOrNull() ?: return ""
        val km = Regex("([0-9]{1,3}(?:[.,][0-9]{1,2})?)\\s*km", RegexOption.IGNORE_CASE)
            .findAll(text).mapNotNull { it.groupValues[1].replace(",", ".").toDoubleOrNull() }.filter { it in 0.1..200.0 }.take(3).toList()
        if (km.isEmpty()) return ""
        val distance = km.sum(); val perKm = money / distance; val fuel = distance * 4.45 / 9.0
        val verdict = when { perKm >= 2.60 -> "BOA OFERTA"; perKm >= 2.50 -> "NO ALVO"; perKm >= 2.20 -> "ANALISAR COM CUIDADO"; else -> "ABAIXO DO SEU ALVO" }
        return String.format(Locale("pt", "BR"), "OFERTA IDENTIFICADA\\nValor: R$ %.2f\\nDistância lida: %.1f km\\nR$/km: %.2f\\nCombustível estimado: R$ %.2f\\nApós combustível: R$ %.2f\\n%s\\nConfira embarque e retorno.", money, distance, perKm, fuel, money-fuel, verdict)
    }
    private fun showBubble() {
        val b = TextView(this).apply { text="AP"; textSize=17f; setTextColor(Color.WHITE); gravity=Gravity.CENTER; setPadding(18,14,18,14); setBackgroundColor(Color.rgb(20,120,100)); setOnClickListener { togglePanel() } }
        bubble=b
        val p=WindowManager.LayoutParams(WindowManager.LayoutParams.WRAP_CONTENT,WindowManager.LayoutParams.WRAP_CONTENT,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,PixelFormat.TRANSLUCENT).apply { gravity=Gravity.TOP or Gravity.END; x=20; y=260 }
        windowManager.addView(b,p)
    }
    private fun togglePanel() {
        if(panel!=null){windowManager.removeView(panel);panel=null;return}
        val box=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(22,18,22,18);setBackgroundColor(Color.rgb(25,35,45))}
        box.addView(TextView(this).apply{text="ANALISADOR PRO • META R$ 500";textSize=17f;setTextColor(Color.WHITE)})
        resultText=TextView(this).apply{text=lastPanelMessage;textSize=15f;setTextColor(Color.WHITE);setPadding(0,16,0,16)}
        box.addView(resultText)
        box.addView(Button(this).apply{text="Fechar painel";setOnClickListener{if(panel!=null)windowManager.removeView(panel);panel=null}})
        val p=WindowManager.LayoutParams((resources.displayMetrics.widthPixels*0.88).toInt(),WindowManager.LayoutParams.WRAP_CONTENT,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,PixelFormat.TRANSLUCENT).apply{gravity=Gravity.CENTER}
        panel=box;windowManager.addView(box,p)
    }
    private fun updatePanel(message:String){lastPanelMessage=message;Handler(mainLooper).post{resultText?.text=message}}
    override fun onDestroy(){bubble?.let{try{windowManager.removeView(it)}catch(_:Exception){}};panel?.let{try{windowManager.removeView(it)}catch(_:Exception){}};super.onDestroy()}
    override fun onBind(intent:Intent?):IBinder?=null
}