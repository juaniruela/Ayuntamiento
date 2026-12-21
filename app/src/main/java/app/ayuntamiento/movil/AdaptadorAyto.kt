package app.ayuntamiento.movil

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.CheckBox
import android.widget.TextView

/** Fila de la pestaña «Ayuntamientos»: cabecera de ayuntamiento, publicación, ayuntamiento del catálogo o mensaje. */
class FilaAyto(val tipo: Int, val ayto: Ayto? = null, val pub: Publicacion? = null, val texto: String = "") {
    companion object {
        const val CABECERA = 0
        const val PUBLICACION = 1
        const val CATALOGO = 2
        const val MENSAJE = 3
    }
}

class AdaptadorAyto(private val c: Context) : BaseAdapter() {
    var filas: List<FilaAyto> = emptyList()
        set(v) { field = v; notifyDataSetChanged() }

    override fun getCount() = filas.size
    override fun getItem(p: Int) = filas[p]
    override fun getItemId(p: Int) = p.toLong()
    override fun getViewTypeCount() = 4
    override fun getItemViewType(p: Int) = filas[p].tipo
    override fun isEnabled(p: Int) = filas[p].tipo != FilaAyto.MENSAJE

    override fun getView(p: Int, conv: View?, parent: ViewGroup?): View {
        val f = filas[p]
        val inf = LayoutInflater.from(c)
        when (f.tipo) {
            FilaAyto.CABECERA -> {
                val v = conv ?: inf.inflate(R.layout.item_cabecera_ayto, parent, false)
                v.findViewById<TextView>(R.id.cab_nombre).text = "🏛️ " + (f.ayto?.nombre ?: "")
                return v
            }
            FilaAyto.PUBLICACION -> {
                val v = conv ?: inf.inflate(R.layout.item_fila, parent, false)
                val pb = f.pub!!
                v.findViewById<TextView>(R.id.fila_fecha).text = Fechas.cortaMs(pb.fecha)
                v.findViewById<TextView>(R.id.fila_titulo).text = pb.titulo
                val d = v.findViewById<TextView>(R.id.fila_detalle)
                d.text = pb.resumen
                d.visibility = if (pb.resumen.isBlank()) View.GONE else View.VISIBLE
                return v
            }
            FilaAyto.CATALOGO -> {
                val v = conv ?: inf.inflate(R.layout.item_ayto, parent, false)
                val a = f.ayto!!
                v.findViewById<TextView>(R.id.ay_nombre).text = a.nombre
                val partes = listOf(a.cp, a.telefono).filter { it.isNotBlank() }
                val det = partes.joinToString(" · ") + (if (!a.publicable) (if (partes.isEmpty()) "" else "\n") + "Sin web indicada todavía" else "")
                val tv = v.findViewById<TextView>(R.id.ay_detalle)
                tv.text = det
                tv.visibility = if (det.isBlank()) View.GONE else View.VISIBLE
                v.findViewById<CheckBox>(R.id.ay_sigue).isChecked = a.sigue
                return v
            }
            else -> {
                val v = conv ?: inf.inflate(R.layout.item_mensaje_ayto, parent, false)
                v.findViewById<TextView>(R.id.msg_ayto).text = f.texto
                return v
            }
        }
    }
}
