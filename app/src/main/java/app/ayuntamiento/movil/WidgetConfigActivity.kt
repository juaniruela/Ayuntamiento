package app.ayuntamiento.movil

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.Spinner

/** Pantalla que se abre al añadir un widget: cada usuario elige qué datos muestra. */
class WidgetConfigActivity : Activity() {
    private var widgetId = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        setResult(RESULT_CANCELED)
        widgetId = intent?.extras?.getInt(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) { finish(); return }
        setContentView(R.layout.config_widget)

        val fuentes = Fuente.values()
        val sFuente = findViewById<Spinner>(R.id.sp_fuente)
        sFuente.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, fuentes.map { it.etiqueta })
        sFuente.setSelection(Prefs.widgetFuente(this, widgetId).ordinal)

        val cantidades = listOf(1, 2, 3, 4, 5)
        val sCant = findViewById<Spinner>(R.id.sp_cantidad)
        sCant.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, cantidades.map { "$it elementos" })
        sCant.setSelection(cantidades.indexOf(Prefs.widgetCantidad(this, widgetId)).coerceAtLeast(0))

        val sTema = findViewById<Spinner>(R.id.sp_tema)
        sTema.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, listOf("Claro", "Oscuro", "Azul ayuntamiento"))
        sTema.setSelection(Prefs.widgetTema(this, widgetId))

        val cbResumen = findViewById<CheckBox>(R.id.cb_resumen)
        cbResumen.isChecked = Prefs.widgetResumen(this, widgetId)

        findViewById<Button>(R.id.btn_guardar).setOnClickListener {
            Prefs.widgetGuardar(this, widgetId, fuentes[sFuente.selectedItemPosition],
                cantidades[sCant.selectedItemPosition], cbResumen.isChecked, sTema.selectedItemPosition)
            val mgr = AppWidgetManager.getInstance(this)
            WidgetProvider.pintar(this, mgr, widgetId, false)
            Programador.iniciar(this)
            Programador.refrescarWidgetsYa(this)
            setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
            finish()
        }
    }
}
