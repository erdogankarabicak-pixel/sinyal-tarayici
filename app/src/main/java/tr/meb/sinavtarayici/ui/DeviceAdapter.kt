package tr.meb.sinavtarayici.ui

import android.graphics.drawable.GradientDrawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import tr.meb.sinavtarayici.R
import tr.meb.sinavtarayici.model.DetectedDevice

class DeviceAdapter : RecyclerView.Adapter<DeviceAdapter.Holder>() {
    private val items = mutableListOf<DetectedDevice>()

    fun submit(list: List<DetectedDevice>) {
        items.clear()
        items.addAll(list)
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_device, parent, false)
        return Holder(view)
    }

    override fun onBindViewHolder(holder: Holder, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount(): Int = items.size

    class Holder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val root: LinearLayout = itemView.findViewById(R.id.rootItem)
        private val title: TextView = itemView.findViewById(R.id.textTitle)
        private val subtitle: TextView = itemView.findViewById(R.id.textSubtitle)
        private val meta: TextView = itemView.findViewById(R.id.textMeta)
        private val badge: TextView = itemView.findViewById(R.id.textBadge)

        fun bind(device: DetectedDevice) {
            title.text = device.title
            subtitle.text = device.subtitle
            meta.text = device.meta

            val bg = GradientDrawable()
            bg.cornerRadius = 8f * itemView.resources.displayMetrics.density
            if (device.suspicious) {
                bg.setColor(ContextCompat.getColor(itemView.context, R.color.suspicious_bg))
                bg.setStroke(
                    (2 * itemView.resources.displayMetrics.density).toInt(),
                    ContextCompat.getColor(itemView.context, R.color.suspicious_border)
                )
                badge.visibility = View.VISIBLE
                badge.text = itemView.context.getString(R.string.badge_suspicious)
            } else {
                bg.setColor(ContextCompat.getColor(itemView.context, R.color.ok_bg))
                bg.setStroke(
                    (1 * itemView.resources.displayMetrics.density).toInt(),
                    ContextCompat.getColor(itemView.context, R.color.divider)
                )
                badge.visibility = View.GONE
            }
            root.background = bg
        }
    }
}
