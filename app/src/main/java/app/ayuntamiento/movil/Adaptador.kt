package app.ayuntamiento.movil

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.TextView

class Adaptador(private val c: Context) : BaseAdapter() {
    var items: List<Item> = emptyList()
        set(v) { field = v; notifyDataSetChanged() }

    override fun getCount() = items.size
    override fun getItem(p: Int) = items[p]
    override fun getItemId(p: Int) = items[p].id.toLong()
    override fun getView(p: Int, conv: View?, parent: ViewGroup?): View {
        val v = conv ?: LayoutInflater.from(c).inflate(R.layout.item_fila, parent, false)
        val it = items[p]
        v.findViewById<TextView>(R.id.fila_fecha).text = it.fecha
        v.findViewById<TextView>(R.id.fila_titulo).text = it.titulo
        val d = v.findViewById<TextView>(R.id.fila_detalle)
        d.text = it.detalle
        d.visibility = if (it.detalle.isBlank()) View.GONE else View.VISIBLE
        return v
    }
}
