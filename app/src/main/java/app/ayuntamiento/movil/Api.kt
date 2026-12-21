package app.ayuntamiento.movil

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ApiException(mensaje: String, val codigo: Int = 0) : Exception(mensaje)

/** Una fila de una lista (aviso, noticia, evento o incidencia). */
data class Item(val id: Int, val titulo: String, val detalle: String, val fecha: String, val url: String?)

/** Orígenes de datos que se pueden ver en la app y elegir en cada widget. */
enum class Fuente(val etiqueta: String, val accion: String, val clave: String, val requiereSesion: Boolean = false) {
    AVISOS("Avisos para el móvil", "avisos", "avisos"),
    NOTICIAS("Noticias", "noticias", "noticias"),
    AGENDA("Agenda de eventos", "eventos", "eventos"),
    INCIDENCIAS("Mis incidencias", "mis_incidencias", "incidencias", true);

    companion object {
        fun desde(n: String?): Fuente = values().firstOrNull { it.name == n } ?: AVISOS
    }
}

object Api {
    private fun llamar(c: Context, accion: String, metodo: String, cuerpo: JSONObject?, token: String?): JSONObject {
        val url = URL(Prefs.servidor(c) + "/api/movil.php?accion=" + accion)
        val con = url.openConnection() as HttpURLConnection
        try {
            con.connectTimeout = 15000
            con.readTimeout = 20000
            con.requestMethod = metodo
            con.setRequestProperty("Accept", "application/json")
            if (token != null) {
                con.setRequestProperty("Authorization", "Bearer $token")
                con.setRequestProperty("X-Api-Token", token)
            }
            if (cuerpo != null) {
                con.doOutput = true
                con.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                con.outputStream.use { it.write(cuerpo.toString().toByteArray(Charsets.UTF_8)) }
            }
            val codigo = con.responseCode
            val flujo = if (codigo < 400) con.inputStream else con.errorStream
            val texto = flujo?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            val json = try { JSONObject(texto) } catch (e: Exception) {
                throw ApiException("El servidor no ha respondido correctamente ($codigo).", codigo)
            }
            if (codigo >= 400 || !json.optBoolean("ok", true)) {
                throw ApiException(json.optString("error", "Error $codigo"), codigo)
            }
            return json
        } finally {
            con.disconnect()
        }
    }

    /** Archivo para subir: nombre, tipo MIME y contenido. */
    class Archivo(val nombre: String, val mime: String, val datos: ByteArray)

    /** Envía un formulario con archivos adjuntos (campo «adjuntos[]»). */
    fun postConArchivos(c: Context, accion: String, campos: Map<String, String>, archivos: List<Archivo>, token: String): JSONObject {
        val limite = "----ayto" + System.currentTimeMillis()
        val con = URL(Prefs.servidor(c) + "/api/movil.php?accion=" + accion).openConnection() as HttpURLConnection
        try {
            con.connectTimeout = 20000
            con.readTimeout = 90000
            con.requestMethod = "POST"
            con.doOutput = true
            con.setChunkedStreamingMode(0)
            con.setRequestProperty("Accept", "application/json")
            con.setRequestProperty("Authorization", "Bearer $token")
            con.setRequestProperty("X-Api-Token", token)
            con.setRequestProperty("Content-Type", "multipart/form-data; boundary=$limite")
            con.outputStream.use { o ->
                fun escribir(s: String) = o.write(s.toByteArray(Charsets.UTF_8))
                for ((k, v) in campos) {
                    escribir("--$limite\r\nContent-Disposition: form-data; name=\"$k\"\r\n\r\n$v\r\n")
                }
                for (a in archivos) {
                    val nombre = a.nombre.replace("\"", "_").replace("\r", "").replace("\n", "")
                    escribir("--$limite\r\nContent-Disposition: form-data; name=\"adjuntos[]\"; filename=\"$nombre\"\r\nContent-Type: ${a.mime}\r\n\r\n")
                    o.write(a.datos)
                    escribir("\r\n")
                }
                escribir("--$limite--\r\n")
            }
            val codigo = con.responseCode
            val flujo = if (codigo < 400) con.inputStream else con.errorStream
            val texto = flujo?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            val json = try { JSONObject(texto) } catch (e: Exception) {
                throw ApiException("El servidor no ha respondido correctamente ($codigo).", codigo)
            }
            if (codigo >= 400 || !json.optBoolean("ok", true)) throw ApiException(json.optString("error", "Error $codigo"), codigo)
            return json
        } finally {
            con.disconnect()
        }
    }

