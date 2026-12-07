package app.ayuntamiento.movil

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.provider.OpenableColumns
import android.media.ExifInterface
import java.io.ByteArrayOutputStream

/** Prepara fotos y archivos para enviarlos con una incidencia. */
object Adjuntos {
    const val MAX_ARCHIVOS = 5
    private const val MAX_BYTES = 7 * 1024 * 1024
    private const val LADO_MAX = 1600

    fun nombre(c: Context, uri: Uri): String {
        try {
            c.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                if (it.moveToFirst()) return it.getString(0) ?: "archivo"
            }
        } catch (e: Exception) { }
        return uri.lastPathSegment ?: "archivo"
    }

    /** Fotos: se reducen y se envían como JPG (ahorra datos y evita el límite de subida del servidor). */
    fun preparar(c: Context, uri: Uri): Api.Archivo? {
        val mime = c.contentResolver.getType(uri) ?: "application/octet-stream"
        val nombre = nombre(c, uri)
        if (mime.startsWith("image/") && mime != "image/gif") {
            val datos = reducirImagen(c, uri) ?: return null
            val base = nombre.substringBeforeLast('.', nombre)
            return Api.Archivo("$base.jpg", "image/jpeg", datos)
        }
        val datos = c.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
        if (datos.size > MAX_BYTES) return null
        return Api.Archivo(nombre, if (mime == "application/octet-stream") tipoPorExtension(nombre) else mime, datos)
    }

    private fun tipoPorExtension(n: String) = when (n.substringAfterLast('.', "").lowercase()) {
        "pdf" -> "application/pdf"; "txt" -> "text/plain"
        "doc" -> "application/msword"
        "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
        "xls" -> "application/vnd.ms-excel"
        "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        else -> "application/octet-stream"
    }

    private fun reducirImagen(c: Context, uri: Uri): ByteArray? {
        val opc = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        c.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opc) }
        if (opc.outWidth <= 0) return null
        var muestra = 1
        while (opc.outWidth / muestra > LADO_MAX * 2 || opc.outHeight / muestra > LADO_MAX * 2) muestra *= 2
        val real = BitmapFactory.Options().apply { inSampleSize = muestra }
        var bmp = c.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, real) } ?: return null
        val giro = try {
            c.contentResolver.openInputStream(uri)?.use {
                when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            } ?: 0f
        } catch (e: Exception) { 0f }
        val escala = minOf(1f, LADO_MAX.toFloat() / maxOf(bmp.width, bmp.height))
        if (escala < 1f || giro != 0f) {
            val m = Matrix().apply { postScale(escala, escala); postRotate(giro) }
            bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
        }
        val salida = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, 82, salida)
        return salida.toByteArray()
    }
}
