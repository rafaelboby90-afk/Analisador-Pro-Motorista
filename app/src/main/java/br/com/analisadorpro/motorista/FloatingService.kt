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
        private const val FUEL_PRICE = 4.45
        private const val CONSUMPTION_KM_L = 9.0
        private const val WEEKLY_RENT = 850.0
        private const val WORK_DAYS_PER_WEEK = 5.0
        private const val HOURS_PER_DAY = 10.0
        private const val DAILY_NET_TARGET = 500.0
    }

    private lateinit var windowManager: WindowManager
    private var bubble: TextView? = null
    private var panel: LinearLayout? = null
    private var resultText: TextView? = null
    private val channelId = "analisador_overlay"
    private var lastPanelMessage = "Aguardando uma oferta da Uber ou 99..."

    override fun onCreate() {
        super.onCreate()
        createNotification()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        showBubble()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_OFFER_TEXT) {
            updatePanel(analyzeOffer(intent.getStringExtra(EXTRA_OFFER_TEXT).orEmpty()))
        } else updatePanel("Aguardando oferta da Uber ou 99...")
        return START_STICKY
    }

    private fun createNotification() {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(channelId, "Analisador Pro", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
        val notification = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, channelId)
            .setContentTitle("Analisador Pro Motorista").setContentText("Análise de ofertas ativa")
            .setSmallIcon(android.R.drawable.ic_dialog_info).build()
        else Notification.Builder(this).setContentTitle("Analisador Pro Motorista").setContentText("Análise de ofertas ativa")
            .setSmallIcon(android.R.drawable.ic_dialog_info).build()
        if (Build.VERSION.SDK_INT >= 29) startForeground(7, notification, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        else startForeground(7, notification)
    }

    private fun analyzeOffer(raw: String): String {
        val text = raw.replace("\n", " ").replace(Regex("\\s+"), " ")
        val fare = Regex("""R\$\s*([0-9]{1,4}(?:[.,][0-9]{2})?)""", RegexOption.IGNORE_CASE)
            .find(text)?.groupValues?.getOrNull(1)?.replace(",", ".")?.toDoubleOrNull()
            ?: return "NÃO FOI POSSÍVEL ANALISAR\nNão identifiquei o valor da oferta."
        val legs = Regex("""([0-9]{1,3})\s*min(?:utos?)?\s*[•·-]\s*([0-9]+(?:[.,][0-9]+)?)\s*km""", RegexOption.IGNORE_CASE)
            .findAll(text).map { Pair(it.groupValues[1].toDouble(), it.groupValues[2].replace(",", ".").toDouble()) }.toList()
        if (legs.size < 2) return "NÃO FOI POSSÍVEL ANALISAR\nValor: @@{brl(fare)}\nNão identifiquei tempo e distância de embarque e viagem. Mantenha o cartão inteiro visível."
        val pickupMin = legs[0].first
        val pickupKm = legs[0].second
        val tripMin = legs[1].first
        val tripKm = legs[1].second
        val minutes = pickupMin + tripMin
        val km = pickupKm + tripKm
        if (minutes <= 0 || km <= 0) return "NÃO FOI POSSÍVEL ANALISAR\nTempo ou distância inválidos."
        val fuelCost = km * (FUEL_PRICE / CONSUMPTION_KM_L)
        val rentShare = (WEEKLY_RENT / WORK_DAYS_PER_WEEK / HOURS_PER_DAY) * (minutes / 60.0)
        val net = fare - fuelCost - rentShare
        val netHour = net / (minutes / 60.0)
        val grossHour = fare / (minutes / 60.0)
        val rateKm = fare / km
        val accept = net > 0 && netHour >= DAILY_NET_TARGET / HOURS_PER_DAY
        val decision = if (accept) "ACEITAR" else "RECUSAR"
        val reason = if (accept) "A corrida atinge sua meta líquida por hora." else "A corrida fica abaixo da meta líquida de R$ 50,00 por hora."
        return "$decision\nRecebimento: @@{brl(fare)}\n" +
            "Embarque: @@{fmt(pickupMin)} min • @@{fmt(pickupKm)} km\n" +
            "Viagem: @@{fmt(tripMin)} min • @@{fmt(tripKm)} km\n" +
            "Total: @@{fmt(minutes)} min • @@{fmt(km)} km\n" +
            "Bruto por hora: @@{brl(grossHour)}\n" +
            "Combustível: -@@{brl(fuelCost)}\nAluguel rateado: -@@{brl(rentShare)}\n" +
            "Líquido estimado: @@{brl(net)}\nLíquido por hora: @@{brl(netHour)}\n" +
            "Receita por km total: @@{brl(rateKm)}\n$reason"
    }

    private fun brl(value: Double): String = "R$ " + String.format(Locale("pt", "BR"), "%.2f", value)
    private fun fmt(value: Double): String = String.format(Locale("pt", "BR"), "%.1f", value)

    private fun showBubble() {
        val b = TextView(this).apply {
            text = "AP"
            textSize = 17f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(18, 14, 18, 14)
            setBackgroundColor(Color.rgb(20, 120, 100))
            setOnClickListener { togglePanel() }
        }
        bubble = b
        val p = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.END; x = 20; y = 260 }
        windowManager.addView(b, p)
    }

    private fun togglePanel() {
        if (panel != null) {
            windowManager.removeView(panel)
            panel = null
            return
        }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(22, 18, 22, 18)
            setBackgroundColor(Color.rgb(25, 35, 45))
        }
        box.addView(TextView(this).apply {
            text = "ANALISADOR PRO"
            textSize = 18f
            setTextColor(Color.WHITE)
        })
        resultText = TextView(this).apply {
            text = lastPanelMessage
            textSize = 30f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(0, 24, 0, 24)
        }
        box.addView(resultText)
        box.addView(Button(this).apply {
            text = "FECHAR"
            setOnClickListener {
                if (panel != null) windowManager.removeView(panel)
                panel = null
            }
        })
        val p = WindowManager.LayoutParams(
            (resources.displayMetrics.widthPixels * 0.88).toInt(),
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.CENTER }
        panel = box
        windowManager.addView(box, p)
    }

    private fun updatePanel(message: String) {
        lastPanelMessage = message
        Handler(mainLooper).post { resultText?.text = message }
    }

    override fun onDestroy() {
        bubble?.let { try { windowManager.removeView(it) } catch (_: Exception) { } }
        panel?.let { try { windowManager.removeView(it) } catch (_: Exception) { } }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}