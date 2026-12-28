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
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions

class OfferAccessibilityService : AccessibilityService() {
    private var lastCaptureAt = 0L
    private var captureInProgress = false
    private var capturePending = false
    private var offerWasVisible = false
    private var latestTreeText = ""
    // Guarda o evento recente da Uber mesmo quando outra aplicação fica como janela ativa.
    private var lastUberEventAt = 0L
    private val handler = Handler(Looper.getMainLooper())
    private val recognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }

    private val hideOfferRunnable = Runnable {
        if (offerWasVisible) {
            offerWasVisible = false
            hidePanel()
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
    }

    private val scanCurrentOfferRunnable = Runnable {
        if (!getSharedPreferences("analisador_settings", MODE_PRIVATE).getBoolean("analyzer_enabled", false)) return@Runnable
        if (Build.VERSION.SDK_INT < 30) return@Runnable

        val root = rootInActiveWindow
        val activePackage = root?.packageName?.toString().orEmpty()
        val recentUberEvent = System.currentTimeMillis() - lastUberEventAt < 3000L
        if (!activePackage.contains("uber", true) && !recentUberEvent) {
            scheduleHideIfNeeded()
            return@Runnable
        }

        if (captureInProgress) {
            capturePending = true
            return@Runnable
        }

        val parts = mutableListOf<String>()
        if (activePackage.contains("uber", true)) {
            try { collectText(root, parts, 0) } catch (_: Exception) { }
        }
        val currentText = parts.distinct().joinToString(" ").trim()
        // Nunca misture a árvore de outro aplicativo com a oferta atual.
        latestTreeText = currentText

        if (activePackage.contains("uber", true) && isRideOffer(currentText)) {
            showOffer(currentText)
            return@Runnable
        }

        // A tela atual da Uber pode não expor todos os textos na árvore acessível.
        // Fazemos OCR de uma captura nova, sem reaproveitar texto da oferta anterior.
        startFreshScreenshot()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (!getSharedPreferences("analisador_settings", MODE_PRIVATE).getBoolean("analyzer_enabled", false)) return
        if (event == null || Build.VERSION.SDK_INT < 30) return

        val eventPackage = event.packageName?.toString().orEmpty()
        if (eventPackage.contains("uber", true)) {
            lastUberEventAt = System.currentTimeMillis()
        }
        val recentUberEvent = System.currentTimeMillis() - lastUberEventAt < 3000L
        // A Uber pode exibir a oferta sobre outro app; nesse caso o root ativo
        // deixa de ser da Uber, mas o evento original continua sendo dela.
        if (!eventPackage.contains("uber", true) && !recentUberEvent) return

        handler.removeCallbacks(hideOfferRunnable)
        handler.removeCallbacks(scanCurrentOfferRunnable)
        handler.postDelayed(scanCurrentOfferRunnable, 280)
    }

    private fun processPendingCapture() {
        if (!getSharedPreferences("analisador_settings", MODE_PRIVATE).getBoolean("analyzer_enabled", false)) {
            capturePending = false
            return
        }
        if (!capturePending || captureInProgress) return
        capturePending = false
        // Aguarda a interface da Uber terminar a transição para ler a oferta atual.
        handler.postDelayed({
            val root = rootInActiveWindow
            val pkg = root?.packageName?.toString().orEmpty()
            val recentUberEvent = System.currentTimeMillis() - lastUberEventAt < 3000L
            if (!pkg.contains("uber", true) && !recentUberEvent) {
                scheduleHideIfNeeded()
                return@postDelayed
            }
            val parts = mutableListOf<String>()
            if (pkg.contains("uber", true)) {
                try { collectText(root, parts, 0) } catch (_: Exception) { }
            }
            latestTreeText = parts.distinct().joinToString(" ").trim()
            // Mesmo com outra aplicação em primeiro plano, captura a tela onde
            // a oferta da Uber foi exibida por cima.
            startFreshScreenshot()
        }, 100)
    }

    private fun startFreshScreenshot() {
        if (captureInProgress) {
            capturePending = true
            return
        }
        captureInProgress = true
        lastCaptureAt = System.currentTimeMillis()
        takeScreenshot(Display.DEFAULT_DISPLAY, mainExecutor, object : TakeScreenshotCallback {
            override fun onSuccess(result: ScreenshotResult) {
                try {
                    val buffer = result.hardwareBuffer
                    val bitmap = Bitmap.wrapHardwareBuffer(buffer, result.colorSpace ?: ColorSpace.get(ColorSpace.Named.SRGB))
                    buffer.close()
                    if (bitmap == null) {
                        captureInProgress = false
                        scheduleHideIfNeeded()
                        processPendingCapture()
                        return
                    }
                    recognizer.process(InputImage.fromBitmap(bitmap, 0))
                        .addOnSuccessListener { visionText ->
                            if (!capturePending) {
                                val text = visionText.text.trim()
                                val combined = listOf(latestTreeText, text).filter { it.isNotBlank() }.joinToString(" ")
                                if (isRideOffer(combined)) showOffer(combined) else scheduleHideIfNeeded()
                            }
                        }
                        .addOnFailureListener { if (!capturePending) scheduleHideIfNeeded() }
                        .addOnCompleteListener {
                            bitmap.recycle()
                            captureInProgress = false
                            processPendingCapture()
                        }
                } catch (_: Exception) {
                    captureInProgress = false
                    scheduleHideIfNeeded()
                    processPendingCapture()
                }
            }

            override fun onFailure(errorCode: Int) {
                captureInProgress = false
                scheduleHideIfNeeded()
                processPendingCapture()
            }
        })
    }

    private fun isRideOffer(text: String): Boolean {
        if (!Regex("""R\$\s*[0-9]{1,4}(?:[.,][0-9]{1,2})?""", RegexOption.IGNORE_CASE).containsMatchIn(text)) return false
        val patterns = listOf(
            Regex("""[0-9]{1,3}(?:[.,][0-9]+)?\s*min(?:utos?)?\s*[•·|,( -]+\s*[0-9]+(?:[.,][0-9]+)?\s*km""", RegexOption.IGNORE_CASE),
            Regex("""[0-9]+(?:[.,][0-9]+)?\s*km\s*[•·|,( -]+\s*[0-9]{1,3}(?:[.,][0-9]+)?\s*min(?:utos?)?""", RegexOption.IGNORE_CASE)
        )
        return patterns.any { it.findAll(text).count() >= 2 }
    }

    private fun showOffer(text: String) {
        offerWasVisible = true
        handler.removeCallbacks(hideOfferRunnable)
        sendOfferText(text)
    }

    private fun scheduleHideIfNeeded() {
        if (offerWasVisible) {
            handler.removeCallbacks(hideOfferRunnable)
            handler.postDelayed(hideOfferRunnable, 10000)
        }
    }

    private fun sendOfferText(text: String) {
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

    private fun hidePanel() {
        val intent = Intent(this, FloatingService::class.java).apply {
            action = FloatingService.ACTION_HIDE_PANEL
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

    override fun onInterrupt() {
        scheduleHideIfNeeded()
    }
}
