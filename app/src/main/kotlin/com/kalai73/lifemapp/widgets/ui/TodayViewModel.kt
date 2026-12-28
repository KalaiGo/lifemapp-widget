package com.kalai73.lifemapp.widgets.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.kalai73.lifemapp.widgets.R
import com.kalai73.lifemapp.widgets.core.data.LifeMappGraph
import com.kalai73.lifemapp.widgets.core.data.repository.ItemText
import com.kalai73.lifemapp.widgets.core.data.repository.TaskText
import com.kalai73.lifemapp.widgets.core.model.AccountAccess
import com.kalai73.lifemapp.widgets.core.model.AuthState
import com.kalai73.lifemapp.widgets.core.model.CachedState
import com.kalai73.lifemapp.widgets.core.model.CustomTag
import com.kalai73.lifemapp.widgets.core.model.DashboardTab
import com.kalai73.lifemapp.widgets.core.presentation.BusinessPresenter
import com.kalai73.lifemapp.widgets.core.presentation.MonthlyPresenter
import com.kalai73.lifemapp.widgets.core.presentation.MonthlyUi
import com.kalai73.lifemapp.widgets.core.presentation.WidgetPresenter
import com.kalai73.lifemapp.widgets.core.presentation.WidgetUi
import com.kalai73.lifemapp.widgets.core.presentation.panel.ItemTags
import com.kalai73.lifemapp.widgets.widget.DeepLink
import com.kalai73.lifemapp.widgets.widget.sync.SyncScheduler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException

/**
 * The Today screen: what it draws (the widgets' [WidgetUi], from the shared presenter), what widget taps ask it to
 * show, and the edits made on it (tasks, items, topics, scoring). Sign-in, unlock and settings are [AppViewModel]'s.
 */
class TodayViewModel(app: Application) : AndroidViewModel(app) {
    private val graph = LifeMappGraph.get(app)

    /** What the Today screen draws: decrypted and formatted like the widgets (shared presenter). */
    private val _today = MutableStateFlow(WidgetUi.SignedOut)
    val today: StateFlow<WidgetUi> = _today.asStateFlow()

    /** What the Monthly screen draws: decrypted and formatted. */
    private val _monthly = MutableStateFlow(MonthlyUi.SignedOut)
    val monthly: StateFlow<MonthlyUi> = _monthly.asStateFlow()

    /** What the Business screen draws (BUSINESS MAPP, positions 20–29): decrypted and formatted. */
    private val _business = MutableStateFlow(MonthlyUi.SignedOut.copy(business = true))
    val business: StateFlow<MonthlyUi> = _business.asStateFlow()

    val activeTab = MutableStateFlow(DashboardTab.TODAY)
    fun selectTab(tab: DashboardTab) { activeTab.value = tab }

    private val _crossTabScroll = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val crossTabScroll: SharedFlow<String> = _crossTabScroll.asSharedFlow()

    fun requestTodaySection(section: String) {
        activeTab.value = DashboardTab.TODAY
        _crossTabScroll.tryEmit(section)
    }

    private val _busy = MutableStateFlow(false)

    /** The last failed edit's message, until the next edit starts or [clearError] */
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    /** Account access flags (admin, subscription tier, Business Mapp toggle). */
    private val _accountAccess = MutableStateFlow(AccountAccess())
    val accountAccess: StateFlow<AccountAccess> = _accountAccess.asStateFlow()

    /** The user is an admin: sees admin-gated features like Coach and Business Mapp setup. */
    private val _isAdmin = MutableStateFlow(false)
    val isAdmin: StateFlow<Boolean> = _isAdmin.asStateFlow()

    init {
        // Sign-in, unlock and lock change the secrets, which aren't observable: they bump the widgets' invalidation
        viewModelScope.launch {
            combine(graph.cache.state, graph.widgetInvalidations) { _, _ ->
                Triple(presentToday(), presentMonthly(), presentBusiness())
            }.collect { (t, m, b) ->
                _today.value = t
                _monthly.value = m
                _business.value = b
                // Read once per user (cached); a failed read keeps what was known
                if (t.authState != AuthState.SIGNED_IN) {
                    _isAdmin.value = false
                    _accountAccess.value = AccountAccess()
                } else {
                    launch {
                        graph.items.accountAccess()?.let { access ->
                            _accountAccess.value = access
                            _isAdmin.value = access.isAdmin
                        }
                    }
                }
            }
        }
    }

