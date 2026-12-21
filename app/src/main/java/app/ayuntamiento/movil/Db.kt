package app.ayuntamiento.movil

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/** Un ayuntamiento del catálogo. */
data class Ayto(
    val id: Int, val ine: String, val nombre: String, val poblacion: String, val provincia: String, val cp: String,
    val direccion: String, val telefono: String, val email: String, val web: String, val publicable: Boolean, val sigue: Boolean
)

/** Una publicación leída de la web de un ayuntamiento. */
data class Publicacion(val aytoId: Int, val pid: Int, val titulo: String, val resumen: String, val url: String, val imagen: String, val fecha: Long)

/** Un elemento del ayuntamiento de referencia guardado en el dispositivo (evento, aviso o noticia). */
data class Local(val tipo: String, val id: Int, val titulo: String, val detalle: String, val inicio: Long, val fin: Long, val url: String, val imagen: String)

/** Base de datos local de cada dispositivo: catálogo, publicaciones de los ayuntamientos seguidos y datos del ayuntamiento de referencia. */
class Db private constructor(c: Context) : SQLiteOpenHelper(c.applicationContext, "ayuntamientos.db", null, 1) {

    override fun onCreate(d: SQLiteDatabase) {
        d.execSQL("CREATE TABLE ayto (id INTEGER PRIMARY KEY, ine TEXT, nombre TEXT, poblacion TEXT, provincia TEXT, cp TEXT, direccion TEXT, telefono TEXT, email TEXT, web TEXT, publicable INTEGER DEFAULT 0, sigue INTEGER DEFAULT 0)")
        d.execSQL("CREATE TABLE publicacion (ayto_id INTEGER, pid INTEGER, titulo TEXT, resumen TEXT, url TEXT, imagen TEXT, fecha INTEGER, PRIMARY KEY (ayto_id, pid))")
        d.execSQL("CREATE INDEX idx_pub_fecha ON publicacion (ayto_id, fecha)")
        d.execSQL("CREATE TABLE local (tipo TEXT, id INTEGER, titulo TEXT, detalle TEXT, inicio INTEGER, fin INTEGER, url TEXT, imagen TEXT, PRIMARY KEY (tipo, id))")
        d.execSQL("CREATE INDEX idx_local_inicio ON local (tipo, inicio)")
    }

    override fun onUpgrade(d: SQLiteDatabase, antes: Int, ahora: Int) {}

    // ---------- Catálogo ----------
    fun numAyuntamientos(): Int {
        readableDatabase.rawQuery("SELECT COUNT(*) FROM ayto", null).use { return if (it.moveToFirst()) it.getInt(0) else 0 }
    }

    /** Actualiza el catálogo conservando cuáles sigue el usuario; quita los que ya no existen en el servidor. */
    fun guardarCatalogo(lista: List<Ayto>) {
        val d = writableDatabase
        d.beginTransaction()
        try {
            val vivos = HashSet<Int>()
            for (a in lista) {
                vivos.add(a.id)
                val v = ContentValues()
                v.put("ine", a.ine); v.put("nombre", a.nombre); v.put("poblacion", a.poblacion); v.put("provincia", a.provincia)
                v.put("cp", a.cp); v.put("direccion", a.direccion); v.put("telefono", a.telefono); v.put("email", a.email)
                v.put("web", a.web); v.put("publicable", if (a.publicable) 1 else 0)
                val n = d.update("ayto", v, "id = ?", arrayOf(a.id.toString()))
                if (n == 0) {
                    v.put("id", a.id); v.put("sigue", 0)
                    d.insert("ayto", null, v)
                }
            }
            val existentes = ArrayList<Int>()
            d.rawQuery("SELECT id FROM ayto", null).use { while (it.moveToNext()) existentes.add(it.getInt(0)) }
            for (id in existentes) if (id !in vivos) {
                d.delete("ayto", "id = ?", arrayOf(id.toString()))
                d.delete("publicacion", "ayto_id = ?", arrayOf(id.toString()))
            }
            d.setTransactionSuccessful()
        } finally {
            d.endTransaction()
        }
    }

    private fun leerAyto(q: android.database.Cursor) = Ayto(
        q.getInt(0), q.getString(1) ?: "", q.getString(2) ?: "", q.getString(3) ?: "", q.getString(4) ?: "", q.getString(5) ?: "",
        q.getString(6) ?: "", q.getString(7) ?: "", q.getString(8) ?: "", q.getString(9) ?: "", q.getInt(10) == 1, q.getInt(11) == 1
    )

    private val columnas = "id, ine, nombre, poblacion, provincia, cp, direccion, telefono, email, web, publicable, sigue"

    /** Ayuntamientos del catálogo, filtrando por texto (nombre, población o código postal). */
    fun ayuntamientos(texto: String = "", soloSeguidos: Boolean = false): List<Ayto> {
        val where = ArrayList<String>()
        val args = ArrayList<String>()
        if (texto.isNotBlank()) {
            where.add("(nombre LIKE ? OR poblacion LIKE ? OR cp LIKE ?)")
            val t = "%" + texto.trim() + "%"
            args.add(t); args.add(t); args.add(t)
        }
        if (soloSeguidos) where.add("sigue = 1")
        val sql = "SELECT $columnas FROM ayto" + (if (where.isEmpty()) "" else " WHERE " + where.joinToString(" AND ")) + " ORDER BY nombre COLLATE LOCALIZED"
        val r = ArrayList<Ayto>()
        try {
            readableDatabase.rawQuery(sql, args.toTypedArray()).use { while (it.moveToNext()) r.add(leerAyto(it)) }
        } catch (e: Exception) {
            readableDatabase.rawQuery(sql.replace(" COLLATE LOCALIZED", ""), args.toTypedArray()).use { while (it.moveToNext()) r.add(leerAyto(it)) }
        }
        return r
    }

