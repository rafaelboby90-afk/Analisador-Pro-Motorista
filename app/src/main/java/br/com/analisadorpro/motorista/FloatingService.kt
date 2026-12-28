package br.com.analisadorpro.motorista

import android.app.*
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.graphics.drawable.GradientDrawable
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import java.util.Locale

class FloatingService : Service() {
    companion object {
        const val ACTION_OFFER_TEXT = "br.com.analisadorpro.motorista.OFFER_TEXT"
        const val ACTION_HIDE_PANEL = "br.com.analisadorpro.motorista.HIDE_PANEL"
        const val EXTRA_OFFER_TEXT = "offer_text"
        private const val FUEL_PRICE = 4.45
        private const val CONSUMPTION_KM_L = 9.0
        private const val WEEKLY_RENT = 850.0
        private const val WORK_DAYS_PER_WEEK = 5.0
        private const val HOURS_PER_DAY = 10.0
        private const val IDEAL_PROFIT_MARGIN = 50.0
        private const val MIN_ACCEPTABLE_MARGIN = 40.0
    }

    private lateinit var windowManager: WindowManager
    private var bubble: TextView? = null
    private var panel: LinearLayout? = null
    private var verdictText: TextView? = null
    private var ratingText: TextView? = null
    private var detailsText: TextView? = null
    private val channelId = "analisador_overlay"
    private var lastPanelMessage = "Aguardando uma oferta da Uber ou 99..."

    override fun onCreate() {
        super.onCreate()
        createNotification()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        if (Build.VERSION.SDK_INT < 23 || android.provider.Settings.canDrawOverlays(this)) showBubble()
        else stopSelf()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_OFFER_TEXT -> updatePanel(analyzeOffer(intent.getStringExtra(EXTRA_OFFER_TEXT).orEmpty()))
            ACTION_HIDE_PANEL -> hidePanel()
        }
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

    private data class Leg(val minutes: Double, val km: Double)

