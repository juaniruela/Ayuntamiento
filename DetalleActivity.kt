package app.ayuntamiento.movil

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.ProgressBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import android.webkit.WebChromeClient

/** Muestra una noticia, aviso o página de la web dentro de la app. */
class DetalleActivity : AppCompatActivity() {
    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        if (!intent.hasExtra("url") && intent.hasExtra("fuente")) {
            // Elemento sin página propia (evento, incidencia…): se abre la lista en la app
            startActivity(Intent(this, MainActivity::class.java).putExtra("fuente", intent.getStringExtra("fuente")))
            finish()
            return
        }
        setContentView(R.layout.activity_detalle)
        val url = intent.getStringExtra("url") ?: Prefs.servidor(this)
        findViewById<TextView>(R.id.titulo).text = intent.getStringExtra("titulo") ?: "Ayuntamiento"
        val web = findViewById<WebView>(R.id.web)
        val progreso = findViewById<ProgressBar>(R.id.progreso)
        val hostInicial = (Uri.parse(url).host ?: "").removePrefix("www.")
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest): Boolean {
                // Las páginas del propio ayuntamiento se ven dentro; el resto, en el navegador
                val destino = r.url
                val h = (destino.host ?: "").removePrefix("www.")
                return if (destino.host == Uri.parse(Prefs.servidor(this@DetalleActivity)).host || (hostInicial.isNotEmpty() && h == hostInicial)) false
                else { startActivity(Intent(Intent.ACTION_VIEW, destino)); true }
            }
        }
        web.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(v: WebView, p: Int) {
                progreso.progress = p
                progreso.visibility = if (p >= 100) android.view.View.GONE else android.view.View.VISIBLE
            }
        }
        web.loadUrl(url)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        val web = findViewById<WebView>(R.id.web)
        if (web.canGoBack()) web.goBack() else super.onBackPressed()
    }
}