    private suspend fun presentToday(): WidgetUi {
        val secrets = runCatching { graph.secrets.read() }.getOrNull()
        val auth = if (secrets?.session != null) AuthState.SIGNED_IN else AuthState.SIGNED_OUT
        return WidgetPresenter.present(graph.cache.current(), auth, secrets?.dataKey, applyTagFilter = true)
    }

    private suspend fun presentMonthly(): MonthlyUi {
        val secrets = runCatching { graph.secrets.read() }.getOrNull()
        val auth = if (secrets?.session != null) AuthState.SIGNED_IN else AuthState.SIGNED_OUT
        return MonthlyPresenter.present(graph.cache.current(), auth, secrets?.dataKey)
    }

    private suspend fun presentBusiness(): MonthlyUi {
        val secrets = runCatching { graph.secrets.read() }.getOrNull()
        val auth = if (secrets?.session != null) AuthState.SIGNED_IN else AuthState.SIGNED_OUT
        return BusinessPresenter.present(graph.cache.current(), auth, secrets?.dataKey)
    }

    // ── Widget taps ──────────────────────────────────────────────────────────

    /** The item (subsubdomain) a widget tap asked to open in the item modal, until it's shown */
    private val _openItem = MutableStateFlow<String?>(null)
    val openItem: StateFlow<String?> = _openItem.asStateFlow()

    fun itemOpened() { _openItem.value = null }

    /** The event or task a widget tap asked to show in the details modal, until it's shown */
    private val _openEntry = MutableStateFlow<TodayEntry?>(null)
    val openEntry: StateFlow<TodayEntry?> = _openEntry.asStateFlow()

    fun entryOpened() { _openEntry.value = null }

    /** The section (a LifeMappWidgets.SECTION_ value or "domain-<id>") a widget tap asked to scroll to, until it's shown */
    private val _openSection = MutableStateFlow<String?>(null)
    val openSection: StateFlow<String?> = _openSection.asStateFlow()

    fun sectionOpened() { _openSection.value = null }

    /** A widget tap: what it points at opens on the Today screen. */
    fun open(link: DeepLink) {
        when (link) {
            is DeepLink.Item -> _openItem.value = link.itemId
            is DeepLink.Event -> _openEntry.value = TodayEntry.Event(link.eventId, link.start)
            is DeepLink.Task -> _openEntry.value = TodayEntry.Task(link.taskId)
            is DeepLink.Section -> {
                link.topicId?.let(::expandTopic)
                _openSection.value = link.section
            }
            // The side panel's (MainActivity hands these to SidePanelViewModel)
            is DeepLink.Panel -> Unit
        }
    }

    // ── Sync ─────────────────────────────────────────────────────────────────

    /** Reload button / pull-to-refresh (debounced like the widgets' reload). */
    fun reload() {
        if (!SyncScheduler.canSyncManually()) return
        viewModelScope.launch {
            graph.snapshots.markSyncing()
            SyncScheduler.syncNow(getApplication(), manual = true)
            graph.items.accountAccess(forceRefresh = true)?.let { access ->
                _accountAccess.value = access
                _isAdmin.value = access.isAdmin
            }
        }
    }

    // ── Tasks ────────────────────────────────────────────────────────────────

    /** Hides the task at once, then a worker confirms it with the server (the widgets' path). */
    fun completeTask(taskId: String) {
        viewModelScope.launch {
            graph.tasks.markCompletedLocally(taskId)
            refreshWidgets()
            SyncScheduler.completeTask(getApplication(), taskId)
        }
    }

    fun dismissCompletionFailure() {
        viewModelScope.launch { graph.tasks.dismissFailure() }
    }

    /** A LIFE MAPP task's whole title and description for the task dialog's editor. Throws on network errors. */
    suspend fun loadTaskText(taskId: String): TaskText = graph.tasks.loadText(taskId)

    /**
     * Saves a task's new [title], [html] description, and/or [labels] (null keeps each) on the server and in the cached
     * snapshot, encrypted when the account is.
     */
    fun saveTask(taskId: String, title: String?, html: String?, labels: List<String>? = null) {
        if (title != null && title.isBlank()) return
        if (title == null && html == null && labels == null) return
        run {
            if (!graph.tasks.saveText(taskId, title, html, encrypted, labels)) fail(R.string.error_task_locked)
        }
    }

