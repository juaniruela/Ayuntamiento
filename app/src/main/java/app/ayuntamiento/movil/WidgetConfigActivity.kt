package app.ayuntamiento.movil

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import android.widget.ArrayAdapter
import android.widget.Button
import android.view.View
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.RadioButton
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

        val rbAyto = findViewById<RadioButton>(R.id.rb_ayuntamientos)
        val rbSemana = findViewById<RadioButton>(R.id.rb_semana)
        val grupoSemana = findViewById<LinearLayout>(R.id.grupo_semana)
        val grupoAyto = findViewById<LinearLayout>(R.id.grupo_ayto)
        val sPor = findViewById<Spinner>(R.id.sp_por_ayto)
        sPor.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, (1..10).map { it.toString() })
        sPor.setSelection((Prefs.widgetPorAyto(this, widgetId) - 1).coerceIn(0, 9))
        fun ver() {
            grupoSemana.visibility = if (rbAyto.isChecked) View.GONE else View.VISIBLE
            grupoAyto.visibility = if (rbAyto.isChecked) View.VISIBLE else View.GONE
        }
        if (Prefs.widgetModo(this, widgetId) == "ayuntamientos") rbAyto.isChecked = true else rbSemana.isChecked = true
        rbAyto.setOnCheckedChangeListener { _, _ -> ver() }
        rbSemana.setOnCheckedChangeListener { _, _ -> ver() }
        ver()

        val cbResumen = findViewById<CheckBox>(R.id.cb_resumen)
        cbResumen.isChecked = Prefs.widgetResumen(this, widgetId)

        findViewById<Button>(R.id.btn_guardar).setOnClickListener {
            val elegidos = casillas.filter { it.value.isChecked }.keys.toList()
            if (!rbAyto.isChecked && elegidos.isEmpty()) {
                Toast.makeText(this, "Elige al menos un contenido", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            Prefs.widgetGuardar(this, widgetId, if (elegidos.isEmpty()) listOf("eventos") else elegidos, cbResumen.isChecked, sTema.selectedItemPosition)
            Prefs.widgetModo(this, widgetId, if (rbAyto.isChecked) "ayuntamientos" else "semana")
            Prefs.widgetPorAyto(this, widgetId, sPor.selectedItemPosition + 1)
            val mgr = AppWidgetManager.getInstance(this)
            WidgetProvider.pintar(this, mgr, widgetId, false, cargando = true)
            Programador.iniciar(this)
            Programador.refrescarWidgetsYa(this)
            if (rbAyto.isChecked) Programador.seguidosYa(this)
            setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
            finish()
        }
    }
}
