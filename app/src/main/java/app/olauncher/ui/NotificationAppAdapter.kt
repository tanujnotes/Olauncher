package app.olauncher.ui

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import app.olauncher.R
import app.olauncher.data.NotificationApp
import app.olauncher.databinding.AdapterNotificationAppBinding
import app.olauncher.helper.getColorFromAttr

class NotificationAppAdapter(
    private val clickListener: (Item) -> Unit,
) : ListAdapter<NotificationAppAdapter.Item, NotificationAppAdapter.ViewHolder>(DIFF_CALLBACK) {

    data class Item(val app: NotificationApp, val isImportant: Boolean)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = ViewHolder(
        AdapterNotificationAppBinding.inflate(LayoutInflater.from(parent.context), parent, false)
    )

    override fun onBindViewHolder(holder: ViewHolder, position: Int) = holder.bind(getItem(position))

    inner class ViewHolder(private val binding: AdapterNotificationAppBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(item: Item) = with(binding) {
            val color = root.context.getColorFromAttr(
                if (item.isImportant) R.attr.primaryColor else R.attr.primaryColorTrans50
            )
            appLabel.text = item.app.label
            appLabel.setTextColor(color)
            appStatus.setText(if (item.isImportant) R.string.important else R.string.filtered)
            appStatus.setTextColor(color)
            root.setOnClickListener { clickListener(item) }
        }
    }

    companion object {
        private val DIFF_CALLBACK = object : DiffUtil.ItemCallback<Item>() {
            override fun areItemsTheSame(oldItem: Item, newItem: Item) =
                oldItem.app.packageName == newItem.app.packageName

            override fun areContentsTheSame(oldItem: Item, newItem: Item) = oldItem == newItem
        }
    }
}
