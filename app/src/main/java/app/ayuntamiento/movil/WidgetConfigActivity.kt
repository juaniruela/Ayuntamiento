package app.ayuntamiento.movil

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.Spinner
import android.widget.Toast

/** Pantalla que se abre al añadir un widget: cada usuario elige qué contenidos muestra. */
class WidgetConfigActivity : Activity() {
    private var widgetId = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        setResult(RESULT_CANCELED)
        widgetId = intent?.extras?.getInt(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) { finish(); return }
        setContentView(R.layout.config_widget)

        val casillas = linkedMapOf(
            "eventos" to findViewById<CheckBox>(R.id.cb_eventos),
            "avisos" to findViewById<CheckBox>(R.id.cb_avisos),
            "noticias" to findViewById<CheckBox>(R.id.cb_noticias),
            "incidencias" to findViewById<CheckBox>(R.id.cb_incidencias)
        )
        val actuales = Prefs.widgetTipos(this, widgetId)
        for ((k, cb) in casillas) cb.isChecked = k in actuales

        val sTema = findViewById<Spinner>(R.id.sp_tema)
        sTema.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, listOf("Claro", "Oscuro", "Azul ayuntamiento"))
        sTema.setSelection(Prefs.widgetTema(this, widgetId))

        val cbResumen = findViewById<CheckBox>(R.id.cb_resumen)
        cbResumen.isChecked = Prefs.widgetResumen(this, widgetId)

        findViewById<Button>(R.id.btn_guardar).setOnClickListener {
            val elegidos = casillas.filter { it.value.isChecked }.keys.toList()
            if (elegidos.isEmpty()) {
                Toast.makeText(this, "Elige al menos un contenido", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            Prefs.widgetGuardar(this, widgetId, elegidos, cbResumen.isChecked, sTema.selectedItemPosition)
            val mgr = AppWidgetManager.getInstance(this)
            WidgetProvider.pintar(this, mgr, widgetId, false, cargando = true)
            Programador.iniciar(this)
            Programador.refrescarWidgetsYa(this)
            setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
            finish()
        }
    }
}
