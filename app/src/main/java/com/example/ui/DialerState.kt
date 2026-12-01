package com.example.ui

import androidx.annotation.StringRes
import com.example.data.Contact
import com.example.data.ContactMatch
import com.example.data.ContactSaveTarget
import com.example.data.PhoneCallHelper
import com.example.data.RecentCall
import com.example.i18n.AppLanguage

enum class DialerTab {
    KEYPAD,
    CONTACTS,
    RECENTS,
}

enum class ContactDialogAction {
    CALL,
    EDIT,
    REORDER_FAVORITE,
    SEND_SMS,
    DELETE,
    CLOSE,
}

enum class ContactsOptionsAction {
    REFRESH,
    SELECT,
    LANGUAGE,
    CLOSE,
}

enum class OptionsMenuPage {
    MAIN,
    LANGUAGE_PICKER,
}

data class ContactsOptionsMenuState(
    val page: OptionsMenuPage = OptionsMenuPage.MAIN,
    val selectedAction: ContactsOptionsAction = ContactsOptionsAction.REFRESH,
    val focusedLanguageIndex: Int = 0,
)

data class StatusBanner(
    @StringRes val resId: Int? = null,
    val formatArgs: List<Any> = emptyList(),
    val fallbackText: String = "",
)

enum class EditContactField {
    FIRST_NAME,
    LAST_NAME,
    PHONE_NUMBER,
    SAVE_ACCOUNT,
    FAVORITE,
    ACTIONS,
}

enum class NewContactField {
    FIRST_NAME,
    LAST_NAME,
    SAVE_ACCOUNT,
    FAVORITE,
    ACTIONS,
}

data class ContactEditDraft(
    val contactId: Long,
    val rawContactId: Long = -1L,
    val nameDataId: Long? = null,
    val phoneDataId: Long? = null,
    val firstNameCommitted: String = "",
    val lastNameCommitted: String = "",
    val phoneNumber: String = "",
    val selectedTarget: ContactSaveTarget = ContactSaveTarget.device(),
    val isStarred: Boolean = false,
    val activeField: EditContactField = EditContactField.FIRST_NAME,
    val pendingKey: Char? = null,
    val pendingIndex: Int = 0,
    val pendingCandidates: List<Char> = emptyList(),
    val focusedButtonIndex: Int = 0, // 0 = Salva, 1 = Annulla
    val isLoading: Boolean = false,
    val isSaving: Boolean = false,
) {
    val isNewContact: Boolean
        get() = contactId <= 0L

    val availableFields: List<EditContactField>
        get() = if (isNewContact) {
            listOf(
                EditContactField.FIRST_NAME,
                EditContactField.LAST_NAME,
                EditContactField.PHONE_NUMBER,
                EditContactField.SAVE_ACCOUNT,
                EditContactField.FAVORITE,
                EditContactField.ACTIONS,
            )
        } else {
            listOf(
                EditContactField.FIRST_NAME,
                EditContactField.LAST_NAME,
                EditContactField.PHONE_NUMBER,
                EditContactField.FAVORITE,
                EditContactField.ACTIONS,
            )
        }

    val pendingChar: Char?
        get() = pendingCandidates.getOrNull(pendingIndex)

    val firstNameDisplay: String
        get() = if (activeField == EditContactField.FIRST_NAME && pendingChar != null) {
            firstNameCommitted + pendingChar
        } else {
            firstNameCommitted
        }

    val lastNameDisplay: String
        get() = if (activeField == EditContactField.LAST_NAME && pendingChar != null) {
            lastNameCommitted + pendingChar
        } else {
            lastNameCommitted
        }

    val combinedFullName: String
        get() = listOf(firstNameDisplay.trim(), lastNameDisplay.trim())
            .filter { it.isNotEmpty() }
            .joinToString(" ")
}

