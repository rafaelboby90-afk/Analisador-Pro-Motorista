
package br.com.analisadorpro.motorista

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.graphics.Color
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    private lateinit var botao: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        montarTela()
    }

    private fun montarTela() {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(32, 32, 32, 32)
            setBackgroundColor(Color.rgb(15, 20, 30))
        }

        val titulo = TextView(this).apply {
            text = "ANALISADOR PRO MOTORISTA"
            textSize = 25f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }

        val descricao = TextView(this).apply {
            text = """
                Meta diária: R$ 300
                Alvo mínimo: R$ 2,50 por km
                Veículo: Onix 1.0
                Consumo: 9 km/l
                Combustível: Etanol
            """.trimIndent()
            textSize = 18f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(0, 30, 0, 30)
        }

        botao = Button(this).apply {
            text = "ATIVAR BOLHA FLUTUANTE"
            textSize = 16f
            setOnClickListener {
                ativarBolha()
            }
        }

        layout.addView(titulo)
        layout.addView(descricao)
        layout.addView(
            botao,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        )

        setContentView(layout)
    }

    private fun ativarBolha() {
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(
                this,
                "Autorize aparecer sobre outros aplicativos.",
                Toast.LENGTH_LONG
            ).show()

            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            )

            startActivity(intent)
            return
        }

        try {
            val intent = Intent(this, FloatingService::class.java)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(intent)
            } else {
                startService(intent)
            }

            Toast.makeText(
                this,
                "Solicitação para ativar a bolha enviada.",
                Toast.LENGTH_SHORT
            ).show()

        } catch (e: Exception) {
            Toast.makeText(
                this,
                "Erro ao iniciar a bolha: ${e.message}",
                Toast.LENGTH_LONG
            ).show()
        }
    }
}
