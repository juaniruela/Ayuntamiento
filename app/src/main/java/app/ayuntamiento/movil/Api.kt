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

object Fechas {
    private val iso = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.US)
    private val corta = SimpleDateFormat("d MMM HH:mm", Locale("es", "ES"))
    private val hora = SimpleDateFormat("HH:mm", Locale("es", "ES"))
    fun corta(s: String): String = try { corta.format(iso.parse(s)!!) } catch (e: Exception) { s }
    fun hora(ms: Long): String = hora.format(Date(ms))
}
