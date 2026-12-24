package app.olauncher.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import app.olauncher.MainViewModel
import app.olauncher.R
import app.olauncher.data.FilteredNotification
import app.olauncher.data.NotificationRepository
import app.olauncher.databinding.FragmentNotificationsBinding
import app.olauncher.helper.appLabelMatches
import app.olauncher.helper.getColorFromAttr
import app.olauncher.helper.hideKeyboard
import app.olauncher.helper.isNotificationAccessGranted
import app.olauncher.helper.openNotificationAccessSettings
import app.olauncher.helper.showToast
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * The filtered inbox, and the list of apps to mark as important or filtered.
 *
 * Opt-in: until notification access is granted, this screen only opens from settings and shows how to turn
 * it on, and the home screen looks the same as without the feature.
 */
class NotificationsFragment : BaseFragment() {

    private val viewModel: MainViewModel by activityViewModels()
    private var _binding: FragmentNotificationsBinding? = null
    private val binding get() = _binding!!

    private lateinit var inboxAdapter: FilteredNotificationAdapter
    private lateinit var appAdapter: NotificationAppAdapter
    private var isAppsTabSelected = false

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentNotificationsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        initAdapters()
        initClickListeners()
        initObservers()
        selectTab(savedInstanceState?.getBoolean(KEY_APPS_TAB) ?: isAppsTabSelected)
    }

    override fun onResume() {
        super.onResume()
        // Access may have been changed in the system settings
        binding.accessBanner.isVisible = !requireContext().isNotificationAccessGranted()
    }

    private fun initAdapters() {
        inboxAdapter = FilteredNotificationAdapter(
            clickListener = { viewModel.openFilteredNotification(it) },
            allowListener = { allowApp(it) }
        )
        appAdapter = NotificationAppAdapter { viewModel.setImportantApp(it.app.packageName, !it.isImportant) }
        binding.inboxRecyclerView.adapter = inboxAdapter
        binding.inboxRecyclerView.itemAnimator = null
        binding.appsRecyclerView.adapter = appAdapter
        binding.appsRecyclerView.itemAnimator = null
    }

    private fun initClickListeners() {
        binding.tabInbox.setOnClickListener { selectTab(false) }
        binding.tabApps.setOnClickListener { selectTab(true) }
        binding.accessBanner.setOnClickListener { requireContext().openNotificationAccessSettings() }
        binding.clearAll.setOnClickListener { viewModel.clearFilteredNotifications() }
        binding.searchApps.doAfterTextChanged {
            updateApps { _binding?.appsRecyclerView?.scrollToPosition(0) }
        }
        binding.searchApps.setOnEditorActionListener { view, _, _ ->
            view.hideKeyboard()
            true
        }
    }

    private fun initObservers() {
        viewModel.notificationApps.observe(viewLifecycleOwner) { updateApps() }
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    combine(NotificationRepository.inbox, NotificationRepository.importantApps, ::Pair)
                        .collect { (inbox, importantApps) -> updateInbox(inbox, importantApps) }
                }
                launch { NotificationRepository.importantApps.collect { updateApps() } }
            }
        }
    }

    private fun selectTab(appsTab: Boolean) {
        isAppsTabSelected = appsTab
        binding.inboxLayout.isVisible = !appsTab
        binding.appsLayout.isVisible = appsTab
        setTabSelected(binding.tabInbox, !appsTab)
        setTabSelected(binding.tabApps, appsTab)
        if (appsTab) viewModel.getNotificationAppList()
        else binding.searchApps.hideKeyboard()
    }

    private fun setTabSelected(tab: TextView, selected: Boolean) {
        tab.isSelected = selected
        tab.setTextColor(
            requireContext().getColorFromAttr(if (selected) R.attr.primaryColor else R.attr.primaryColorTrans50)
        )
    }

    private fun updateInbox(inbox: List<FilteredNotification>, importantApps: Set<String>) {
        inboxAdapter.submitList(inbox.map {
            FilteredNotificationAdapter.Item(it, it.packageName in importantApps)
        })
        binding.clearAll.isVisible = inbox.isNotEmpty()
        binding.emptyInbox.isVisible = inbox.isEmpty()
    }

    // The order is only refreshed when the tab is opened, so rows don't jump away when tapped
    private fun updateApps(onUpdated: Runnable? = null) {
        val query = binding.searchApps.text?.toString().orEmpty().trim()
        val importantApps = NotificationRepository.importantApps.value
        val items = viewModel.notificationApps.value.orEmpty()
            .filter { query.isEmpty() || appLabelMatches(it.label, query) }
            .map { NotificationAppAdapter.Item(it, it.packageName in importantApps) }
        appAdapter.submitList(items, onUpdated)
    }

    private fun allowApp(notification: FilteredNotification) {
        viewModel.setImportantApp(notification.packageName, true)
        requireContext().showToast(getString(R.string.app_is_now_important, notification.appName))
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(KEY_APPS_TAB, isAppsTabSelected)
    }

    override fun onStop() {
        binding.searchApps.hideKeyboard()
        super.onStop()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    private companion object {
        const val KEY_APPS_TAB = "apps_tab"
    }
}