    // ── Context tags ─────────────────────────────────────────────────────────

    /** Switches the active context tag filter shared by Today and Monthly ("all", "me", "work", "family", or "c-…"). */
    fun setActiveTag(tag: String) {
        viewModelScope.launch { graph.items.setActiveTag(ItemTags.normalizeTagFilter(tag)) }
    }

    fun saveTopicTags(topicId: String, tags: List<String>) =
        toggle { graph.items.saveTopicTags(topicId, ItemTags.topicTags(tags)) }

    fun saveItemTags(itemId: String, topicTags: List<String>, picked: List<String>) =
        toggle { graph.items.saveItemTags(itemId, ItemTags.itemTagsToStore(topicTags, picked)) }

    fun saveCustomTags(tags: List<CustomTag>) =
        toggle { graph.items.saveCustomTags(ItemTags.normalizeCustomTags(tags)) }

    fun deleteCustomTag(tagId: String) =
        toggle { graph.items.deleteCustomTag(tagId) }

    // ── Items and topics ─────────────────────────────────────────────────────

    /** An item's whole text for the edit dialog, fresh from the server. Throws on network errors. */
    suspend fun loadItemText(itemId: String): ItemText = graph.items.loadText(itemId)

    private val images = ItemImageLoader(graph.items)

    /** An image item's picture. Never throws: failures are [ItemImage.Failed]. */
    suspend fun loadItemImage(itemId: String): ItemImage = images.load(itemId)

    /**
     * Saves an item's new [name] and/or [html] text (null keeps it) on the server and in the cached snapshot,
     * encrypted when the account is.
     */
    fun saveItem(itemId: String, name: String?, html: String?) {
        if (name != null && name.isBlank()) return
        if (name == null && html == null) return
        run {
            if (!graph.items.save(itemId, name, html, encrypted)) fail(R.string.error_item_locked)
        }
    }

    /** What the item editor needs beside the texts: saves that report back, tags and the reminder. */
    internal val itemEditing = object : ItemEditing {
        private val customTags = MutableStateFlow<Map<String, String>>(emptyMap())

        override fun meta(itemId: String): Flow<ItemMeta?> = combine(graph.cache.state, customTags) { state, custom ->
            val snapshot = state.snapshot ?: return@combine null
            val names = state.customTags.associate { it.id to it.name }.ifEmpty { custom }
            // The full domain list first: the Today cards of older servers come without tags and reminders
            val topics = (snapshot.monthlyDomains + listOfNotNull(snapshot.integrity) + snapshot.todayDomains).asSequence().flatMap { it.topics }
            topics.firstNotNullOfOrNull { topic -> topic.items.firstOrNull { it.id == itemId }?.let { ItemMeta.of(topic, it, names) } }
        }

        override suspend fun loadCustomTags() { customTags.value = graph.items.customTags().associate { it.id to it.name } }

        override suspend fun saveNow(itemId: String, name: String?, html: String?): Boolean = try {
            _error.value = null
            graph.items.save(itemId, name, html, encrypted).also { if (!it) fail(R.string.error_item_locked) else refreshWidgets() }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            report(e)
            false
        }

        override fun saveTags(itemId: String, tags: List<String>) = toggle { graph.items.saveTags(itemId, tags) }

        override fun saveReminder(itemId: String, date: String?, rule: String?, leadDays: Int) =
            toggle { graph.items.saveReminder(itemId, date, rule, leadDays) }
    }

    /** Moves an item one place up or down in its topic (the item menu's Move up / Move down). */
    fun moveItem(itemId: String, topicId: String, up: Boolean) = run { graph.items.move(itemId, topicId, up) }

    /** Adds or removes an item's warning icon. */
    fun setItemWarning(itemId: String, warning: Boolean) = run { graph.items.setWarning(itemId, warning) }

    fun deleteItem(itemId: String) = run { graph.items.delete(itemId) }

    /** Collapses or expands an item (an image item's header tap), like [setTopicCollapsed]. */
    fun setItemCollapsed(itemId: String, collapsed: Boolean) =
        toggle { graph.items.setItemCollapsed(itemId, collapsed) { refreshWidgets() } }

    /**
     * Collapses or expands a topic: the cached snapshot (app and widgets) at once, then the server. Not behind
     * [run]'s busy gate, so quick taps on several headers all land; the repository undoes a refused change.
     */
    fun setTopicCollapsed(topicId: String, collapsed: Boolean) =
        toggle { graph.items.setTopicCollapsed(topicId, collapsed) { refreshWidgets() } }