    private fun analyzeOffer(raw: String): String {
        val text = raw.replace("\n", " ").replace(Regex("\\s+"), " ")
        // Quando o OCR também enxerga o painel flutuante, seus valores podem
        // contaminar a oferta seguinte. Priorize o trecho do cartão da Uber.
        val uberCardStart = Regex("""Uber\\s*X|UberX|Exclusivo""", RegexOption.IGNORE_CASE).find(text)?.range?.first
        val cardText = if (uberCardStart != null) text.substring(uberCardStart) else text
        val fareRegex = Regex("""R\\$\\s*([0-9]{1,4}(?:[.,][0-9]{1,2})?)""", RegexOption.IGNORE_CASE)
        val fareMatch = fareRegex.findAll(cardText).firstOrNull { match ->
            !cardText.substring(match.range.last + 1).trimStart().startsWith("/km", ignoreCase = true)
        } ?: fareRegex.findAll(text).firstOrNull { match ->
            !text.substring(match.range.last + 1).trimStart().startsWith("/km", ignoreCase = true)
        } ?: return "AGUARDANDO OFERTA VÁLIDA\\nNão consegui identificar o valor da corrida. Deixe o cartão inteiro visível."
        val fare = fareMatch.groupValues[1].replace(",", ".").toDoubleOrNull()
            ?: return "NÃO FOI POSSÍVEL LER O VALOR DA OFERTA"

        // Nota e etapas são lidas prioritariamente dentro do cartão, não do painel.
        val ratingPatterns = listOf(
            Regex("""(?:★|☆|star)?\\s*([0-5][.,][0-9]{2})\\s*[（(]\\s*[0-9]{1,6}\\s*[）)]""", RegexOption.IGNORE_CASE),
            Regex("""(?:★|☆|star)\\s*([0-5][.,][0-9]{2})""", RegexOption.IGNORE_CASE)
        )
        val ratingMatch = ratingPatterns.asSequence().mapNotNull { it.find(cardText) }.firstOrNull()
            ?: ratingPatterns.asSequence().mapNotNull { it.find(text) }.firstOrNull()
        val passengerRating = ratingMatch?.groupValues?.get(1)?.replace(",", ".")?.toDoubleOrNull()

        val patterns = listOf(
            Regex("""([0-9]{1,3}(?:[.,][0-9]+)?)\s*min(?:utos?)?\s*[•·|,( -]+\s*([0-9]+(?:[.,][0-9]+)?)\s*km""", RegexOption.IGNORE_CASE),
            Regex("""([0-9]+(?:[.,][0-9]+)?)\s*km\s*[•·|,( -]+\s*([0-9]{1,3}(?:[.,][0-9]+)?)\s*min(?:utos?)?""", RegexOption.IGNORE_CASE)
        )
        val legs = mutableListOf<Leg>()
        for ((index, pattern) in patterns.withIndex()) {
            for (match in pattern.findAll(cardText)) {
                val first = match.groupValues[1].replace(",", ".").toDoubleOrNull() ?: continue
                val second = match.groupValues[2].replace(",", ".").toDoubleOrNull() ?: continue
                legs.add(if (index == 0) Leg(first, second) else Leg(second, first))
            }
            if (legs.size >= 2) break
        }
        if (legs.size < 2) return "OFERTA DETECTADA\nValor: ${brl(fare)}\nNão consegui confirmar tempo e distância do embarque e da viagem. Não vou chutar os dados."

        val pickup = legs[0]
        val trip = legs[1]
        val totalMinutes = pickup.minutes + trip.minutes
        val totalKm = pickup.km + trip.km
        if (totalMinutes <= 0.0 || totalKm <= 0.0) return "NÃO FOI POSSÍVEL ANALISAR\nTempo ou distância inválidos."

        val fuelCost = totalKm * (FUEL_PRICE / CONSUMPTION_KM_L)
        val rentPerHour = WEEKLY_RENT / WORK_DAYS_PER_WEEK / HOURS_PER_DAY
        val rentShare = rentPerHour * (totalMinutes / 60.0)
        val net = fare - fuelCost - rentShare
        val netPerHour = net / (totalMinutes / 60.0)
        val grossPerHour = fare / (totalMinutes / 60.0)
        val farePerKm = fare / totalKm
        val profitMargin = if (fare > 0.0) (net / fare) * 100.0 else 0.0
        val profitable = net > 0.0 && profitMargin >= MIN_ACCEPTABLE_MARGIN
        val verdict = if (profitable) "ACEITAR" else "RECUSAR"
        val reason = when {
            net <= 0.0 -> "A corrida não cobre os custos estimados."
            profitMargin < 30.0 -> "Margem muito baixa: abaixo de 30%."
            profitMargin < MIN_ACCEPTABLE_MARGIN -> "Margem abaixo do mínimo recomendado de 40%."
            profitMargin < IDEAL_PROFIT_MARGIN -> "Boa margem. A referência ideal é 50%."
            else -> "Excelente margem: atingiu ou superou os 50%."
        }
        return "$verdict\n" +
            "Corrida: ${brl(fare)}\n" +
            "Distância: ${number(totalKm)} km • ${number(totalMinutes)} min\n" +
            "Lucro líquido: ${brl(net)}\n" +
            "Margem: ${number(profitMargin)}%\n" +
            "Nota do passageiro: ${passengerRating?.let { number(it) } ?: "Não identificada"}"
    }

    private fun brl(value: Double): String = "R$ " + String.format(Locale("pt", "BR"), "%.2f", value)
    private fun number(value: Double): String = String.format(Locale("pt", "BR"), "%.1f", value)

