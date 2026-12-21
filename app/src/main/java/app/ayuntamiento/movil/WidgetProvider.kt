package app.ayuntamiento.movil

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.view.View
import android.widget.RemoteViews

class WidgetProvider : AppWidgetProvider() {

    override fun onUpdate(c: Context, mgr: AppWidgetManager, ids: IntArray) {
        for (id in ids) pintar(c, mgr, id, false)
        Programador.iniciar(c)
        Programador.refrescarWidgetsYa(c)
    }

    override fun onReceive(c: Context, i: Intent) {
        super.onReceive(c, i)
        val mgr = AppWidgetManager.getInstance(c)
        when (i.action) {
            ACCION_ACTUALIZAR -> {
                val ids = mgr.getAppWidgetIds(ComponentName(c, WidgetProvider::class.java))
                for (id in ids) pintar(c, mgr, id, false, cargando = true)
                Programador.refrescarWidgetsYa(c)
                Programador.seguidosYa(c)
            }
            ACCION_SEMANA -> {
                val id = i.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
                if (id == AppWidgetManager.INVALID_APPWIDGET_ID) return
                val delta = i.getIntExtra("delta", 0)
                // delta 0 = volver a «hoy»
                Prefs.widgetSemana(c, id, if (delta == 0) 0 else Prefs.widgetSemana(c, id) + delta)
                pintar(c, mgr, id, false, cargando = true)
                Programador.refrescarWidgetsYa(c)
            }
        }
    }

    override fun onDeleted(c: Context, ids: IntArray) {
        for (id in ids) Prefs.widgetBorrar(c, id)
    }

    companion object {
        const val ACCION_ACTUALIZAR = "app.ayuntamiento.movil.ACTUALIZAR_WIDGETS"
        const val ACCION_SEMANA = "app.ayuntamiento.movil.SEMANA_WIDGET"

        /** Vuelve a dibujar todos los widgets con los datos de la base de datos local (tras una sincronización). */
        fun repintarTodos(c: Context) {
            val mgr = AppWidgetManager.getInstance(c)
            for (id in mgr.getAppWidgetIds(ComponentName(c, WidgetProvider::class.java))) pintar(c, mgr, id, false)
        }

        private fun inmutable() = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        private fun mutable() = PendingIntent.FLAG_UPDATE_CURRENT or
            (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)

        private fun botonSemana(c: Context, id: Int, delta: Int): PendingIntent {
            val i = Intent(c, WidgetProvider::class.java).setAction(ACCION_SEMANA)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id).putExtra("delta", delta)
            i.data = Uri.parse("app://semana/$id/$delta")
            return PendingIntent.getBroadcast(c, id * 10 + (delta + 2), i, inmutable())
        }