    /** A widget topic header's tap: the topic opens expanded (saved like a header tap here); no-op if it already is. */
    private fun expandTopic(topicId: String) {
        viewModelScope.launch {
            val snapshot = graph.cache.current().snapshot ?: return@launch
            val topic = (listOfNotNull(snapshot.integrity) + snapshot.todayDomains)
                .flatMap { it.topics }.firstOrNull { it.id == topicId } ?: return@launch
            if (topic.collapsed) setTopicCollapsed(topicId, false)
        }
    }

    // ── Scoring ──────────────────────────────────────────────────────────────

    /** Hides or shows a domain on Today, Monthly or Business; unhidable domains (1, 5, 10) always stay. */
    fun toggleDomainHidden(domainId: String) {
        val domain = (_today.value.scoring?.domains ?: _monthly.value.scoring?.domains)?.firstOrNull { it.id == domainId }
            ?: _monthly.value.scoring?.domains?.firstOrNull { it.id == domainId }
            ?: _business.value.scoring?.domains?.firstOrNull { it.id == domainId }
            ?: return
        if (domain.unhidable) return
        toggle { graph.scoring.setHidden(mapOf(domainId to !domain.hidden)) }
    }

    /** Hides (true) or shows every domain that can be hidden (the scoring section's eye button). */
    fun setAllDomainsHidden(hidden: Boolean) {
        val domains = _today.value.scoring?.domains?.filterNot { it.unhidable } ?: return
        toggle { graph.scoring.setHidden(domains.associate { it.id to hidden }) }
    }

    /** Hides (true) or shows every hidable monthly domain (11–19, exempting Trayectory 10). */
    fun setAllMonthlyDomainsHidden(hidden: Boolean) {
        val domains = _monthly.value.scoring?.domains?.filterNot { it.unhidable } ?: return
        toggle { graph.scoring.setHidden(domains.associate { it.id to hidden }) }
    }

    /** Hides (true) or shows every business domain (20–29). */
    fun setAllBusinessDomainsHidden(hidden: Boolean) {
        val domains = _business.value.scoring?.domains?.filterNot { it.unhidable } ?: return
        toggle { graph.scoring.setHidden(domains.associate { it.id to hidden }) }
    }

    /**
     * Saves new ratings (domain id → 1–10) with the web's bulk route, encrypted when the account is; the cached
     * snapshot takes them at once, so the cards and the widgets' average follow without a sync.
     */
    fun rateDomains(ratings: Map<String, Int>) = run {
        if (!graph.scoring.rate(ratings, encrypted)) fail(R.string.error_rating_locked)
    }

    /** Saves new BUSINESS MAPP ratings (domain id → 1–10), scored apart from the life domains as on the web. */
    fun rateBusinessDomains(ratings: Map<String, Int>) = run {
        if (!graph.scoring.rateBusiness(ratings, encrypted)) fail(R.string.error_rating_locked)
    }

    // ── Running edits ────────────────────────────────────────────────────────

    fun clearError() { _error.value = null }

    private val cache: StateFlow<CachedState> = graph.cache.state.stateIn(viewModelScope, SharingStarted.Eagerly, CachedState())

    /** Whether the account is end-to-end encrypted, as the cached snapshot says */
    private val encrypted: Boolean get() = cache.value.snapshot?.settings?.encryptionEnabled == true

    /** Re-renders every placed widget (installed by the widget module; no Glance knowledge needed here). */
    private suspend fun refreshWidgets() = graph.refreshWidgets()

    private fun fail(res: Int) { _error.value = getApplication<Application>().getString(res) }

    private fun report(e: Exception) {
        if (e is IOException) fail(R.string.error_network) else _error.value = e.message ?: e.javaClass.simpleName
    }

    /** One edit at a time; the widgets follow every edit, failed ones too (an optimistic change may have been undone). */
    private fun run(block: suspend () -> Unit) {
        if (_busy.value) return
        _busy.value = true
        _error.value = null
        viewModelScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                report(e)
            } finally {
                _busy.update { false }
                refreshWidgets()
            }
        }
    }

    /** Like [run] without the busy gate, for quick toggles. */
    private fun toggle(block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                report(e)
            }
            refreshWidgets()
        }
    }
}
