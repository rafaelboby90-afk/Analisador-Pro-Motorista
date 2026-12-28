package br.com.analisadorpro.motorista

import android.app.*
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.util.DisplayMetrics
import android.view.Gravity
import android.view.WindowManager
import android.view.WindowInsets
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.view.ViewGroup
import android.content.pm.ServiceInfo
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.util.Locale

class FloatingService : Service() {
    companion object {
        const val EXTRA_RESULT_CODE = "capture_result_code"
        const val EXTRA_RESULT_DATA = "capture_result_data"
    }

    private lateinit var windowManager: WindowManager
    private var bubble: TextView? = null
    private var panel: LinearLayout? = null
    private var resultText: TextView? = null
    private val channelId = "analisador_overlay"
    private val recognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }
    private var projection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var captureHandler: Handler? = null
    private var captureThread: HandlerThread? = null
    private var processing = false
    private var lastAnalysis = ""
    private var lastPanelMessage = "Aguardando leitura da oferta Uber/99..."
    private var screenWidth = 0
    private var screenHeight = 0
    private var screenDensity = 0

    override fun onCreate() {
        super.onCreate()
        createNotification()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        showBubble()
        readDisplayMetrics()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val resultCode = intent?.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED) ?: Activity.RESULT_CANCELED
        val data: Intent? = if (Build.VERSION.SDK_INT >= 33) {
            intent?.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            (intent?.getParcelableExtra(EXTRA_RESULT_DATA) as? Intent)
        }
        if (resultCode == Activity.RESULT_OK && data != null && projection == null) startScreenCapture(resultCode, data)
        return START_NOT_STICKY
    }

    private fun readDisplayMetrics() {
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        (getSystemService(WINDOW_SERVICE) as WindowManager).defaultDisplay.getRealMetrics(metrics)
        screenWidth = metrics.widthPixels
        screenHeight = metrics.heightPixels
        screenDensity = metrics.densityDpi
    }

    private fun createNotification() {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(channelId, "Analisador Pro", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
        val notification = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, channelId)
            .setContentTitle("Analisador Pro Motorista")
            .setContentText("Leitura de tela ativa enquanto autorizada")
            .setSmallIcon(android.R.drawable.ic_dialog_info).build()
        else Notification.Builder(this).setContentTitle("Analisador Pro Motorista")
            .setContentText("Leitura de tela ativa").setSmallIcon(android.R.drawable.ic_dialog_info).build()
        if (Build.VERSION.SDK_INT >= 29) startForeground(7, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        else startForeground(7, notification)
    }

    private fun startScreenCapture(resultCode: Int, data: Intent) {
        try {
            val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            projection = manager.getMediaProjection(resultCode, data)
            captureThread = HandlerThread("offer-screen-reader").also { it.start() }
            captureHandler = Handler(captureThread!!.looper)
            imageReader = ImageReader.newInstance(screenWidth, screenHeight, PixelFormat.RGBA_8888, 2)
            projection?.registerCallback(object : MediaProjection.Callback() {
                override fun onStop() {
                    stopCaptureResources()
                    updatePanel("Captura encerrada pelo Android. Inicie novamente pelo aplicativo.")
                }
            }, captureHandler)
            virtualDisplay = projection?.createVirtualDisplay(
                "AnalisadorProCapture", screenWidth, screenHeight, screenDensity,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                imageReader!!.surface, null, captureHandler
            )
            imageReader?.setOnImageAvailableListener({ reader ->
                val image = try { reader.acquireLatestImage() } catch (_: Exception) { null }
                if (image != null) {
                    if (processing) {
                        image.close()
                    } else {
                        processing = true
                        val bitmap = imageToBitmap(image)
                        image.close()
                        if (bitmap == null) {
                            processing = false
                            updatePanel("Captura ativa, mas não consegui converter a imagem.")
                        } else {
                            recognizer.process(InputImage.fromBitmap(bitmap, 0))
                                .addOnSuccessListener { visionText ->
                                    val parsed = analyzeOffer(visionText.text)
                                    if (parsed.isNotBlank()) {
                                        lastAnalysis = parsed
                                        updatePanel(parsed)
                                    } else {
                                        updatePanel("Captura ativa. Aguardando identificar valor e distância da oferta.")
                                    }
                                }
                                .addOnFailureListener { updatePanel("Falha no reconhecimento do texto. Mantenha a oferta aberta.") }
                                .addOnCompleteListener {
                                    bitmap.recycle()
                                    processing = false
                                }
                        }
                    }
                }
            }, captureHandler)
            updatePanel("Captura contínua ativada. Abra Uber ou 99 e mantenha a oferta visível.")
            updatePanel("Lendo a tela. Abra Uber ou 99 e aguarde uma oferta.\nA leitura pode falhar se o app ocultar a captura.")
        } catch (e: Exception) {
            updatePanel("Não foi possível iniciar a captura: ${e.message}")
        }
    }

    private val captureRunnable = object : Runnable {
        override fun run() {
            if (projection == null) return
            val image = try { imageReader?.acquireLatestImage() } catch (_: Exception) { null }
            if (image != null && !processing) {
                processing = true
                val bitmap = imageToBitmap(image)
                image.close()
                if (bitmap != null) {
                    recognizer.process(InputImage.fromBitmap(bitmap, 0))
                        .addOnSuccessListener { visionText ->
                            val parsed = analyzeOffer(visionText.text)
                            if (parsed.isNotBlank() && parsed != lastAnalysis) {
                                lastAnalysis = parsed
                                updatePanel(parsed)
                            }
                        }
                        .addOnFailureListener { updatePanel("Não consegui reconhecer o texto desta tela. Tente manter a oferta visível.") }
                        .addOnCompleteListener {
                            bitmap.recycle()
                            processing = false
                        }
                } else {
                    processing = false
                }
            }
            captureHandler?.postDelayed(this, 1300)
        }
    }

    private fun imageToBitmap(image: Image): Bitmap? {
        return try {
            val plane = image.planes[0]
            val buffer = plane.buffer
            val pixelStride = plane.pixelStride
            val rowStride = plane.rowStride
            val rowPadding = rowStride - pixelStride * screenWidth
            val paddedWidth = screenWidth + rowPadding / pixelStride
            val padded = Bitmap.createBitmap(paddedWidth, screenHeight, Bitmap.Config.ARGB_8888)
            buffer.rewind()
            padded.copyPixelsFromBuffer(buffer)
            val cropped = Bitmap.createBitmap(padded, 0, 0, screenWidth, screenHeight)
            padded.recycle()
            cropped
        } catch (_: Exception) { null }
    }

    private fun analyzeOffer(raw: String): String {
        val text = raw.replace("\\n", " ").replace(Regex("\\s+"), " ")
        val moneyRegex = Regex("R\\$\\s*([0-9]{1,4}(?:[.,][0-9]{1,2})?)", RegexOption.IGNORE_CASE)
        val fare = moneyRegex.findAll(text).mapNotNull { it.groupValues[1].replace(".", "").replace(",", ".").toDoubleOrNull() }.firstOrNull()
            ?: return ""
        val kmRegex = Regex("([0-9]{1,3}(?:[.,][0-9]{1,2})?)\\s*km", RegexOption.IGNORE_CASE)
        val distances = kmRegex.findAll(text).mapNotNull { it.groupValues[1].replace(",", ".").toDoubleOrNull() }.filter { it in 0.1..200.0 }.take(3).toList()
        if (distances.isEmpty()) return ""
        val totalKm = distances.sum()
        val perKm = fare / totalKm
        val fuelCost = totalKm * 4.45 / 9.0
        val netBeforeOtherCosts = fare - fuelCost
        val recommendation = when {
            perKm >= 2.60 -> "BOA OFERTA — confira embarque e retorno"
            perKm >= 2.50 -> "NO ALVO — confira tempo e retorno"
            perKm >= 2.20 -> "ANALISAR COM CUIDADO"
            else -> "ABAIXO DO SEU ALVO — tendência a recusar"
        }
        return String.format(Locale("pt", "BR"),
            "OFERTA IDENTIFICADA\\nValor: R$ %.2f\\nDistância lida: %.1f km\\nR$/km: %.2f\\nCombustível estimado: R$ %.2f\\nApós combustível: R$ %.2f\\n%s\\nConfira se a distância inclui embarque e viagem. O OCR pode confundir números.",
            fare, totalKm, perKm, fuelCost, netBeforeOtherCosts, recommendation)
    }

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
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.END; x = 20; y = 260 }
        windowManager.addView(b, params)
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
            text = "ANALISADOR PRO • META R$ 500"
            textSize = 17f
            setTextColor(Color.WHITE)
        })
        resultText = TextView(this).apply {
            text = lastPanelMessage
            textSize = 15f
            setTextColor(Color.WHITE)
            setPadding(0, 16, 0, 16)
        }
        box.addView(resultText)
        box.addView(Button(this).apply {
            text = "Fechar painel"
            setOnClickListener { if (panel != null) windowManager.removeView(panel); panel = null }
        })
        val params = WindowManager.LayoutParams(
            (resources.displayMetrics.widthPixels * 0.88).toInt(),
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.CENTER }
        panel = box
        windowManager.addView(box, params)
    }

    private fun updatePanel(message: String) {
        lastPanelMessage = message
        Handler(mainLooper).post { resultText?.text = message }
    }

    private fun stopCaptureResources() {
        captureHandler?.removeCallbacksAndMessages(null)
        virtualDisplay?.release()
        virtualDisplay = null
        imageReader?.close()
        imageReader = null
        projection = null
    }

    override fun onDestroy() {
        stopCaptureResources()
        captureThread?.quitSafely()
        try { recognizer.close() } catch (_: Exception) {}
        bubble?.let { try { windowManager.removeView(it) } catch (_: Exception) {} }
        panel?.let { try { windowManager.removeView(it) } catch (_: Exception) {} }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}