    private fun showBubble() {
        val params = WindowManager.LayoutParams(
            dp(44), dp(44),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.END; x = 8; y = dp(260) }

        val touchSlop = ViewConfiguration.get(this).scaledTouchSlop
        val view = TextView(this).apply {
            text = "AP"
            textSize = 14f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            alpha = 0.78f
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.rgb(20, 120, 100))
            }
            setOnTouchListener(object : View.OnTouchListener {
                private var downX = 0f
                private var downY = 0f
                private var startX = 0
                private var startY = 0
                private var dragging = false

                override fun onTouch(v: View, event: MotionEvent): Boolean {
                    when (event.action) {
                        MotionEvent.ACTION_DOWN -> {
                            downX = event.rawX
                            downY = event.rawY
                            startX = params.x
                            startY = params.y
                            dragging = false
                            return true
                        }
                        MotionEvent.ACTION_MOVE -> {
                            val dx = (event.rawX - downX).toInt()
                            val dy = (event.rawY - downY).toInt()
                            if (kotlin.math.abs(dx) > touchSlop || kotlin.math.abs(dy) > touchSlop) dragging = true
                            if (dragging) {
                                params.x = (startX - dx).coerceAtLeast(0)
                                params.y = (startY + dy).coerceAtLeast(0)
                                try { windowManager.updateViewLayout(v, params) } catch (_: Exception) {}
                            }
                            return true
                        }
                        MotionEvent.ACTION_UP -> {
                            if (!dragging) togglePanel()
                            return true
                        }
                    }
                    return true
                }
            })
        }
        bubble = view
        windowManager.addView(view, params)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun togglePanel() {
        if (panel != null) {
            hidePanel()
        } else {
            showPanel()
        }
    }

    private fun showPanel() {
        if (panel != null) return
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(16, 12, 16, 12)
            background = GradientDrawable().apply {
                setColor(Color.rgb(25, 35, 45))
                cornerRadius = dp(14).toFloat()
            }
        }
        box.addView(TextView(this).apply {
            text = "ANALISADOR PRO"
            textSize = 15f
            setTextColor(Color.WHITE)
        })
        verdictText = TextView(this).apply {
            text = "AGUARDANDO"
            textSize = 30f
            setTypeface(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(0, dp(12), 0, dp(8))
        }
        box.addView(verdictText)
        ratingText = TextView(this).apply {
            textSize = 19f
            setTypeface(Typeface.DEFAULT, Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(8))
        }
        box.addView(ratingText)
        detailsText = TextView(this).apply {
            textSize = 17f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setLineSpacing(dp(4).toFloat(), 1.0f)
            setPadding(dp(4), dp(6), dp(4), dp(12))
        }
        box.addView(detailsText)
        renderPanelMessage(lastPanelMessage)
        box.addView(Button(this).apply {
            text = "FECHAR"
            setOnClickListener { hidePanel() }
        })
        val params = WindowManager.LayoutParams(
            (resources.displayMetrics.widthPixels * 0.82).toInt(),
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = dp(90)
        }
        panel = box
        windowManager.addView(box, params)
    }

    private fun hidePanel() {
        panel?.let { try { windowManager.removeView(it) } catch (_: Exception) {} }
        panel = null
        verdictText = null
        ratingText = null
        detailsText = null
    }

    private fun updatePanel(message: String) {
        lastPanelMessage = message
        Handler(mainLooper).post {
            if (message.startsWith("ACEITAR") || message.startsWith("RECUSAR")) {
                showPanel()
            }
            renderPanelMessage(message)
        }
    }

    private fun renderPanelMessage(message: String) {
        val lines = message.lines()
        val verdict = lines.firstOrNull().orEmpty().trim()
        val isAccept = verdict == "ACEITAR"
        val isDecline = verdict == "RECUSAR"
        verdictText?.apply {
            text = when {
                isAccept -> "ACEITAR"
                isDecline -> "RECUSAR"
                else -> verdict
            }
            setTextColor(when {
                isAccept -> Color.rgb(40, 220, 110)
                isDecline -> Color.rgb(255, 75, 75)
                else -> Color.WHITE
            })
            textSize = if (isAccept || isDecline) 32f else 21f
        }
        val ratingLine = lines.firstOrNull { it.startsWith("Nota do passageiro:") }.orEmpty()
        val ratingValue = Regex("""([0-5][.,][0-9]{2})""").find(ratingLine)?.groupValues?.get(1)?.replace(",", ".")?.toDoubleOrNull()
        ratingText?.apply {
            text = if (ratingValue != null) "NOTA DO PASSAGEIRO  ${String.format(Locale("pt", "BR"), "%.2f", ratingValue)}" else "NOTA DO PASSAGEIRO  Não identificada"
            setTextColor(when {
                ratingValue == null -> Color.LTGRAY
                ratingValue < 4.80 -> Color.rgb(255, 75, 75)
                ratingValue > 4.80 -> Color.rgb(40, 220, 110)
                else -> Color.WHITE
            })
        }
        val summaryLines = lines.drop(1).map { it.trim() }.filter { line ->
            line.startsWith("Corrida:") ||
            line.startsWith("Distância:") ||
            line.startsWith("Lucro líquido:") ||
            line.startsWith("Margem:")
        }
        detailsText?.text = if (summaryLines.isNotEmpty()) {
            summaryLines.joinToString("\n")
        } else if (isAccept || isDecline) {
            "Aguardando os dados da oferta."
        } else {
            lines.drop(1).filterNot { it.startsWith("Nota do passageiro:") }.joinToString("\n").ifBlank { message }
        }
    }

    override fun onDestroy() {
        bubble?.let { try { windowManager.removeView(it) } catch (_: Exception) {} }
        panel?.let { try { windowManager.removeView(it) } catch (_: Exception) {} }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}