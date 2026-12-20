package app.ayuntamiento.movil

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

object Notificador {
    private const val CANAL = "avisos"

    fun crearCanal(c: Context) {
        if (Build.VERSION.SDK_INT >= 26) {
            val m = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            m.createNotificationChannel(NotificationChannel(CANAL, "Avisos del ayuntamiento", NotificationManager.IMPORTANCE_DEFAULT))
        }
    }

    fun puedeNotificar(c: Context): Boolean =
        Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(c, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun avisar(c: Context, nuevos: List<Item>) {
        if (nuevos.isEmpty() || !puedeNotificar(c)) return
        crearCanal(c)
        val nm = NotificationManagerCompat.from(c)
        // Si llegan muchos a la vez, uno por aviso hasta 3 y un resumen del resto
        nuevos.take(3).forEach { a ->
            val intent = Intent(c, DetalleActivity::class.java).putExtra("url", a.url).putExtra("titulo", a.titulo)
            val pi = PendingIntent.getActivity(c, a.id, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val n = NotificationCompat.Builder(c, CANAL)
                .setSmallIcon(R.drawable.ic_notificacion)
                .setContentTitle(a.titulo)
                .setContentText(a.detalle)
                .setStyle(NotificationCompat.BigTextStyle().bigText(a.detalle))
                .setContentIntent(pi).setAutoCancel(true)
                .build()
            try { nm.notify(1000 + a.id, n) } catch (e: SecurityException) { /* sin permiso */ }
        }
        if (nuevos.size > 3) {
            val pi = PendingIntent.getActivity(c, 1, Intent(c, MainActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val n = NotificationCompat.Builder(c, CANAL).setSmallIcon(R.drawable.ic_notificacion)
                .setContentTitle("${nuevos.size - 3} avisos más").setContentText("Abre la app para verlos")
                .setContentIntent(pi).setAutoCancel(true).build()
            try { nm.notify(999, n) } catch (e: SecurityException) { }
        }
    }

    /** Avisa de publicaciones nuevas en las webs de los ayuntamientos que sigue el usuario. */
    fun avisarPublicaciones(c: Context, nuevas: List<Publicacion>) {
        if (nuevas.isEmpty() || !puedeNotificar(c)) return
        crearCanal(c)
        val db = Db.de(c)
        val nm = NotificationManagerCompat.from(c)
        nuevas.take(3).forEach { p ->
            val nombre = db.ayuntamiento(p.aytoId)?.nombre ?: "Ayuntamiento"
            val intent = Intent(c, DetalleActivity::class.java).putExtra("url", p.url).putExtra("titulo", p.titulo)
            val pi = PendingIntent.getActivity(c, 5000 + (p.aytoId * 31 + p.pid) % 20000, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val n = NotificationCompat.Builder(c, CANAL)
                .setSmallIcon(R.drawable.ic_notificacion)
                .setContentTitle(nombre)
                .setContentText(p.titulo)
                .setStyle(NotificationCompat.BigTextStyle().bigText(p.titulo + (if (p.resumen.isNotBlank()) "\n" + p.resumen else "")))
                .setContentIntent(pi).setAutoCancel(true)
                .build()
            try { nm.notify(5000 + (p.aytoId * 31 + p.pid) % 20000, n) } catch (e: SecurityException) { }
        }
        if (nuevas.size > 3) {
            val pi = PendingIntent.getActivity(c, 2, Intent(c, MainActivity::class.java).putExtra("seccion", "siguiendo"), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val n = NotificationCompat.Builder(c, CANAL).setSmallIcon(R.drawable.ic_notificacion)
                .setContentTitle("${nuevas.size - 3} publicaciones más").setContentText("Abre la app para verlas")
                .setContentIntent(pi).setAutoCancel(true).build()
            try { nm.notify(998, n) } catch (e: SecurityException) { }
        }
    }
}