        fun pintar(c: Context, mgr: AppWidgetManager, id: Int, sinRed: Boolean, cargando: Boolean = false) {
            val tema = Prefs.widgetTema(c, id)
            val (fondo, sub) = when (tema) {
                1 -> Pair(R.drawable.fondo_oscuro, Color.parseColor("#B8C4DD"))
                2 -> Pair(R.drawable.fondo_azul, Color.parseColor("#C5D5F5"))
                else -> Pair(R.drawable.fondo_claro, Color.parseColor("#5B6577"))
            }
            val semana = Prefs.widgetSemana(c, id)
            val desde = Semanas.desde(semana)
            val tipos = Semanas.tiposPedidos(c, Prefs.widgetTipos(c, id)).ifEmpty { listOf("eventos") }
            val modoAyto = Prefs.widgetModo(c, id) == "ayuntamientos"
            val datos = if (modoAyto) null else Semanas.obtener(c, id, desde, tipos)

            val v = RemoteViews(c.packageName, R.layout.widget)
            v.setInt(R.id.raiz, "setBackgroundResource", fondo)
            if (modoAyto) {
                val n = Db.de(c).seguidos().size
                v.setTextViewText(R.id.titulo, "Mis ayuntamientos")
                v.setTextViewText(R.id.subtitulo, if (n == 0) "Ninguno seleccionado" else if (n == 1) "1 ayuntamiento" else "$n ayuntamientos")
                v.setViewVisibility(R.id.btn_anterior, View.GONE)
                v.setViewVisibility(R.id.btn_siguiente, View.GONE)
            } else {
                v.setViewVisibility(R.id.btn_anterior, View.VISIBLE)
                v.setViewVisibility(R.id.btn_siguiente, View.VISIBLE)
                v.setTextViewText(R.id.titulo, Semanas.rango(datos, desde))
                val nSeg = Db.de(c).seguidos().size
                val extra = if (nSeg > 0) " · +$nSeg ayto." else ""
                v.setTextViewText(R.id.subtitulo, when {
                    semana == 0 -> "Próximos 7 días$extra"
                    semana > 0 -> "Dentro de $semana semana" + (if (semana > 1) "s" else "") + extra
                    else -> "Hace ${-semana} semana" + (if (semana < -1) "s" else "") + extra
                })
            }

            val abrirApp = PendingIntent.getActivity(c, 0,
                Intent(c, MainActivity::class.java).putExtra("seccion", if (modoAyto) "siguiendo" else ""), inmutable())
            v.setOnClickPendingIntent(R.id.bloque_titulo, abrirApp)
            v.setOnClickPendingIntent(R.id.btn_anterior, botonSemana(c, id, -1))
            v.setOnClickPendingIntent(R.id.btn_siguiente, botonSemana(c, id, 1))
            v.setOnClickPendingIntent(R.id.btn_hoy, botonSemana(c, id, 0))
            v.setViewVisibility(R.id.btn_hoy, if (semana == 0 || modoAyto) View.GONE else View.VISIBLE)
            v.setOnClickPendingIntent(R.id.btn_actualizar,
                PendingIntent.getBroadcast(c, 1, Intent(c, WidgetProvider::class.java).setAction(ACCION_ACTUALIZAR), inmutable()))

            // Lista desplazable con los días y sus elementos
            val svc = Intent(c, WidgetServicio::class.java).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
            svc.data = Uri.parse(svc.toUri(Intent.URI_INTENT_SCHEME))
            v.setRemoteAdapter(R.id.lista, svc)
            v.setEmptyView(R.id.lista, R.id.vacio)
            val plantilla = Intent(c, DetalleActivity::class.java)
            v.setPendingIntentTemplate(R.id.lista, PendingIntent.getActivity(c, id, plantilla, mutable()))

            val sinSesion = "incidencias" in Prefs.widgetTipos(c, id) && Prefs.token(c) == null
            v.setTextColor(R.id.vacio, sub)
            v.setTextViewText(R.id.vacio, when {
                cargando -> "Cargando…"
                modoAyto -> "Abre la app, entra en «Ayuntamientos» y marca los que quieres seguir."
                else -> "Sin datos todavía. Pulsa ⟳ para actualizar."
            })

            val ts = if (modoAyto) Prefs.ultimaSincSeguidos(c) else maxOf(Prefs.widgetHora(c, id), Prefs.ultimaSincReferencia(c))
            val pie = when {
                cargando -> "Actualizando…"
                sinRed -> "Sin conexión · datos de las " + Fechas.hora(ts)
                sinSesion && !modoAyto -> "Inicia sesión en la app para ver tus incidencias"
                ts > 0 -> "Actualizado a las " + Fechas.hora(ts)
                else -> ""
            }
            v.setTextViewText(R.id.pie, pie)
            v.setTextColor(R.id.pie, sub)
            v.setTextColor(R.id.subtitulo, Color.parseColor("#DCE7FA"))
            mgr.updateAppWidget(id, v)
            mgr.notifyAppWidgetViewDataChanged(id, R.id.lista)
        }
    }
}