data class DeleteContactConfirmation(
    val contact: Contact,
    val secondsRemaining: Int = 5,
    val totalSeconds: Int = 5,
    val focusedButtonIndex: Int = 0, // 0 = Annulla, 1 = Elimina
    val isDeleting: Boolean = false,
)

data class NewContactDraft(
    val phoneNumber: String,
    val firstNameCommitted: String = "",
    val lastNameCommitted: String = "",
    val selectedTarget: ContactSaveTarget = ContactSaveTarget.device(),
    val isStarred: Boolean = false,
    val activeField: NewContactField = NewContactField.FIRST_NAME,
    val pendingKey: Char? = null,
    val pendingIndex: Int = 0,
    val pendingCandidates: List<Char> = emptyList(),
    val isSaving: Boolean = false,
    val focusedButtonIndex: Int = 0, // 0 = Salva, 1 = Annulla
) {
    val pendingChar: Char?
        get() = pendingCandidates.getOrNull(pendingIndex)

    val firstNameDisplay: String
        get() = if (activeField == NewContactField.FIRST_NAME && pendingChar != null) {
            firstNameCommitted + pendingChar
        } else {
            firstNameCommitted
        }

    val lastNameDisplay: String
        get() = if (activeField == NewContactField.LAST_NAME && pendingChar != null) {
            lastNameCommitted + pendingChar
        } else {
            lastNameCommitted
        }

    val fullName: String
        get() = listOf(firstNameDisplay.trim(), lastNameDisplay.trim())
            .filter { it.isNotEmpty() }
            .joinToString(" ")
}

