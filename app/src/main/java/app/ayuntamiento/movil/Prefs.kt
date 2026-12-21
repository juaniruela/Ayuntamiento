package app.ayuntamiento.movil

import android.content.Context

/** Ajustes de la app y configuración de cada widget. */
object Prefs {
    private fun p(c: Context) = c.getSharedPreferences("ajustes", Context.MODE_PRIVATE)

    fun servidor(c: Context): String = p(c).getString("servidor", BuildConfig.SERVIDOR)!!.trim().trimEnd('/')
    fun servidor(c: Context, v: String) = p(c).edit().putString("servidor", v.trim().trimEnd('/')).apply()

    fun token(c: Context): String? = p(c).getString("token", null)
    fun nombre(c: Context): String? = p(c).getString("nombre", null)
    fun guardarSesion(c: Context, token: String, nombre: String) =
        p(c).edit().putString("token", token).putString("nombre", nombre).apply()
    fun cerrarSesion(c: Context) = p(c).edit().remove("token").remove("nombre").apply()

    fun notificaciones(c: Context): Boolean = p(c).getBoolean("notificaciones", true)
    fun notificaciones(c: Context, v: Boolean) = p(c).edit().putBoolean("notificaciones", v).apply()

    fun avisosVistos(c: Context): MutableSet<String> = p(c).getStringSet("avisos_vistos", null)?.toMutableSet() ?: mutableSetOf()
    fun avisosVistos(c: Context, v: Set<String>) = p(c).edit().putStringSet("avisos_vistos", v).apply()
    fun primeraComprobacion(c: Context): Boolean = !p(c).contains("avisos_vistos")

    fun ultimaBusquedaVersion(c: Context): Long = p(c).getLong("version_ts", 0L)
    fun ultimaBusquedaVersion(c: Context, v: Long) = p(c).edit().putLong("version_ts", v).apply()

    // ---- Ayuntamientos seguidos ----
    /** Cada cuántos minutos se actualizan los ayuntamientos seguidos (mínimo 15: límite de Android para tareas periódicas). */
    fun minutos(c: Context): Int = p(c).getInt("minutos", 60).coerceIn(15, 1440)
    fun minutos(c: Context, v: Int) = p(c).edit().putInt("minutos", v.coerceIn(15, 1440)).apply()
    fun avisarPublicaciones(c: Context): Boolean = p(c).getBoolean("avisar_pub", false)
    fun avisarPublicaciones(c: Context, v: Boolean) = p(c).edit().putBoolean("avisar_pub", v).apply()
    fun ultimaSincSeguidos(c: Context): Long = p(c).getLong("sinc_seguidos", 0L)
    fun ultimaSincSeguidos(c: Context, v: Long) = p(c).edit().putLong("sinc_seguidos", v).apply()
    fun ultimaSincReferencia(c: Context): Long = p(c).getLong("sinc_ref", 0L)
    fun ultimaSincReferencia(c: Context, v: Long) = p(c).edit().putLong("sinc_ref", v).apply()
    fun nombreReferencia(c: Context): String = p(c).getString("nombre_ref", "") ?: ""
    fun nombreReferencia(c: Context, v: String) = p(c).edit().putString("nombre_ref", v).apply()

    // ---- Caché de listas (para ver datos sin conexión y para los widgets) ----
    fun cache(c: Context, fuente: Fuente): String? = p(c).getString("cache_" + fuente.name, null)
    fun cache(c: Context, fuente: Fuente, json: String) =
        p(c).edit().putString("cache_" + fuente.name, json).putLong("cache_ts_" + fuente.name, System.currentTimeMillis()).apply()
    fun cacheHora(c: Context, fuente: Fuente): Long = p(c).getLong("cache_ts_" + fuente.name, 0L)

    // ---- Configuración por widget ----
    private fun w(c: Context) = c.getSharedPreferences("widgets", Context.MODE_PRIVATE)
    /** Contenidos que muestra el widget: avisos, noticias, eventos, incidencias (se pueden combinar). */
    fun widgetTipos(c: Context, id: Int): List<String> =
        (w(c).getString("w${id}_tipos", null) ?: "eventos,avisos").split(',').filter { it.isNotBlank() }
    /** Modo del widget: "semana" (agenda del ayuntamiento de referencia) o "ayuntamientos" (últimas publicaciones de los que sigues). */
    fun widgetModo(c: Context, id: Int): String = w(c).getString("w${id}_modo", "semana") ?: "semana"
    fun widgetModo(c: Context, id: Int, v: String) = w(c).edit().putString("w${id}_modo", v).apply()
    /** Publicaciones que se muestran por ayuntamiento en el modo «ayuntamientos». */
    fun widgetPorAyto(c: Context, id: Int): Int = w(c).getInt("w${id}_por_ayto", 3)
    fun widgetPorAyto(c: Context, id: Int, v: Int) = w(c).edit().putInt("w${id}_por_ayto", v).apply()
    fun widgetResumen(c: Context, id: Int): Boolean = w(c).getBoolean("w${id}_resumen", true)
    fun widgetTema(c: Context, id: Int): Int = w(c).getInt("w${id}_tema", 0)
    /** Semanas respecto a la actual: 0 = próximos 7 días, 1 = la siguiente, -1 = la anterior… */
    fun widgetSemana(c: Context, id: Int): Int = w(c).getInt("w${id}_semana", 0)
    fun widgetSemana(c: Context, id: Int, v: Int) = w(c).edit().putInt("w${id}_semana", v).apply()
    fun widgetGuardar(c: Context, id: Int, tipos: List<String>, resumen: Boolean, tema: Int) =
        w(c).edit().putString("w${id}_tipos", tipos.joinToString(",")).putBoolean("w${id}_resumen", resumen)
            .putInt("w${id}_tema", tema).putInt("w${id}_semana", 0).apply()
    /** Última semana descargada para este widget (JSON del servidor). */
    fun widgetDatos(c: Context, id: Int): String? = w(c).getString("w${id}_json", null)
    fun widgetDatos(c: Context, id: Int, json: String, clave: String) =
        w(c).edit().putString("w${id}_json", json).putString("w${id}_clave", clave).putLong("w${id}_ts", System.currentTimeMillis()).apply()
    fun widgetClave(c: Context, id: Int): String? = w(c).getString("w${id}_clave", null)
    fun widgetHora(c: Context, id: Int): Long = w(c).getLong("w${id}_ts", 0L)
    fun widgetBorrar(c: Context, id: Int) {
        val e = w(c).edit()
        for (k in listOf("tipos", "resumen", "tema", "semana", "json", "clave", "ts", "modo", "por_ayto")) e.remove("w${id}_$k")
        e.apply()
    }
}
