package app.ayuntamiento.movil

import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.Constraints
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

/** Comprueba cada ~15 minutos si hay avisos nuevos y los notifica. */
class AvisosWorker(c: Context, p: WorkerParameters) : CoroutineWorker(c, p) {
    override suspend fun doWork(): Result {
        return try {
            Comprobador.avisosNuevos(applicationContext)
            Result.success()
        } catch (e: Exception) {
            Result.retry()
        }
    }
}

/** Refresca todos los widgets (cada 30 minutos o cuando se pulsa el icono de actualizar). */
class WidgetsWorker(c: Context, p: WorkerParameters) : CoroutineWorker(c, p) {
    override suspend fun doWork(): Result {
        val ctx = applicationContext
        val mgr = AppWidgetManager.getInstance(ctx)
        val ids = mgr.getAppWidgetIds(ComponentName(ctx, WidgetProvider::class.java))
        var sinRed = false
        for (id in ids) {
            if (Prefs.widgetModo(ctx, id) == "ayuntamientos") continue   // se alimenta de la base de datos local
            try { Semanas.cargarWidget(ctx, id) } catch (e: Exception) { sinRed = true }
        }
        for (id in ids) WidgetProvider.pintar(ctx, mgr, id, sinRed)
        return Result.success()
    }
}

/** Lee las webs de los ayuntamientos que sigue el usuario, con la frecuencia que haya elegido en Ajustes. */
class SeguidosWorker(c: Context, p: WorkerParameters) : CoroutineWorker(c, p) {
    override suspend fun doWork(): Result {
        val ctx = applicationContext
        return try {
            val nuevas = Sync.seguidos(ctx)
            if (Prefs.avisarPublicaciones(ctx) && nuevas.isNotEmpty() && Prefs.ultimaSincSeguidos(ctx) > 0L) Notificador.avisarPublicaciones(ctx, nuevas)
            WidgetProvider.repintarTodos(ctx)
            Result.success()
        } catch (e: Exception) {
            Result.retry()
        }
    }
}

/** Mantiene al día los datos del ayuntamiento de referencia (un mes antes y un mes después de la semana actual). */
class ReferenciaWorker(c: Context, p: WorkerParameters) : CoroutineWorker(c, p) {
    override suspend fun doWork(): Result {
        val ctx = applicationContext
        return try {
            Sync.referencia(ctx)
            WidgetProvider.repintarTodos(ctx)
            Result.success()
        } catch (e: Exception) {
            Result.retry()
        }
    }
}

object Comprobador {
    /** Descarga los avisos «para el móvil» y notifica los que no se han visto aún. */
    fun avisosNuevos(c: Context) {
        val lista = Api.cargar(c, Fuente.AVISOS)
        val vistos = Prefs.avisosVistos(c)
        val primera = Prefs.primeraComprobacion(c)
        val nuevos = lista.filter { it.id.toString() !in vistos }
        if (!primera && Prefs.notificaciones(c)) Notificador.avisar(c, nuevos)
        Prefs.avisosVistos(c, lista.map { it.id.toString() }.toSet() + vistos.take(200))
    }
}

object Programador {
    fun iniciar(c: Context) {
        val wm = WorkManager.getInstance(c)
        val red = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
        wm.enqueueUniquePeriodicWork("avisos", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<AvisosWorker>(15, TimeUnit.MINUTES).setConstraints(red).build())
        wm.enqueueUniquePeriodicWork("widgets", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<WidgetsWorker>(30, TimeUnit.MINUTES).setConstraints(red).build())
        wm.enqueueUniquePeriodicWork("referencia", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<ReferenciaWorker>(3, TimeUnit.HOURS).setConstraints(red).build())
        programarSeguidos(c, false)
    }

    /** (Re)programa la lectura de los ayuntamientos seguidos según los minutos elegidos en Ajustes. */
    fun programarSeguidos(c: Context, reemplazar: Boolean) {
        val red = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
        WorkManager.getInstance(c).enqueueUniquePeriodicWork("seguidos",
            if (reemplazar) ExistingPeriodicWorkPolicy.UPDATE else ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<SeguidosWorker>(Prefs.minutos(c).toLong(), TimeUnit.MINUTES).setConstraints(red).build())
    }

    fun seguidosYa(c: Context) {
        WorkManager.getInstance(c).enqueueUniqueWork("seguidos_ya", ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<SeguidosWorker>().build())
    }

    fun refrescarWidgetsYa(c: Context) {
        WorkManager.getInstance(c).enqueueUniqueWork("widgets_ya", ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<WidgetsWorker>().build())
    }
}

/** Reprograma las comprobaciones tras reiniciar el móvil o actualizar la app. */
class ArranqueReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) { Programador.iniciar(c) }
}
