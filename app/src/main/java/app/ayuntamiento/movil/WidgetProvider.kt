package app.ayuntamiento.movil

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.view.View
import android.widget.RemoteViews

class WidgetProvider : AppWidgetProvider() {

    override fun onUpdate(c: Context, mgr: AppWidgetManager, ids: IntArray) {
        // Se pinta enseguida con lo que haya en caché y se pide una descarga fresca
        for (id in ids) pintar(c, mgr, id, false)
        Programador.iniciar(c)
        Programador.refrescarWidgetsYa(c)
    }

    override fun onReceive(c: Context, i: Intent) {
        super.onReceive(c, i)
        if (i.action == ACCION_ACTUALIZAR) {
            val mgr = AppWidgetManager.getInstance(c)
            val ids = mgr.getAppWidgetIds(ComponentName(c, WidgetProvider::class.java))
            for (id in ids) pintar(c, mgr, id, false, cargando = true)
            Programador.refrescarWidgetsYa(c)
        }
    }

    override fun onDeleted(c: Context, ids: IntArray) {
        for (id in ids) Prefs.widgetBorrar(c, id)
    }

    companion object {
        const val ACCION_ACTUALIZAR = "app.ayuntamiento.movil.ACTUALIZAR_WIDGETS"
        private val FILAS = intArrayOf(R.id.fila1, R.id.fila2, R.id.fila3, R.id.fila4, R.id.fila5)
        private val TITULOS = intArrayOf(R.id.t1, R.id.t2, R.id.t3, R.id.t4, R.id.t5)
        private val SUBS = intArrayOf(R.id.s1, R.id.s2, R.id.s3, R.id.s4, R.id.s5)

        fun pintar(c: Context, mgr: AppWidgetManager, id: Int, sinRed: Boolean, cargando: Boolean = false) {
            val f = Prefs.widgetFuente(c, id)
            val max = Prefs.widgetCantidad(c, id).coerceIn(1, 5)
            val conResumen = Prefs.widgetResumen(c, id)
            val tema = Prefs.widgetTema(c, id)
            val (fondo, txt, sub) = when (tema) {
                1 -> Triple(R.drawable.fondo_oscuro, Color.WHITE, Color.parseColor("#B8C4DD"))
                2 -> Triple(R.drawable.fondo_azul, Color.WHITE, Color.parseColor("#C5D5F5"))
                else -> Triple(R.drawable.fondo_claro, Color.parseColor("#14213D"), Color.parseColor("#5B6577"))
            }

            val v = RemoteViews(c.packageName, R.layout.widget)
            v.setInt(R.id.raiz, "setBackgroundResource", fondo)
            v.setTextViewText(R.id.titulo, f.etiqueta)

            val abrirApp = PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java).putExtra("fuente", f.name),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            v.setOnClickPendingIntent(R.id.titulo, abrirApp)
            v.setOnClickPendingIntent(R.id.raiz, abrirApp)

            val refrescar = PendingIntent.getBroadcast(c, 1,
                Intent(c, WidgetProvider::class.java).setAction(ACCION_ACTUALIZAR),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            v.setOnClickPendingIntent(R.id.btn_actualizar, refrescar)

            val sinSesion = f.requiereSesion && Prefs.token(c) == null
            val items = if (sinSesion) emptyList() else Api.enCache(c, f).take(max)

            for (i in 0 until 5) {
                if (i < items.size) {
                    val it = items[i]
                    v.setViewVisibility(FILAS[i], View.VISIBLE)
                    v.setTextViewText(TITULOS[i], it.titulo)
                    v.setTextColor(TITULOS[i], txt)
                    val s = if (conResumen && it.detalle.isNotBlank()) it.fecha + " · " + it.detalle else it.fecha
                    v.setTextViewText(SUBS[i], s)
                    v.setTextColor(SUBS[i], sub)
                    val abrir = if (it.url != null)
                        Intent(c, DetalleActivity::class.java).putExtra("url", it.url).putExtra("titulo", it.titulo)
                    else Intent(c, MainActivity::class.java).putExtra("fuente", f.name)
                    abrir.data = android.net.Uri.parse("app://item/$id/$i/${it.id}")
                    v.setOnClickPendingIntent(FILAS[i], PendingIntent.getActivity(c, id * 10 + i, abrir,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
                } else {
                    v.setViewVisibility(FILAS[i], View.GONE)
                }
            }

            if (items.isEmpty()) {
                v.setViewVisibility(R.id.vacio, View.VISIBLE)
                v.setTextColor(R.id.vacio, sub)
                v.setTextViewText(R.id.vacio, if (sinSesion) "Abre la app e inicia sesión para ver tus incidencias." else "Sin datos todavía. Pulsa ⟳ para actualizar.")
            } else v.setViewVisibility(R.id.vacio, View.GONE)

            val ts = Prefs.cacheHora(c, f)
            val pie = when {
                cargando -> "Actualizando…"
                sinRed -> "Sin conexión · datos de las " + Fechas.hora(ts)
                ts > 0 -> "Actualizado a las " + Fechas.hora(ts)
                else -> ""
            }
            v.setTextViewText(R.id.pie, pie)
            v.setTextColor(R.id.pie, sub)
            mgr.updateAppWidget(id, v)
        }
    }
}