    fun get(c: Context, accion: String, token: String? = null) = llamar(c, accion, "GET", null, token)
    fun post(c: Context, accion: String, cuerpo: JSONObject, token: String? = null) = llamar(c, accion, "POST", cuerpo, token)

    /** Descarga una fuente, la guarda en caché y la devuelve. Lanza excepción si no hay red. */
    fun cargar(c: Context, f: Fuente): List<Item> {
        val token = if (f.requiereSesion) (Prefs.token(c) ?: throw ApiException("Inicia sesión para ver tus incidencias.", 401)) else null
        val json = get(c, f.accion, token)
        Prefs.cache(c, f, json.toString())
        return analizar(f, json)
    }

    /** Datos guardados de la última descarga (o lista vacía). */
    fun enCache(c: Context, f: Fuente): List<Item> {
        val t = Prefs.cache(c, f) ?: return emptyList()
        return try { analizar(f, JSONObject(t)) } catch (e: Exception) { emptyList() }
    }

    private fun analizar(f: Fuente, j: JSONObject): List<Item> {
        val a: JSONArray = j.optJSONArray(f.clave) ?: return emptyList()
        val lista = ArrayList<Item>()
        for (i in 0 until a.length()) {
            val o = a.getJSONObject(i)
            lista.add(
                when (f) {
                    Fuente.AVISOS, Fuente.NOTICIAS -> Item(o.optInt("id"), o.optString("titulo"), o.optString("resumen"),
                        Fechas.corta(o.optString("fecha")), o.optString("url").ifBlank { null })
                    Fuente.AGENDA -> Item(o.optInt("id"), o.optString("titulo"),
                        listOf(o.optString("lugar"), o.optString("descripcion")).filter { it.isNotBlank() && it != "null" }.joinToString(" · "),
                        Fechas.corta(o.optString("inicio")), o.optString("enlace").ifBlank { null }.takeIf { it != "null" })
                    Fuente.INCIDENCIAS -> Item(o.optInt("id"), o.optString("asunto"),
                        estado(o.optString("estado")) + (o.optString("departamento").takeIf { it.isNotBlank() && it != "null" }?.let { " · $it" } ?: ""),
                        Fechas.corta(o.optString("fecha")), null)
                }
            )
        }
        return lista
    }

    private fun estado(e: String) = when (e) {
        "nueva" -> "Recibida"; "en_curso" -> "En curso"; "resuelta" -> "Resuelta"; "cerrada" -> "Cerrada"; else -> e
    }
}

/** Un elemento de la agenda semanal (evento, aviso, noticia o incidencia). */
data class ItemSemana(val tipo: String, val id: Int, val titulo: String, val detalle: String, val hora: String, val url: String?)
data class DiaSemana(val etiqueta: String, val hoy: Boolean, val items: List<ItemSemana>)
data class Semana(val desde: String, val hasta: String, val dias: List<DiaSemana>)

object Semanas {
    private val f = SimpleDateFormat("yyyy-MM-dd", Locale.US)

    /** Fecha de inicio (yyyy-MM-dd) de la ventana de 7 días para un desplazamiento en semanas. */
    fun desde(semana: Int): String {
        val cal = java.util.Calendar.getInstance()
        cal.add(java.util.Calendar.DAY_OF_YEAR, semana * 7)
        return f.format(cal.time)
    }

    /** Tipos que se pueden pedir sin sesión; las incidencias exigen haber iniciado sesión. */
    fun tiposPedidos(c: Context, tipos: List<String>): List<String> =
        tipos.filter { it != "incidencias" || Prefs.token(c) != null }

    fun clave(desde: String, tipos: List<String>) = desde + "|" + tipos.sorted().joinToString(",")

    /** Descarga la semana de un widget y la guarda en su caché. */
    fun cargarWidget(c: Context, id: Int) {
        val tipos = tiposPedidos(c, Prefs.widgetTipos(c, id)).ifEmpty { listOf("eventos") }
        val desde = desde(Prefs.widgetSemana(c, id))
        val acc = "semana&desde=" + desde + "&tipos=" + tipos.joinToString(",")
        val json = Api.get(c, acc, Prefs.token(c))
        Prefs.widgetDatos(c, id, json.toString(), clave(desde, tipos))
    }

    /** Semana del widget: la descargada si coincide con lo pedido; si no, la construida con la base de datos local del ayuntamiento de referencia. */
    fun obtener(c: Context, id: Int, desde: String, tipos: List<String>): Semana? {
        if (Prefs.widgetClave(c, id) == clave(desde, tipos)) {
            val s = analizar(Prefs.widgetDatos(c, id))
            if (s != null) return s
        }
        return desdeLocal(c, desde, tipos)
    }

