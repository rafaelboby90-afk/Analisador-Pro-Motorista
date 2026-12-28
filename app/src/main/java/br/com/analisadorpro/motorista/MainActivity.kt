package br.com.analisadorpro.motorista

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    private val prefs by lazy { getSharedPreferences("analisador_settings", MODE_PRIVATE) }
    private var toggleButton: Button? = null
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(32, 32, 32, 32)
            setBackgroundColor(0xFF101722.toInt())
        }
        root.addView(TextView(this).apply {
            text = "ANALISADOR PRO"
            textSize = 27f
            setTextColor(0xFFFFFFFF.toInt())
            gravity = Gravity.CENTER
        })
        root.addView(TextView(this).apply {
            text = "ANÁLISE AUTOMÁTICA DE CORRIDAS\n\nOnix 1.0 • 9 km/l\nEtanol: R$ 4,45/l\nAluguel: R$ 850 por semana\nMeta líquida: R$ 500 por dia\n\nO aplicativo lê a oferta e calcula o lucro estimado. Você decide se aceita ou recusa."
            textSize = 17f
            setTextColor(0xFFE2E8F0.toInt())
            gravity = Gravity.CENTER
            setPadding(0, 28, 0, 28)
        })
        toggleButton = Button(this).apply {
            setOnClickListener {
                if (prefs.getBoolean("analyzer_enabled", false)) {
                    prefs.edit().putBoolean("analyzer_enabled", false).apply()
                    stopService(Intent(this@MainActivity, FloatingService::class.java))
                    Toast.makeText(this@MainActivity, "Analisador desativado.", Toast.LENGTH_SHORT).show()
                    updateToggleButton()
                } else {
                    continueSetup()
                }
            }
        }
        root.addView(toggleButton, LinearLayout.LayoutParams(-1, -2))
        updateToggleButton()
        root.addView(TextView(this).apply {
            text = "\nNão aceitamos nem recusamos corridas automaticamente."
            textSize = 13f
            setTextColor(0xFFB8C2D1.toInt())
            gravity = Gravity.CENTER
        })
        setContentView(root)
    }

    override fun onResume() {
        super.onResume()
        updateToggleButton()
        if (prefs.getBoolean("analyzer_enabled", false) &&
            Settings.canDrawOverlays(this) && isAccessibilityEnabled()) startAnalyzer()
    }

    private fun updateToggleButton() {
        toggleButton?.text = if (prefs.getBoolean("analyzer_enabled", false)) "DESATIVAR ANALISADOR" else "CONFIGURAR E ATIVAR"
    }

    private fun continueSetup() {
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Permita a exibição sobre outros aplicativos.", Toast.LENGTH_LONG).show()
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            return
        }
        if (!isAccessibilityEnabled()) {
            Toast.makeText(this, "Ative o Analisador Pro na lista de Acessibilidade.", Toast.LENGTH_LONG).show()
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            return
        }
        startAnalyzer()
    }

    private fun isAccessibilityEnabled(): Boolean {
        val expected = ComponentName(this, OfferAccessibilityService::class.java).flattenToString()
        val enabled = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
        return enabled.split(':').any { it.equals(expected, ignoreCase = true) }
    }

    private fun startAnalyzer() {
        prefs.edit().putBoolean("analyzer_enabled", true).apply()
        updateToggleButton()
        val intent = Intent(this, FloatingService::class.java)
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(intent) else startService(intent)
        Toast.makeText(this, "Analisador ativado. Abra Uber ou 99.", Toast.LENGTH_SHORT).show()
    }
}