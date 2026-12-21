package app.ayuntamiento.movil

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.widget.RemoteViews
import android.widget.RemoteViewsService

/** Alimenta la lista desplazable del widget: un encabezado por día y debajo sus elementos. */
class WidgetServicio : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory =
        Fabrica(applicationContext, intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID))

    private class Fila(val dia: String?, val hoy: Boolean, val item: ItemSemana?, val fechaTxt: String = "")

    private class Fabrica(val c: Context, val id: Int) : RemoteViewsFactory {
        private var filas: List<Fila> = emptyList()

        override fun onCreate() {}
        override fun onDestroy() {}

        override fun onDataSetChanged() {
            if (Prefs.widgetModo(c, id) == "ayuntamientos") {
                val r = ArrayList<Fila>()
                anadirAyuntamientos(r)
                filas = r
                return
            }
            val desde = Semanas.desde(Prefs.widgetSemana(c, id))
            val tipos = Semanas.tiposPedidos(c, Prefs.widgetTipos(c, id)).ifEmpty { listOf("eventos") }
            val s = Semanas.obtener(c, id, desde, tipos)
            val r = ArrayList<Fila>()
            if (s != null) for (d in s.dias) {
                r.add(Fila(d.etiqueta, d.hoy, null))
                if (d.items.isEmpty()) r.add(Fila(null, false, null))
                for (i in d.items) r.add(Fila(null, false, i))
            }
            anadirAyuntamientos(r)   // además de la agenda, las publicaciones de los ayuntamientos que sigue el usuario
            filas = r
        }

        /** Un encabezado por ayuntamiento seguido con sus últimas publicaciones. */
        private fun anadirAyuntamientos(r: ArrayList<Fila>) {
            val db = Db.de(c)
            val n = Prefs.widgetPorAyto(c, id)
            for (a in db.seguidos()) {
                r.add(Fila("🏛️ " + a.nombre, false, null))
                val pubs = db.publicaciones(a.id, n)
                if (pubs.isEmpty()) r.add(Fila(null, false, null))
                for (p in pubs) r.add(Fila(null, false, ItemSemana("publicacion", p.pid, p.titulo, p.resumen, "", p.url), Fechas.dia(p.fecha)))
            }
        }

        override fun getCount() = filas.size
        override fun getViewTypeCount() = 3
        override fun getItemId(p: Int) = p.toLong()
        override fun hasStableIds() = false
        override fun getLoadingView(): RemoteViews? = null

        override fun getViewAt(p: Int): RemoteViews {
            val tema = Prefs.widgetTema(c, id)
            val txt = if (tema == 0) Color.parseColor("#14213D") else Color.WHITE
            val sub = if (tema == 0) Color.parseColor("#5B6577") else Color.parseColor("#C5D5F5")
            val acento = if (tema == 0) Color.parseColor("#1F5FA8") else Color.parseColor("#9CC4FF")
            val f = filas[p]
            if (f.dia != null) {
                val v = RemoteViews(c.packageName, R.layout.widget_dia)
                v.setTextViewText(R.id.dia, (if (f.hoy) "● " else "") + f.dia.replaceFirstChar { it.uppercase() })
                v.setTextColor(R.id.dia, acento)
                return v
            }
            val v = RemoteViews(c.packageName, R.layout.widget_item)
            val it = f.item
            if (it == null) {
                v.setTextViewText(R.id.titulo_item, "Sin actividad")
                v.setTextColor(R.id.titulo_item, sub)
                v.setTextViewText(R.id.detalle_item, "")
                v.setViewVisibility(R.id.detalle_item, android.view.View.GONE)
                return v
            }
            val icono = when (it.tipo) { "evento" -> "📅"; "aviso" -> "📢"; "noticia" -> "📰"; "incidencia" -> "🧾"; else -> "•" }
            val antes = if (f.fechaTxt.isNotBlank()) f.fechaTxt + " · " else if (it.hora.isNotBlank()) it.hora + "  " else ""
            v.setTextViewText(R.id.titulo_item, icono + " " + antes + it.titulo)
            v.setTextColor(R.id.titulo_item, txt)
            val verResumen = Prefs.widgetResumen(c, id) && it.detalle.isNotBlank()
            v.setTextViewText(R.id.detalle_item, it.detalle)
            v.setTextColor(R.id.detalle_item, sub)
            v.setViewVisibility(R.id.detalle_item, if (verResumen) android.view.View.VISIBLE else android.view.View.GONE)
            val fill = Intent()
            if (it.url != null) fill.putExtra("url", it.url)
            fill.putExtra("titulo", it.titulo)
            fill.putExtra("fuente", when (it.tipo) { "evento" -> "AGENDA"; "noticia" -> "NOTICIAS"; "incidencia" -> "INCIDENCIAS"; else -> "AVISOS" })
            v.setOnClickFillInIntent(R.id.fila_item, fill)
            return v
        }
    }
}
