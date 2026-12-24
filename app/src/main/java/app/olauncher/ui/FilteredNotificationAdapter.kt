package app.olauncher.ui

import android.text.format.DateUtils
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import app.olauncher.R
import app.olauncher.data.FilteredNotification
import app.olauncher.databinding.AdapterFilteredNotificationBinding

/** Inbox rows. Tap opens the notification, long press shows or hides its full text. */
class FilteredNotificationAdapter(
    private val clickListener: (FilteredNotification) -> Unit,
    private val allowListener: (FilteredNotification) -> Unit,
) : ListAdapter<FilteredNotificationAdapter.Item, FilteredNotificationAdapter.ViewHolder>(DIFF_CALLBACK) {

    // Ids of the rows showing their full text
    private val expandedIds = mutableSetOf<String>()

    data class Item(val notification: FilteredNotification, val isAppImportant: Boolean)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = ViewHolder(
        AdapterFilteredNotificationBinding.inflate(LayoutInflater.from(parent.context), parent, false)
    )

    override fun onBindViewHolder(holder: ViewHolder, position: Int) = holder.bind(getItem(position))

    inner class ViewHolder(private val binding: AdapterFilteredNotificationBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(item: Item) = with(binding) {
            val notification = item.notification
            val time = DateUtils.getRelativeTimeSpanString(
                notification.postTime,
                System.currentTimeMillis(),
                DateUtils.MINUTE_IN_MILLIS,
                DateUtils.FORMAT_ABBREV_RELATIVE
            )
            appNameTime.text =
                root.context.getString(R.string.notification_app_time, notification.appName, time)
            title.text = notification.title
            title.isVisible = notification.title.isNotBlank()
            val isExpanded = notification.id in expandedIds
            title.maxLines = if (isExpanded) Int.MAX_VALUE else 1
            message.text = if (isExpanded) notification.fullText else notification.text
            message.maxLines = if (isExpanded) Int.MAX_VALUE else 2
            message.isVisible = notification.text.isNotBlank()
            allow.isVisible = !item.isAppImportant

            root.setOnClickListener { clickListener(notification) }
            root.setOnLongClickListener {
                toggleExpanded(notification.id)
                true
            }
            ViewCompat.replaceAccessibilityAction(
                root,
                AccessibilityActionCompat.ACTION_LONG_CLICK,
                root.context.getString(if (isExpanded) R.string.collapse else R.string.expand),
                null
            )
            allow.setOnClickListener { allowListener(notification) }
        }

        private fun toggleExpanded(id: String) {
            if (!expandedIds.remove(id)) expandedIds.add(id)
            if (bindingAdapterPosition != RecyclerView.NO_POSITION) notifyItemChanged(bindingAdapterPosition)
        }
    }

    companion object {
        private val DIFF_CALLBACK = object : DiffUtil.ItemCallback<Item>() {
            override fun areItemsTheSame(oldItem: Item, newItem: Item) =
                oldItem.notification.id == newItem.notification.id

            override fun areContentsTheSame(oldItem: Item, newItem: Item) = oldItem == newItem
        }
    }
}
