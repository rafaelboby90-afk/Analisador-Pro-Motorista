package br.com.analisadorpro.motorista

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityService.TakeScreenshotCallback
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.ColorSpace
import android.hardware.HardwareBuffer
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions

class OfferAccessibilityService : AccessibilityService() {
    private var lastText = ""
    private var lastCaptureAt = 0L
    private var captureInProgress = false
    private val recognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }

    override fun onServiceConnected() {
        super.onServiceConnected()
        sendToPanel("ACESSIBILIDADE CONECTADA. Aguardando oferta para capturar a tela...")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || Build.VERSION.SDK_INT < 30) return
        val pkg = event.packageName?.toString().orEmpty()
        if (!(pkg.contains("uber", true) || pkg.contains("99", true))) return
        val now = System.currentTimeMillis()
        if (captureInProgress || now - lastCaptureAt < 1200) return
        lastCaptureAt = now

        val parts = mutableListOf<String>()
        event.text.forEach { if (!it.isNullOrBlank()) parts.add(it.toString()) }
        try { collectText(rootInActiveWindow, parts, 0) } catch (_: Exception) { }
        val treeText = parts.distinct().joinToString(" ").trim()
        // A árvore pode conter apenas notificações, como o aviso de bateria.
        // Só usamos esse texto se ele trouxer a taxa R$/km da oferta.
        val hasFare = Regex("""R\$\s*[0-9]{1,4}(?:[.,][0-9]{1,2})?""", RegexOption.IGNORE_CASE).containsMatchIn(treeText)
        val hasTwoDistanceTimePairs = Regex("""[0-9]{1,3}(?:[.,][0-9]+)?\s*min(?:utos?)?\s*[•·|,( -]+\s*[0-9]+(?:[.,][0-9]+)?\s*km""", RegexOption.IGNORE_CASE).findAll(treeText).count() >= 2
        if (hasFare && hasTwoDistanceTimePairs) {
            sendToPanel(treeText)
            return
        }

        captureInProgress = true
        sendToPanel("Uber/99 detectada. Capturando a tela para leitura OCR...")
        takeScreenshot(Display.DEFAULT_DISPLAY, mainExecutor, object : TakeScreenshotCallback {
            override fun onSuccess(result: ScreenshotResult) {
                try {
                    val buffer: HardwareBuffer = result.hardwareBuffer
                    val bitmap = Bitmap.wrapHardwareBuffer(buffer, result.colorSpace ?: ColorSpace.get(ColorSpace.Named.SRGB))
                    buffer.close()
                    if (bitmap == null) {
                        captureInProgress = false
                        sendToPanel("Captura recebida, mas não foi possível converter a imagem.")
                        return
                    }
                    recognizer.process(InputImage.fromBitmap(bitmap, 0))
                        .addOnSuccessListener { visionText ->
                            val text = visionText.text.trim()
                            if (text.isNotBlank() && text != lastText) {
                                lastText = text
                                sendToPanel("OCR DA TELA: $text")
                            } else if (text.isBlank()) {
                                sendToPanel("Captura realizada, mas o OCR não encontrou texto nesta tela.")
                            }
                        }
                        .addOnFailureListener { e -> sendToPanel("Falha no OCR: ${e.localizedMessage ?: "erro desconhecido"}") }
                        .addOnCompleteListener {
                            bitmap.recycle()
                            captureInProgress = false
                        }
                } catch (e: Exception) {
                    captureInProgress = false
                    sendToPanel("Erro ao processar captura: ${e.localizedMessage ?: "erro"}")
                }
            }

            override fun onFailure(errorCode: Int) {
                captureInProgress = false
                sendToPanel("Android bloqueou a captura de tela (código $errorCode).")
            }
        })
    }

    private fun sendToPanel(text: String) {
        val intent = Intent(this, FloatingService::class.java).apply {
            action = FloatingService.ACTION_OFFER_TEXT
            putExtra(FloatingService.EXTRA_OFFER_TEXT, text)
        }
        try {
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(intent) else startService(intent)
        } catch (_: Exception) {
            try { startService(intent) } catch (_: Exception) { }
        }
    }

    private fun collectText(node: AccessibilityNodeInfo?, out: MutableList<String>, depth: Int) {
        if (node == null || depth > 20 || out.size > 200) return
        node.text?.toString()?.takeIf { it.isNotBlank() }?.let { out.add(it) }
        node.contentDescription?.toString()?.takeIf { it.isNotBlank() }?.let { out.add(it) }
        for (i in 0 until node.childCount) {
            try { collectText(node.getChild(i), out, depth + 1) } catch (_: Exception) { }
        }
    }

    override fun onInterrupt() {}
}