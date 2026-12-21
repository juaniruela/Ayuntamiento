package app.ayuntamiento.movil

import android.content.Context
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/** Sincronización de la base de datos local con el servidor. Todo se ejecuta en segundo plano (nunca en el hilo principal). */
object Sync {
    private val iso = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.US)
    private val dia = SimpleDateFormat("yyyy-MM-dd", Locale.US)

    private fun texto(o: JSONObject, k: String): String = if (o.isNull(k)) "" else o.optString(k, "")

    fun fechaMs(s: String): Long = try { iso.parse(s)!!.time } catch (e: Exception) { 0L }

    /** Ventana del ayuntamiento de referencia: desde un mes antes de la semana actual hasta un mes después de ella. */
    fun ventana(): Pair<Calendar, Calendar> {
        val ini = Calendar.getInstance()
        ini.firstDayOfWeek = Calendar.MONDAY
        ini.set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
        ini.add(Calendar.MONTH, -1)
        val fin = Calendar.getInstance()
        fin.firstDayOfWeek = Calendar.MONDAY
        fin.set(Calendar.DAY_OF_WEEK, Calendar.SUNDAY)
        fin.add(Calendar.MONTH, 1)
        return Pair(ini, fin)
    }

    /** Descarga el catálogo de ayuntamientos. Devuelve cuántos hay. */
    fun catalogo(c: Context): Int {
        val j = Api.get(c, "ayuntamientos")
        val a = j.optJSONArray("ayuntamientos") ?: return Db.de(c).numAyuntamientos()
        val lista = ArrayList<Ayto>()
        for (i in 0 until a.length()) {
            val o = a.getJSONObject(i)
            lista.add(Ayto(o.optInt("id"), texto(o, "ine"), texto(o, "nombre"), texto(o, "poblacion"), texto(o, "provincia"), texto(o, "cp"),
                texto(o, "direccion"), texto(o, "telefono"), texto(o, "email"), texto(o, "web"), o.optBoolean("publicable"), false))
        }
        Db.de(c).guardarCatalogo(lista)
        return lista.size
    }

    /**
     * Lee las últimas publicaciones de los ayuntamientos que sigue el usuario.
     * Devuelve las publicaciones que no se tenían antes (para avisar al usuario).
     */
    @Volatile var informe: String = ""

    fun seguidos(c: Context): List<Publicacion> {
        val db = Db.de(c)
        val sig = db.seguidos()
        val ids = sig.filter { it.publicable }.map { it.id }
        informe = ""
        if (ids.isEmpty()) { informe = if (sig.isEmpty()) "" else "Ninguno de los seguidos tiene web en el catálogo."; return emptyList() }
        var recibidas = 0
        val errores = ArrayList<String>()
        val antes = db.idsPublicaciones()
        val nuevas = ArrayList<Publicacion>()
        var vuelta = 0
        var pendientes: Int
        do {
            val j = Api.get(c, "publicaciones&ids=" + ids.joinToString(",") + "&limite=20")
            pendientes = j.optInt("pendientes", 0)
            val arr = j.optJSONArray("ayuntamientos")
            if (arr != null) for (i in 0 until arr.length()) {
                val a = arr.getJSONObject(i)
                val aid = a.optInt("id")
                val ps = a.optJSONArray("publicaciones") ?: continue
                recibidas += ps.length()
                if (ps.length() == 0) errores.add(texto(a, "nombre") + ": " + (texto(a, "error").ifBlank { "el servidor aún no ha guardado publicaciones" }))
                val lista = ArrayList<Publicacion>()
                for (k in 0 until ps.length()) {
                    val p = ps.getJSONObject(k)
                    lista.add(Publicacion(aid, p.optInt("id"), texto(p, "titulo"), texto(p, "resumen"), texto(p, "url"), texto(p, "imagen"), fechaMs(texto(p, "fecha"))))
                }
                if (lista.isNotEmpty()) {
                    db.guardarPublicaciones(aid, lista, 30)
                    for (p in lista) if ((aid.toString() + ":" + p.pid) !in antes) nuevas.add(p)
                }
            }
            vuelta++
        } while (pendientes > 0 && vuelta < 3)
        informe = "Recibidas " + recibidas + " publicación(es)" + (if (errores.isEmpty()) "" else " · " + errores.joinToString("; "))
        Prefs.ultimaSincSeguidos(c, System.currentTimeMillis())
        return nuevas
    }

    /** Descarga la ventana de fechas del ayuntamiento de referencia y la guarda en la base de datos local. */
    fun referencia(c: Context) {
        val (ini, fin) = ventana()
        val j = Api.get(c, "rango&desde=" + dia.format(ini.time) + "&hasta=" + dia.format(fin.time))
        val arr = j.optJSONArray("items") ?: return
        val lista = ArrayList<Local>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val inicio = fechaMs(texto(o, "fecha"))
            if (inicio == 0L) continue
            lista.add(Local(texto(o, "tipo"), o.optInt("id"), texto(o, "titulo"), texto(o, "detalle"), inicio, fechaMs(texto(o, "fin")), texto(o, "url"), texto(o, "imagen")))
        }
        Db.de(c).reemplazarLocal(lista)
        Prefs.ultimaSincReferencia(c, System.currentTimeMillis())
        try { Prefs.nombreReferencia(c, texto(Api.get(c, "info"), "municipio")) } catch (e: Exception) { }
    }

    /** Tipos de elementos locales que corresponden a cada fuente de la app. */
    fun tipoLocal(f: Fuente): String? = when (f) {
        Fuente.NOTICIAS -> "noticia"
        Fuente.AVISOS -> "aviso"
        Fuente.AGENDA -> "evento"
        else -> null
    }

    /** Lista de una fuente leída de la base de datos local (la agenda en orden cronológico, lo demás de más nuevo a más antiguo). */
    fun lista(c: Context, f: Fuente): List<Item> {
        val tipo = tipoLocal(f) ?: return emptyList()
        return Db.de(c).local(tipo, f == Fuente.AGENDA).map {
            Item(it.id, it.titulo, it.detalle, Fechas.cortaMs(it.inicio), it.url.ifBlank { null })
        }
    }

    /** Posición del primer evento que aún no ha pasado (para colocar la agenda en «hoy»). */
    fun primeroProximo(c: Context): Int {
        val ahora = System.currentTimeMillis()
        val l = Db.de(c).local("evento", true)
        val i = l.indexOfFirst { (if (it.fin > 0) it.fin else it.inicio) >= ahora }
        return if (i < 0) 0 else i
    }
}
