package com.example.ui

import android.view.KeyEvent
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.data.Contact
import com.example.data.ContactSaveTarget
import com.example.data.ContactsRepository
import com.example.data.DeleteContactResult
import com.example.data.DeleteContactsResult
import com.example.data.DeleteRecentsResult
import com.example.data.PhoneCallHelper
import com.example.data.PhoneType
import com.example.data.RecentCall
import com.example.data.SaveContactResult
import com.example.data.StructuredContactDetails
import com.example.data.T9Matcher
import com.example.data.UpdateContactResult
import com.example.i18n.AppLanguage
import com.example.i18n.AppLanguageManager
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class DialerViewModel(
    private val contactsRepository: ContactsRepository?,
    private val clockMillis: () -> Long = { System.nanoTime() / 1_000_000L },
) : ViewModel() {

    private val _uiState = MutableStateFlow(DialerUiState())
    val uiState: StateFlow<DialerUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<DialerEvent>(extraBufferCapacity = 16)
    val events: SharedFlow<DialerEvent> = _events.asSharedFlow()

    private enum class PendingWriteAction {
        SAVE_NEW_CONTACT,
        SAVE_EDITED_CONTACT,
        DELETE_CONTACT,
        DELETE_CONTACTS_BATCH,
        DELETE_RECENT_CALLS,
    }

    private val consumedDownKeys = mutableSetOf<Int>()
    private var zeroLongPressConverted = false
    private var centerLongPressHandled = false
    private var centerShortPressPending = false
    private var lastVerticalNavAtMs: Long = Long.MIN_VALUE
    private var bannerClearJob: Job? = null
    private var keyFlashJob: Job? = null
    private var multiTapCommitJob: Job? = null
    private var recentMultiTapCommitJob: Job? = null
    private var draftMultiTapCommitJob: Job? = null
    private var editMultiTapCommitJob: Job? = null
    private var deleteCountdownJob: Job? = null
    private var pendingWriteAction: PendingWriteAction? = null

    init {
        val savedOrder = contactsRepository?.loadFavoriteOrder().orEmpty()
        val savedLanguage = contactsRepository?.loadSelectedLanguage() ?: AppLanguage.SYSTEM
        if (savedOrder.isNotEmpty() || savedLanguage != AppLanguage.SYSTEM) {
            _uiState.update {
                it.copy(
                    favoriteOrder = savedOrder,
                    selectedLanguage = savedLanguage,
                )
            }
        }
    }

    fun syncPermissions(
        hasContacts: Boolean,
        hasWriteContacts: Boolean = _uiState.value.hasWriteContactsPermission,
        hasCallLog: Boolean,
        hasWriteCallLog: Boolean = _uiState.value.hasWriteCallLogPermission,
        hasCall: Boolean,
        isDefaultDialer: Boolean = _uiState.value.isDefaultDialer,
    ) {
        val prevContacts = _uiState.value.hasContactsPermission
        val prevCallLog = _uiState.value.hasCallLogPermission
        _uiState.update {
            it.copy(
                hasContactsPermission = hasContacts,
                hasWriteContactsPermission = hasWriteContacts,
                hasCallLogPermission = hasCallLog,
                hasWriteCallLogPermission = hasWriteCallLog,
                hasCallPermission = hasCall,
                isDefaultDialer = isDefaultDialer,
            )
        }
        if (hasContacts && (!prevContacts || _uiState.value.allContacts.isEmpty())) {
            refreshContacts()
        }
        if (hasCallLog && (!prevCallLog || _uiState.value.recentCalls.isEmpty())) {
            refreshRecentCalls()
        }
        val action = pendingWriteAction
        if (action != null) {
            when (action) {
                PendingWriteAction.SAVE_NEW_CONTACT -> if (hasWriteContacts) {
                    pendingWriteAction = null
                    saveNewContact()
                }
                PendingWriteAction.SAVE_EDITED_CONTACT -> if (hasWriteContacts) {
                    pendingWriteAction = null
                    saveEditedContact()
                }
                PendingWriteAction.DELETE_CONTACT -> if (hasWriteContacts) {
                    pendingWriteAction = null
                    confirmDeleteContact()
                }
                PendingWriteAction.DELETE_CONTACTS_BATCH -> if (hasWriteContacts) {
                    pendingWriteAction = null
                    deleteSelectedContacts()
                }
                PendingWriteAction.DELETE_RECENT_CALLS -> if (hasWriteCallLog) {
                    pendingWriteAction = null
                    deleteSelectedRecents()
                }
            }
        }
    }

    fun updateDefaultDialerStatus(isDefault: Boolean) {
        _uiState.update { it.copy(isDefaultDialer = isDefault) }
    }

    fun refreshAllData() {
        val repo = contactsRepository ?: return
        viewModelScope.launch {
            if (_uiState.value.hasContactsPermission) {
                _uiState.update { it.copy(isLoadingContacts = true) }
                val loaded = repo.loadContacts()
                val targets = repo.loadSaveTargets()
                val fallbackGoogle = if (targets.none { it.isGoogle }) {
                    repo.findDefaultGoogleAccount()?.name
                } else {
                    null
                }
                setContactsInternal(loaded)
                setSaveTargetsInternal(targets, fallbackGoogle)
            }
            if (_uiState.value.hasCallLogPermission) {
                _uiState.update { it.copy(isLoadingRecents = true) }
                val loadedRecents = repo.loadRecentCalls(
                    knownContacts = _uiState.value.allContacts,
                    hasContactsPermission = _uiState.value.hasContactsPermission,
                )
                setRecentCallsInternal(loadedRecents)
            }
        }
    }

    fun refreshContacts() {
        val repo = contactsRepository ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingContacts = true) }
            val loaded = repo.loadContacts()
            val targets = repo.loadSaveTargets()
            val fallbackGoogle = if (targets.none { it.isGoogle }) {
                repo.findDefaultGoogleAccount()?.name
            } else {
                null
            }
            setContactsInternal(loaded)
            setSaveTargetsInternal(targets, fallbackGoogle)
        }
    }

    fun setSaveTargetsInternal(
        targets: List<ContactSaveTarget>,
        fallbackGoogleAccountName: String? = null,
    ) {
        val normalized = buildList {
            if (targets.none { it.isGoogle } && !fallbackGoogleAccountName.isNullOrBlank()) {
                add(ContactSaveTarget.google(fallbackGoogleAccountName))
            }
            addAll(targets)
            if (none { it.id == ContactSaveTarget.DEVICE_TARGET_ID }) {
                add(ContactSaveTarget.device())
            }
        }
        val primaryGoogle = normalized.firstOrNull { it.isGoogle }?.accountName ?: fallbackGoogleAccountName
        _uiState.update { state ->
            state.copy(
                availableSaveTargets = normalized,
                googleAccountName = primaryGoogle,
            )
        }
    }

    private fun defaultSaveTarget(state: DialerUiState = _uiState.value): ContactSaveTarget {
        return state.availableSaveTargets.firstOrNull { it.isGoogle }
            ?: state.googleAccountName?.takeIf { it.isNotBlank() }?.let { ContactSaveTarget.google(it) }
            ?: state.availableSaveTargets.firstOrNull()
            ?: ContactSaveTarget.device()
    }

    fun refreshRecentCalls() {
        val repo = contactsRepository ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingRecents = true) }
            val loaded = repo.loadRecentCalls(
                knownContacts = _uiState.value.allContacts,
                hasContactsPermission = _uiState.value.hasContactsPermission,
            )
            setRecentCallsInternal(loaded)
        }
    }

    fun setContactsInternal(contacts: List<Contact>) {
        _uiState.update { state ->
            val filteredContacts = T9Matcher.filterByText(
                contacts = contacts,
                rawQuery = state.contactFilterQuery,
                favoriteOrder = state.favoriteOrder,
            )
            val keypadMatches = if (state.dialedNumber.isNotEmpty()) {
                T9Matcher.filterAndRank(contacts, state.dialedNumber)
            } else {
                emptyList()
            }
            val activeReorderKey = state.reorderingFavoriteKey?.takeIf { key ->
                filteredContacts.any { it.contact.isStarred && it.contact.favoriteOrderKey == key }
            }
            val safeContactIdx = if (activeReorderKey != null) {
                filteredContacts.indexOfFirst {
                    it.contact.isStarred && it.contact.favoriteOrderKey == activeReorderKey
                }.takeIf { it >= 0 } ?: clampIndex(state.selectedContactIndex, filteredContacts.size)
            } else {
                clampIndex(state.selectedContactIndex, filteredContacts.size)
            }
            val safeKeypadIdx = state.selectedKeypadMatchIndex?.let { idx ->
                if (keypadMatches.isEmpty()) null else idx.coerceIn(0, keypadMatches.lastIndex)
            }
            val validContactIds = contacts.mapNotNullTo(HashSet()) { it.contactId.takeIf { id -> id > 0L } }
            val prunedContactSelection = state.selectedContactIdsForDeletion.filterTo(HashSet()) { it in validContactIds }
            state.copy(
                allContacts = contacts,
                isLoadingContacts = false,
                filteredContacts = filteredContacts,
                selectedContactIndex = safeContactIdx,
                selectedContactIdsForDeletion = prunedContactSelection,
                isContactsSelectionMode = state.isContactsSelectionMode && contacts.isNotEmpty(),
                reorderingFavoriteKey = activeReorderKey,
                favoriteOrderBeforeReorder = if (activeReorderKey != null) state.favoriteOrderBeforeReorder else null,
                keypadMatches = keypadMatches,
                selectedKeypadMatchIndex = safeKeypadIdx,
            )
        }
    }

    fun setRecentCallsInternal(recents: List<RecentCall>) {
        _uiState.update { state ->
            val filtered = T9Matcher.filterRecentsByText(recents, state.recentFilterQuery)
            val safeIdx = clampIndex(state.selectedRecentIndex, filtered.size)
            val validIds = recents.mapTo(HashSet()) { it.id }
            val prunedSelection = state.selectedRecentIdsForDeletion.filterTo(HashSet()) { it in validIds }
            state.copy(
                recentCalls = recents,
                filteredRecentCalls = filtered,
                isLoadingRecents = false,
                selectedRecentIndex = safeIdx,
                selectedRecentIdsForDeletion = prunedSelection,
                isRecentsSelectionMode = state.isRecentsSelectionMode && recents.isNotEmpty(),
            )
        }
    }

    fun setInitialDialNumber(rawNumber: String) {
        val cleaned = T9Matcher.normalizePhoneNumber(rawNumber)
        if (cleaned.isEmpty()) return
        commitPendingMultiTap()
        commitRecentPendingMultiTap()
        _uiState.update { state ->
            val matches = T9Matcher.filterAndRank(state.allContacts, cleaned)
            state.copy(
                activeTab = DialerTab.KEYPAD,
                dialedNumber = cleaned,
                keypadMatches = matches,
                selectedKeypadMatchIndex = null,
                isNewContactButtonFocused = false,
                isContactsSelectionMode = false,
                selectedContactIdsForDeletion = emptySet(),
                isDeletingContacts = false,
                isRecentsSelectionMode = false,
                selectedRecentIdsForDeletion = emptySet(),
                isDeletingRecents = false,
            )
        }
    }

    fun selectTab(tab: DialerTab) {
        commitPendingMultiTap()
        commitRecentPendingMultiTap()
        if (_uiState.value.isReorderingFavorite) {
            cancelReorderFavorite()
        }
        if (pendingWriteAction == PendingWriteAction.DELETE_RECENT_CALLS ||
            pendingWriteAction == PendingWriteAction.DELETE_CONTACTS_BATCH
        ) {
            pendingWriteAction = null
        }
        _uiState.update { state ->
            if (state.activeTab == tab &&
                state.activeContactDialog == null &&
                state.contactsOptionsMenu == null &&
                !state.isContactsSelectionMode &&
                !state.isRecentsSelectionMode
            ) {
                return@update state
            }
            state.copy(
                activeTab = tab,
                activeContactDialog = null,
                contactsOptionsMenu = null,
                selectedDialogAction = ContactDialogAction.EDIT,
                isNewContactButtonFocused = false,
                isContactsSelectionMode = false,
                selectedContactIdsForDeletion = emptySet(),
                isDeletingContacts = false,
                isRecentsSelectionMode = false,
                selectedRecentIdsForDeletion = emptySet(),
                isDeletingRecents = false,
                selectedContactIndex = if (tab == DialerTab.CONTACTS) 0 else clampIndex(state.selectedContactIndex, state.filteredContacts.size),
                selectedRecentIndex = if (tab == DialerTab.RECENTS) 0 else clampIndex(state.selectedRecentIndex, state.filteredRecentCalls.size),
            )
        }
        if (tab == DialerTab.RECENTS && _uiState.value.hasCallLogPermission) {
            refreshRecentCalls()
        }
    }

    private fun moveTabLeft() {
        val tabs = DialerTab.entries
        val curIdx = tabs.indexOf(_uiState.value.activeTab)
        if (curIdx > 0) {
            selectTab(tabs[curIdx - 1])
        }
    }

    private fun moveTabRight() {
        val tabs = DialerTab.entries
        val curIdx = tabs.indexOf(_uiState.value.activeTab)
        if (curIdx < tabs.lastIndex) {
            selectTab(tabs[curIdx + 1])
        }
    }

    fun selectContactAt(index: Int) {
        commitPendingMultiTap()
        _uiState.update { state ->
            if (state.filteredContacts.isEmpty()) return@update state
            state.copy(selectedContactIndex = index.coerceIn(0, state.filteredContacts.lastIndex))
        }
    }

    fun openContactMenuAt(index: Int) {
        commitPendingMultiTap()
        val state = _uiState.value
        if (state.isReorderingFavorite) return
        val match = state.filteredContacts.getOrNull(index) ?: return
        _uiState.update {
            it.copy(
                selectedContactIndex = index.coerceIn(0, it.filteredContacts.lastIndex),
                activeContactDialog = match.contact,
                selectedDialogAction = ContactDialogAction.EDIT,
            )
        }
    }

    fun onContactsSearchBarTapped() {
        showStatusBanner(
            resId = R.string.contacts_search_keypad_hint,
            fallback = "Usa i tasti fisici 2-9 per cercare",
        )
    }

    // --- Contacts Options Menu & Multi-Language Selection ---

    fun openContactsOptionsMenu() {
        commitPendingMultiTap()
        commitRecentPendingMultiTap()
        val state = _uiState.value
        if (state.isReorderingFavorite || state.isContactsSelectionMode || state.isRecentsSelectionMode) return
        val activeLangIdx = AppLanguage.orderedOptions.indexOf(state.selectedLanguage).coerceAtLeast(0)
        _uiState.update {
            it.copy(
                activeContactDialog = null,
                contactsOptionsMenu = ContactsOptionsMenuState(
                    page = OptionsMenuPage.MAIN,
                    selectedAction = ContactsOptionsAction.REFRESH,
                    focusedLanguageIndex = activeLangIdx,
                ),
            )
        }
    }

    fun dismissContactsOptionsMenu() {
        _uiState.update { it.copy(contactsOptionsMenu = null) }
    }

    fun openLanguagePicker() {
        val state = _uiState.value
        val activeLangIdx = AppLanguage.orderedOptions.indexOf(state.selectedLanguage).coerceAtLeast(0)
        _uiState.update {
            it.copy(
                contactsOptionsMenu = ContactsOptionsMenuState(
                    page = OptionsMenuPage.LANGUAGE_PICKER,
                    selectedAction = ContactsOptionsAction.LANGUAGE,
                    focusedLanguageIndex = activeLangIdx,
                )
            )
        }
    }

    fun backFromLanguagePicker() {
        _uiState.update { state ->
            val menu = state.contactsOptionsMenu ?: return@update state
            state.copy(
                contactsOptionsMenu = menu.copy(
                    page = OptionsMenuPage.MAIN,
                    selectedAction = ContactsOptionsAction.LANGUAGE,
                )
            )
        }
    }

    fun executeOptionsAction(action: ContactsOptionsAction) {
        val state = _uiState.value
        when (action) {
            ContactsOptionsAction.REFRESH -> {
                dismissContactsOptionsMenu()
                if (state.activeTab == DialerTab.RECENTS) {
                    if (state.hasCallLogPermission) {
                        refreshRecentCalls()
                        showStatusBanner(
                            resId = R.string.status_recents_refreshed,
                            fallback = "Chiamate recenti aggiornate",
                        )
                    } else {
                        _events.tryEmit(DialerEvent.RequestAllPermissions)
                    }
                } else {
                    if (state.hasContactsPermission) {
                        refreshContacts()
                        showStatusBanner(
                            resId = R.string.status_contacts_refreshed,
                            fallback = "Contatti aggiornati",
                        )
                    } else {
                        _events.tryEmit(DialerEvent.RequestAllPermissions)
                    }
                }
            }
            ContactsOptionsAction.SELECT -> {
                dismissContactsOptionsMenu()
                if (state.activeTab == DialerTab.RECENTS) {
                    if (state.filteredRecentCalls.isNotEmpty()) {
                        enterRecentsSelectionModeFromMenu()
                    } else {
                        showStatusBanner(
                            resId = R.string.recents_empty_title,
                            fallback = "Nessuna chiamata",
                        )
                    }
                } else {
                    if (state.filteredContacts.isNotEmpty()) {
                        enterContactsSelectionModeFromMenu()
                    } else {
                        showStatusBanner(
                            resId = R.string.contacts_empty_title,
                            fallback = "Nessun contatto",
                        )
                    }
                }
            }
            ContactsOptionsAction.LANGUAGE -> {
                openLanguagePicker()
            }
            ContactsOptionsAction.CLOSE -> {
                dismissContactsOptionsMenu()
            }
        }
    }

    fun selectAppLanguage(language: AppLanguage) {
        contactsRepository?.saveSelectedLanguage(language)
        _uiState.update {
            it.copy(
                selectedLanguage = language,
                contactsOptionsMenu = null,
            )
        }
        val effectiveName = if (language == AppLanguage.SYSTEM) {
            AppLanguageManager.resolveEffectiveLanguage(AppLanguage.SYSTEM).nativeName
        } else {
            language.nativeName
        }
        showStatusBanner(
            resId = R.string.status_language_changed,
            effectiveName,
            fallback = "Lingua: $effectiveName",
        )
    }

    // --- Favorite Contacts Custom Reordering ---

    fun startReorderFavorite(contact: Contact) {
        if (!contact.isStarred) return
        multiTapCommitJob?.cancel()
        recentMultiTapCommitJob?.cancel()

        val state = _uiState.value
        val sortedFavorites = T9Matcher.sortContactsForDisplay(
            contacts = state.allContacts,
            favoriteOrder = state.favoriteOrder,
        ).filter { it.isStarred }

        if (sortedFavorites.size < 2) {
            showStatusBanner(
                resId = R.string.status_favorites_need_two,
                fallback = "Servono almeno 2 preferiti per riordinare",
            )
            return
        }

        val targetIndex = sortedFavorites.indexOfFirst { it.favoriteOrderKey == contact.favoriteOrderKey }
            .takeIf { it >= 0 }
            ?: sortedFavorites.indexOfFirst { it.id == contact.id }.takeIf { it >= 0 }
            ?: sortedFavorites.indexOfFirst { it.contactId == contact.contactId }.takeIf { it >= 0 }
            ?: return

        val workingOrder = sortedFavorites.map { it.favoriteOrderKey }
        val targetKey = workingOrder[targetIndex]
        val filtered = T9Matcher.filterByText(
            contacts = state.allContacts,
            rawQuery = "",
            favoriteOrder = workingOrder,
        )

        _uiState.update { s ->
            s.copy(
                activeTab = DialerTab.CONTACTS,
                activeContactDialog = null,
                selectedDialogAction = ContactDialogAction.EDIT,
                contactSearchCommitted = "",
                pendingMultiTapKey = null,
                pendingMultiTapIndex = 0,
                pendingMultiTapCandidates = emptyList(),
                isContactsSelectionMode = false,
                selectedContactIdsForDeletion = emptySet(),
                isDeletingContacts = false,
                isRecentsSelectionMode = false,
                selectedRecentIdsForDeletion = emptySet(),
                favoriteOrderBeforeReorder = s.favoriteOrder,
                favoriteOrder = workingOrder,
                reorderingFavoriteKey = targetKey,
                filteredContacts = filtered,
                selectedContactIndex = targetIndex,
            )
        }
    }

    fun moveReorderingFavoriteUp() {
        val state = _uiState.value
        val key = state.reorderingFavoriteKey ?: return
        val favorites = state.filteredContacts.filter { it.contact.isStarred }
        val currentIdx = favorites.indexOfFirst { it.contact.favoriteOrderKey == key }
        if (currentIdx > 0) {
            moveReorderingFavoriteTo(currentIdx - 1)
        }
    }

    fun moveReorderingFavoriteDown() {
        val state = _uiState.value
        val key = state.reorderingFavoriteKey ?: return
        val favorites = state.filteredContacts.filter { it.contact.isStarred }
        val currentIdx = favorites.indexOfFirst { it.contact.favoriteOrderKey == key }
        if (currentIdx in 0 until favorites.lastIndex) {
            moveReorderingFavoriteTo(currentIdx + 1)
        }
    }

    fun moveReorderingFavoriteTo(targetIndex: Int) {
        _uiState.update { state ->
            val key = state.reorderingFavoriteKey ?: return@update state
            val favorites = state.filteredContacts.filter { it.contact.isStarred }
            if (favorites.size < 2) return@update state

            val currentIdx = favorites.indexOfFirst { it.contact.favoriteOrderKey == key }
            if (currentIdx < 0) return@update state

            val clampedTarget = targetIndex.coerceIn(0, favorites.lastIndex)
            if (clampedTarget == currentIdx) return@update state

            val mutableKeys = favorites.map { it.contact.favoriteOrderKey }.toMutableList()
            val moved = mutableKeys.removeAt(currentIdx)
            mutableKeys.add(clampedTarget, moved)

            val filtered = T9Matcher.filterByText(
                contacts = state.allContacts,
                rawQuery = "",
                favoriteOrder = mutableKeys,
            )
            state.copy(
                favoriteOrder = mutableKeys,
                filteredContacts = filtered,
                selectedContactIndex = clampedTarget,
            )
        }
    }

    fun confirmReorderFavorite() {
        val state = _uiState.value
        val key = state.reorderingFavoriteKey ?: return
        val finalOrder = state.favoriteOrder
        contactsRepository?.saveFavoriteOrder(finalOrder)
        val finalIdx = state.filteredContacts.indexOfFirst {
            it.contact.isStarred && it.contact.favoriteOrderKey == key
        }.takeIf { it >= 0 } ?: clampIndex(state.selectedContactIndex, state.filteredContacts.size)

        _uiState.update { s ->
            s.copy(
                reorderingFavoriteKey = null,
                favoriteOrderBeforeReorder = null,
                selectedContactIndex = finalIdx,
            )
        }
        showStatusBanner(
            resId = R.string.status_favorites_order_saved,
            fallback = "Ordine preferiti salvato",
        )
    }

    fun cancelReorderFavorite() {
        val state = _uiState.value
        val key = state.reorderingFavoriteKey ?: return
        val restoredOrder = state.favoriteOrderBeforeReorder ?: emptyList()
        val filtered = T9Matcher.filterByText(
            contacts = state.allContacts,
            rawQuery = "",
            favoriteOrder = restoredOrder,
        )
        val restoredIdx = filtered.indexOfFirst {
            it.contact.isStarred && it.contact.favoriteOrderKey == key
        }.takeIf { it >= 0 } ?: clampIndex(state.selectedContactIndex, filtered.size)

        _uiState.update { s ->
            s.copy(
                favoriteOrder = restoredOrder,
                filteredContacts = filtered,
                selectedContactIndex = restoredIdx,
                reorderingFavoriteKey = null,
                favoriteOrderBeforeReorder = null,
            )
        }
    }

    fun selectRecentAt(index: Int) {
        commitRecentPendingMultiTap()
        _uiState.update { state ->
            if (state.filteredRecentCalls.isEmpty()) return@update state
            state.copy(selectedRecentIndex = index.coerceIn(0, state.filteredRecentCalls.lastIndex))
        }
    }

    fun openRecentMenuAt(index: Int) {
        commitRecentPendingMultiTap()
        val state = _uiState.value
        val recent = state.filteredRecentCalls.getOrNull(index) ?: return
        val clamped = index.coerceIn(0, state.filteredRecentCalls.lastIndex)
        if (recent.phoneNumber.isBlank()) {
            _uiState.update { it.copy(selectedRecentIndex = clamped) }
            return
        }
        val resolved = resolveRecentContact(recent)
        _uiState.update {
            it.copy(
                selectedRecentIndex = clamped,
                activeContactDialog = resolved,
                selectedDialogAction = ContactDialogAction.EDIT,
            )
        }
    }

    // --- Contacts Multi-Selection & Batch Deletion ---

    fun enterContactsSelectionMode(index: Int) {
        commitPendingMultiTap()
        _uiState.update { state ->
            if (state.isReorderingFavorite) return@update state
            val match = state.filteredContacts.getOrNull(index) ?: return@update state
            val clamped = index.coerceIn(0, state.filteredContacts.lastIndex)
            val updatedSelection = if (match.contact.contactId > 0L) {
                state.selectedContactIdsForDeletion + match.contact.contactId
            } else {
                state.selectedContactIdsForDeletion
            }
            state.copy(
                activeContactDialog = null,
                contactsOptionsMenu = null,
                selectedContactIndex = clamped,
                isContactsSelectionMode = true,
                selectedContactIdsForDeletion = updatedSelection,
                isDeletingContacts = false,
            )
        }
    }

    fun enterContactsSelectionModeFromMenu() {
        commitPendingMultiTap()
        _uiState.update { state ->
            if (state.isReorderingFavorite || state.filteredContacts.isEmpty()) return@update state
            state.copy(
                activeContactDialog = null,
                contactsOptionsMenu = null,
                isContactsSelectionMode = true,
                selectedContactIdsForDeletion = emptySet(),
                isDeletingContacts = false,
            )
        }
    }

    fun toggleContactSelectionAt(index: Int) {
        commitPendingMultiTap()
        _uiState.update { state ->
            if (!state.isContactsSelectionMode) return@update state
            val match = state.filteredContacts.getOrNull(index) ?: return@update state
            val clamped = index.coerceIn(0, state.filteredContacts.lastIndex)
            val contactId = match.contact.contactId
            val updated = if (contactId <= 0L) {
                state.selectedContactIdsForDeletion
            } else if (contactId in state.selectedContactIdsForDeletion) {
                state.selectedContactIdsForDeletion - contactId
            } else {
                state.selectedContactIdsForDeletion + contactId
            }
            state.copy(
                selectedContactIndex = clamped,
                selectedContactIdsForDeletion = updated,
            )
        }
    }

    fun toggleSelectAllContacts() {
        _uiState.update { state ->
            if (!state.isContactsSelectionMode) return@update state
            val visibleIds = state.filteredContacts.mapNotNullTo(HashSet()) {
                it.contact.contactId.takeIf { id -> id > 0L }
            }
            if (visibleIds.isEmpty()) return@update state
            val allSelected = visibleIds.all { it in state.selectedContactIdsForDeletion }
            state.copy(
                selectedContactIdsForDeletion = if (allSelected) emptySet() else visibleIds,
            )
        }
    }

    fun exitContactsSelectionMode() {
        if (pendingWriteAction == PendingWriteAction.DELETE_CONTACTS_BATCH) {
            pendingWriteAction = null
        }
        _uiState.update { state ->
            if (!state.isContactsSelectionMode && state.selectedContactIdsForDeletion.isEmpty()) {
                return@update state
            }
            state.copy(
                isContactsSelectionMode = false,
                selectedContactIdsForDeletion = emptySet(),
                isDeletingContacts = false,
            )
        }
    }

    fun deleteSelectedContacts() {
        val state = _uiState.value
        if (!state.isContactsSelectionMode || state.isDeletingContacts) return

        val idsToDelete = state.selectedContactIdsForDeletion
        if (idsToDelete.isEmpty()) {
            showStatusBanner(
                resId = R.string.status_contacts_select_one,
                fallback = "Seleziona almeno un contatto",
            )
            return
        }

        if (!state.hasWriteContactsPermission) {
            pendingWriteAction = PendingWriteAction.DELETE_CONTACTS_BATCH
            _events.tryEmit(DialerEvent.RequestWriteContactsPermission)
            return
        }

        val repo = contactsRepository
        if (repo == null) {
            val remaining = state.allContacts.filterNot { it.contactId in idsToDelete }
            val deletedCount = idsToDelete.count { id -> state.allContacts.any { it.contactId == id } }
            exitContactsSelectionMode()
            setContactsInternal(remaining)
            if (deletedCount == 1) {
                showStatusBanner(
                    resId = R.string.status_contacts_deleted_one,
                    fallback = "1 contatto eliminato",
                )
            } else {
                showStatusBanner(
                    resId = R.string.status_contacts_deleted_many,
                    deletedCount,
                    fallback = "$deletedCount contatti eliminati",
                )
            }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isDeletingContacts = true) }
            when (val result = repo.deleteContacts(idsToDelete)) {
                is DeleteContactsResult.Deleted -> {
                    exitContactsSelectionMode()
                    refreshAllData()
                    if (result.count == 1) {
                        showStatusBanner(
                            resId = R.string.status_contacts_deleted_one,
                            fallback = "1 contatto eliminato",
                        )
                    } else {
                        showStatusBanner(
                            resId = R.string.status_contacts_deleted_many,
                            result.count,
                            fallback = "${result.count} contatti eliminati",
                        )
                    }
                }
                DeleteContactsResult.PermissionDenied -> {
                    _uiState.update { it.copy(isDeletingContacts = false) }
                    pendingWriteAction = PendingWriteAction.DELETE_CONTACTS_BATCH
                    _events.tryEmit(DialerEvent.RequestWriteContactsPermission)
                }
                DeleteContactsResult.Failed -> {
                    _uiState.update { it.copy(isDeletingContacts = false) }
                    showStatusBanner(
                        resId = R.string.status_contacts_delete_error,
                        fallback = "Impossibile eliminare i contatti",
                    )
                }
            }
        }
    }

    // --- Recents Multi-Selection & Batch Deletion ---

    fun enterRecentsSelectionMode(index: Int) {
        commitRecentPendingMultiTap()
        _uiState.update { state ->
            val recent = state.filteredRecentCalls.getOrNull(index) ?: return@update state
            val clamped = index.coerceIn(0, state.filteredRecentCalls.lastIndex)
            state.copy(
                activeContactDialog = null,
                contactsOptionsMenu = null,
                selectedRecentIndex = clamped,
                isRecentsSelectionMode = true,
                selectedRecentIdsForDeletion = state.selectedRecentIdsForDeletion + recent.id,
                isDeletingRecents = false,
            )
        }
    }

    fun enterRecentsSelectionModeFromMenu() {
        commitRecentPendingMultiTap()
        _uiState.update { state ->
            if (state.filteredRecentCalls.isEmpty()) return@update state
            state.copy(
                activeContactDialog = null,
                contactsOptionsMenu = null,
                isRecentsSelectionMode = true,
                selectedRecentIdsForDeletion = emptySet(),
                isDeletingRecents = false,
            )
        }
    }

    fun toggleRecentSelectionAt(index: Int) {
        commitRecentPendingMultiTap()
        _uiState.update { state ->
            if (!state.isRecentsSelectionMode) return@update state
            val recent = state.filteredRecentCalls.getOrNull(index) ?: return@update state
            val clamped = index.coerceIn(0, state.filteredRecentCalls.lastIndex)
            val updated = if (recent.id in state.selectedRecentIdsForDeletion) {
                state.selectedRecentIdsForDeletion - recent.id
            } else {
                state.selectedRecentIdsForDeletion + recent.id
            }
            state.copy(
                selectedRecentIndex = clamped,
                selectedRecentIdsForDeletion = updated,
            )
        }
    }

    fun toggleSelectAllRecents() {
        _uiState.update { state ->
            if (!state.isRecentsSelectionMode) return@update state
            val visibleIds = state.filteredRecentCalls.mapTo(HashSet()) { it.id }
            if (visibleIds.isEmpty()) return@update state
            val allSelected = visibleIds.all { it in state.selectedRecentIdsForDeletion }
            state.copy(
                selectedRecentIdsForDeletion = if (allSelected) emptySet() else visibleIds,
            )
        }
    }

    fun exitRecentsSelectionMode() {
        if (pendingWriteAction == PendingWriteAction.DELETE_RECENT_CALLS) {
            pendingWriteAction = null
        }
        _uiState.update { state ->
            if (!state.isRecentsSelectionMode && state.selectedRecentIdsForDeletion.isEmpty()) {
                return@update state
            }
            state.copy(
                isRecentsSelectionMode = false,
                selectedRecentIdsForDeletion = emptySet(),
                isDeletingRecents = false,
            )
        }
    }

    fun deleteSelectedRecents() {
        val state = _uiState.value
        if (!state.isRecentsSelectionMode || state.isDeletingRecents) return

        val idsToDelete = state.selectedRecentIdsForDeletion
        if (idsToDelete.isEmpty()) {
            showStatusBanner(
                resId = R.string.status_recents_select_one,
                fallback = "Seleziona almeno una chiamata",
            )
            return
        }

        if (!state.hasWriteCallLogPermission) {
            pendingWriteAction = PendingWriteAction.DELETE_RECENT_CALLS
            _events.tryEmit(DialerEvent.RequestWriteCallLogPermission)
            return
        }

        val repo = contactsRepository
        if (repo == null) {
            // Unit-test / no-repo path
            val remaining = state.recentCalls.filterNot { it.id in idsToDelete }
            val deletedCount = state.recentCalls.size - remaining.size
            exitRecentsSelectionMode()
            setRecentCallsInternal(remaining)
            if (deletedCount == 1) {
                showStatusBanner(
                    resId = R.string.status_recents_deleted_one,
                    fallback = "1 chiamata eliminata",
                )
            } else {
                showStatusBanner(
                    resId = R.string.status_recents_deleted_many,
                    deletedCount,
                    fallback = "$deletedCount chiamate eliminate",
                )
            }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isDeletingRecents = true) }
            when (val result = repo.deleteRecentCalls(idsToDelete)) {
                is DeleteRecentsResult.Deleted -> {
                    exitRecentsSelectionMode()
                    refreshRecentCalls()
                    if (result.count == 1) {
                        showStatusBanner(
                            resId = R.string.status_recents_deleted_one,
                            fallback = "1 chiamata eliminata",
                        )
                    } else {
                        showStatusBanner(
                            resId = R.string.status_recents_deleted_many,
                            result.count,
                            fallback = "${result.count} chiamate eliminate",
                        )
                    }
                }
                DeleteRecentsResult.PermissionDenied -> {
                    _uiState.update { it.copy(isDeletingRecents = false) }
                    pendingWriteAction = PendingWriteAction.DELETE_RECENT_CALLS
                    _events.tryEmit(DialerEvent.RequestWriteCallLogPermission)
                }
                DeleteRecentsResult.Failed -> {
                    _uiState.update { it.copy(isDeletingRecents = false) }
                    showStatusBanner(
                        resId = R.string.status_recents_delete_error,
                        fallback = "Impossibile eliminare le chiamate",
                    )
                }
            }
        }
    }

    fun selectKeypadMatchAt(index: Int?) {
        _uiState.update { state ->
            val clamped = index?.let {
                if (state.keypadMatches.isEmpty()) null else it.coerceIn(0, state.keypadMatches.lastIndex)
            }
            state.copy(
                selectedKeypadMatchIndex = clamped,
                isNewContactButtonFocused = false,
            )
        }
    }

    // --- New Contact (Google Account default) ---

    fun openNewContactFromDialer() {
        val num = _uiState.value.dialedNumber.trim()
        if (num.isBlank()) return
        openNewContactDraft(num)
    }

    fun openNewContactDraft(phoneNumber: String) {
        draftMultiTapCommitJob?.cancel()
        _uiState.update { state ->
            state.copy(
                activeContactDialog = null,
                isNewContactButtonFocused = false,
                newContactDraft = NewContactDraft(
                    phoneNumber = phoneNumber.trim(),
                    selectedTarget = defaultSaveTarget(state),
                ),
            )
        }
    }

    fun dismissNewContactDraft() {
        draftMultiTapCommitJob?.cancel()
        if (pendingWriteAction == PendingWriteAction.SAVE_NEW_CONTACT) {
            pendingWriteAction = null
        }
        _uiState.update { it.copy(newContactDraft = null) }
    }

    fun selectNewContactField(field: NewContactField) {
        commitDraftPendingMultiTap()
        _uiState.update { state ->
            val draft = state.newContactDraft ?: return@update state
            state.copy(
                newContactDraft = draft.copy(
                    activeField = field,
                    focusedButtonIndex = if (field == NewContactField.ACTIONS) 0 else draft.focusedButtonIndex,
                )
            )
        }
    }

    fun clearNewContactField(field: NewContactField) {
        draftMultiTapCommitJob?.cancel()
        _uiState.update { state ->
            val draft = state.newContactDraft ?: return@update state
            val updated = when (field) {
                NewContactField.FIRST_NAME -> draft.copy(
                    firstNameCommitted = "",
                    pendingKey = null,
                    pendingIndex = 0,
                    pendingCandidates = emptyList(),
                )
                NewContactField.LAST_NAME -> draft.copy(
                    lastNameCommitted = "",
                    pendingKey = null,
                    pendingIndex = 0,
                    pendingCandidates = emptyList(),
                )
                NewContactField.SAVE_ACCOUNT,
                NewContactField.FAVORITE,
                NewContactField.ACTIONS -> draft
            }
            state.copy(newContactDraft = updated)
        }
    }

    fun cycleNewContactSaveTarget(delta: Int = 1) {
        commitDraftPendingMultiTap()
        _uiState.update { state ->
            val draft = state.newContactDraft ?: return@update state
            val targets = state.availableSaveTargets
            if (targets.size <= 1) {
                return@update state.copy(
                    newContactDraft = draft.copy(activeField = NewContactField.SAVE_ACCOUNT)
                )
            }
            val currentIdx = targets.indexOfFirst { it.id == draft.selectedTarget.id }.coerceAtLeast(0)
            val nextIdx = ((currentIdx + delta) % targets.size + targets.size) % targets.size
            state.copy(
                newContactDraft = draft.copy(
                    selectedTarget = targets[nextIdx],
                    activeField = NewContactField.SAVE_ACCOUNT,
                )
            )
        }
    }

    fun toggleNewContactFavorite() {
        commitDraftPendingMultiTap()
        _uiState.update { state ->
            val draft = state.newContactDraft ?: return@update state
            state.copy(
                newContactDraft = draft.copy(
                    isStarred = !draft.isStarred,
                    activeField = NewContactField.FAVORITE,
                )
            )
        }
    }

    fun pickNewContactCandidate(candidateIndex: Int) {
        draftMultiTapCommitJob?.cancel()
        _uiState.update { state ->
            val draft = state.newContactDraft ?: return@update state
            val chosen = draft.pendingCandidates.getOrNull(candidateIndex) ?: return@update state
            val updated = when (draft.activeField) {
                NewContactField.FIRST_NAME -> draft.copy(
                    firstNameCommitted = (draft.firstNameCommitted + chosen).take(MAX_CONTACT_NAME_LENGTH),
                    pendingKey = null,
                    pendingIndex = 0,
                    pendingCandidates = emptyList(),
                )
                NewContactField.LAST_NAME -> draft.copy(
                    lastNameCommitted = (draft.lastNameCommitted + chosen).take(MAX_CONTACT_NAME_LENGTH),
                    pendingKey = null,
                    pendingIndex = 0,
                    pendingCandidates = emptyList(),
                )
                else -> draft
            }
            state.copy(newContactDraft = updated)
        }
    }

    fun commitDraftPendingMultiTap() {
        draftMultiTapCommitJob?.cancel()
        draftMultiTapCommitJob = null
        _uiState.update { state ->
            val draft = state.newContactDraft ?: return@update state
            val pending = draft.pendingChar ?: return@update state
            val updated = when (draft.activeField) {
                NewContactField.FIRST_NAME -> draft.copy(
                    firstNameCommitted = (draft.firstNameCommitted + pending).take(MAX_CONTACT_NAME_LENGTH),
                    pendingKey = null,
                    pendingIndex = 0,
                    pendingCandidates = emptyList(),
                )
                NewContactField.LAST_NAME -> draft.copy(
                    lastNameCommitted = (draft.lastNameCommitted + pending).take(MAX_CONTACT_NAME_LENGTH),
                    pendingKey = null,
                    pendingIndex = 0,
                    pendingCandidates = emptyList(),
                )
                else -> draft.copy(
                    pendingKey = null,
                    pendingIndex = 0,
                    pendingCandidates = emptyList(),
                )
            }
            state.copy(newContactDraft = updated)
        }
    }

    private fun handleDraftMultiTapKey(key: Char) {
        val rawCandidates = T9Matcher.multiTapCandidatesFor(key) ?: return
        draftMultiTapCommitJob?.cancel()

        _uiState.update { state ->
            val draft = state.newContactDraft ?: return@update state
            val isFirst = draft.activeField == NewContactField.FIRST_NAME
            val isLast = draft.activeField == NewContactField.LAST_NAME
            if (!isFirst && !isLast) return@update state

            val currentCommitted = if (isFirst) draft.firstNameCommitted else draft.lastNameCommitted
            val isSameKey = draft.pendingKey == key && draft.pendingCandidates.isNotEmpty()
            val newCommitted: String
            val newIndex: Int
            val candidates: List<Char>

            if (isSameKey) {
                newCommitted = currentCommitted
                newIndex = (draft.pendingIndex + 1) % draft.pendingCandidates.size
                candidates = draft.pendingCandidates
            } else {
                val prevPending = draft.pendingChar
                val base = if (prevPending != null) {
                    (currentCommitted + prevPending).take(MAX_CONTACT_NAME_LENGTH)
                } else {
                    currentCommitted
                }
                if (base.length >= MAX_CONTACT_NAME_LENGTH) {
                    val cleared = if (isFirst) {
                        draft.copy(firstNameCommitted = base, pendingKey = null, pendingIndex = 0, pendingCandidates = emptyList())
                    } else {
                        draft.copy(lastNameCommitted = base, pendingKey = null, pendingIndex = 0, pendingCandidates = emptyList())
                    }
                    return@update state.copy(newContactDraft = cleared)
                }
                newCommitted = base
                newIndex = 0
                val shouldCapitalize = newCommitted.isEmpty() || newCommitted.endsWith(' ')
                candidates = if (shouldCapitalize) {
                    rawCandidates.map { if (it.isLetter()) it.uppercaseChar() else it }
                } else {
                    rawCandidates
                }
            }

            val updated = if (isFirst) {
                draft.copy(
                    firstNameCommitted = newCommitted,
                    pendingKey = key,
                    pendingIndex = newIndex,
                    pendingCandidates = candidates,
                )
            } else {
                draft.copy(
                    lastNameCommitted = newCommitted,
                    pendingKey = key,
                    pendingIndex = newIndex,
                    pendingCandidates = candidates,
                )
            }
            state.copy(newContactDraft = updated)
        }

        draftMultiTapCommitJob = viewModelScope.launch {
            delay(MULTI_TAP_TIMEOUT_MS)
            commitDraftPendingMultiTap()
        }
    }

    private fun handleDraftBackspace() {
        draftMultiTapCommitJob?.cancel()
        _uiState.update { state ->
            val draft = state.newContactDraft ?: return@update state
            val updatedDraft = when (draft.activeField) {
                NewContactField.FIRST_NAME -> when {
                    draft.pendingKey != null -> draft.copy(
                        pendingKey = null,
                        pendingIndex = 0,
                        pendingCandidates = emptyList(),
                    )
                    draft.firstNameCommitted.isNotEmpty() -> draft.copy(
                        firstNameCommitted = draft.firstNameCommitted.dropLast(1),
                    )
                    else -> return@update state
                }
                NewContactField.LAST_NAME -> when {
                    draft.pendingKey != null -> draft.copy(
                        pendingKey = null,
                        pendingIndex = 0,
                        pendingCandidates = emptyList(),
                    )
                    draft.lastNameCommitted.isNotEmpty() -> draft.copy(
                        lastNameCommitted = draft.lastNameCommitted.dropLast(1),
                    )
                    else -> return@update state
                }
                NewContactField.SAVE_ACCOUNT,
                NewContactField.FAVORITE,
                NewContactField.ACTIONS -> return@update state
            }
            state.copy(newContactDraft = updatedDraft)
        }
    }

    fun saveNewContact() {
        commitDraftPendingMultiTap()
        val draft = _uiState.value.newContactDraft ?: return
        if (draft.isSaving) return

        val first = draft.firstNameCommitted.trim()
        val last = draft.lastNameCommitted.trim()
        val finalName = listOf(first, last).filter { it.isNotEmpty() }.joinToString(" ")
        if (finalName.isEmpty()) {
            showStatusBanner(
                resId = R.string.status_enter_contact_name,
                fallback = "Inserisci il nome del contatto",
            )
            selectNewContactField(NewContactField.FIRST_NAME)
            return
        }

        if (!_uiState.value.hasWriteContactsPermission) {
            pendingWriteAction = PendingWriteAction.SAVE_NEW_CONTACT
            _events.tryEmit(DialerEvent.RequestWriteContactsPermission)
            return
        }

        val repo = contactsRepository
        if (repo == null) {
            // Unit-test / no-repo path
            val synthetic = Contact(
                id = "saved_${System.currentTimeMillis()}",
                contactId = System.currentTimeMillis(),
                displayName = finalName,
                phoneNumber = draft.phoneNumber,
                normalizedNumber = T9Matcher.normalizePhoneNumber(draft.phoneNumber),
                phoneType = PhoneType.MOBILE,
                initials = T9Matcher.computeInitials(finalName),
                isStarred = draft.isStarred,
            )
            setContactsInternal(
                (_uiState.value.allContacts + synthetic)
                    .sortedWith(compareByDescending<Contact> { it.isStarred }.thenBy { it.displayName.lowercase() })
            )
            dismissNewContactDraft()
            when {
                draft.selectedTarget.isGoogle && !draft.selectedTarget.accountName.isNullOrBlank() ->
                    showStatusBanner(
                        resId = R.string.status_contact_saved_google,
                        draft.selectedTarget.accountName,
                        fallback = "Salvato su Google (${draft.selectedTarget.accountName})",
                    )
                draft.selectedTarget.accountType != null ->
                    showStatusBanner(
                        resId = R.string.status_contact_saved_account,
                        draft.selectedTarget.label,
                        fallback = "Salvato in ${draft.selectedTarget.label}",
                    )
                else ->
                    showStatusBanner(
                        resId = R.string.status_contact_saved_local,
                        fallback = "Contatto salvato sul dispositivo",
                    )
            }
            return
        }

        viewModelScope.launch {
            _uiState.update { state ->
                state.copy(newContactDraft = state.newContactDraft?.copy(isSaving = true))
            }
            val result = repo.saveContactToGoogle(
                displayName = finalName,
                phoneNumber = draft.phoneNumber,
                firstName = first,
                lastName = last,
                isStarred = draft.isStarred,
                saveTarget = draft.selectedTarget,
            )
            when (result) {
                is SaveContactResult.SavedToGoogle -> {
                    dismissNewContactDraft()
                    refreshAllData()
                    showStatusBanner(
                        resId = R.string.status_contact_saved_google,
                        result.accountName,
                        fallback = "Salvato su Google (${result.accountName})",
                    )
                }
                is SaveContactResult.SavedToAccount -> {
                    dismissNewContactDraft()
                    refreshAllData()
                    showStatusBanner(
                        resId = R.string.status_contact_saved_account,
                        result.accountLabel,
                        fallback = "Salvato in ${result.accountLabel}",
                    )
                }
                SaveContactResult.SavedToDevice -> {
                    dismissNewContactDraft()
                    refreshAllData()
                    showStatusBanner(
                        resId = R.string.status_contact_saved_local,
                        fallback = "Contatto salvato sul dispositivo",
                    )
                }
                SaveContactResult.PermissionDenied -> {
                    _uiState.update { state ->
                        state.copy(newContactDraft = state.newContactDraft?.copy(isSaving = false))
                    }
                    pendingWriteAction = PendingWriteAction.SAVE_NEW_CONTACT
                    _events.tryEmit(DialerEvent.RequestWriteContactsPermission)
                }
                else -> {
                    _uiState.update { state ->
                        state.copy(newContactDraft = state.newContactDraft?.copy(isSaving = false))
                    }
                    showStatusBanner(
                        resId = R.string.status_contact_save_error,
                        fallback = "Impossibile salvare il contatto",
                    )
                }
            }
        }
    }

    // --- Edit Contact Form (Nome, Cognome, Numero) ---

    fun openEditContact(contact: Contact) {
        editMultiTapCommitJob?.cancel()
        val isExisting = contact.contactId > 0L
        val split = if (isExisting) {
            ContactsRepository.splitDisplayName(contact.displayName)
        } else {
            "" to ""
        }
        val repo = contactsRepository

        _uiState.update { state ->
            state.copy(
                activeContactDialog = null,
                selectedDialogAction = ContactDialogAction.EDIT,
                contactEditDraft = ContactEditDraft(
                    contactId = contact.contactId,
                    firstNameCommitted = split.first,
                    lastNameCommitted = split.second,
                    phoneNumber = contact.phoneNumber,
                    selectedTarget = defaultSaveTarget(state),
                    isStarred = contact.isStarred,
                    activeField = EditContactField.FIRST_NAME,
                    isLoading = repo != null && isExisting,
                ),
            )
        }

        if (repo != null && isExisting) {
            viewModelScope.launch {
                val details = repo.loadContactDetails(contact)
                _uiState.update { state ->
                    val current = state.contactEditDraft ?: return@update state
                    if (current.contactId != contact.contactId) return@update state
                    state.copy(
                        contactEditDraft = current.copy(
                            rawContactId = details.rawContactId,
                            nameDataId = details.nameDataId,
                            phoneDataId = details.phoneDataId,
                            firstNameCommitted = details.firstName,
                            lastNameCommitted = details.lastName,
                            phoneNumber = details.phoneNumber,
                            isStarred = details.isStarred,
                            isLoading = false,
                        )
                    )
                }
            }
        }
    }

    fun dismissContactEdit() {
        editMultiTapCommitJob?.cancel()
        if (pendingWriteAction == PendingWriteAction.SAVE_EDITED_CONTACT) {
            pendingWriteAction = null
        }
        _uiState.update { it.copy(contactEditDraft = null) }
    }

    fun selectEditField(field: EditContactField) {
        commitEditPendingMultiTap()
        _uiState.update { state ->
            val draft = state.contactEditDraft ?: return@update state
            state.copy(
                contactEditDraft = draft.copy(
                    activeField = field,
                    focusedButtonIndex = if (field == EditContactField.ACTIONS) 0 else draft.focusedButtonIndex,
                )
            )
        }
    }

    fun cycleEditContactSaveTarget(delta: Int = 1) {
        commitEditPendingMultiTap()
        _uiState.update { state ->
            val draft = state.contactEditDraft ?: return@update state
            if (!draft.isNewContact) return@update state
            val targets = state.availableSaveTargets
            if (targets.size <= 1) {
                return@update state.copy(
                    contactEditDraft = draft.copy(activeField = EditContactField.SAVE_ACCOUNT)
                )
            }
            val currentIdx = targets.indexOfFirst { it.id == draft.selectedTarget.id }.coerceAtLeast(0)
            val nextIdx = ((currentIdx + delta) % targets.size + targets.size) % targets.size
            state.copy(
                contactEditDraft = draft.copy(
                    selectedTarget = targets[nextIdx],
                    activeField = EditContactField.SAVE_ACCOUNT,
                )
            )
        }
    }

    fun toggleEditContactFavorite() {
        commitEditPendingMultiTap()
        _uiState.update { state ->
            val draft = state.contactEditDraft ?: return@update state
            state.copy(
                contactEditDraft = draft.copy(
                    isStarred = !draft.isStarred,
                    activeField = EditContactField.FAVORITE,
                )
            )
        }
    }

    fun clearEditField(field: EditContactField) {
        editMultiTapCommitJob?.cancel()
        _uiState.update { state ->
            val draft = state.contactEditDraft ?: return@update state
            val updated = when (field) {
                EditContactField.FIRST_NAME -> draft.copy(
                    firstNameCommitted = "",
                    pendingKey = null,
                    pendingIndex = 0,
                    pendingCandidates = emptyList(),
                )
                EditContactField.LAST_NAME -> draft.copy(
                    lastNameCommitted = "",
                    pendingKey = null,
                    pendingIndex = 0,
                    pendingCandidates = emptyList(),
                )
                EditContactField.PHONE_NUMBER -> draft.copy(
                    phoneNumber = "",
                    pendingKey = null,
                    pendingIndex = 0,
                    pendingCandidates = emptyList(),
                )
                EditContactField.SAVE_ACCOUNT,
                EditContactField.FAVORITE,
                EditContactField.ACTIONS -> draft
            }
            state.copy(contactEditDraft = updated)
        }
    }

    fun pickEditCandidate(candidateIndex: Int) {
        editMultiTapCommitJob?.cancel()
        _uiState.update { state ->
            val draft = state.contactEditDraft ?: return@update state
            val chosen = draft.pendingCandidates.getOrNull(candidateIndex) ?: return@update state
            val updated = when (draft.activeField) {
                EditContactField.FIRST_NAME -> draft.copy(
                    firstNameCommitted = (draft.firstNameCommitted + chosen).take(MAX_CONTACT_NAME_LENGTH),
                    pendingKey = null,
                    pendingIndex = 0,
                    pendingCandidates = emptyList(),
                )
                EditContactField.LAST_NAME -> draft.copy(
                    lastNameCommitted = (draft.lastNameCommitted + chosen).take(MAX_CONTACT_NAME_LENGTH),
                    pendingKey = null,
                    pendingIndex = 0,
                    pendingCandidates = emptyList(),
                )
                else -> draft
            }
            state.copy(contactEditDraft = updated)
        }
    }

    fun commitEditPendingMultiTap() {
        editMultiTapCommitJob?.cancel()
        editMultiTapCommitJob = null
        _uiState.update { state ->
            val draft = state.contactEditDraft ?: return@update state
            val pending = draft.pendingChar ?: return@update state
            val updated = when (draft.activeField) {
                EditContactField.FIRST_NAME -> draft.copy(
                    firstNameCommitted = (draft.firstNameCommitted + pending).take(MAX_CONTACT_NAME_LENGTH),
                    pendingKey = null,
                    pendingIndex = 0,
                    pendingCandidates = emptyList(),
                )
                EditContactField.LAST_NAME -> draft.copy(
                    lastNameCommitted = (draft.lastNameCommitted + pending).take(MAX_CONTACT_NAME_LENGTH),
                    pendingKey = null,
                    pendingIndex = 0,
                    pendingCandidates = emptyList(),
                )
                else -> draft.copy(
                    pendingKey = null,
                    pendingIndex = 0,
                    pendingCandidates = emptyList(),
                )
            }
            state.copy(contactEditDraft = updated)
        }
    }

    private fun handleEditMultiTapKey(key: Char) {
        val rawCandidates = T9Matcher.multiTapCandidatesFor(key) ?: return
        editMultiTapCommitJob?.cancel()

        _uiState.update { state ->
            val draft = state.contactEditDraft ?: return@update state
            val isFirst = draft.activeField == EditContactField.FIRST_NAME
            val isLast = draft.activeField == EditContactField.LAST_NAME
            if (!isFirst && !isLast) return@update state

            val currentCommitted = if (isFirst) draft.firstNameCommitted else draft.lastNameCommitted
            val isSameKey = draft.pendingKey == key && draft.pendingCandidates.isNotEmpty()
            val newCommitted: String
            val newIndex: Int
            val candidates: List<Char>

            if (isSameKey) {
                newCommitted = currentCommitted
                newIndex = (draft.pendingIndex + 1) % draft.pendingCandidates.size
                candidates = draft.pendingCandidates
            } else {
                val prevPending = draft.pendingChar
                val base = if (prevPending != null) {
                    (currentCommitted + prevPending).take(MAX_CONTACT_NAME_LENGTH)
                } else {
                    currentCommitted
                }
                if (base.length >= MAX_CONTACT_NAME_LENGTH) {
                    val cleared = if (isFirst) {
                        draft.copy(firstNameCommitted = base, pendingKey = null, pendingIndex = 0, pendingCandidates = emptyList())
                    } else {
                        draft.copy(lastNameCommitted = base, pendingKey = null, pendingIndex = 0, pendingCandidates = emptyList())
                    }
                    return@update state.copy(contactEditDraft = cleared)
                }
                newCommitted = base
                newIndex = 0
                val shouldCapitalize = newCommitted.isEmpty() || newCommitted.endsWith(' ')
                candidates = if (shouldCapitalize) {
                    rawCandidates.map { if (it.isLetter()) it.uppercaseChar() else it }
                } else {
                    rawCandidates
                }
            }

            val updated = if (isFirst) {
                draft.copy(
                    firstNameCommitted = newCommitted,
                    pendingKey = key,
                    pendingIndex = newIndex,
                    pendingCandidates = candidates,
                )
            } else {
                draft.copy(
                    lastNameCommitted = newCommitted,
                    pendingKey = key,
                    pendingIndex = newIndex,
                    pendingCandidates = candidates,
                )
            }
            state.copy(contactEditDraft = updated)
        }

        editMultiTapCommitJob = viewModelScope.launch {
            delay(MULTI_TAP_TIMEOUT_MS)
            commitEditPendingMultiTap()
        }
    }

    private fun handleEditPhoneChar(ch: Char) {
        _uiState.update { state ->
            val draft = state.contactEditDraft ?: return@update state
            if (draft.phoneNumber.length >= 32) return@update state
            state.copy(contactEditDraft = draft.copy(phoneNumber = draft.phoneNumber + ch))
        }
    }

    private fun handleEditLongPressZero() {
        _uiState.update { state ->
            val draft = state.contactEditDraft ?: return@update state
            if (draft.activeField != EditContactField.PHONE_NUMBER) return@update state
            val updated = if (draft.phoneNumber.endsWith("0")) {
                draft.phoneNumber.dropLast(1) + "+"
            } else {
                draft.phoneNumber + "+"
            }
            state.copy(contactEditDraft = draft.copy(phoneNumber = updated))
        }
        flashKey('+')
    }

    private fun handleEditBackspace() {
        editMultiTapCommitJob?.cancel()
        _uiState.update { state ->
            val draft = state.contactEditDraft ?: return@update state
            val updated = when (draft.activeField) {
                EditContactField.FIRST_NAME -> when {
                    draft.pendingKey != null -> draft.copy(
                        pendingKey = null,
                        pendingIndex = 0,
                        pendingCandidates = emptyList(),
                    )
                    draft.firstNameCommitted.isNotEmpty() -> draft.copy(
                        firstNameCommitted = draft.firstNameCommitted.dropLast(1),
                    )
                    else -> draft
                }
                EditContactField.LAST_NAME -> when {
                    draft.pendingKey != null -> draft.copy(
                        pendingKey = null,
                        pendingIndex = 0,
                        pendingCandidates = emptyList(),
                    )
                    draft.lastNameCommitted.isNotEmpty() -> draft.copy(
                        lastNameCommitted = draft.lastNameCommitted.dropLast(1),
                    )
                    else -> draft
                }
                EditContactField.PHONE_NUMBER -> if (draft.phoneNumber.isNotEmpty()) {
                    draft.copy(phoneNumber = draft.phoneNumber.dropLast(1))
                } else {
                    draft
                }
                EditContactField.SAVE_ACCOUNT,
                EditContactField.FAVORITE,
                EditContactField.ACTIONS -> draft
            }
            state.copy(contactEditDraft = updated)
        }
    }

    fun saveEditedContact() {
        commitEditPendingMultiTap()
        val draft = _uiState.value.contactEditDraft ?: return
        if (draft.isSaving || draft.isLoading) return

        val first = draft.firstNameCommitted.trim()
        val last = draft.lastNameCommitted.trim()
        val combinedName = listOf(first, last).filter { it.isNotEmpty() }.joinToString(" ")
        val number = draft.phoneNumber.trim()

        if (combinedName.isEmpty()) {
            showStatusBanner(
                resId = R.string.status_enter_contact_name,
                fallback = "Inserisci il nome del contatto",
            )
            selectEditField(EditContactField.FIRST_NAME)
            return
        }
        if (number.isEmpty()) {
            showStatusBanner(
                resId = R.string.status_enter_contact_number,
                fallback = "Inserisci un numero di telefono",
            )
            selectEditField(EditContactField.PHONE_NUMBER)
            return
        }

        if (!_uiState.value.hasWriteContactsPermission) {
            pendingWriteAction = PendingWriteAction.SAVE_EDITED_CONTACT
            _events.tryEmit(DialerEvent.RequestWriteContactsPermission)
            return
        }

        val repo = contactsRepository
        if (repo == null) {
            // Unit-test / no-repo path
            val normalized = T9Matcher.normalizePhoneNumber(number)
            val updatedList = if (draft.isNewContact) {
                val created = Contact(
                    id = "saved_${System.currentTimeMillis()}",
                    contactId = System.currentTimeMillis(),
                    displayName = combinedName,
                    phoneNumber = number,
                    normalizedNumber = normalized,
                    phoneType = PhoneType.MOBILE,
                    initials = T9Matcher.computeInitials(combinedName),
                    isStarred = draft.isStarred,
                )
                _uiState.value.allContacts + created
            } else {
                _uiState.value.allContacts.map { c ->
                    if (c.contactId == draft.contactId) {
                        c.copy(
                            displayName = combinedName,
                            phoneNumber = number,
                            normalizedNumber = normalized,
                            initials = T9Matcher.computeInitials(combinedName),
                            isStarred = draft.isStarred,
                        )
                    } else {
                        c
                    }
                }
            }
            setContactsInternal(
                updatedList.sortedWith(compareByDescending<Contact> { it.isStarred }.thenBy { it.displayName.lowercase() })
            )
            dismissContactEdit()
            if (draft.isNewContact) {
                showStatusBanner(
                    resId = R.string.status_contact_saved,
                    fallback = "Contatto salvato",
                )
            } else {
                showStatusBanner(
                    resId = R.string.status_contact_updated,
                    fallback = "Contatto aggiornato",
                )
            }
            return
        }

        viewModelScope.launch {
            _uiState.update { state ->
                state.copy(contactEditDraft = state.contactEditDraft?.copy(isSaving = true))
            }
            if (draft.isNewContact) {
                val result = repo.saveContactToGoogle(
                    displayName = combinedName,
                    phoneNumber = number,
                    firstName = first,
                    lastName = last,
                    isStarred = draft.isStarred,
                    saveTarget = draft.selectedTarget,
                )
                when (result) {
                    is SaveContactResult.SavedToGoogle -> {
                        dismissContactEdit()
                        refreshAllData()
                        showStatusBanner(
                            resId = R.string.status_contact_saved_google,
                            result.accountName,
                            fallback = "Salvato su Google (${result.accountName})",
                        )
                    }
                    is SaveContactResult.SavedToAccount -> {
                        dismissContactEdit()
                        refreshAllData()
                        showStatusBanner(
                            resId = R.string.status_contact_saved_account,
                            result.accountLabel,
                            fallback = "Salvato in ${result.accountLabel}",
                        )
                    }
                    SaveContactResult.SavedToDevice -> {
                        dismissContactEdit()
                        refreshAllData()
                        showStatusBanner(
                            resId = R.string.status_contact_saved_local,
                            fallback = "Contatto salvato sul dispositivo",
                        )
                    }
                    SaveContactResult.PermissionDenied -> {
                        _uiState.update { s ->
                            s.copy(contactEditDraft = s.contactEditDraft?.copy(isSaving = false))
                        }
                        pendingWriteAction = PendingWriteAction.SAVE_EDITED_CONTACT
                        _events.tryEmit(DialerEvent.RequestWriteContactsPermission)
                    }
                    else -> {
                        _uiState.update { s ->
                            s.copy(contactEditDraft = s.contactEditDraft?.copy(isSaving = false))
                        }
                        showStatusBanner(
                            resId = R.string.status_contact_save_error,
                            fallback = "Impossibile salvare il contatto",
                        )
                    }
                }
            } else {
                val details = StructuredContactDetails(
                    contactId = draft.contactId,
                    rawContactId = draft.rawContactId,
                    firstName = first,
                    lastName = last,
                    phoneNumber = number,
                    nameDataId = draft.nameDataId,
                    phoneDataId = draft.phoneDataId,
                    isStarred = draft.isStarred,
                )
                when (repo.updateContact(details, first, last, number, isStarred = draft.isStarred)) {
                    UpdateContactResult.Updated -> {
                        dismissContactEdit()
                        refreshAllData()
                        showStatusBanner(
                            resId = R.string.status_contact_updated,
                            fallback = "Contatto aggiornato",
                        )
                    }
                    UpdateContactResult.PermissionDenied -> {
                        _uiState.update { s ->
                            s.copy(contactEditDraft = s.contactEditDraft?.copy(isSaving = false))
                        }
                        pendingWriteAction = PendingWriteAction.SAVE_EDITED_CONTACT
                        _events.tryEmit(DialerEvent.RequestWriteContactsPermission)
                    }
                    UpdateContactResult.Failed -> {
                        _uiState.update { s ->
                            s.copy(contactEditDraft = s.contactEditDraft?.copy(isSaving = false))
                        }
                        showStatusBanner(
                            resId = R.string.status_contact_update_error,
                            fallback = "Impossibile modificare il contatto",
                        )
                    }
                }
            }
        }
    }

    // --- Delete Contact Confirmation (5-second auto-close) ---

    fun openDeleteConfirmation(contact: Contact) {
        if (contact.contactId <= 0L) return
        deleteCountdownJob?.cancel()
        _uiState.update {
            it.copy(
                activeContactDialog = null,
                selectedDialogAction = ContactDialogAction.EDIT,
                deleteContactConfirmation = DeleteContactConfirmation(
                    contact = contact,
                    secondsRemaining = DELETE_CONFIRM_SECONDS,
                    totalSeconds = DELETE_CONFIRM_SECONDS,
                    focusedButtonIndex = 0,
                    isDeleting = false,
                ),
            )
        }
        deleteCountdownJob = viewModelScope.launch {
            for (remaining in (DELETE_CONFIRM_SECONDS - 1) downTo 1) {
                delay(1000L)
                val current = _uiState.value.deleteContactConfirmation ?: return@launch
                if (current.isDeleting) return@launch
                _uiState.update { s ->
                    s.copy(
                        deleteContactConfirmation = s.deleteContactConfirmation?.copy(
                            secondsRemaining = remaining,
                        )
                    )
                }
            }
            delay(1000L)
            val current = _uiState.value.deleteContactConfirmation ?: return@launch
            if (!current.isDeleting) {
                dismissDeleteConfirmation()
            }
        }
    }

    fun dismissDeleteConfirmation() {
        deleteCountdownJob?.cancel()
        deleteCountdownJob = null
        if (pendingWriteAction == PendingWriteAction.DELETE_CONTACT) {
            pendingWriteAction = null
        }
        _uiState.update { it.copy(deleteContactConfirmation = null) }
    }

    fun confirmDeleteContact() {
        val confirmation = _uiState.value.deleteContactConfirmation ?: return
        if (confirmation.isDeleting) return
        deleteCountdownJob?.cancel()
        deleteCountdownJob = null

        if (!_uiState.value.hasWriteContactsPermission) {
            pendingWriteAction = PendingWriteAction.DELETE_CONTACT
            _events.tryEmit(DialerEvent.RequestWriteContactsPermission)
            return
        }

        val target = confirmation.contact
        val repo = contactsRepository
        if (repo == null) {
            // Unit-test / no-repo path
            val remaining = _uiState.value.allContacts.filterNot { it.contactId == target.contactId }
            setContactsInternal(remaining)
            dismissDeleteConfirmation()
            showStatusBanner(
                resId = R.string.status_contact_deleted,
                fallback = "Contatto eliminato",
            )
            return
        }

        viewModelScope.launch {
            _uiState.update { s ->
                s.copy(deleteContactConfirmation = s.deleteContactConfirmation?.copy(isDeleting = true))
            }
            when (repo.deleteContact(target.contactId)) {
                DeleteContactResult.Deleted -> {
                    dismissDeleteConfirmation()
                    refreshAllData()
                    showStatusBanner(
                        resId = R.string.status_contact_deleted,
                        fallback = "Contatto eliminato",
                    )
                }
                DeleteContactResult.PermissionDenied -> {
                    _uiState.update { s ->
                        s.copy(deleteContactConfirmation = s.deleteContactConfirmation?.copy(isDeleting = false))
                    }
                    pendingWriteAction = PendingWriteAction.DELETE_CONTACT
                    _events.tryEmit(DialerEvent.RequestWriteContactsPermission)
                }
                DeleteContactResult.Failed -> {
                    dismissDeleteConfirmation()
                    showStatusBanner(
                        resId = R.string.status_contact_delete_error,
                        fallback = "Impossibile eliminare il contatto",
                    )
                }
            }
        }
    }

    // --- Contacts Multi-Tap Search ---

    fun pickMultiTapCandidate(candidateIndex: Int) {
        multiTapCommitJob?.cancel()
        _uiState.update { state ->
            val chosen = state.pendingMultiTapCandidates.getOrNull(candidateIndex) ?: return@update state
            val updatedCommitted = (state.contactSearchCommitted + chosen).take(MAX_CONTACT_QUERY_LENGTH)
            val filtered = T9Matcher.filterByText(state.allContacts, updatedCommitted, state.favoriteOrder)
            state.copy(
                contactSearchCommitted = updatedCommitted,
                pendingMultiTapKey = null,
                pendingMultiTapIndex = 0,
                pendingMultiTapCandidates = emptyList(),
                filteredContacts = filtered,
                selectedContactIndex = 0,
            )
        }
    }

    fun commitPendingMultiTap() {
        multiTapCommitJob?.cancel()
        multiTapCommitJob = null
        val current = _uiState.value
        val pendingChar = current.pendingMultiTapChar ?: return
        _uiState.update { state ->
            val updatedCommitted = (state.contactSearchCommitted + pendingChar).take(MAX_CONTACT_QUERY_LENGTH)
            state.copy(
                contactSearchCommitted = updatedCommitted,
                pendingMultiTapKey = null,
                pendingMultiTapIndex = 0,
                pendingMultiTapCandidates = emptyList(),
            )
        }
    }

    private fun handleContactsMultiTapKey(key: Char) {
        val candidates = T9Matcher.multiTapCandidatesFor(key) ?: return
        multiTapCommitJob?.cancel()

        _uiState.update { state ->
            val isSameKey = state.pendingMultiTapKey == key && state.pendingMultiTapCandidates.isNotEmpty()
            val newCommitted: String
            val newIndex: Int

            if (isSameKey) {
                newCommitted = state.contactSearchCommitted
                newIndex = (state.pendingMultiTapIndex + 1) % candidates.size
            } else {
                val prevPending = state.pendingMultiTapChar
                val base = if (prevPending != null) {
                    (state.contactSearchCommitted + prevPending).take(MAX_CONTACT_QUERY_LENGTH)
                } else {
                    state.contactSearchCommitted
                }
                if (base.length >= MAX_CONTACT_QUERY_LENGTH) {
                    return@update state.copy(
                        contactSearchCommitted = base,
                        pendingMultiTapKey = null,
                        pendingMultiTapIndex = 0,
                        pendingMultiTapCandidates = emptyList(),
                    )
                }
                newCommitted = base
                newIndex = 0
            }

            val effectiveQuery = newCommitted + candidates[newIndex]
            val filtered = T9Matcher.filterByText(state.allContacts, effectiveQuery, state.favoriteOrder)
            state.copy(
                contactSearchCommitted = newCommitted,
                pendingMultiTapKey = key,
                pendingMultiTapIndex = newIndex,
                pendingMultiTapCandidates = candidates,
                filteredContacts = filtered,
                selectedContactIndex = 0,
            )
        }

        multiTapCommitJob = viewModelScope.launch {
            delay(MULTI_TAP_TIMEOUT_MS)
            commitPendingMultiTap()
        }
    }

    // --- Recents Multi-Tap Search ---

    fun pickRecentMultiTapCandidate(candidateIndex: Int) {
        recentMultiTapCommitJob?.cancel()
        _uiState.update { state ->
            val chosen = state.pendingRecentMultiTapCandidates.getOrNull(candidateIndex) ?: return@update state
            val updatedCommitted = (state.recentSearchCommitted + chosen).take(MAX_CONTACT_QUERY_LENGTH)
            val filtered = T9Matcher.filterRecentsByText(state.recentCalls, updatedCommitted)
            state.copy(
                recentSearchCommitted = updatedCommitted,
                pendingRecentMultiTapKey = null,
                pendingRecentMultiTapIndex = 0,
                pendingRecentMultiTapCandidates = emptyList(),
                filteredRecentCalls = filtered,
                selectedRecentIndex = 0,
            )
        }
    }

    fun commitRecentPendingMultiTap() {
        recentMultiTapCommitJob?.cancel()
        recentMultiTapCommitJob = null
        val current = _uiState.value
        val pendingChar = current.pendingRecentMultiTapChar ?: return
        _uiState.update { state ->
            val updatedCommitted = (state.recentSearchCommitted + pendingChar).take(MAX_CONTACT_QUERY_LENGTH)
            state.copy(
                recentSearchCommitted = updatedCommitted,
                pendingRecentMultiTapKey = null,
                pendingRecentMultiTapIndex = 0,
                pendingRecentMultiTapCandidates = emptyList(),
            )
        }
    }

    private fun handleRecentsMultiTapKey(key: Char) {
        val candidates = T9Matcher.multiTapCandidatesFor(key) ?: return
        recentMultiTapCommitJob?.cancel()

        _uiState.update { state ->
            val isSameKey = state.pendingRecentMultiTapKey == key && state.pendingRecentMultiTapCandidates.isNotEmpty()
            val newCommitted: String
            val newIndex: Int

            if (isSameKey) {
                newCommitted = state.recentSearchCommitted
                newIndex = (state.pendingRecentMultiTapIndex + 1) % candidates.size
            } else {
                val prevPending = state.pendingRecentMultiTapChar
                val base = if (prevPending != null) {
                    (state.recentSearchCommitted + prevPending).take(MAX_CONTACT_QUERY_LENGTH)
                } else {
                    state.recentSearchCommitted
                }
                if (base.length >= MAX_CONTACT_QUERY_LENGTH) {
                    return@update state.copy(
                        recentSearchCommitted = base,
                        pendingRecentMultiTapKey = null,
                        pendingRecentMultiTapIndex = 0,
                        pendingRecentMultiTapCandidates = emptyList(),
                    )
                }
                newCommitted = base
                newIndex = 0
            }

            val effectiveQuery = newCommitted + candidates[newIndex]
            val filtered = T9Matcher.filterRecentsByText(state.recentCalls, effectiveQuery)
            state.copy(
                recentSearchCommitted = newCommitted,
                pendingRecentMultiTapKey = key,
                pendingRecentMultiTapIndex = newIndex,
                pendingRecentMultiTapCandidates = candidates,
                filteredRecentCalls = filtered,
                selectedRecentIndex = 0,
            )
        }

        recentMultiTapCommitJob = viewModelScope.launch {
            delay(MULTI_TAP_TIMEOUT_MS)
            commitRecentPendingMultiTap()
        }
    }

    private fun appendCommittedRecentChar(ch: Char) {
        _uiState.update { state ->
            if (state.recentSearchCommitted.length >= MAX_CONTACT_QUERY_LENGTH) return@update state
            val updated = state.recentSearchCommitted + ch
            val filtered = T9Matcher.filterRecentsByText(state.recentCalls, updated)
            state.copy(
                recentSearchCommitted = updated,
                filteredRecentCalls = filtered,
                selectedRecentIndex = 0,
            )
        }
    }

    fun onDigitPressed(digit: Char, playTone: Boolean = true) {
        flashKey(digit)

        val current = _uiState.value
        if (current.deleteContactConfirmation != null) {
            if (digit == '0') dismissDeleteConfirmation()
            return
        }

        if (current.contactEditDraft != null) {
            val draft = current.contactEditDraft
            when (draft.activeField) {
                EditContactField.FIRST_NAME,
                EditContactField.LAST_NAME -> when {
                    digit in '0'..'9' -> handleEditMultiTapKey(digit)
                    digit == '#' -> commitEditPendingMultiTap()
                }
                EditContactField.PHONE_NUMBER -> {
                    if (digit in '0'..'9' || digit == '*' || digit == '#' || digit == '+') {
                        handleEditPhoneChar(digit)
                    }
                }
                EditContactField.SAVE_ACCOUNT,
                EditContactField.FAVORITE,
                EditContactField.ACTIONS -> Unit
            }
            return
        }

        if (current.newContactDraft != null) {
            when (current.newContactDraft.activeField) {
                NewContactField.FIRST_NAME,
                NewContactField.LAST_NAME -> when {
                    digit in '0'..'9' -> handleDraftMultiTapKey(digit)
                    digit == '#' -> commitDraftPendingMultiTap()
                }
                NewContactField.SAVE_ACCOUNT,
                NewContactField.FAVORITE,
                NewContactField.ACTIONS -> Unit
            }
            return
        }

        current.contactsOptionsMenu?.let { menu ->
            when (menu.page) {
                OptionsMenuPage.MAIN -> when (digit) {
                    '1' -> executeOptionsAction(ContactsOptionsAction.REFRESH)
                    '2' -> executeOptionsAction(ContactsOptionsAction.SELECT)
                    '3' -> executeOptionsAction(ContactsOptionsAction.LANGUAGE)
                    '0' -> dismissContactsOptionsMenu()
                }
                // Language picker uses classic D-Pad Up/Down + OK + Back navigation (more than 9 options)
                OptionsMenuPage.LANGUAGE_PICKER -> Unit
            }
            return
        }

        if (current.activeContactDialog != null) {
            val upper = current.upperDialogActions
            when (digit) {
                '1' -> executeDialogAction(ContactDialogAction.CALL)
                '0' -> dismissContactDialog()
                in '2'..'9' -> {
                    val idx = digit - '2'
                    upper.getOrNull(idx)?.let { executeDialogAction(it) }
                }
            }
            return
        }

        if (current.isReorderingFavorite) {
            return
        }

        when (current.activeTab) {
            DialerTab.KEYPAD -> {
                if (playTone) {
                    _events.tryEmit(DialerEvent.PlayDtmf(digit))
                }
                appendDialedDigit(digit)
            }
            DialerTab.CONTACTS -> {
                if (current.isContactsSelectionMode) return
                when {
                    digit in '0'..'9' -> handleContactsMultiTapKey(digit)
                    digit == '#' -> commitPendingMultiTap()
                    digit == '+' -> {
                        commitPendingMultiTap()
                        appendCommittedContactChar('+')
                    }
                }
            }
            DialerTab.RECENTS -> {
                if (current.isRecentsSelectionMode) return
                when {
                    digit in '0'..'9' -> handleRecentsMultiTapKey(digit)
                    digit == '#' -> commitRecentPendingMultiTap()
                    digit == '+' -> {
                        commitRecentPendingMultiTap()
                        appendCommittedRecentChar('+')
                    }
                }
            }
        }
    }

    fun onLongPressZero() {
        val current = _uiState.value
        if (current.deleteContactConfirmation != null) return
        if (current.contactEditDraft != null) {
            handleEditLongPressZero()
            return
        }
        if (current.newContactDraft != null ||
            current.contactsOptionsMenu != null ||
            current.activeContactDialog != null ||
            current.isReorderingFavorite
        ) return
        when (current.activeTab) {
            DialerTab.KEYPAD -> {
                _uiState.update { state ->
                    val updated = if (state.dialedNumber.endsWith("0")) {
                        state.dialedNumber.dropLast(1) + "+"
                    } else {
                        state.dialedNumber + "+"
                    }
                    val matches = T9Matcher.filterAndRank(state.allContacts, updated)
                    state.copy(
                        dialedNumber = updated,
                        keypadMatches = matches,
                        selectedKeypadMatchIndex = null,
                        isNewContactButtonFocused = false,
                    )
                }
                flashKey('+')
            }
            DialerTab.CONTACTS -> {
                if (current.isContactsSelectionMode) return
                multiTapCommitJob?.cancel()
                _uiState.update { state ->
                    val base = state.contactSearchCommitted
                    val updated = (base + "+").take(MAX_CONTACT_QUERY_LENGTH)
                    val filtered = T9Matcher.filterByText(state.allContacts, updated, state.favoriteOrder)
                    state.copy(
                        contactSearchCommitted = updated,
                        pendingMultiTapKey = null,
                        pendingMultiTapIndex = 0,
                        pendingMultiTapCandidates = emptyList(),
                        filteredContacts = filtered,
                        selectedContactIndex = 0,
                    )
                }
                flashKey('+')
            }
            DialerTab.RECENTS -> {
                if (current.isRecentsSelectionMode) return
                recentMultiTapCommitJob?.cancel()
                _uiState.update { state ->
                    val base = state.recentSearchCommitted
                    val updated = (base + "+").take(MAX_CONTACT_QUERY_LENGTH)
                    val filtered = T9Matcher.filterRecentsByText(state.recentCalls, updated)
                    state.copy(
                        recentSearchCommitted = updated,
                        pendingRecentMultiTapKey = null,
                        pendingRecentMultiTapIndex = 0,
                        pendingRecentMultiTapCandidates = emptyList(),
                        filteredRecentCalls = filtered,
                        selectedRecentIndex = 0,
                    )
                }
                flashKey('+')
            }
        }
    }

    private fun appendCommittedContactChar(ch: Char) {
        _uiState.update { state ->
            if (state.contactSearchCommitted.length >= MAX_CONTACT_QUERY_LENGTH) return@update state
            val updated = state.contactSearchCommitted + ch
            val filtered = T9Matcher.filterByText(state.allContacts, updated, state.favoriteOrder)
            state.copy(
                contactSearchCommitted = updated,
                filteredContacts = filtered,
                selectedContactIndex = 0,
            )
        }
    }

    private fun appendDialedDigit(digit: Char) {
        _uiState.update { state ->
            if (state.dialedNumber.length >= 32) return@update state
            val updated = state.dialedNumber + digit
            val matches = T9Matcher.filterAndRank(state.allContacts, updated)
            state.copy(
                dialedNumber = updated,
                keypadMatches = matches,
                selectedKeypadMatchIndex = null,
                isNewContactButtonFocused = false,
            )
        }
    }

    fun onBackspace() {
        val state = _uiState.value
        if (state.deleteContactConfirmation != null) {
            dismissDeleteConfirmation()
            return
        }
        if (state.contactEditDraft != null) {
            handleEditBackspace()
            return
        }
        if (state.newContactDraft != null) {
            handleDraftBackspace()
            return
        }
        state.contactsOptionsMenu?.let { menu ->
            if (menu.page == OptionsMenuPage.LANGUAGE_PICKER) {
                backFromLanguagePicker()
            } else {
                dismissContactsOptionsMenu()
            }
            return
        }
        if (state.activeContactDialog != null) {
            dismissContactDialog()
            return
        }
        if (state.isReorderingFavorite) {
            cancelReorderFavorite()
            return
        }
        when (state.activeTab) {
            DialerTab.KEYPAD -> {
                if (state.dialedNumber.isNotEmpty()) {
                    _uiState.update { s ->
                        val updated = s.dialedNumber.dropLast(1)
                        val matches = if (updated.isNotEmpty()) {
                            T9Matcher.filterAndRank(s.allContacts, updated)
                        } else {
                            emptyList()
                        }
                        s.copy(
                            dialedNumber = updated,
                            keypadMatches = matches,
                            selectedKeypadMatchIndex = null,
                            isNewContactButtonFocused = false,
                        )
                    }
                }
            }
            DialerTab.CONTACTS -> {
                if (state.isContactsSelectionMode) {
                    exitContactsSelectionMode()
                    return
                }
                multiTapCommitJob?.cancel()
                if (state.pendingMultiTapKey != null) {
                    _uiState.update { s ->
                        val filtered = T9Matcher.filterByText(s.allContacts, s.contactSearchCommitted, s.favoriteOrder)
                        s.copy(
                            pendingMultiTapKey = null,
                            pendingMultiTapIndex = 0,
                            pendingMultiTapCandidates = emptyList(),
                            filteredContacts = filtered,
                            selectedContactIndex = 0,
                        )
                    }
                } else if (state.contactSearchCommitted.isNotEmpty()) {
                    _uiState.update { s ->
                        val updated = s.contactSearchCommitted.dropLast(1)
                        val filtered = T9Matcher.filterByText(s.allContacts, updated, s.favoriteOrder)
                        s.copy(
                            contactSearchCommitted = updated,
                            filteredContacts = filtered,
                            selectedContactIndex = 0,
                        )
                    }
                }
            }
            DialerTab.RECENTS -> {
                if (state.isRecentsSelectionMode) {
                    exitRecentsSelectionMode()
                    return
                }
                recentMultiTapCommitJob?.cancel()
                if (state.pendingRecentMultiTapKey != null) {
                    _uiState.update { s ->
                        val filtered = T9Matcher.filterRecentsByText(s.recentCalls, s.recentSearchCommitted)
                        s.copy(
                            pendingRecentMultiTapKey = null,
                            pendingRecentMultiTapIndex = 0,
                            pendingRecentMultiTapCandidates = emptyList(),
                            filteredRecentCalls = filtered,
                            selectedRecentIndex = 0,
                        )
                    }
                } else if (state.recentSearchCommitted.isNotEmpty()) {
                    _uiState.update { s ->
                        val updated = s.recentSearchCommitted.dropLast(1)
                        val filtered = T9Matcher.filterRecentsByText(s.recentCalls, updated)
                        s.copy(
                            recentSearchCommitted = updated,
                            filteredRecentCalls = filtered,
                            selectedRecentIndex = 0,
                        )
                    }
                }
            }
        }
    }

    fun onClearAll() {
        val state = _uiState.value
        if (state.deleteContactConfirmation != null) {
            dismissDeleteConfirmation()
            return
        }
        if (state.contactEditDraft != null) {
            clearEditField(state.contactEditDraft.activeField)
            return
        }
        if (state.newContactDraft != null) {
            clearNewContactField(state.newContactDraft.activeField)
            return
        }
        if (state.contactsOptionsMenu != null) {
            dismissContactsOptionsMenu()
            return
        }
        if (state.activeContactDialog != null) {
            dismissContactDialog()
            return
        }
        if (state.isReorderingFavorite) {
            cancelReorderFavorite()
            return
        }
        when (state.activeTab) {
            DialerTab.KEYPAD -> {
                _uiState.update {
                    it.copy(
                        dialedNumber = "",
                        keypadMatches = emptyList(),
                        selectedKeypadMatchIndex = null,
                        isNewContactButtonFocused = false,
                    )
                }
            }
            DialerTab.CONTACTS -> {
                if (state.isContactsSelectionMode) {
                    exitContactsSelectionMode()
                    return
                }
                multiTapCommitJob?.cancel()
                _uiState.update { s ->
                    val filtered = T9Matcher.filterByText(s.allContacts, "", s.favoriteOrder)
                    s.copy(
                        contactSearchCommitted = "",
                        pendingMultiTapKey = null,
                        pendingMultiTapIndex = 0,
                        pendingMultiTapCandidates = emptyList(),
                        filteredContacts = filtered,
                        selectedContactIndex = 0,
                    )
                }
            }
            DialerTab.RECENTS -> {
                if (state.isRecentsSelectionMode) {
                    exitRecentsSelectionMode()
                    return
                }
                recentMultiTapCommitJob?.cancel()
                _uiState.update { s ->
                    s.copy(
                        recentSearchCommitted = "",
                        pendingRecentMultiTapKey = null,
                        pendingRecentMultiTapIndex = 0,
                        pendingRecentMultiTapCandidates = emptyList(),
                        filteredRecentCalls = s.recentCalls,
                        selectedRecentIndex = 0,
                    )
                }
            }
        }
    }

    fun onMoveSelectionUp() {
        val state = _uiState.value
        if (state.deleteContactConfirmation != null) {
            _uiState.update { s ->
                s.copy(
                    deleteContactConfirmation = s.deleteContactConfirmation?.copy(
                        focusedButtonIndex = if (s.deleteContactConfirmation.focusedButtonIndex == 0) 1 else 0
                    )
                )
            }
            return
        }
        if (state.contactEditDraft != null) {
            val fields = state.contactEditDraft.availableFields
            val curIdx = fields.indexOf(state.contactEditDraft.activeField)
            if (curIdx > 0) {
                selectEditField(fields[curIdx - 1])
            }
            return
        }
        if (state.newContactDraft != null) {
            val fields = NewContactField.entries
            val curIdx = fields.indexOf(state.newContactDraft.activeField)
            if (curIdx > 0) {
                selectNewContactField(fields[curIdx - 1])
            }
            return
        }
        state.contactsOptionsMenu?.let { menu ->
            when (menu.page) {
                OptionsMenuPage.MAIN -> {
                    val actions = ContactsOptionsAction.entries
                    val curIdx = actions.indexOf(menu.selectedAction)
                    if (curIdx > 0) {
                        _uiState.update { s ->
                            s.copy(
                                contactsOptionsMenu = s.contactsOptionsMenu?.copy(
                                    selectedAction = actions[curIdx - 1]
                                )
                            )
                        }
                    }
                }
                OptionsMenuPage.LANGUAGE_PICKER -> {
                    if (menu.focusedLanguageIndex > 0) {
                        _uiState.update { s ->
                            s.copy(
                                contactsOptionsMenu = s.contactsOptionsMenu?.copy(
                                    focusedLanguageIndex = (menu.focusedLanguageIndex - 1).coerceAtLeast(0)
                                )
                            )
                        }
                    }
                }
            }
            return
        }
        if (state.activeContactDialog != null) {
            val upper = state.upperDialogActions
            if (upper.isNotEmpty()) {
                _uiState.update { s ->
                    val next = when (s.selectedDialogAction) {
                        ContactDialogAction.CALL,
                        ContactDialogAction.CLOSE -> upper.last()
                        else -> {
                            val idx = upper.indexOf(s.selectedDialogAction)
                            if (idx > 0) upper[idx - 1] else upper.first()
                        }
                    }
                    s.copy(selectedDialogAction = next)
                }
            }
            return
        }

        if (state.isReorderingFavorite) {
            moveReorderingFavoriteUp()
            return
        }

        when (state.activeTab) {
            DialerTab.CONTACTS -> {
                commitPendingMultiTap()
                val cur = _uiState.value
                if (cur.filteredContacts.isEmpty()) return
                _uiState.update { s ->
                    s.copy(selectedContactIndex = (s.selectedContactIndex - 1).coerceAtLeast(0))
                }
            }
            DialerTab.RECENTS -> {
                commitRecentPendingMultiTap()
                val cur = _uiState.value
                if (cur.filteredRecentCalls.isEmpty()) return
                _uiState.update { s ->
                    s.copy(selectedRecentIndex = (s.selectedRecentIndex - 1).coerceAtLeast(0))
                }
            }
            DialerTab.KEYPAD -> {
                if (state.keypadMatches.isNotEmpty()) {
                    _uiState.update { s ->
                        when {
                            s.selectedKeypadMatchIndex == null -> {
                                s.copy(
                                    selectedKeypadMatchIndex = s.keypadMatches.lastIndex,
                                    isNewContactButtonFocused = false,
                                )
                            }
                            s.selectedKeypadMatchIndex == 0 -> {
                                s.copy(
                                    selectedKeypadMatchIndex = null,
                                    isNewContactButtonFocused = s.canCreateNewContactFromDialer,
                                )
                            }
                            else -> s.copy(
                                selectedKeypadMatchIndex = s.selectedKeypadMatchIndex - 1,
                                isNewContactButtonFocused = false,
                            )
                        }
                    }
                } else if (state.canCreateNewContactFromDialer) {
                    _uiState.update { s ->
                        s.copy(isNewContactButtonFocused = !s.isNewContactButtonFocused)
                    }
                }
            }
        }
    }

    fun onMoveSelectionDown() {
        val state = _uiState.value
        if (state.deleteContactConfirmation != null) {
            _uiState.update { s ->
                s.copy(
                    deleteContactConfirmation = s.deleteContactConfirmation?.copy(
                        focusedButtonIndex = if (s.deleteContactConfirmation.focusedButtonIndex == 0) 1 else 0
                    )
                )
            }
            return
        }
        if (state.contactEditDraft != null) {
            val fields = state.contactEditDraft.availableFields
            val curIdx = fields.indexOf(state.contactEditDraft.activeField)
            if (curIdx < fields.lastIndex) {
                selectEditField(fields[curIdx + 1])
            }
            return
        }
        if (state.newContactDraft != null) {
            val fields = NewContactField.entries
            val curIdx = fields.indexOf(state.newContactDraft.activeField)
            if (curIdx < fields.lastIndex) {
                selectNewContactField(fields[curIdx + 1])
            }
            return
        }
        state.contactsOptionsMenu?.let { menu ->
            when (menu.page) {
                OptionsMenuPage.MAIN -> {
                    val actions = ContactsOptionsAction.entries
                    val curIdx = actions.indexOf(menu.selectedAction)
                    if (curIdx in 0 until actions.lastIndex) {
                        _uiState.update { s ->
                            s.copy(
                                contactsOptionsMenu = s.contactsOptionsMenu?.copy(
                                    selectedAction = actions[curIdx + 1]
                                )
                            )
                        }
                    }
                }
                OptionsMenuPage.LANGUAGE_PICKER -> {
                    val lastIdx = AppLanguage.orderedOptions.lastIndex
                    if (menu.focusedLanguageIndex < lastIdx) {
                        _uiState.update { s ->
                            s.copy(
                                contactsOptionsMenu = s.contactsOptionsMenu?.copy(
                                    focusedLanguageIndex = (menu.focusedLanguageIndex + 1).coerceAtMost(lastIdx)
                                )
                            )
                        }
                    }
                }
            }
            return
        }
        if (state.activeContactDialog != null) {
            val upper = state.upperDialogActions
            _uiState.update { s ->
                val idx = upper.indexOf(s.selectedDialogAction)
                val next = when {
                    idx in 0 until upper.lastIndex -> upper[idx + 1]
                    idx == upper.lastIndex -> ContactDialogAction.CALL
                    else -> s.selectedDialogAction
                }
                s.copy(selectedDialogAction = next)
            }
            return
        }

        if (state.isReorderingFavorite) {
            moveReorderingFavoriteDown()
            return
        }

        when (state.activeTab) {
            DialerTab.CONTACTS -> {
                commitPendingMultiTap()
                val cur = _uiState.value
                if (cur.filteredContacts.isEmpty()) return
                _uiState.update { s ->
                    s.copy(
                        selectedContactIndex = (s.selectedContactIndex + 1).coerceAtMost(s.filteredContacts.lastIndex)
                    )
                }
            }
            DialerTab.RECENTS -> {
                commitRecentPendingMultiTap()
                val cur = _uiState.value
                if (cur.filteredRecentCalls.isEmpty()) return
                _uiState.update { s ->
                    s.copy(
                        selectedRecentIndex = (s.selectedRecentIndex + 1).coerceAtMost(s.filteredRecentCalls.lastIndex)
                    )
                }
            }
            DialerTab.KEYPAD -> {
                if (state.keypadMatches.isNotEmpty()) {
                    _uiState.update { s ->
                        when {
                            s.isNewContactButtonFocused -> s.copy(
                                isNewContactButtonFocused = false,
                                selectedKeypadMatchIndex = 0,
                            )
                            s.selectedKeypadMatchIndex == null -> {
                                if (s.canCreateNewContactFromDialer) {
                                    s.copy(isNewContactButtonFocused = true)
                                } else {
                                    s.copy(selectedKeypadMatchIndex = 0)
                                }
                            }
                            s.selectedKeypadMatchIndex == s.keypadMatches.lastIndex -> s.copy(
                                selectedKeypadMatchIndex = null,
                                isNewContactButtonFocused = false,
                            )
                            else -> s.copy(
                                selectedKeypadMatchIndex = s.selectedKeypadMatchIndex + 1,
                            )
                        }
                    }
                } else if (state.canCreateNewContactFromDialer) {
                    _uiState.update { s ->
                        s.copy(isNewContactButtonFocused = !s.isNewContactButtonFocused)
                    }
                }
            }
        }
    }

    fun onCallActionPressed() {
        val state = _uiState.value
        if (state.deleteContactConfirmation != null) return
        if (state.contactEditDraft != null) {
            saveEditedContact()
            return
        }
        if (state.newContactDraft != null) {
            saveNewContact()
            return
        }
        if (state.contactsOptionsMenu != null) return

        commitPendingMultiTap()
        commitRecentPendingMultiTap()
        val updatedState = _uiState.value

        updatedState.activeContactDialog?.let { contact ->
            dismissContactDialog()
            initiateCall(contact.phoneNumber, contact.displayName)
            return
        }

        if (updatedState.isReorderingFavorite) {
            return
        }

        when (updatedState.activeTab) {
            DialerTab.CONTACTS -> {
                if (updatedState.isContactsSelectionMode) return
                val highlighted = updatedState.selectedContact
                if (highlighted != null) {
                    initiateCall(highlighted.phoneNumber, highlighted.displayName)
                } else if (!updatedState.hasContactsPermission) {
                    _events.tryEmit(DialerEvent.RequestAllPermissions)
                }
            }
            DialerTab.RECENTS -> {
                if (updatedState.isRecentsSelectionMode) return
                val highlighted = updatedState.selectedRecentCall
                if (highlighted != null && highlighted.phoneNumber.isNotBlank()) {
                    initiateCall(highlighted.phoneNumber, highlighted.displayName)
                } else if (!updatedState.hasCallLogPermission) {
                    _events.tryEmit(DialerEvent.RequestAllPermissions)
                }
            }
            DialerTab.KEYPAD -> {
                val highlightedT9 = updatedState.selectedKeypadContact
                when {
                    highlightedT9 != null -> {
                        initiateCall(highlightedT9.phoneNumber, highlightedT9.displayName)
                    }
                    updatedState.dialedNumber.isNotBlank() -> {
                        initiateCall(updatedState.dialedNumber, updatedState.dialedNumber)
                    }
                    updatedState.lastDialedNumber.isNotBlank() -> {
                        _uiState.update { s ->
                            val matches = T9Matcher.filterAndRank(s.allContacts, s.lastDialedNumber)
                            s.copy(
                                dialedNumber = s.lastDialedNumber,
                                keypadMatches = matches,
                                selectedKeypadMatchIndex = null,
                            )
                        }
                    }
                    updatedState.recentCalls.isNotEmpty() && updatedState.recentCalls.first().phoneNumber.isNotBlank() -> {
                        val lastNum = updatedState.recentCalls.first().normalizedNumber
                        _uiState.update { s ->
                            val matches = T9Matcher.filterAndRank(s.allContacts, lastNum)
                            s.copy(
                                dialedNumber = lastNum,
                                keypadMatches = matches,
                                selectedKeypadMatchIndex = null,
                            )
                        }
                    }
                    else -> {
                        showStatusBanner(
                            resId = R.string.status_no_number_or_contacts,
                            fallback = "Digita un numero o vai su Contatti",
                        )
                    }
                }
            }
        }
    }

    fun onCenterOkPressed() {
        val state = _uiState.value

        state.deleteContactConfirmation?.let { confirmation ->
            if (confirmation.focusedButtonIndex == 1) {
                confirmDeleteContact()
            } else {
                dismissDeleteConfirmation()
            }
            return
        }

        state.contactEditDraft?.let { draft ->
            if (draft.pendingKey != null) {
                commitEditPendingMultiTap()
                return
            }
            when (draft.activeField) {
                EditContactField.FIRST_NAME -> selectEditField(EditContactField.LAST_NAME)
                EditContactField.LAST_NAME -> selectEditField(EditContactField.PHONE_NUMBER)
                EditContactField.PHONE_NUMBER -> selectEditField(
                    if (draft.isNewContact) EditContactField.SAVE_ACCOUNT else EditContactField.FAVORITE
                )
                EditContactField.SAVE_ACCOUNT -> cycleEditContactSaveTarget(1)
                EditContactField.FAVORITE -> toggleEditContactFavorite()
                EditContactField.ACTIONS -> {
                    if (draft.focusedButtonIndex == 0) {
                        saveEditedContact()
                    } else {
                        dismissContactEdit()
                    }
                }
            }
            return
        }

        state.newContactDraft?.let { draft ->
            if (draft.pendingKey != null) {
                commitDraftPendingMultiTap()
                return
            }
            when (draft.activeField) {
                NewContactField.FIRST_NAME -> selectNewContactField(NewContactField.LAST_NAME)
                NewContactField.LAST_NAME -> selectNewContactField(NewContactField.SAVE_ACCOUNT)
                NewContactField.SAVE_ACCOUNT -> cycleNewContactSaveTarget(1)
                NewContactField.FAVORITE -> toggleNewContactFavorite()
                NewContactField.ACTIONS -> {
                    if (draft.focusedButtonIndex == 0) {
                        saveNewContact()
                    } else {
                        dismissNewContactDraft()
                    }
                }
            }
            return
        }

        state.contactsOptionsMenu?.let { menu ->
            when (menu.page) {
                OptionsMenuPage.MAIN -> executeOptionsAction(menu.selectedAction)
                OptionsMenuPage.LANGUAGE_PICKER -> {
                    AppLanguage.orderedOptions.getOrNull(menu.focusedLanguageIndex)?.let {
                        selectAppLanguage(it)
                    }
                }
            }
            return
        }

        if (state.activeContactDialog != null) {
            executeDialogAction(state.selectedDialogAction)
            return
        }

        if (state.isReorderingFavorite) {
            confirmReorderFavorite()
            return
        }

        when (state.activeTab) {
            DialerTab.CONTACTS -> {
                if (state.isContactsSelectionMode) {
                    toggleContactSelectionAt(state.selectedContactIndex)
                    return
                }
                if (state.pendingMultiTapKey != null) {
                    commitPendingMultiTap()
                    return
                }
                if (!state.hasContactsPermission) {
                    _events.tryEmit(DialerEvent.RequestAllPermissions)
                    return
                }
                state.selectedContact?.let { openContactDialog(it) }
            }
            DialerTab.RECENTS -> {
                if (state.isRecentsSelectionMode) {
                    toggleRecentSelectionAt(state.selectedRecentIndex)
                    return
                }
                if (state.pendingRecentMultiTapKey != null) {
                    commitRecentPendingMultiTap()
                    return
                }
                if (!state.hasCallLogPermission) {
                    _events.tryEmit(DialerEvent.RequestAllPermissions)
                    return
                }
                state.selectedRecentCall?.let { recent ->
                    if (recent.phoneNumber.isNotBlank()) {
                        openContactDialog(resolveRecentContact(recent))
                    }
                }
            }
            DialerTab.KEYPAD -> {
                when {
                    state.isNewContactButtonFocused && state.canCreateNewContactFromDialer -> {
                        openNewContactFromDialer()
                    }
                    state.selectedKeypadContact != null -> openContactDialog(state.selectedKeypadContact!!)
                    state.dialedNumber.isNotBlank() -> initiateCall(state.dialedNumber, state.dialedNumber)
                }
            }
        }
    }

    fun openContactDialog(contact: Contact) {
        commitPendingMultiTap()
        commitRecentPendingMultiTap()
        _uiState.update {
            it.copy(
                activeContactDialog = contact,
                selectedDialogAction = ContactDialogAction.EDIT,
            )
        }
    }

    fun dismissContactDialog() {
        _uiState.update {
            it.copy(
                activeContactDialog = null,
                selectedDialogAction = ContactDialogAction.EDIT,
            )
        }
    }

    fun executeDialogAction(action: ContactDialogAction) {
        val contact = _uiState.value.activeContactDialog ?: return
        dismissContactDialog()
        when (action) {
            ContactDialogAction.CALL -> initiateCall(contact.phoneNumber, contact.displayName)
            ContactDialogAction.EDIT -> openEditContact(contact)
            ContactDialogAction.REORDER_FAVORITE -> startReorderFavorite(contact)
            ContactDialogAction.SEND_SMS -> {
                _events.tryEmit(DialerEvent.OpenSms(contact.phoneNumber))
            }
            ContactDialogAction.DELETE -> openDeleteConfirmation(contact)
            ContactDialogAction.CLOSE -> Unit
        }
    }

    fun initiateCall(phoneNumber: String, displayLabel: String) {
        val cleaned = T9Matcher.normalizePhoneNumber(phoneNumber).ifBlank { phoneNumber.trim() }
        if (cleaned.isBlank()) return

        _uiState.update { it.copy(lastDialedNumber = cleaned) }
        if (_uiState.value.hasCallPermission) {
            _events.tryEmit(DialerEvent.PlaceCall(cleaned, displayLabel))
        } else {
            _events.tryEmit(DialerEvent.RequestCallPermissionThenCall(cleaned, displayLabel))
        }
    }

    fun requestPermissions() {
        _events.tryEmit(DialerEvent.RequestAllPermissions)
    }

    fun requestDefaultDialer() {
        _events.tryEmit(DialerEvent.RequestDefaultDialer)
    }

    fun openActiveCall() {
        _events.tryEmit(DialerEvent.OpenActiveCall)
    }

    fun showStatusBanner(message: String) {
        showStatusBanner(StatusBanner(resId = null, fallbackText = message))
    }

    fun showStatusBanner(
        @StringRes resId: Int,
        vararg formatArgs: Any,
        fallback: String = "",
    ) {
        showStatusBanner(
            StatusBanner(
                resId = resId,
                formatArgs = formatArgs.toList(),
                fallbackText = fallback,
            )
        )
    }

    private fun showStatusBanner(banner: StatusBanner) {
        bannerClearJob?.cancel()
        _uiState.update { it.copy(statusBannerMessage = banner) }
        bannerClearJob = viewModelScope.launch {
            delay(2600)
            _uiState.update { it.copy(statusBannerMessage = null) }
        }
    }

    private fun flashKey(char: Char) {
        keyFlashJob?.cancel()
        _uiState.update { it.copy(lastPressedKeyChar = char) }
        keyFlashJob = viewModelScope.launch {
            delay(160)
            _uiState.update { it.copy(lastPressedKeyChar = null) }
        }
    }

    private fun canTriggerCenterLongPressSelection(state: DialerUiState): Boolean {
        val noOverlayOpen = state.deleteContactConfirmation == null &&
            state.contactEditDraft == null &&
            state.newContactDraft == null &&
            state.contactsOptionsMenu == null &&
            state.activeContactDialog == null
        if (!noOverlayOpen) return false
        return when (state.activeTab) {
            DialerTab.CONTACTS ->
                !state.isContactsSelectionMode &&
                    !state.isReorderingFavorite &&
                    state.pendingMultiTapKey == null &&
                    state.hasContactsPermission &&
                    state.filteredContacts.isNotEmpty()
            DialerTab.RECENTS ->
                !state.isRecentsSelectionMode &&
                    state.pendingRecentMultiTapKey == null &&
                    state.hasCallLogPermission &&
                    state.filteredRecentCalls.isNotEmpty()
            DialerTab.KEYPAD -> false
        }
    }

    fun handleHardwareKeyEvent(keyCode: Int, action: Int, repeatCount: Int): Boolean {
        val isCenterKey = keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
            keyCode == KeyEvent.KEYCODE_ENTER ||
            keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER

        if (action == KeyEvent.ACTION_UP) {
            if (keyCode == KeyEvent.KEYCODE_0 || keyCode == KeyEvent.KEYCODE_NUMPAD_0) {
                zeroLongPressConverted = false
            }
            if (keyCode == KeyEvent.KEYCODE_DPAD_UP || keyCode == KeyEvent.KEYCODE_DPAD_DOWN) {
                lastVerticalNavAtMs = Long.MIN_VALUE
            }
            if (isCenterKey) {
                val shouldTriggerShortPress = centerShortPressPending && !centerLongPressHandled
                centerShortPressPending = false
                centerLongPressHandled = false
                val wasConsumed = consumedDownKeys.remove(keyCode)
                if (wasConsumed && shouldTriggerShortPress && canTriggerCenterLongPressSelection(_uiState.value)) {
                    onCenterOkPressed()
                }
                return wasConsumed
            }
            return consumedDownKeys.remove(keyCode)
        }

        if (action != KeyEvent.ACTION_DOWN) {
            return false
        }

        if (!isCenterKey) {
            centerShortPressPending = false
        }

        val handled = when (keyCode) {
            KeyEvent.KEYCODE_DPAD_UP -> {
                if (shouldTriggerVerticalStep(repeatCount)) {
                    onMoveSelectionUp()
                }
                true
            }
            KeyEvent.KEYCODE_DPAD_DOWN -> {
                if (shouldTriggerVerticalStep(repeatCount)) {
                    onMoveSelectionDown()
                }
                true
            }
            KeyEvent.KEYCODE_DPAD_LEFT -> {
                if (repeatCount == 0) {
                    val state = _uiState.value
                    when {
                        state.deleteContactConfirmation != null -> {
                            _uiState.update { s ->
                                s.copy(deleteContactConfirmation = s.deleteContactConfirmation?.copy(focusedButtonIndex = 0))
                            }
                        }
                        state.contactEditDraft != null -> {
                            commitEditPendingMultiTap()
                            when (state.contactEditDraft.activeField) {
                                EditContactField.SAVE_ACCOUNT -> cycleEditContactSaveTarget(-1)
                                EditContactField.FAVORITE -> toggleEditContactFavorite()
                                EditContactField.ACTIONS -> {
                                    _uiState.update { s ->
                                        s.copy(contactEditDraft = s.contactEditDraft?.copy(focusedButtonIndex = 1))
                                    }
                                }
                                else -> Unit
                            }
                        }
                        state.newContactDraft != null -> {
                            commitDraftPendingMultiTap()
                            when (state.newContactDraft.activeField) {
                                NewContactField.SAVE_ACCOUNT -> cycleNewContactSaveTarget(-1)
                                NewContactField.FAVORITE -> toggleNewContactFavorite()
                                NewContactField.ACTIONS -> {
                                    _uiState.update { s ->
                                        s.copy(newContactDraft = s.newContactDraft?.copy(focusedButtonIndex = 1))
                                    }
                                }
                                else -> Unit
                            }
                        }
                        state.contactsOptionsMenu != null -> {
                            if (state.contactsOptionsMenu.page == OptionsMenuPage.LANGUAGE_PICKER) {
                                backFromLanguagePicker()
                            }
                        }
                        state.activeContactDialog != null -> {
                            if (state.selectedDialogAction == ContactDialogAction.CALL) {
                                _uiState.update { s ->
                                    s.copy(selectedDialogAction = ContactDialogAction.CLOSE)
                                }
                            }
                        }
                        state.isReorderingFavorite -> Unit
                        state.activeTab == DialerTab.CONTACTS && state.isContactsSelectionMode -> Unit
                        state.activeTab == DialerTab.RECENTS && state.isRecentsSelectionMode -> Unit
                        else -> moveTabLeft()
                    }
                }
                true
            }
            KeyEvent.KEYCODE_DPAD_RIGHT -> {
                if (repeatCount == 0) {
                    val state = _uiState.value
                    when {
                        state.deleteContactConfirmation != null -> {
                            _uiState.update { s ->
                                s.copy(deleteContactConfirmation = s.deleteContactConfirmation?.copy(focusedButtonIndex = 1))
                            }
                        }
                        state.contactEditDraft != null -> {
                            commitEditPendingMultiTap()
                            when (state.contactEditDraft.activeField) {
                                EditContactField.SAVE_ACCOUNT -> cycleEditContactSaveTarget(1)
                                EditContactField.FAVORITE -> toggleEditContactFavorite()
                                EditContactField.ACTIONS -> {
                                    _uiState.update { s ->
                                        s.copy(contactEditDraft = s.contactEditDraft?.copy(focusedButtonIndex = 0))
                                    }
                                }
                                else -> Unit
                            }
                        }
                        state.newContactDraft != null -> {
                            commitDraftPendingMultiTap()
                            when (state.newContactDraft.activeField) {
                                NewContactField.SAVE_ACCOUNT -> cycleNewContactSaveTarget(1)
                                NewContactField.FAVORITE -> toggleNewContactFavorite()
                                NewContactField.ACTIONS -> {
                                    _uiState.update { s ->
                                        s.copy(newContactDraft = s.newContactDraft?.copy(focusedButtonIndex = 0))
                                    }
                                }
                                else -> Unit
                            }
                        }
                        state.contactsOptionsMenu != null -> {
                            if (state.contactsOptionsMenu.page == OptionsMenuPage.MAIN &&
                                state.contactsOptionsMenu.selectedAction == ContactsOptionsAction.LANGUAGE
                            ) {
                                openLanguagePicker()
                            }
                        }
                        state.activeContactDialog != null -> {
                            if (state.selectedDialogAction == ContactDialogAction.CLOSE) {
                                _uiState.update { s ->
                                    s.copy(selectedDialogAction = ContactDialogAction.CALL)
                                }
                            }
                        }
                        state.isReorderingFavorite -> Unit
                        state.activeTab == DialerTab.CONTACTS && state.isContactsSelectionMode -> Unit
                        state.activeTab == DialerTab.RECENTS && state.isRecentsSelectionMode -> Unit
                        else -> moveTabRight()
                    }
                }
                true
            }

            KeyEvent.KEYCODE_CALL -> {
                if (repeatCount == 0) {
                    onCallActionPressed()
                }
                true
            }

            KeyEvent.KEYCODE_DPAD_CENTER,
            KeyEvent.KEYCODE_ENTER,
            KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                if (repeatCount == 0) {
                    centerLongPressHandled = false
                    val state = _uiState.value
                    if (canTriggerCenterLongPressSelection(state)) {
                        // Defer opening the contact menu until ACTION_UP so a long-press
                        // enters multi-selection cleanly without flashing the menu first.
                        centerShortPressPending = true
                    } else {
                        centerShortPressPending = false
                        onCenterOkPressed()
                    }
                } else if (repeatCount >= 1 && !centerLongPressHandled && centerShortPressPending) {
                    val state = _uiState.value
                    if (canTriggerCenterLongPressSelection(state)) {
                        centerLongPressHandled = true
                        centerShortPressPending = false
                        when (state.activeTab) {
                            DialerTab.RECENTS -> enterRecentsSelectionMode(state.selectedRecentIndex)
                            DialerTab.CONTACTS -> enterContactsSelectionMode(state.selectedContactIndex)
                            DialerTab.KEYPAD -> Unit
                        }
                    }
                }
                true
            }

            KeyEvent.KEYCODE_SOFT_LEFT,
            KeyEvent.KEYCODE_MENU -> {
                if (repeatCount == 0) {
                    val state = _uiState.value
                    when {
                        state.deleteContactConfirmation != null -> confirmDeleteContact()
                        state.contactEditDraft != null -> saveEditedContact()
                        state.newContactDraft != null -> saveNewContact()
                        state.contactsOptionsMenu != null -> dismissContactsOptionsMenu()
                        state.activeContactDialog != null -> dismissContactDialog()
                        state.isReorderingFavorite -> confirmReorderFavorite()
                        state.activeTab == DialerTab.CONTACTS && state.isContactsSelectionMode -> deleteSelectedContacts()
                        state.activeTab == DialerTab.RECENTS && state.isRecentsSelectionMode -> deleteSelectedRecents()
                        state.activeTab == DialerTab.KEYPAD && state.canCreateNewContactFromDialer ->
                            openNewContactFromDialer()
                        state.activeTab == DialerTab.CONTACTS || state.activeTab == DialerTab.RECENTS ->
                            openContactsOptionsMenu()
                        else -> {
                            val tabs = DialerTab.entries
                            val nextIdx = (tabs.indexOf(state.activeTab) + 1) % tabs.size
                            selectTab(tabs[nextIdx])
                        }
                    }
                }
                true
            }

            KeyEvent.KEYCODE_DEL,
            KeyEvent.KEYCODE_FORWARD_DEL,
            KeyEvent.KEYCODE_SOFT_RIGHT -> {
                if (repeatCount == 0) {
                    onBackspace()
                } else if (repeatCount == 3) {
                    onClearAll()
                }
                true
            }
            KeyEvent.KEYCODE_CLEAR -> {
                if (repeatCount == 0) {
                    onClearAll()
                }
                true
            }

            KeyEvent.KEYCODE_BACK -> handleBackKey(repeatCount)

            KeyEvent.KEYCODE_ENDCALL -> {
                val state = _uiState.value
                when {
                    state.deleteContactConfirmation != null -> {
                        if (repeatCount == 0) dismissDeleteConfirmation()
                        true
                    }
                    state.contactEditDraft != null -> {
                        if (repeatCount == 0) dismissContactEdit()
                        true
                    }
                    state.newContactDraft != null -> {
                        if (repeatCount == 0) dismissNewContactDraft()
                        true
                    }
                    state.contactsOptionsMenu != null -> {
                        if (repeatCount == 0) dismissContactsOptionsMenu()
                        true
                    }
                    state.activeContactDialog != null -> {
                        if (repeatCount == 0) dismissContactDialog()
                        true
                    }
                    state.isReorderingFavorite -> {
                        if (repeatCount == 0) cancelReorderFavorite()
                        true
                    }
                    state.activeTab == DialerTab.CONTACTS && state.isContactsSelectionMode -> {
                        if (repeatCount == 0) exitContactsSelectionMode()
                        true
                    }
                    state.activeTab == DialerTab.RECENTS && state.isRecentsSelectionMode -> {
                        if (repeatCount == 0) exitRecentsSelectionMode()
                        true
                    }
                    state.activeTab == DialerTab.KEYPAD && state.dialedNumber.isNotEmpty() -> {
                        if (repeatCount == 0) onClearAll()
                        true
                    }
                    state.activeTab == DialerTab.CONTACTS && state.contactFilterQuery.isNotEmpty() -> {
                        if (repeatCount == 0) onClearAll()
                        true
                    }
                    state.activeTab == DialerTab.RECENTS && state.recentFilterQuery.isNotEmpty() -> {
                        if (repeatCount == 0) onClearAll()
                        true
                    }
                    else -> false
                }
            }

            KeyEvent.KEYCODE_0,
            KeyEvent.KEYCODE_NUMPAD_0 -> {
                if (repeatCount == 0) {
                    zeroLongPressConverted = false
                    onDigitPressed('0')
                } else if (repeatCount >= 1 && !zeroLongPressConverted) {
                    zeroLongPressConverted = true
                    onLongPressZero()
                }
                true
            }

            KeyEvent.KEYCODE_1, KeyEvent.KEYCODE_NUMPAD_1 -> handleSinglePressDigit('1', repeatCount)
            KeyEvent.KEYCODE_2, KeyEvent.KEYCODE_NUMPAD_2 -> handleSinglePressDigit('2', repeatCount)
            KeyEvent.KEYCODE_3, KeyEvent.KEYCODE_NUMPAD_3 -> handleSinglePressDigit('3', repeatCount)
            KeyEvent.KEYCODE_4, KeyEvent.KEYCODE_NUMPAD_4 -> handleSinglePressDigit('4', repeatCount)
            KeyEvent.KEYCODE_5, KeyEvent.KEYCODE_NUMPAD_5 -> handleSinglePressDigit('5', repeatCount)
            KeyEvent.KEYCODE_6, KeyEvent.KEYCODE_NUMPAD_6 -> handleSinglePressDigit('6', repeatCount)
            KeyEvent.KEYCODE_7, KeyEvent.KEYCODE_NUMPAD_7 -> handleSinglePressDigit('7', repeatCount)
            KeyEvent.KEYCODE_8, KeyEvent.KEYCODE_NUMPAD_8 -> handleSinglePressDigit('8', repeatCount)
            KeyEvent.KEYCODE_9, KeyEvent.KEYCODE_NUMPAD_9 -> handleSinglePressDigit('9', repeatCount)
            KeyEvent.KEYCODE_STAR, KeyEvent.KEYCODE_NUMPAD_MULTIPLY -> handleSinglePressDigit('*', repeatCount)
            KeyEvent.KEYCODE_POUND -> handleSinglePressDigit('#', repeatCount)
            KeyEvent.KEYCODE_PLUS -> handleSinglePressDigit('+', repeatCount)

            else -> false
        }

        if (handled) {
            consumedDownKeys.add(keyCode)
        }
        return handled
    }

    private fun handleSinglePressDigit(digit: Char, repeatCount: Int): Boolean {
        if (repeatCount == 0) {
            onDigitPressed(digit)
        }
        return true
    }

    private fun handleBackKey(repeatCount: Int): Boolean {
        val state = _uiState.value
        val draft = state.newContactDraft
        return when {
            state.deleteContactConfirmation != null -> {
                if (repeatCount == 0) dismissDeleteConfirmation()
                true
            }
            state.contactEditDraft != null -> {
                val editDraft = state.contactEditDraft
                val hasActiveContent = when (editDraft.activeField) {
                    EditContactField.FIRST_NAME -> editDraft.firstNameDisplay.isNotEmpty()
                    EditContactField.LAST_NAME -> editDraft.lastNameDisplay.isNotEmpty()
                    EditContactField.PHONE_NUMBER -> editDraft.phoneNumber.isNotEmpty()
                    EditContactField.SAVE_ACCOUNT,
                    EditContactField.FAVORITE,
                    EditContactField.ACTIONS -> false
                }
                if (hasActiveContent) {
                    if (repeatCount == 0) handleEditBackspace()
                    else if (repeatCount == 3) clearEditField(editDraft.activeField)
                } else {
                    if (repeatCount == 0) dismissContactEdit()
                }
                true
            }
            draft != null -> {
                val hasActiveContent = when (draft.activeField) {
                    NewContactField.FIRST_NAME -> draft.firstNameDisplay.isNotEmpty()
                    NewContactField.LAST_NAME -> draft.lastNameDisplay.isNotEmpty()
                    NewContactField.SAVE_ACCOUNT,
                    NewContactField.FAVORITE,
                    NewContactField.ACTIONS -> false
                }
                if (hasActiveContent) {
                    if (repeatCount == 0) handleDraftBackspace()
                    else if (repeatCount == 3) clearNewContactField(draft.activeField)
                } else {
                    if (repeatCount == 0) dismissNewContactDraft()
                }
                true
            }
            state.contactsOptionsMenu != null -> {
                if (repeatCount == 0) {
                    if (state.contactsOptionsMenu.page == OptionsMenuPage.LANGUAGE_PICKER) {
                        backFromLanguagePicker()
                    } else {
                        dismissContactsOptionsMenu()
                    }
                }
                true
            }
            state.activeContactDialog != null -> {
                if (repeatCount == 0) dismissContactDialog()
                true
            }
            state.isReorderingFavorite -> {
                if (repeatCount == 0) cancelReorderFavorite()
                true
            }
            state.activeTab == DialerTab.CONTACTS && state.isContactsSelectionMode -> {
                if (repeatCount == 0) exitContactsSelectionMode()
                true
            }
            state.activeTab == DialerTab.RECENTS && state.isRecentsSelectionMode -> {
                if (repeatCount == 0) exitRecentsSelectionMode()
                true
            }
            state.activeTab == DialerTab.CONTACTS && state.contactFilterQuery.isNotEmpty() -> {
                if (repeatCount == 0) onBackspace()
                else if (repeatCount == 3) onClearAll()
                true
            }
            state.activeTab == DialerTab.RECENTS && state.recentFilterQuery.isNotEmpty() -> {
                if (repeatCount == 0) onBackspace()
                else if (repeatCount == 3) onClearAll()
                true
            }
            state.activeTab == DialerTab.KEYPAD && state.dialedNumber.isNotEmpty() -> {
                if (repeatCount == 0) onBackspace()
                else if (repeatCount == 3) onClearAll()
                true
            }
            state.activeTab == DialerTab.RECENTS -> {
                if (repeatCount == 0) selectTab(DialerTab.CONTACTS)
                true
            }
            else -> false
        }
    }

    private fun resolveRecentContact(recent: RecentCall): Contact {
        return PhoneCallHelper.findContactByNumber(_uiState.value.allContacts, recent.phoneNumber)
            ?: recent.toTransientContact()
    }

    private fun RecentCall.toTransientContact(): Contact = Contact(
        id = "recent_$id",
        contactId = -1L,
        displayName = displayName.ifBlank { phoneNumber },
        phoneNumber = phoneNumber,
        normalizedNumber = normalizedNumber,
        phoneType = PhoneType.OTHER,
        initials = T9Matcher.computeInitials(displayName.ifBlank { phoneNumber }),
    )

    private fun shouldTriggerVerticalStep(repeatCount: Int): Boolean {
        val now = clockMillis()
        if (repeatCount == 0) {
            lastVerticalNavAtMs = now
            return true
        }
        val elapsed = now - lastVerticalNavAtMs
        if (lastVerticalNavAtMs == Long.MIN_VALUE || elapsed >= DPAD_HOLD_STEP_INTERVAL_MS) {
            lastVerticalNavAtMs = now
            return true
        }
        return false
    }

    private fun clampIndex(index: Int, size: Int): Int {
        return if (size <= 0) 0 else index.coerceIn(0, size - 1)
    }

    companion object {
        const val MULTI_TAP_TIMEOUT_MS = 850L
        const val DELETE_CONFIRM_SECONDS = 5
        const val DPAD_HOLD_STEP_INTERVAL_MS = 165L
        private const val MAX_CONTACT_QUERY_LENGTH = 28
        private const val MAX_CONTACT_NAME_LENGTH = 40
    }

    class Factory(private val repository: ContactsRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return DialerViewModel(repository) as T
        }
    }
}
