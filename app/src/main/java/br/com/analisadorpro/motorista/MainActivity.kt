package br.com.analisadorpro.motorista

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(32, 32, 32, 32)
            setBackgroundColor(0xFF0F141E.toInt())
        }
        layout.addView(TextView(this).apply {
            text = "ANALISADOR PRO MOTORISTA"
            textSize = 25f
            setTextColor(-1)
            gravity = Gravity.CENTER
        })
        layout.addView(TextView(this).apply {
            text = "Meta diária: R$ 500\nAlvo mínimo: R$ 2,50 por km\nVeículo: Onix 1.0 • 9 km/l\nEtanol: R$ 4,45/l • Aluguel: R$ 850/semana\n\nAgora a leitura usa ACESSIBILIDADE, como o método divulgado pelo GigU. Não precisa compartilhar a tela. O app apenas lê a oferta e nunca aceita ou recusa por você."
            textSize = 16f
            setTextColor(-1)
            gravity = Gravity.CENTER
            setPadding(0, 28, 0, 28)
        })
        layout.addView(Button(this).apply {
            text = "ATIVAR LEITURA DE OFERTAS"
            setOnClickListener {
                val service = ComponentName(this@MainActivity, OfferAccessibilityService::class.java)
                val enabled = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
                val isEnabled = enabled.split(':').any { it.equals(service.flattenToString(), true) }
                val start = Intent(this@MainActivity, FloatingService::class.java)
                if (android.os.Build.VERSION.SDK_INT >= 26) startForegroundService(start) else startService(start)
                if (!isEnabled) {
                    Toast.makeText(this@MainActivity, "Ative Analisador Pro na lista de acessibilidade.", Toast.LENGTH_LONG).show()
                    startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                } else {
                    Toast.makeText(this@MainActivity, "Leitura por acessibilidade ativada. Abra Uber ou 99.", Toast.LENGTH_LONG).show()
                }
            }
        }, LinearLayout.LayoutParams(-1, -2))
        layout.addView(TextView(this).apply {
            text = "\nPrimeiro uso: toque no botão, encontre Analisador Pro nas configurações de Acessibilidade e ative. Depois volte e abra Uber ou 99."
            textSize = 14f
            setTextColor(0xFFCCCCCC.toInt())
            gravity = Gravity.CENTER
        })
        setContentView(layout)
    }
}