data class DialerUiState(
    val activeTab: DialerTab = DialerTab.CONTACTS,
    val dialedNumber: String = "",
    val lastDialedNumber: String = "",
    // Contacts state with custom Multi-Tap ABC text search
    val allContacts: List<Contact> = emptyList(),
    val isLoadingContacts: Boolean = false,
    val hasContactsPermission: Boolean = false,
    val hasWriteContactsPermission: Boolean = false,
    val googleAccountName: String? = null,
    val availableSaveTargets: List<ContactSaveTarget> = listOf(ContactSaveTarget.device()),
    val contactSearchCommitted: String = "",
    val pendingMultiTapKey: Char? = null,
    val pendingMultiTapIndex: Int = 0,
    val pendingMultiTapCandidates: List<Char> = emptyList(),
    val filteredContacts: List<ContactMatch> = emptyList(),
    val selectedContactIndex: Int = 0,
    val isContactsSelectionMode: Boolean = false,
    val selectedContactIdsForDeletion: Set<Long> = emptySet(),
    val isDeletingContacts: Boolean = false,
    // Custom favorite ordering & active in-list reorder mode
    val favoriteOrder: List<String> = emptyList(),
    val reorderingFavoriteKey: String? = null,
    val favoriteOrderBeforeReorder: List<String>? = null,
    // Recents (Call Log) state with on-demand Multi-Tap ABC search
    val recentCalls: List<RecentCall> = emptyList(),
    val filteredRecentCalls: List<RecentCall> = emptyList(),
    val recentSearchCommitted: String = "",
    val pendingRecentMultiTapKey: Char? = null,
    val pendingRecentMultiTapIndex: Int = 0,
    val pendingRecentMultiTapCandidates: List<Char> = emptyList(),
    val isLoadingRecents: Boolean = false,
    val hasCallLogPermission: Boolean = false,
    val hasWriteCallLogPermission: Boolean = false,
    val selectedRecentIndex: Int = 0,
    val isRecentsSelectionMode: Boolean = false,
    val selectedRecentIdsForDeletion: Set<String> = emptySet(),
    val isDeletingRecents: Boolean = false,
    // Phone call permission & Default Dialer role
    val hasCallPermission: Boolean = false,
    val isDefaultDialer: Boolean = true,
    // Keypad T9 search state
    val keypadMatches: List<ContactMatch> = emptyList(),
    val selectedKeypadMatchIndex: Int? = null,
    val isNewContactButtonFocused: Boolean = false,
    // Quick-action overlay triggered by OK/DPAD_CENTER or second touch tap
    val activeContactDialog: Contact? = null,
    val selectedDialogAction: ContactDialogAction = ContactDialogAction.EDIT,
    // Simple Edit Contact form overlay (Nome, Cognome, Numero)
    val contactEditDraft: ContactEditDraft? = null,
    // Delete Contact confirmation overlay (5-second auto-close)
    val deleteContactConfirmation: DeleteContactConfirmation? = null,
    // New Contact in-app overlay from Keypad (saves to Google account by default)
    val newContactDraft: NewContactDraft? = null,
    // Contacts Options & Language Selection overlay
    val selectedLanguage: AppLanguage = AppLanguage.SYSTEM,
    val contactsOptionsMenu: ContactsOptionsMenuState? = null,
    // Transient feedback
    val statusBannerMessage: StatusBanner? = null,
    val lastPressedKeyChar: Char? = null,
) {
    val statusBanner: String?
        get() = statusBannerMessage?.fallbackText

    val pendingMultiTapChar: Char?
        get() = pendingMultiTapCandidates.getOrNull(pendingMultiTapIndex)

    val contactFilterQuery: String
        get() = pendingMultiTapChar?.let { contactSearchCommitted + it } ?: contactSearchCommitted

    val pendingRecentMultiTapChar: Char?
        get() = pendingRecentMultiTapCandidates.getOrNull(pendingRecentMultiTapIndex)

    val recentFilterQuery: String
        get() = pendingRecentMultiTapChar?.let { recentSearchCommitted + it } ?: recentSearchCommitted

    val isReorderingFavorite: Boolean
        get() = reorderingFavoriteKey != null

    val upperDialogActions: List<ContactDialogAction>
        get() {
            val contact = activeContactDialog ?: return emptyList()
            return if (contact.contactId > 0L) {
                buildList {
                    add(ContactDialogAction.EDIT)
                    if (contact.isStarred) {
                        add(ContactDialogAction.REORDER_FAVORITE)
                    }
                    add(ContactDialogAction.SEND_SMS)
                    add(ContactDialogAction.DELETE)
                }
            } else {
                listOf(
                    ContactDialogAction.EDIT,
                    ContactDialogAction.SEND_SMS,
                )
            }
        }

    val availableDialogActions: List<ContactDialogAction>
        get() {
            if (activeContactDialog == null) return emptyList()
            return upperDialogActions + listOf(ContactDialogAction.CLOSE, ContactDialogAction.CALL)
        }

    val canCreateNewContactFromDialer: Boolean
        get() {
            val num = dialedNumber.trim()
            if (num.length < 3) return false
            if (num.startsWith("*") || num.startsWith("#")) return false
            if (!num.any { it.isDigit() }) return false
            return !PhoneCallHelper.isNumberSaved(allContacts, num)
        }

    val selectedContact: Contact?
        get() = filteredContacts.getOrNull(selectedContactIndex)?.contact

    val selectedKeypadContact: Contact?
        get() = selectedKeypadMatchIndex?.let { keypadMatches.getOrNull(it)?.contact }

    val selectedRecentCall: RecentCall?
        get() = filteredRecentCalls.getOrNull(selectedRecentIndex)
}

sealed interface DialerEvent {
    data class PlaceCall(val phoneNumber: String, val displayLabel: String) : DialerEvent
    data class OpenSms(val phoneNumber: String) : DialerEvent
    data class PlayDtmf(val digit: Char) : DialerEvent
    data object RequestAllPermissions : DialerEvent
    data object RequestWriteContactsPermission : DialerEvent
    data object RequestWriteCallLogPermission : DialerEvent
    data object RequestDefaultDialer : DialerEvent
    data object OpenActiveCall : DialerEvent
    data class RequestCallPermissionThenCall(val phoneNumber: String, val displayLabel: String) : DialerEvent
}
