package dev.gbrun.leisecarj

import android.app.Activity
import android.os.Bundle
import android.widget.TextView

/** Tela mínima no celular; o app de verdade roda no Android Auto. */
class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val t = TextView(this)
        t.text = "Lei Seca RJ\n\nEste app aparece na tela do carro (Android Auto), na lista de apps."
        t.textSize = 18f
        t.setPadding(48, 96, 48, 48)
        setContentView(t)
    }
}
