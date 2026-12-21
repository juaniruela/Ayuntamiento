package app.ayuntamiento.movil

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import android.text.Editable
import android.text.TextWatcher
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import java.io.File
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import com.google.android.material.bottomnavigation.BottomNavigationView
import org.json.JSONObject

class MainActivity : AppCompatActivity() {
    private lateinit var refresco: SwipeRefreshLayout
    private lateinit var lista: ListView
    private lateinit var vacio: TextView
    private lateinit var panelInc: ScrollView
    private lateinit var panelAj: ScrollView
    private lateinit var titulo: TextView
    private lateinit var nav: BottomNavigationView
    private lateinit var adaptador: Adaptador
    private lateinit var panelAy: LinearLayout
    private lateinit var adaptadorAy: AdaptadorAyto
    private var modoAy = "siguiendo"

    private var fuente: Fuente = Fuente.NOTICIAS
    private var panel = "lista"
    private var deptos: List<Pair<Int, String>> = emptyList()
    private var urgencias: List<Pair<Int, String>> = emptyList()
    private val adjuntos = mutableListOf<Uri>()
    private var fotoUri: Uri? = null

    private val elegirArchivos = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        val antes = adjuntos.size
        for (u in uris) if (adjuntos.size < Adjuntos.MAX_ARCHIVOS) adjuntos.add(u)
        if (antes + uris.size > Adjuntos.MAX_ARCHIVOS) aviso("Solo se pueden adjuntar ${Adjuntos.MAX_ARCHIVOS} archivos.")
        mostrarAdjuntos()
    }
    private val hacerFoto = registerForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val u = fotoUri
        if (ok && u != null && adjuntos.size < Adjuntos.MAX_ARCHIVOS) adjuntos.add(u)
        mostrarAdjuntos()
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        setContentView(R.layout.activity_main)
        refresco = findViewById(R.id.refresco)
        lista = findViewById(R.id.lista)
        vacio = findViewById(R.id.vacio)
        panelInc = findViewById(R.id.panel_incidencias)
        panelAj = findViewById(R.id.panel_ajustes)
        panelAy = findViewById(R.id.panel_aytos)
        titulo = findViewById(R.id.titulo)
        nav = findViewById(R.id.navegacion)

        adaptador = Adaptador(this)
        lista.adapter = adaptador
        lista.setOnItemClickListener { _, _, pos, _ ->
            val it = adaptador.items[pos]
            if (it.url != null) startActivity(Intent(this, DetalleActivity::class.java).putExtra("url", it.url).putExtra("titulo", it.titulo))
        }
        refresco.setOnRefreshListener { cargar() }
        findViewById<ImageButton>(R.id.btn_actualizar).setOnClickListener { actualizarTodo() }
        findViewById<View>(R.id.btn_ayto_hdr).setOnClickListener { irAElegirAyuntamientos() }

        nav.setOnItemSelectedListener { m ->
            when (m.itemId) {
                R.id.nav_noticias -> mostrarLista(Fuente.NOTICIAS)
                R.id.nav_avisos -> mostrarLista(Fuente.AVISOS)
                R.id.nav_agenda -> mostrarLista(Fuente.AGENDA)
                R.id.nav_ayuntamientos -> mostrarAyuntamientos()
                R.id.nav_ajustes -> mostrarAjustes()
            }
            true
        }
        nav.setOnItemReselectedListener { m -> if (m.itemId == R.id.nav_ajustes) mostrarAjustes() }

        iniciarIncidencias()
        iniciarAjustes()
        iniciarAyuntamientos()

        Notificador.crearCanal(this)
        Programador.iniciar(this)
        if (Db.de(this).numAyuntamientos() == 0) Thread { try { Sync.catalogo(this) } catch (e: Exception) { } }.start()
        if (Build.VERSION.SDK_INT >= 33 && !Notificador.puedeNotificar(this)) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 10)
        }

        // Si se abrió desde un widget, se va directamente a su sección
        val inicial = Fuente.desde(intent.getStringExtra("fuente"))
        val destino = if (intent.hasExtra("fuente")) inicial else Fuente.NOTICIAS
        if (intent.getStringExtra("seccion") == "siguiendo") {
            modoAy = "siguiendo"
            nav.selectedItemId = R.id.nav_ayuntamientos
        } else when (destino) {
            Fuente.AVISOS -> nav.selectedItemId = R.id.nav_avisos
            Fuente.AGENDA -> nav.selectedItemId = R.id.nav_agenda
            Fuente.INCIDENCIAS -> { nav.selectedItemId = R.id.nav_ajustes; mostrarIncidencias() }
            else -> { nav.selectedItemId = R.id.nav_noticias; mostrarLista(Fuente.NOTICIAS) }
        }

        Actualizador.comprobar(this, false)
    }

    private fun actualizarTodo() {
        if (panel == "lista") cargar() else if (panel == "incidencias") cargarCatalogo()
        else if (panel == "ayuntamientos") sincronizarAyuntamientos(true)
        Programador.refrescarWidgetsYa(this)
    }

    // ---------- Listas ----------
    private fun mostrarPanel(nombre: String) {
        panel = nombre
        refresco.visibility = if (nombre == "lista") View.VISIBLE else View.GONE
        panelInc.visibility = if (nombre == "incidencias") View.VISIBLE else View.GONE
        panelAj.visibility = if (nombre == "ajustes") View.VISIBLE else View.GONE
        panelAy.visibility = if (nombre == "ayuntamientos") View.VISIBLE else View.GONE
    }

    private fun mostrarLista(f: Fuente) {
        fuente = f
        mostrarPanel("lista")
        titulo.text = f.etiqueta
        mostrarLocal(f)
        vacio.text = "Cargando…"
        cargar()
    }

    /** Muestra la lista guardada en la base de datos local del dispositivo (funciona sin conexión). */
    private fun mostrarLocal(f: Fuente) {
        adaptador.items = Sync.lista(this, f)
        if (f == Fuente.AGENDA && adaptador.items.isNotEmpty()) lista.setSelection(Sync.primeroProximo(this))
        vacio.visibility = if (adaptador.items.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun cargar() {
        val f = fuente
        refresco.isRefreshing = true
        Thread {
            var error: String? = null
            try { Sync.referencia(this) } catch (e: Exception) { error = e.message ?: "No se pudo conectar." }
            // Si el servidor aún no tiene la versión nueva de la API, se usa la descarga directa de la lista
            var directa: List<Item>? = null
            if (error != null && Sync.lista(this, f).isEmpty()) {
                try { directa = Api.cargar(this, f); error = null } catch (e: Exception) { }
            }
            val dir = directa
            val err = error
            runOnUiThread {
                refresco.isRefreshing = false
                if (f != fuente || panel != "lista") return@runOnUiThread
                if (dir != null) adaptador.items = dir else mostrarLocal(f)
                vacio.text = if (err != null) "Sin conexión con el servidor.\n$err" else "No hay elementos que mostrar."
                vacio.visibility = if (adaptador.items.isEmpty()) View.VISIBLE else View.GONE
                if (err != null && adaptador.items.isNotEmpty()) Toast.makeText(this, "Sin conexión: se muestran los datos guardados en el dispositivo", Toast.LENGTH_SHORT).show()
                WidgetProvider.repintarTodos(this)
            }
        }.start()
    }

    // ---------- Incidencias ----------
    private fun iniciarIncidencias() {
        findViewById<Button>(R.id.btn_entrar).setOnClickListener {
            val u = findViewById<EditText>(R.id.et_usuario).text.toString().trim()
            val p = findViewById<EditText>(R.id.et_pass).text.toString()
            if (u.isEmpty() || p.isEmpty()) { aviso("Escribe usuario y contraseña."); return@setOnClickListener }
            val btn = it as Button; btn.isEnabled = false
            Thread {
                try {
                    val r = Api.post(this, "login", JSONObject().put("usuario", u).put("password", p).put("dispositivo", Build.MODEL ?: "Android"))
                    Prefs.guardarSesion(this, r.getString("token"), r.optString("nombre"))
                    runOnUiThread {
                        findViewById<EditText>(R.id.et_pass).setText("")
                        refrescarSesion(); cargarCatalogo(); Programador.refrescarWidgetsYa(this)
                    }
                } catch (e: Exception) { runOnUiThread { aviso(e.message ?: "No se pudo entrar.") } }
                runOnUiThread { btn.isEnabled = true }
            }.start()
        }
        findViewById<Button>(R.id.btn_registro).setOnClickListener {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(Prefs.servidor(this) + "/registro.php")))
        }
        findViewById<Spinner>(R.id.sp_tipo).adapter =
            ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, listOf("Incidencia", "Sugerencia"))
        findViewById<Button>(R.id.btn_enviar).setOnClickListener { enviarIncidencia() }
        findViewById<Button>(R.id.btn_adjuntar).setOnClickListener {
            if (adjuntos.size >= Adjuntos.MAX_ARCHIVOS) { aviso("Máximo ${Adjuntos.MAX_ARCHIVOS} archivos."); return@setOnClickListener }
            elegirArchivos.launch(arrayOf("image/*", "application/pdf", "text/plain", "application/msword",
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document", "application/vnd.ms-excel",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
        }
        findViewById<Button>(R.id.btn_foto).setOnClickListener {
            if (adjuntos.size >= Adjuntos.MAX_ARCHIVOS) { aviso("Máximo ${Adjuntos.MAX_ARCHIVOS} archivos."); return@setOnClickListener }
            try {
                val dir = File(cacheDir, "fotos").apply { mkdirs() }
                val f = File.createTempFile("foto_", ".jpg", dir)
                val u = FileProvider.getUriForFile(this, "$packageName.fotos", f)
                fotoUri = u
                hacerFoto.launch(u)
            } catch (e: Exception) { aviso("No se pudo abrir la cámara: " + e.message) }
        }
        findViewById<Button>(R.id.btn_quitar_adj).setOnClickListener { adjuntos.clear(); mostrarAdjuntos() }
        findViewById<Button>(R.id.btn_mis).setOnClickListener { startActivity(Intent(this, MisIncidenciasActivity::class.java)) }
        findViewById<Button>(R.id.btn_salir).setOnClickListener {
            val t = Prefs.token(this)
            Prefs.cerrarSesion(this)
            if (t != null) Thread { try { Api.post(this, "logout", JSONObject(), t) } catch (e: Exception) { } }.start()
            refrescarSesion(); Programador.refrescarWidgetsYa(this)
        }
    }

    private fun mostrarAdjuntos() {
        val tv = findViewById<TextView>(R.id.tv_adjuntos)
        val q = findViewById<Button>(R.id.btn_quitar_adj)
        if (adjuntos.isEmpty()) { tv.visibility = View.GONE; q.visibility = View.GONE; return }
        tv.text = adjuntos.size.toString() + " archivo(s): " + adjuntos.joinToString(", ") { Adjuntos.nombre(this, it) }
        tv.visibility = View.VISIBLE; q.visibility = View.VISIBLE
    }

    private fun mostrarIncidencias() {
        titulo.text = "Enviar incidencia"
        mostrarPanel("incidencias")
        refrescarSesion(); cargarCatalogo()
    }

    private fun refrescarSesion() {
        val dentro = Prefs.token(this) != null
        findViewById<View>(R.id.caja_login).visibility = if (dentro) View.GONE else View.VISIBLE
        findViewById<View>(R.id.caja_form).visibility = if (dentro) View.VISIBLE else View.GONE
        findViewById<TextView>(R.id.tv_hola).text = "Hola, " + (Prefs.nombre(this) ?: "")
    }

    private fun cargarCatalogo() {
        if (Prefs.token(this) == null) return
        Thread {
            try {
                val j = Api.get(this, "catalogo")
                val d = j.getJSONArray("departamentos"); val u = j.getJSONArray("urgencias")
                val ld = mutableListOf(0 to "(Sin departamento)")
                for (i in 0 until d.length()) d.getJSONObject(i).let { ld.add(it.getInt("id") to ((it.optString("emoji").takeIf { e -> e != "null" } ?: "") + " " + it.getString("nombre")).trim()) }
                val lu = mutableListOf(0 to "(Sin indicar)")
                for (i in 0 until u.length()) u.getJSONObject(i).let { lu.add(it.getInt("id") to ((it.optString("emoji").takeIf { e -> e != "null" } ?: "") + " " + it.getString("nombre")).trim()) }
                deptos = ld; urgencias = lu
                runOnUiThread {
                    findViewById<Spinner>(R.id.sp_depto).adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, ld.map { it.second })
                    findViewById<Spinner>(R.id.sp_urg).adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, lu.map { it.second })
                }
            } catch (e: Exception) { runOnUiThread { aviso("No se pudieron cargar los departamentos: " + e.message) } }
        }.start()
    }

    private fun enviarIncidencia() {
        val token = Prefs.token(this) ?: return
        val asunto = findViewById<EditText>(R.id.et_asunto).text.toString().trim()
        val desc = findViewById<EditText>(R.id.et_desc).text.toString().trim()
        if (asunto.isEmpty()) { aviso("Indica un asunto."); return }
        if (desc.length < 10) { aviso("Describe la incidencia con al menos 10 caracteres."); return }
        val cuerpo = JSONObject()
            .put("tipo", if (findViewById<Spinner>(R.id.sp_tipo).selectedItemPosition == 1) "sugerencia" else "incidencia")
            .put("asunto", asunto).put("descripcion", desc)
        val pd = findViewById<Spinner>(R.id.sp_depto).selectedItemPosition
        val pu = findViewById<Spinner>(R.id.sp_urg).selectedItemPosition
        if (pd > 0 && pd < deptos.size) cuerpo.put("departamento_id", deptos[pd].first)
        if (pu > 0 && pu < urgencias.size) cuerpo.put("urgencia_id", urgencias[pu].first)
        val btn = findViewById<Button>(R.id.btn_enviar); btn.isEnabled = false
        val subir = adjuntos.toList()
        Thread {
            try {
                if (subir.isEmpty()) {
                    Api.post(this, "incidencia", cuerpo, token)
                } else {
                    val campos = mutableMapOf("tipo" to cuerpo.getString("tipo"), "asunto" to asunto, "descripcion" to desc)
                    if (cuerpo.has("departamento_id")) campos["departamento_id"] = cuerpo.getInt("departamento_id").toString()
                    if (cuerpo.has("urgencia_id")) campos["urgencia_id"] = cuerpo.getInt("urgencia_id").toString()
                    val archivos = subir.mapNotNull { try { Adjuntos.preparar(this, it) } catch (e: Exception) { null } }
                    if (archivos.size < subir.size) runOnUiThread { aviso("Algún archivo no se ha podido preparar (¿supera 7 MB?).") }
                    Api.postConArchivos(this, "incidencia", campos, archivos, token)
                }
                runOnUiThread {
                    findViewById<EditText>(R.id.et_asunto).setText(""); findViewById<EditText>(R.id.et_desc).setText("")
                    adjuntos.clear(); mostrarAdjuntos()
                    aviso("Gracias, hemos recibido tu envío. Te llegará un correo de confirmación.")
                }
            } catch (e: ApiException) {
                if (e.codigo == 401) { Prefs.cerrarSesion(this); runOnUiThread { refrescarSesion() } }
                runOnUiThread { aviso(e.message ?: "No se pudo enviar.") }
            } catch (e: Exception) { runOnUiThread { aviso("No se pudo enviar: " + e.message) } }
            runOnUiThread { btn.isEnabled = true }
        }.start()
    }

    // ---------- Ajustes ----------
    private fun iniciarAjustes() {
        findViewById<TextView>(R.id.tv_version).text = "Versión de la app: " + BuildConfig.VERSION_NAME
        findViewById<EditText>(R.id.et_servidor).setText(Prefs.servidor(this))
        findViewById<Button>(R.id.btn_servidor).setOnClickListener {
            val s = findViewById<EditText>(R.id.et_servidor).text.toString().trim()
            if (!s.startsWith("https://") && !s.startsWith("http://")) { aviso("La dirección debe empezar por https://"); return@setOnClickListener }
            Prefs.servidor(this, s)
            Prefs.cerrarSesion(this)
            aviso("Servidor guardado.")
        }
        findViewById<Button>(R.id.btn_web).setOnClickListener {
            startActivity(Intent(this, DetalleActivity::class.java).putExtra("url", Prefs.servidor(this)).putExtra("titulo", "Web del ayuntamiento"))
        }
        findViewById<EditText>(R.id.et_minutos).setText(Prefs.minutos(this).toString())
        findViewById<Button>(R.id.btn_minutos).setOnClickListener {
            val m = findViewById<EditText>(R.id.et_minutos).text.toString().trim().toIntOrNull()
            if (m == null || m < 15) { aviso("Indica un número de minutos (mínimo 15)."); return@setOnClickListener }
            Prefs.minutos(this, m)
            findViewById<EditText>(R.id.et_minutos).setText(Prefs.minutos(this).toString())
            Programador.programarSeguidos(this, true)
            aviso("Los ayuntamientos seguidos se actualizarán cada ${Prefs.minutos(this)} minutos.")
        }
        val cbp = findViewById<CheckBox>(R.id.cb_notif_pub)
        cbp.isChecked = Prefs.avisarPublicaciones(this)
        cbp.setOnCheckedChangeListener { _, v ->
            Prefs.avisarPublicaciones(this, v)
            if (v && Build.VERSION.SDK_INT >= 33 && !Notificador.puedeNotificar(this)) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 10)
        }
        findViewById<Button>(R.id.btn_ir_incidencias).setOnClickListener { mostrarIncidencias() }
        findViewById<Button>(R.id.btn_ir_ayto).setOnClickListener { irAElegirAyuntamientos() }
        val cb = findViewById<CheckBox>(R.id.cb_notif)
        cb.isChecked = Prefs.notificaciones(this)
        cb.setOnCheckedChangeListener { _, v ->
            Prefs.notificaciones(this, v)
            if (v && Build.VERSION.SDK_INT >= 33 && !Notificador.puedeNotificar(this)) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 10)
        }
        findViewById<Button>(R.id.btn_version).setOnClickListener {
            val estado = findViewById<TextView>(R.id.tv_estado_version)
            estado.text = "Buscando…"
            Actualizador.comprobar(this, true) { hay -> estado.text = if (hay) "Hay una versión nueva disponible." else "Tienes la última versión (o no hay conexión)." }
        }
    }

    private fun mostrarAjustes() {
        titulo.text = "Ajustes"
        mostrarPanel("ajustes")
        mostrarReferencia()
    }

    private fun mostrarReferencia() {
        val tv = findViewById<TextView>(R.id.tv_ref)
        val ts = Prefs.ultimaSincReferencia(this)
        val nombre = Prefs.nombreReferencia(this).ifBlank { "tu ayuntamiento" }
        tv.text = "Ayuntamiento de referencia: $nombre.\nSe guardan en este dispositivo sus datos desde un mes antes hasta un mes después de la semana actual" +
            (if (ts > 0) ".\nÚltima sincronización: " + Fechas.cortaMs(ts) else ".")
    }

    // ---------- Ayuntamientos ----------
    private fun iniciarAyuntamientos() {
        adaptadorAy = AdaptadorAyto(this)
        val l = findViewById<ListView>(R.id.lista_ay)
        l.adapter = adaptadorAy
        findViewById<Button>(R.id.btn_ay_siguiendo).setOnClickListener { modoAy = "siguiendo"; pintarAyuntamientos() }
        findViewById<Button>(R.id.btn_ay_todos).setOnClickListener { modoAy = "todos"; pintarAyuntamientos() }
        findViewById<EditText>(R.id.et_buscar_ay).addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) { if (modoAy == "todos") pintarAyuntamientos() }
        })
        l.setOnItemClickListener { _, _, pos, _ ->
            val f = adaptadorAy.filas[pos]
            when (f.tipo) {
                FilaAyto.PUBLICACION -> {
                    val pb = f.pub!!
                    if (pb.url.isNotBlank()) startActivity(Intent(this, DetalleActivity::class.java).putExtra("url", pb.url).putExtra("titulo", pb.titulo))
                }
                FilaAyto.CABECERA, FilaAyto.CATALOGO -> f.ayto?.let { detalleAyuntamiento(it.id) }
                else -> {}
            }
        }
    }

    /** Abre la pestaña de ayuntamientos directamente en «Todos» para marcar los que se quieren seguir. */
    private fun irAElegirAyuntamientos() {
        modoAy = "todos"
        if (nav.selectedItemId == R.id.nav_ayuntamientos) mostrarAyuntamientos() else nav.selectedItemId = R.id.nav_ayuntamientos
    }

    private fun mostrarAyuntamientos() {
        titulo.text = "Ayuntamientos"
        mostrarPanel("ayuntamientos")
        if (Db.de(this).seguidos().isEmpty() && modoAy == "siguiendo") modoAy = "todos"
        pintarAyuntamientos()
        if (Db.de(this).numAyuntamientos() == 0 || System.currentTimeMillis() - Prefs.ultimaSincSeguidos(this) > 10 * 60 * 1000L) sincronizarAyuntamientos(false)
    }

    /** Dibuja la lista según el modo: «Siguiendo» (publicaciones agrupadas por ayuntamiento) o «Todos» (catálogo con buscador). */
    private fun pintarAyuntamientos() {
        val db = Db.de(this)
        val bs = findViewById<Button>(R.id.btn_ay_siguiendo)
        val bt = findViewById<Button>(R.id.btn_ay_todos)
        val buscar = findViewById<EditText>(R.id.et_buscar_ay)
        val estado = findViewById<TextView>(R.id.tv_estado_ay)
        val vac = findViewById<TextView>(R.id.vacio_ay)
        val filas = ArrayList<FilaAyto>()
        if (modoAy == "siguiendo") {
            bs.isEnabled = false; bt.isEnabled = true
            buscar.visibility = View.GONE
            val seg = db.seguidos()
            for (a in seg) {
                filas.add(FilaAyto(FilaAyto.CABECERA, ayto = a))
                val pubs = db.publicaciones(a.id, 5)
                if (pubs.isEmpty()) {
                    filas.add(FilaAyto(FilaAyto.MENSAJE, texto = if (a.publicable) "Todavía no hay publicaciones guardadas. Pulsa ⟳ para actualizar." else "Este ayuntamiento aún no tiene web configurada en el catálogo."))
                }
                for (p in pubs) filas.add(FilaAyto(FilaAyto.PUBLICACION, ayto = a, pub = p))
            }
            val ts = Prefs.ultimaSincSeguidos(this)
            estado.text = if (seg.isEmpty()) "" else seg.size.toString() + " ayuntamiento(s) seguido(s)" + (if (ts > 0) " · actualizado " + Fechas.cortaMs(ts) else "")
            vac.text = "No sigues ningún ayuntamiento todavía.\nEntra en «Todos» y marca los que quieras tener al día."
            vac.visibility = if (seg.isEmpty()) View.VISIBLE else View.GONE
        } else {
            bs.isEnabled = true; bt.isEnabled = false
            buscar.visibility = View.VISIBLE
            val todos = db.ayuntamientos(buscar.text.toString())
            for (a in todos) filas.add(FilaAyto(FilaAyto.CATALOGO, ayto = a))
            estado.text = "Pulsa un ayuntamiento para ver sus datos y marcarlo para seguirlo (" + db.seguidos().size + " seguido(s))"
            vac.text = if (db.numAyuntamientos() == 0) "Descargando el catálogo de ayuntamientos…" else "No hay ayuntamientos con ese texto."
            vac.visibility = if (todos.isEmpty()) View.VISIBLE else View.GONE
        }
        adaptadorAy.filas = filas
    }

    /** Descarga el catálogo y las publicaciones de los ayuntamientos seguidos (en segundo plano). */
    private fun sincronizarAyuntamientos(avisarError: Boolean) {
        Thread {
            var error: String? = null
            try { Sync.catalogo(this) } catch (e: Exception) { error = e.message ?: "No se pudo conectar." }
            if (error == null) try { Sync.seguidos(this) } catch (e: Exception) { error = e.message ?: "No se pudo conectar." }
            val err = error
            runOnUiThread {
                if (panel == "ayuntamientos") pintarAyuntamientos()
                if (err != null && (avisarError || Db.de(this).numAyuntamientos() == 0)) aviso("Sin conexión con el servidor: $err")
                WidgetProvider.repintarTodos(this)
            }
        }.start()
    }

    /** Ventana con los datos del ayuntamiento y acciones: llamar, escribir, ver en el mapa, abrir la web y seguir. */
    private fun detalleAyuntamiento(id: Int) {
        val db = Db.de(this)
        val a = db.ayuntamiento(id) ?: return
        val textos = ArrayList<String>()
        val acciones = ArrayList<() -> Unit>()
        if (a.telefono.isNotBlank()) {
            textos.add("📞 Llamar al " + a.telefono)
            acciones.add { startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + a.telefono.filter { it.isDigit() || it == '+' }))) }
        }
        if (a.email.isNotBlank()) {
            textos.add("✉️ Escribir a " + a.email)
            acciones.add { startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:" + a.email))) }
        }
        if (a.direccion.isNotBlank() || a.poblacion.isNotBlank()) {
            textos.add("📍 Cómo llegar")
            acciones.add {
                val q = listOf(a.direccion, a.cp, a.poblacion.ifBlank { a.nombre }, a.provincia).filter { it.isNotBlank() }.joinToString(", ")
                try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(q)))) } catch (e: Exception) { aviso("No hay ninguna app de mapas.") }
            }
        }
        if (a.web.isNotBlank()) {
            textos.add("🌐 Abrir la web")
            acciones.add { startActivity(Intent(this, DetalleActivity::class.java).putExtra("url", a.web).putExtra("titulo", a.nombre)) }
        }
        textos.add(if (a.sigue) "✖ Dejar de seguir" else "✔ Seguir este ayuntamiento")
        acciones.add {
            db.seguir(a.id, !a.sigue)
            if (!a.sigue) {
                if (!a.publicable) aviso("Este ayuntamiento todavía no tiene web configurada: no habrá publicaciones hasta que se añada.")
                Thread {
                    try { Sync.seguidos(this) } catch (e: Exception) { }
                    runOnUiThread { if (panel == "ayuntamientos") pintarAyuntamientos(); WidgetProvider.repintarTodos(this) }
                }.start()
            }
            pintarAyuntamientos()
            WidgetProvider.repintarTodos(this)
        }
        val cab = listOf(a.direccion, listOf(a.cp, a.poblacion).filter { it.isNotBlank() }.joinToString(" "), a.provincia).filter { it.isNotBlank() }.joinToString("\n")
        AlertDialog.Builder(this)
            .setTitle(a.nombre + "\n" + (if (cab.isBlank()) "Sin datos de contacto todavía." else cab))
            .setItems(textos.toTypedArray()) { _, i -> acciones[i]() }
            .setNegativeButton("Cerrar", null)
            .show()
    }

    private fun aviso(t: String) = Toast.makeText(this, t, Toast.LENGTH_LONG).show()
}
