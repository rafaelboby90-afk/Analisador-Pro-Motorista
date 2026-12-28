package br.com.analisadorpro.motorista

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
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
    private val captureRequest = 4102
    private lateinit var projectionManager: MediaProjectionManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        projectionManager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        montarTela()
    }

    private fun montarTela() {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(32, 32, 32, 32)
            setBackgroundColor(Color.rgb(15, 20, 30))
        }
        layout.addView(TextView(this).apply {
            text = "ANALISADOR PRO MOTORISTA"
            textSize = 25f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        })
        layout.addView(TextView(this).apply {
            text = "Meta diária: R$ 500\nAlvo mínimo: R$ 2,50 por km\nVeículo: Onix 1.0\nConsumo: 9 km/l\nEtanol: R$ 4,45/l\nAluguel: R$ 850/semana\n\nA leitura usa captura de tela e OCR. Confira os dados antes de decidir."
            textSize = 17f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(0, 28, 0, 28)
        })
        layout.addView(Button(this).apply {
            text = "INICIAR LEITURA DAS OFERTAS"
            textSize = 16f
            setOnClickListener { iniciarLeitura() }
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        layout.addView(TextView(this).apply {
            text = "\nComo usar: toque em iniciar, autorize a captura da tela e depois abra Uber ou 99. A bolha mostrará a análise quando reconhecer valor e distância."
            textSize = 14f
            setTextColor(Color.LTGRAY)
            gravity = Gravity.CENTER
        })
        setContentView(layout)
    }

    private fun iniciarLeitura() {
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Autorize o app a aparecer sobre outros aplicativos.", Toast.LENGTH_LONG).show()
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            return
        }
        startActivityForResult(projectionManager.createScreenCaptureIntent(), captureRequest)
    }

    @Deprecated("Deprecated in Android API but required for broad device compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == captureRequest) {
            if (resultCode == RESULT_OK && data != null) {
                val serviceIntent = Intent(this, FloatingService::class.java).apply {
                    putExtra(FloatingService.EXTRA_RESULT_CODE, resultCode)
                    putExtra(FloatingService.EXTRA_RESULT_DATA, data)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(serviceIntent) else startService(serviceIntent)
                Toast.makeText(this, "Leitura iniciada. Abra Uber ou 99.", Toast.LENGTH_LONG).show()
            } else {
                Toast.makeText(this, "A captura de tela não foi autorizada.", Toast.LENGTH_LONG).show()
            }
        }
    }
}