    /** Construye una semana a partir de los datos guardados en el dispositivo (sirve sin conexión). */
    fun desdeLocal(c: Context, desde: String, tipos: List<String>): Semana? {
        if (Prefs.ultimaSincReferencia(c) == 0L) return null
        val cal = java.util.Calendar.getInstance()
        try { cal.time = f.parse(desde)!! } catch (e: Exception) { return null }
        cal.set(java.util.Calendar.HOUR_OF_DAY, 0); cal.set(java.util.Calendar.MINUTE, 0)
        cal.set(java.util.Calendar.SECOND, 0); cal.set(java.util.Calendar.MILLISECOND, 0)
        val t0 = cal.timeInMillis
        val hoy = f.format(java.util.Date())
        val permitidos = HashSet<String>()
        if ("eventos" in tipos) permitidos.add("evento")
        if ("avisos" in tipos) permitidos.add("aviso")
        if ("noticias" in tipos) permitidos.add("noticia")
        val dias = ArrayList<DiaSemana>()
        val db = Db.de(c)
        var hasta = ""
        for (d in 0 until 7) {
            val ini = cal.timeInMillis
            val clave = f.format(cal.time)
            cal.add(java.util.Calendar.DAY_OF_YEAR, 1)
            val fin = cal.timeInMillis - 1
            val items = ArrayList<ItemSemana>()
            for (l in db.localEntre(ini, fin)) {
                if (l.tipo !in permitidos) continue
                // Un evento de varios días aparece solo el primer día de la ventana en la que cae
                if (l.inicio < ini && d != 0) continue
                val hora = java.util.Calendar.getInstance().also { it.timeInMillis = l.inicio }
                val sinHora = hora.get(java.util.Calendar.HOUR_OF_DAY) == 0 && hora.get(java.util.Calendar.MINUTE) == 0
                items.add(ItemSemana(l.tipo, l.id, l.titulo, l.detalle, if (sinHora) "" else Fechas.hora(l.inicio), l.url.ifBlank { null }))
            }
            val etiqueta = Fechas.dia(ini)
            dias.add(DiaSemana(etiqueta, clave == hoy, items))
            hasta = clave
        }
        return Semana(desde, hasta, dias)
    }

    fun analizar(texto: String?): Semana? {
        if (texto == null) return null
        return try {
            val j = JSONObject(texto)
            val dias = ArrayList<DiaSemana>()
            val a = j.optJSONArray("dias") ?: JSONArray()
            for (i in 0 until a.length()) {
                val d = a.getJSONObject(i)
                val its = ArrayList<ItemSemana>()
                val ia = d.optJSONArray("items") ?: JSONArray()
                for (k in 0 until ia.length()) {
                    val o = ia.getJSONObject(k)
                    its.add(ItemSemana(o.optString("tipo"), o.optInt("id"), o.optString("titulo"),
                        if (o.isNull("detalle")) "" else o.optString("detalle"),
                        if (o.isNull("hora")) "" else o.optString("hora"),
                        if (o.isNull("url")) null else o.optString("url").ifBlank { null }))
                }
                dias.add(DiaSemana(d.optString("etiqueta"), d.optBoolean("hoy"), its))
            }
            Semana(j.optString("desde"), j.optString("hasta"), dias)
        } catch (e: Exception) { null }
    }

    /** «06/12 – 12/12» a partir de dos fechas yyyy-MM-dd. */
    fun rango(s: Semana?, desde: String): String {
        fun corto(x: String) = if (x.length >= 10) x.substring(8, 10) + "/" + x.substring(5, 7) else x
        return if (s == null) corto(desde) else corto(s.desde) + " – " + corto(s.hasta)
    }
}

object Fechas {
    private val iso = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.US)
    private val corta = SimpleDateFormat("d MMM HH:mm", Locale("es", "ES"))
    private val hora = SimpleDateFormat("HH:mm", Locale("es", "ES"))
    fun corta(s: String): String = try { corta.format(iso.parse(s)!!) } catch (e: Exception) { s }
    fun hora(ms: Long): String = hora.format(Date(ms))
    fun cortaMs(ms: Long): String = corta.format(Date(ms))
    private val dia = SimpleDateFormat("EEE d MMM", Locale("es", "ES"))
    fun dia(ms: Long): String = dia.format(Date(ms))
}
