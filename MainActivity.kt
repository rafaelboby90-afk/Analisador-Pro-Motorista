package br.com.analisadorpro.motorista

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.graphics.Color
import android.view.Gravity
import android.view.ViewGroup

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(28, 36, 28, 28)
            setBackgroundColor(Color.rgb(246, 248, 251))
        }
        fun text(s: String, size: Float, color: Int = Color.DKGRAY) =
            TextView(this).apply { text = s; textSize = size; setTextColor(color); setPadding(0, 8, 0, 8) }
        layout.addView(text("Analisador Pro Motorista", 25f, Color.BLACK))
        layout.addView(text("Seu perfil de trabalho", 18f, Color.BLACK))
        layout.addView(text(
            "Meta líquida: R$ 300/dia\nAlvo: R$ 2,50/km\nOnix 1.0: 9 km/l\nEtanol: R$ 4,45/l\nAluguel: R$ 850/semana\nJornada: 10 h/dia • 5 dias/semana\nRodagem planejada: 250 km/dia",
            16f))
        layout.addView(text("Estimativa: R$ 123,61 de combustível + R$ 170,00 de aluguel por dia. " +
            "Faturamento de referência: R$ 593,61/dia para buscar R$ 300 livres, antes de outros custos.", 14f))
        val start = Button(this).apply { text = "Ativar bolha flutuante" }
        layout.addView(start, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        start.setOnClickListener {
            if (!Settings.canDrawOverlays(this)) {
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")))
            } else {
                startForegroundService(Intent(this, FloatingService::class.java))
            }
        }
        layout.addView(text("A bolha abre uma análise demonstrativa. A leitura automática das ofertas Uber/99 " +
            "e o OCR ainda precisam ser integrados e testados no aparelho. O app não aceita nem recusa corridas sozinho.", 13f))
        setContentView(layout)
    }

    override fun onResume() {
        super.onResume()
        if (Settings.canDrawOverlays(this)) {
            // O motorista inicia a bolha pelo botão; não iniciamos serviço sem ação explícita.
        }
    }
}
