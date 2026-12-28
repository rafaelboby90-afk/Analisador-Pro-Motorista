package br.com.analisadorpro.motorista

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Build
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class OfferAccessibilityService : AccessibilityService() {
    private var lastText = ""
    private var lastSentAt = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()
        sendToPanel("ACESSIBILIDADE CONECTADA. Aguardando eventos da Uber ou 99...")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString().orEmpty()
        val isTarget = pkg.contains("uber", true) ||
            pkg.contains("99", true) ||
            pkg.contains("taxi", true)
        if (!isTarget) return

        val now = System.currentTimeMillis()
        if (now - lastSentAt < 350) return

        val parts = mutableListOf<String>()
        event.text.forEach { value -> if (!value.isNullOrBlank()) parts.add(value.toString()) }
        try { collectText(rootInActiveWindow, parts, 0) } catch (_: Exception) { }

        val screenText = parts.distinct().joinToString(" ").replace(Regex("\\s+"), " ").trim()
        val diagnostic = if (screenText.isBlank()) {
            "EVENTO RECEBIDO: $pkg. O Android não disponibilizou os textos desta tela."
        } else {
            "TELA $pkg: $screenText"
        }
        if (diagnostic == lastText) return
        lastText = diagnostic
        lastSentAt = now
        sendToPanel(diagnostic)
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
        if (node == null || depth > 22 || out.size > 300) return
        node.text?.toString()?.takeIf { it.isNotBlank() }?.let { out.add(it) }
        node.contentDescription?.toString()?.takeIf { it.isNotBlank() }?.let { out.add(it) }
        for (i in 0 until node.childCount) {
            try { collectText(node.getChild(i), out, depth + 1) } catch (_: Exception) { }
        }
    }

    override fun onInterrupt() {}
}