    fun ayuntamiento(id: Int): Ayto? {
        readableDatabase.rawQuery("SELECT $columnas FROM ayto WHERE id = ?", arrayOf(id.toString())).use {
            return if (it.moveToFirst()) leerAyto(it) else null
        }
    }

    fun seguidos(): List<Ayto> = ayuntamientos("", true)

    fun seguir(id: Int, v: Boolean) {
        val c = ContentValues(); c.put("sigue", if (v) 1 else 0)
        writableDatabase.update("ayto", c, "id = ?", arrayOf(id.toString()))
        if (!v) writableDatabase.delete("publicacion", "ayto_id = ?", arrayOf(id.toString()))
    }

    // ---------- Publicaciones de los ayuntamientos seguidos ----------
    fun idsPublicaciones(): Set<String> {
        val r = HashSet<String>()
        readableDatabase.rawQuery("SELECT ayto_id, pid FROM publicacion", null).use { while (it.moveToNext()) r.add(it.getInt(0).toString() + ":" + it.getInt(1)) }
        return r
    }

    fun guardarPublicaciones(aytoId: Int, lista: List<Publicacion>, conservar: Int) {
        val d = writableDatabase
        d.beginTransaction()
        try {
            for (p in lista) {
                val v = ContentValues()
                v.put("ayto_id", p.aytoId); v.put("pid", p.pid); v.put("titulo", p.titulo); v.put("resumen", p.resumen)
                v.put("url", p.url); v.put("imagen", p.imagen); v.put("fecha", p.fecha)
                d.insertWithOnConflict("publicacion", null, v, SQLiteDatabase.CONFLICT_REPLACE)
            }
            // Solo se conservan las más recientes de cada ayuntamiento
            d.execSQL(
                "DELETE FROM publicacion WHERE ayto_id = ? AND (ayto_id, pid) NOT IN (SELECT ayto_id, pid FROM publicacion WHERE ayto_id = ? ORDER BY fecha DESC, pid DESC LIMIT ?)",
                arrayOf<Any>(aytoId, aytoId, conservar)
            )
            d.setTransactionSuccessful()
        } finally {
            d.endTransaction()
        }
    }

    fun publicaciones(aytoId: Int, limite: Int): List<Publicacion> {
        val r = ArrayList<Publicacion>()
        readableDatabase.rawQuery(
            "SELECT ayto_id, pid, titulo, resumen, url, imagen, fecha FROM publicacion WHERE ayto_id = ? ORDER BY fecha DESC, pid DESC LIMIT ?",
            arrayOf(aytoId.toString(), limite.toString())
        ).use {
            while (it.moveToNext()) r.add(Publicacion(it.getInt(0), it.getInt(1), it.getString(2) ?: "", it.getString(3) ?: "", it.getString(4) ?: "", it.getString(5) ?: "", it.getLong(6)))
        }
        return r
    }

    // ---------- Ayuntamiento de referencia ----------
    /** Sustituye por completo los datos del ayuntamiento de referencia por los de la ventana descargada. */
    fun reemplazarLocal(lista: List<Local>) {
        val d = writableDatabase
        d.beginTransaction()
        try {
            d.delete("local", null, null)
            for (l in lista) {
                val v = ContentValues()
                v.put("tipo", l.tipo); v.put("id", l.id); v.put("titulo", l.titulo); v.put("detalle", l.detalle)
                v.put("inicio", l.inicio); v.put("fin", l.fin); v.put("url", l.url); v.put("imagen", l.imagen)
                d.insertWithOnConflict("local", null, v, SQLiteDatabase.CONFLICT_REPLACE)
            }
            d.setTransactionSuccessful()
        } finally {
            d.endTransaction()
        }
    }

    fun local(tipo: String, ascendente: Boolean): List<Local> {
        val r = ArrayList<Local>()
        readableDatabase.rawQuery(
            "SELECT tipo, id, titulo, detalle, inicio, fin, url, imagen FROM local WHERE tipo = ? ORDER BY inicio " + (if (ascendente) "ASC" else "DESC"),
            arrayOf(tipo)
        ).use {
            while (it.moveToNext()) r.add(Local(it.getString(0) ?: "", it.getInt(1), it.getString(2) ?: "", it.getString(3) ?: "", it.getLong(4), it.getLong(5), it.getString(6) ?: "", it.getString(7) ?: ""))
        }
        return r
    }

    /** Elementos del ayuntamiento de referencia que caen en un intervalo (para el widget semanal sin conexión). */
    fun localEntre(desde: Long, hasta: Long): List<Local> {
        val r = ArrayList<Local>()
        readableDatabase.rawQuery(
            "SELECT tipo, id, titulo, detalle, inicio, fin, url, imagen FROM local WHERE inicio <= ? AND (CASE WHEN fin > 0 THEN fin ELSE inicio END) >= ? ORDER BY inicio",
            arrayOf(hasta.toString(), desde.toString())
        ).use {
            while (it.moveToNext()) r.add(Local(it.getString(0) ?: "", it.getInt(1), it.getString(2) ?: "", it.getString(3) ?: "", it.getLong(4), it.getLong(5), it.getString(6) ?: "", it.getString(7) ?: ""))
        }
        return r
    }

    companion object {
        @Volatile private var instancia: Db? = null
        fun de(c: Context): Db = instancia ?: synchronized(this) { instancia ?: Db(c).also { instancia = it } }
    }
}
