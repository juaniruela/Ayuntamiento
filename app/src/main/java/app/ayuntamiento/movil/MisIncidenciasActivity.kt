package app.ayuntamiento.movil

import android.os.Bundle
import android.widget.ListView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class MisIncidenciasActivity : AppCompatActivity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        setContentView(R.layout.activity_lista)
        val lista = findViewById<ListView>(R.id.lista)
        val vacio = findViewById<TextView>(R.id.vacio)
        val ad = Adaptador(this)
        lista.adapter = ad
        ad.items = Api.enCache(this, Fuente.INCIDENCIAS)
        vacio.text = "Cargando…"
        Thread {
            var error: String? = null
            val datos = try { Api.cargar(this, Fuente.INCIDENCIAS) } catch (e: Exception) { error = e.message; null }
            runOnUiThread {
                if (datos != null) ad.items = datos
                vacio.text = error ?: "Todavía no has enviado ninguna incidencia."
                vacio.visibility = if (ad.items.isEmpty()) android.view.View.VISIBLE else android.view.View.GONE
            }
        }.start()
    }
}
