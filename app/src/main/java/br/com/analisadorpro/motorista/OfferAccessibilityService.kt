package br.com.analisadorpro.motorista

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class OfferAccessibilityService : AccessibilityService() {
    private var lastText = ""
    private var lastSentAt = 0L
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString().orEmpty()
        if (!(pkg.contains("uber", true) || pkg.contains("99", true))) return
        val now = System.currentTimeMillis()
        if (now - lastSentAt < 500) return
        val parts = mutableListOf<String>()
        event.text.forEach { if (!it.isNullOrBlank()) parts.add(it.toString()) }
        collectText(rootInActiveWindow, parts, 0)
        val text = parts.distinct().joinToString(" ").replace(Regex("\\s+"), " ").trim()
        if (text.length < 5 || text == lastText) return
        lastText = text; lastSentAt = now
        val i = Intent(this, FloatingService::class.java).apply {
            action = FloatingService.ACTION_OFFER_TEXT
            putExtra(FloatingService.EXTRA_OFFER_TEXT, text)
        }
        try { startService(i) } catch (_: Exception) { }
    }
    private fun collectText(node: AccessibilityNodeInfo?, out: MutableList<String>, depth: Int) {
        if (node == null || depth > 18 || out.size > 180) return
        node.text?.toString()?.takeIf { it.isNotBlank() }?.let { out.add(it) }
        node.contentDescription?.toString()?.takeIf { it.isNotBlank() }?.let { out.add(it) }
        for (i in 0 until node.childCount) collectText(node.getChild(i), out, depth + 1)
    }
    override fun onInterrupt() {}
}