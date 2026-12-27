
package br.com.analisadorpro.motorista

import android.app.Activity
import android.os.Bundle
import android.graphics.Color
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(32, 32, 32, 32)
            setBackgroundColor(Color.rgb(15, 20, 30))
        }

        val titulo = TextView(this).apply {
            text = "ANALISADOR PRO MOTORISTA"
            textSize = 24f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }

        val descricao = TextView(this).apply {
            text = "\nMeta diária: R$ 300\nAlvo mínimo: R$ 2,50 por km\nVeículo: Onix 1.0"
            textSize = 18f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }

        val botao = Button(this).apply {
            text = "ATIVAR BOLHA FLUTUANTE"
            setOnClickListener {
                android.widget.Toast.makeText(
                    this@MainActivity,
                    "Vamos configurar a bolha na próxima etapa.",
                    android.widget.Toast.LENGTH_LONG
                ).show()
            }
        }

        layout.addView(titulo)
        layout.addView(descricao)
        layout.addView(botao)

        setContentView(layout)
    }
}
