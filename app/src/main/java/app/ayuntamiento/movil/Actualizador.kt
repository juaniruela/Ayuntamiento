package app.ayuntamiento.movil

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.appcompat.app.AlertDialog
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Mira en GitHub (Releases) si hay una versión de la app más nueva que la instalada. */
object Actualizador {
    data class Nueva(val version: String, val notas: String, val descarga: String)

    fun buscar(): Nueva? {
        val con = URL("https://api.github.com/repos/${BuildConfig.REPO_GITHUB}/releases/latest").openConnection() as HttpURLConnection
        try {
            con.connectTimeout = 15000; con.readTimeout = 20000
            con.setRequestProperty("Accept", "application/vnd.github+json")
            if (con.responseCode != 200) return null
            val j = JSONObject(con.inputStream.bufferedReader().use { it.readText() })
            val version = j.optString("tag_name").trimStart('v', 'V')
            if (!esMasNueva(version, BuildConfig.VERSION_NAME)) return null
            var apk: String? = null
            val assets = j.optJSONArray("assets")
            if (assets != null) for (i in 0 until assets.length()) {
                val a = assets.getJSONObject(i)
                if (a.optString("name").endsWith(".apk")) { apk = a.optString("browser_download_url"); break }
            }
            return Nueva(version, j.optString("body"), apk ?: j.optString("html_url"))
        } finally { con.disconnect() }
    }

    fun esMasNueva(remota: String, actual: String): Boolean {
        fun partes(v: String) = v.split('.', '-').map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
        val a = partes(remota); val b = partes(actual)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }; val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    /** Comprueba en segundo plano; si hay versión nueva, avisa con un diálogo. */
    fun comprobar(act: Activity, forzar: Boolean, alTerminar: ((Boolean) -> Unit)? = null) {
        val ahora = System.currentTimeMillis()
        if (!forzar && ahora - Prefs.ultimaBusquedaVersion(act) < 6 * 3600_000L) return
        Thread {
            val nueva = try { buscar() } catch (e: Exception) { null }
            if (nueva != null || forzar) Prefs.ultimaBusquedaVersion(act, ahora)
            act.runOnUiThread {
                alTerminar?.invoke(nueva != null)
                if (nueva != null && !act.isFinishing) dialogo(act, nueva)
            }
        }.start()
    }

    private fun dialogo(act: Activity, n: Nueva) {
        AlertDialog.Builder(act)
            .setTitle("Nueva versión ${n.version}")
            .setMessage(
                "Hay una versión nueva de la app (tienes la ${BuildConfig.VERSION_NAME}).\n\n" +
                    (n.notas.take(600).ifBlank { "Descárgala e instálala para tener las últimas mejoras." })
            )
            .setPositiveButton("Descargar") { _, _ -> act.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(n.descarga))) }
            .setNegativeButton("Ahora no", null)
            .show()
    }
}
