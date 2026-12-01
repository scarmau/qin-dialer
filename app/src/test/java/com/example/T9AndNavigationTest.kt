package com.example

import android.view.KeyEvent
import com.example.data.CallDirection
import com.example.data.Contact
import com.example.data.ContactSaveTarget
import com.example.data.PhoneType
import com.example.data.RecentCall
import com.example.data.T9Matcher
import com.example.i18n.AppLanguage
import com.example.ui.ContactDialogAction
import com.example.ui.ContactsOptionsAction
import com.example.ui.DialerEvent
import com.example.ui.DialerTab
import com.example.ui.DialerViewModel
import com.example.ui.EditContactField
import com.example.ui.NewContactField
import com.example.ui.OptionsMenuPage
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class T9AndNavigationTest {

    private val testDispatcher = StandardTestDispatcher()

    private val sampleContacts = listOf(
        Contact(
            id = "1",
            contactId = 1L,
            displayName = "Anna Bianchi",
            phoneNumber = "+39 333 111 2222",
            normalizedNumber = "+393331112222",
            phoneType = PhoneType.MOBILE,
            initials = "AB",
        ),
        Contact(
            id = "2",
            contactId = 2L,
            displayName = "Marco Rossi",
            phoneNumber = "347 555 6677",
            normalizedNumber = "3475556677",
            phoneType = PhoneType.MOBILE,
            initials = "MR",
        ),
        Contact(
            id = "3",
            contactId = 3L,
            displayName = "Niccolò Verdi",
            phoneNumber = "02 9876 5432",
            normalizedNumber = "0298765432",
            phoneType = PhoneType.HOME,
            initials = "NV",
        ),
    )

    private val sampleRecents = listOf(
        RecentCall(
            id = "r1",
            displayName = "Marco Rossi",
            phoneNumber = "347 555 6677",
            normalizedNumber = "3475556677",
            direction = CallDirection.MISSED,
            timestampMillis = 1_700_000_000_000L,
            durationSeconds = 0L,
        ),
        RecentCall(
            id = "r2",
            displayName = "Anna Bianchi",
            phoneNumber = "+39 333 111 2222",
            normalizedNumber = "+393331112222",
            direction = CallDirection.OUTGOING,
            timestampMillis = 1_699_999_000_000L,
            durationSeconds = 42L,
        ),
    )

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `word search matches accent-insensitive prefixes and surnames`() {
        val accented = T9Matcher.filterByText(sampleContacts, "niccolo")
        assertEquals(1, accented.size)
        assertEquals("Niccolò Verdi", accented[0].contact.displayName)

        val surname = T9Matcher.filterByText(sampleContacts, "ros")
        assertEquals(1, surname.size)
        assertEquals("Marco Rossi", surname[0].contact.displayName)

        val multiWord = T9Matcher.filterByText(sampleContacts, "ma ro")
        assertEquals(1, multiWord.size)
        assertEquals("Marco Rossi", multiWord[0].contact.displayName)
    }

    @Test
    fun `computeInitials handles emojis without broken surrogates or question marks`() {
        assertEquals("MA", T9Matcher.computeInitials("Mamma ❤️"))
        assertEquals("MR", T9Matcher.computeInitials("😊 Mario Rossi"))
        assertEquals("MR", T9Matcher.computeInitials("Mario Rossi 🏠"))
        assertEquals("CA", T9Matcher.computeInitials("📞Casa"))
        assertEquals("😊", T9Matcher.computeInitials("😊"))
        assertEquals("❤️", T9Matcher.computeInitials("❤️"))
    }

    @Test
    fun `contacts multi-tap cycles letters, confirms on timeout, and filters contacts by word`() = runTest(testDispatcher) {
        val vm = DialerViewModel(contactsRepository = null)
        vm.syncPermissions(hasContacts = true, hasCallLog = true, hasCall = true)
        vm.setContactsInternal(sampleContacts)
        vm.selectTab(DialerTab.CONTACTS)

        // Press 2 once -> 'a' pending
        pressKey(vm, KeyEvent.KEYCODE_2)
        assertEquals("a", vm.uiState.value.contactFilterQuery)
        assertEquals('a', vm.uiState.value.pendingMultiTapChar)

        // Press 2 again quickly -> cycles to 'b' (matches Anna Bianchi by surname Bianchi)
        pressKey(vm, KeyEvent.KEYCODE_2)
        assertEquals("b", vm.uiState.value.contactFilterQuery)
        assertEquals('b', vm.uiState.value.pendingMultiTapChar)
        assertEquals("Anna Bianchi", vm.uiState.value.filteredContacts.first().contact.displayName)

        // Press 2 again -> 'c', again -> '2', again -> wraps to 'a'
        pressKey(vm, KeyEvent.KEYCODE_2)
        assertEquals("c", vm.uiState.value.contactFilterQuery)
        pressKey(vm, KeyEvent.KEYCODE_2)
        assertEquals("2", vm.uiState.value.contactFilterQuery)
        pressKey(vm, KeyEvent.KEYCODE_2)
        assertEquals("a", vm.uiState.value.contactFilterQuery)

        // Wait past MULTI_TAP_TIMEOUT_MS -> 'a' is auto-confirmed
        advanceTimeBy(DialerViewModel.MULTI_TAP_TIMEOUT_MS + 50L)
        assertEquals("a", vm.uiState.value.contactSearchCommitted)
        assertNull(vm.uiState.value.pendingMultiTapChar)

        // Now type 'n' (6 twice), fast-confirm with '#', then 'n' (6 twice), then 'a' (2 once) -> "anna"
        pressKey(vm, KeyEvent.KEYCODE_6) // m
        pressKey(vm, KeyEvent.KEYCODE_6) // n
        assertEquals("an", vm.uiState.value.contactFilterQuery)
        pressKey(vm, KeyEvent.KEYCODE_POUND) // fast confirm
        assertNull(vm.uiState.value.pendingMultiTapChar)
        assertEquals("an", vm.uiState.value.contactSearchCommitted)

        pressKey(vm, KeyEvent.KEYCODE_6) // m
        pressKey(vm, KeyEvent.KEYCODE_6) // n
        pressKey(vm, KeyEvent.KEYCODE_2) // different key auto-confirms 'n' and puts 'a' pending
        assertEquals("ann", vm.uiState.value.contactSearchCommitted)
        assertEquals('a', vm.uiState.value.pendingMultiTapChar)
        assertEquals("anna", vm.uiState.value.contactFilterQuery)
        assertEquals(1, vm.uiState.value.filteredContacts.size)
        assertEquals("Anna Bianchi", vm.uiState.value.filteredContacts[0].contact.displayName)

        // Backspace deletes pending 'a' first, leaving committed "ann"
        pressKey(vm, KeyEvent.KEYCODE_DEL)
        assertNull(vm.uiState.value.pendingMultiTapChar)
        assertEquals("ann", vm.uiState.value.contactFilterQuery)
    }

    @Test
    fun `hardware dpad navigates across Telefono Contatti Recenti and green key calls`() = runTest(testDispatcher) {
        val vm = DialerViewModel(contactsRepository = null)
        vm.syncPermissions(hasContacts = true, hasCallLog = true, hasCall = true)
        vm.setContactsInternal(sampleContacts)
        vm.setRecentCallsInternal(sampleRecents)

        val collectedEvents = mutableListOf<DialerEvent>()
        val job = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.events.collect { collectedEvents.add(it) }
        }

        // App now opens directly on Contatti by default
        assertEquals(DialerTab.CONTACTS, vm.uiState.value.activeTab)

        // DPAD_LEFT moves to Telefono (KEYPAD), DPAD_RIGHT returns to Contatti
        pressKey(vm, KeyEvent.KEYCODE_DPAD_LEFT)
        assertEquals(DialerTab.KEYPAD, vm.uiState.value.activeTab)
        pressKey(vm, KeyEvent.KEYCODE_DPAD_RIGHT)
        assertEquals(DialerTab.CONTACTS, vm.uiState.value.activeTab)

        // Type "ma" (6 -> m, 2 -> a) to filter to Marco Rossi, then press Green Call key immediately
        pressKey(vm, KeyEvent.KEYCODE_6)
        pressKey(vm, KeyEvent.KEYCODE_2)
        assertEquals("ma", vm.uiState.value.contactFilterQuery)
        assertEquals("Marco Rossi", vm.uiState.value.selectedContact?.displayName)

        pressKey(vm, KeyEvent.KEYCODE_CALL)
        assertEquals("3475556677", collectedEvents.filterIsInstance<DialerEvent.PlaceCall>().last().phoneNumber)

        // Contatti -> DPAD_RIGHT -> Recenti
        pressKey(vm, KeyEvent.KEYCODE_DPAD_RIGHT)
        assertEquals(DialerTab.RECENTS, vm.uiState.value.activeTab)

        pressKey(vm, KeyEvent.KEYCODE_DPAD_DOWN)
        assertEquals("Anna Bianchi", vm.uiState.value.selectedRecentCall?.displayName)

        pressKey(vm, KeyEvent.KEYCODE_CALL)
        assertEquals("+393331112222", collectedEvents.filterIsInstance<DialerEvent.PlaceCall>().last().phoneNumber)

        job.cancel()
    }

    @Test
    fun `app starts on contacts tab with starred favorites pinned at the top`() = runTest(testDispatcher) {
        val vm = DialerViewModel(contactsRepository = null)
        assertEquals(DialerTab.CONTACTS, vm.uiState.value.activeTab)

        val contactsWithFavorite = listOf(
            sampleContacts[0], // Anna Bianchi (not starred)
            sampleContacts[1], // Marco Rossi (not starred)
            sampleContacts[2].copy(isStarred = true), // Niccolò Verdi (starred!)
        )
        vm.syncPermissions(hasContacts = true, hasCallLog = true, hasCall = true)
        vm.setContactsInternal(contactsWithFavorite)

        assertEquals(
            listOf("Niccolò Verdi", "Anna Bianchi", "Marco Rossi"),
            vm.uiState.value.filteredContacts.map { it.contact.displayName },
        )
        assertEquals(0, vm.uiState.value.selectedContactIndex)
        assertEquals("Niccolò Verdi", vm.uiState.value.selectedContact?.displayName)
    }

    @Test
    fun `keypad physical zero long press inserts plus and back deletes digits`() = runTest(testDispatcher) {
        val vm = DialerViewModel(contactsRepository = null)
        vm.syncPermissions(hasContacts = true, hasCallLog = true, hasCall = true)
        vm.setContactsInternal(sampleContacts)
        vm.selectTab(DialerTab.KEYPAD)

        vm.handleHardwareKeyEvent(KeyEvent.KEYCODE_0, KeyEvent.ACTION_DOWN, 0)
        assertEquals("0", vm.uiState.value.dialedNumber)
        vm.handleHardwareKeyEvent(KeyEvent.KEYCODE_0, KeyEvent.ACTION_DOWN, 1)
        assertEquals("+", vm.uiState.value.dialedNumber)
        vm.handleHardwareKeyEvent(KeyEvent.KEYCODE_0, KeyEvent.ACTION_UP, 0)

        pressKey(vm, KeyEvent.KEYCODE_3)
        assertEquals("+3", vm.uiState.value.dialedNumber)

        assertTrue(vm.handleHardwareKeyEvent(KeyEvent.KEYCODE_BACK, KeyEvent.ACTION_DOWN, 0))
        vm.handleHardwareKeyEvent(KeyEvent.KEYCODE_BACK, KeyEvent.ACTION_UP, 0)
        assertEquals("+", vm.uiState.value.dialedNumber)

        assertTrue(vm.handleHardwareKeyEvent(KeyEvent.KEYCODE_BACK, KeyEvent.ACTION_DOWN, 0))
        vm.handleHardwareKeyEvent(KeyEvent.KEYCODE_BACK, KeyEvent.ACTION_UP, 0)
        assertEquals("", vm.uiState.value.dialedNumber)

        assertFalse(vm.handleHardwareKeyEvent(KeyEvent.KEYCODE_BACK, KeyEvent.ACTION_DOWN, 0))
    }

    @Test
    fun `unsaved number enables nuovo contatto and supports physical multi-tap name input`() = runTest(testDispatcher) {
        val vm = DialerViewModel(contactsRepository = null)
        vm.syncPermissions(hasContacts = true, hasWriteContacts = true, hasCallLog = true, hasCall = true)
        vm.setContactsInternal(sampleContacts)
        vm.selectTab(DialerTab.KEYPAD)

        // Saved number (3331112222 matches +393331112222) should NOT show Nuovo contatto
        "3331112222".forEach { vm.onDigitPressed(it, playTone = false) }
        assertFalse(vm.uiState.value.canCreateNewContactFromDialer)

        // Clear and dial an unsaved number
        vm.onClearAll()
        "3291234567".forEach { vm.onDigitPressed(it, playTone = false) }
        assertTrue(vm.uiState.value.canCreateNewContactFromDialer)

        // DPAD_DOWN focuses the "Nuovo contatto" button, DPAD_CENTER opens the draft
        pressKey(vm, KeyEvent.KEYCODE_DPAD_DOWN)
        assertTrue(vm.uiState.value.isNewContactButtonFocused)
        pressKey(vm, KeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals("3291234567", vm.uiState.value.newContactDraft?.phoneNumber)

        // Type "Lu" using physical multi-tap: 5 three times -> 'L' (auto-capitalized), 8 twice -> 'u'
        pressKey(vm, KeyEvent.KEYCODE_5) // J
        pressKey(vm, KeyEvent.KEYCODE_5) // K
        pressKey(vm, KeyEvent.KEYCODE_5) // L
        assertEquals("L", vm.uiState.value.newContactDraft?.fullName)

        pressKey(vm, KeyEvent.KEYCODE_8) // t -> commits L, pending t
        pressKey(vm, KeyEvent.KEYCODE_8) // u
        assertEquals("Lu", vm.uiState.value.newContactDraft?.fullName)

        // Wait for timeout to confirm 'u'
        advanceTimeBy(DialerViewModel.MULTI_TAP_TIMEOUT_MS + 50L)
        assertEquals("Lu", vm.uiState.value.newContactDraft?.firstNameCommitted)
        assertNull(vm.uiState.value.newContactDraft?.pendingChar)

        // Backspace deletes 'u', leaving 'L'
        pressKey(vm, KeyEvent.KEYCODE_DEL)
        assertEquals("L", vm.uiState.value.newContactDraft?.fullName)
    }

    @Test
    fun `touch tap opens contact menu on contacts and recents without edit-in-keypad and supports edit flow`() = runTest(testDispatcher) {
        val vm = DialerViewModel(contactsRepository = null)
        vm.syncPermissions(hasContacts = true, hasWriteContacts = true, hasCallLog = true, hasCall = true)
        vm.setContactsInternal(sampleContacts)
        vm.setRecentCallsInternal(sampleRecents)

        // Second touch tap in Recents resolves Marco Rossi to his real saved contact (contactId = 2L)
        // First item in the menu (EDIT) is always pre-selected so DPAD_DOWN moves to the second item
        vm.selectTab(DialerTab.RECENTS)
        vm.openRecentMenuAt(0)
        assertEquals(2L, vm.uiState.value.activeContactDialog?.contactId)
        assertEquals(ContactDialogAction.EDIT, vm.uiState.value.selectedDialogAction)
        assertEquals(
            listOf(
                ContactDialogAction.EDIT,
                ContactDialogAction.SEND_SMS,
                ContactDialogAction.DELETE,
                ContactDialogAction.CLOSE,
                ContactDialogAction.CALL,
            ),
            vm.uiState.value.availableDialogActions,
        )

        // DPAD_DOWN walks EDIT -> SEND_SMS -> DELETE -> CALL
        pressKey(vm, KeyEvent.KEYCODE_DPAD_DOWN)
        assertEquals(ContactDialogAction.SEND_SMS, vm.uiState.value.selectedDialogAction)
        pressKey(vm, KeyEvent.KEYCODE_DPAD_DOWN)
        assertEquals(ContactDialogAction.DELETE, vm.uiState.value.selectedDialogAction)
        pressKey(vm, KeyEvent.KEYCODE_DPAD_DOWN)
        assertEquals(ContactDialogAction.CALL, vm.uiState.value.selectedDialogAction)

        // DPAD_LEFT moves from Chiama (bottom-right) to Chiudi (bottom-left), DPAD_RIGHT returns to Chiama
        pressKey(vm, KeyEvent.KEYCODE_DPAD_LEFT)
        assertEquals(ContactDialogAction.CLOSE, vm.uiState.value.selectedDialogAction)
        pressKey(vm, KeyEvent.KEYCODE_DPAD_RIGHT)
        assertEquals(ContactDialogAction.CALL, vm.uiState.value.selectedDialogAction)

        // DPAD_UP jumps from bottom bar into upper options (DELETE)
        pressKey(vm, KeyEvent.KEYCODE_DPAD_UP)
        assertEquals(ContactDialogAction.DELETE, vm.uiState.value.selectedDialogAction)

        // Select EDIT (shortcut '2') -> opens Nome / Cognome / Numero form pre-filled
        pressKey(vm, KeyEvent.KEYCODE_2)
        val draft = vm.uiState.value.contactEditDraft!!
        assertEquals("Marco", draft.firstNameCommitted)
        assertEquals("Rossi", draft.lastNameCommitted)
        assertEquals("347 555 6677", draft.phoneNumber)

        // Physical BACK key deletes last character of active field (Nome: "Marco" -> "Marc")
        pressKey(vm, KeyEvent.KEYCODE_BACK)
        assertEquals("Marc", vm.uiState.value.contactEditDraft?.firstNameCommitted)
        // Re-add 'o' (6 three times) -> "Marco"
        pressKey(vm, KeyEvent.KEYCODE_6) // m
        pressKey(vm, KeyEvent.KEYCODE_6) // n
        pressKey(vm, KeyEvent.KEYCODE_6) // o
        assertEquals("Marco", vm.uiState.value.contactEditDraft?.firstNameDisplay)

        // Clear Cognome, switch to Cognome, type "Bi" and update Numero
        vm.selectEditField(EditContactField.LAST_NAME)
        vm.clearEditField(EditContactField.LAST_NAME)
        pressKey(vm, KeyEvent.KEYCODE_2) // A
        pressKey(vm, KeyEvent.KEYCODE_2) // B
        pressKey(vm, KeyEvent.KEYCODE_4) // commits B, pending g
        pressKey(vm, KeyEvent.KEYCODE_4) // h
        pressKey(vm, KeyEvent.KEYCODE_4) // i
        vm.selectEditField(EditContactField.PHONE_NUMBER)
        vm.clearEditField(EditContactField.PHONE_NUMBER)
        "34799900001".forEach { vm.onDigitPressed(it, playTone = false) }
        // Physical BACK deletes trailing '1' from Numero
        pressKey(vm, KeyEvent.KEYCODE_BACK)
        assertEquals("3479990000", vm.uiState.value.contactEditDraft?.phoneNumber)

        // Save edited contact
        vm.saveEditedContact()
        assertNull(vm.uiState.value.contactEditDraft)
        val updated = vm.uiState.value.allContacts.first { it.contactId == 2L }
        assertEquals("Marco Bi", updated.displayName)
        assertEquals("3479990000", updated.phoneNumber)
    }

    @Test
    fun `delete confirmation counts down 5 seconds and auto-closes or deletes on confirm`() = runTest(testDispatcher) {
        val vm = DialerViewModel(contactsRepository = null)
        vm.syncPermissions(hasContacts = true, hasWriteContacts = true, hasCallLog = true, hasCall = true)
        vm.setContactsInternal(sampleContacts)
        vm.selectTab(DialerTab.CONTACTS)

        // Open menu via touch tap on Anna Bianchi (index 0) and trigger DELETE (shortcut '4')
        // Annulla (index 0) is pre-selected by default so accidental OK does not delete
        vm.openContactMenuAt(0)
        pressKey(vm, KeyEvent.KEYCODE_4)
        assertEquals(5, vm.uiState.value.deleteContactConfirmation?.secondsRemaining)
        assertEquals(0, vm.uiState.value.deleteContactConfirmation?.focusedButtonIndex)

        // After 2 seconds, countdown shows 3s and dialog is still open
        advanceTimeBy(2050L)
        assertEquals(3, vm.uiState.value.deleteContactConfirmation?.secondsRemaining)

        // After 3 more seconds (total 5s), dialog auto-closes without deleting the contact
        advanceTimeBy(3100L)
        assertNull(vm.uiState.value.deleteContactConfirmation)
        assertEquals(3, vm.uiState.value.allContacts.size)

        // Open delete confirmation again: pressing OK immediately chooses Annulla without deleting
        vm.openContactMenuAt(0)
        pressKey(vm, KeyEvent.KEYCODE_4)
        assertEquals(0, vm.uiState.value.deleteContactConfirmation?.focusedButtonIndex)
        pressKey(vm, KeyEvent.KEYCODE_DPAD_CENTER)
        assertNull(vm.uiState.value.deleteContactConfirmation)
        assertEquals(3, vm.uiState.value.allContacts.size)

        // Open delete confirmation again, move right to Elimina (index 1), and confirm with OK -> deletes contact
        vm.openContactMenuAt(0)
        pressKey(vm, KeyEvent.KEYCODE_4)
        pressKey(vm, KeyEvent.KEYCODE_DPAD_RIGHT)
        assertEquals(1, vm.uiState.value.deleteContactConfirmation?.focusedButtonIndex)
        pressKey(vm, KeyEvent.KEYCODE_DPAD_CENTER)
        assertNull(vm.uiState.value.deleteContactConfirmation)
        assertEquals(2, vm.uiState.value.allContacts.size)
        assertTrue(vm.uiState.value.allContacts.none { it.contactId == 1L })
    }

    @Test
    fun `recents multi-tap search filters calls and tab switch always pre-selects first item`() = runTest(testDispatcher) {
        val vm = DialerViewModel(contactsRepository = null)
        vm.syncPermissions(hasContacts = true, hasCallLog = true, hasCall = true)
        vm.setContactsInternal(sampleContacts)
        vm.setRecentCallsInternal(sampleRecents)

        // Switch to Contacts: first item is pre-selected, Down moves to second
        vm.selectTab(DialerTab.CONTACTS)
        assertEquals(0, vm.uiState.value.selectedContactIndex)
        pressKey(vm, KeyEvent.KEYCODE_DPAD_DOWN)
        assertEquals(1, vm.uiState.value.selectedContactIndex)

        // Switch to Recents: first item is pre-selected, search query starts empty
        vm.selectTab(DialerTab.RECENTS)
        assertEquals(0, vm.uiState.value.selectedRecentIndex)
        assertEquals("", vm.uiState.value.recentFilterQuery)
        assertEquals(2, vm.uiState.value.filteredRecentCalls.size)

        // Pressing Down moves from first item (Marco Rossi) to second (Anna Bianchi)
        pressKey(vm, KeyEvent.KEYCODE_DPAD_DOWN)
        assertEquals(1, vm.uiState.value.selectedRecentIndex)
        assertEquals("Anna Bianchi", vm.uiState.value.selectedRecentCall?.displayName)

        // Switch back to Contacts: first item is pre-selected again
        vm.selectTab(DialerTab.CONTACTS)
        assertEquals(0, vm.uiState.value.selectedContactIndex)

        // Switch back to Recents: first item pre-selected again
        vm.selectTab(DialerTab.RECENTS)
        assertEquals(0, vm.uiState.value.selectedRecentIndex)

        // Start typing on keypad in Recents: 2 twice -> 'b' filters uniquely to Anna Bianchi (pre-selected at index 0)
        pressKey(vm, KeyEvent.KEYCODE_2) // 'a'
        pressKey(vm, KeyEvent.KEYCODE_2) // 'b'
        assertEquals("b", vm.uiState.value.recentFilterQuery)
        assertEquals(1, vm.uiState.value.filteredRecentCalls.size)
        assertEquals(0, vm.uiState.value.selectedRecentIndex)
        assertEquals("Anna Bianchi", vm.uiState.value.selectedRecentCall?.displayName)

        // Wait for multi-tap timeout -> 'b' commits
        advanceTimeBy(DialerViewModel.MULTI_TAP_TIMEOUT_MS + 50L)
        assertEquals("b", vm.uiState.value.recentSearchCommitted)
        assertNull(vm.uiState.value.pendingRecentMultiTapChar)

        // Physical BACK removes 'b', restoring full Recents list and hiding search bar
        pressKey(vm, KeyEvent.KEYCODE_BACK)
        assertEquals("", vm.uiState.value.recentFilterQuery)
        assertEquals(2, vm.uiState.value.filteredRecentCalls.size)
        assertEquals(0, vm.uiState.value.selectedRecentIndex)
        assertEquals(DialerTab.RECENTS, vm.uiState.value.activeTab)
    }

    @Test
    fun `recents long press enters multi-select mode, toggles items, and deletes selected calls`() = runTest(testDispatcher) {
        val vm = DialerViewModel(contactsRepository = null)
        vm.syncPermissions(
            hasContacts = true,
            hasWriteContacts = true,
            hasCallLog = true,
            hasWriteCallLog = true,
            hasCall = true,
        )
        vm.setContactsInternal(sampleContacts)
        vm.setRecentCallsInternal(sampleRecents)
        vm.selectTab(DialerTab.RECENTS)

        // Touch long-press on row 0 enters selection mode with r1 checked
        vm.enterRecentsSelectionMode(0)
        assertTrue(vm.uiState.value.isRecentsSelectionMode)
        assertEquals(setOf("r1"), vm.uiState.value.selectedRecentIdsForDeletion)

        // D-Pad Down + OK toggles r2 into selection as well
        pressKey(vm, KeyEvent.KEYCODE_DPAD_DOWN)
        assertEquals(1, vm.uiState.value.selectedRecentIndex)
        pressKey(vm, KeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals(setOf("r1", "r2"), vm.uiState.value.selectedRecentIdsForDeletion)

        // Toggle select all when all selected clears selection; tapping again selects all
        vm.toggleSelectAllRecents()
        assertTrue(vm.uiState.value.selectedRecentIdsForDeletion.isEmpty())
        vm.toggleSelectAllRecents()
        assertEquals(setOf("r1", "r2"), vm.uiState.value.selectedRecentIdsForDeletion)

        // Physical BACK exits selection mode while staying on Recents
        pressKey(vm, KeyEvent.KEYCODE_BACK)
        assertFalse(vm.uiState.value.isRecentsSelectionMode)
        assertTrue(vm.uiState.value.selectedRecentIdsForDeletion.isEmpty())
        assertEquals(DialerTab.RECENTS, vm.uiState.value.activeTab)

        // Physical long-press OK on row 1 enters selection mode with r2 selected WITHOUT flashing contact menu
        vm.handleHardwareKeyEvent(KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.ACTION_DOWN, 0)
        assertNull(vm.uiState.value.activeContactDialog)
        vm.handleHardwareKeyEvent(KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.ACTION_DOWN, 1)
        assertNull(vm.uiState.value.activeContactDialog)
        assertTrue(vm.uiState.value.isRecentsSelectionMode)
        vm.handleHardwareKeyEvent(KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.ACTION_UP, 0)
        assertNull(vm.uiState.value.activeContactDialog)
        assertTrue(vm.uiState.value.isRecentsSelectionMode)
        assertEquals(setOf("r2"), vm.uiState.value.selectedRecentIdsForDeletion)

        vm.deleteSelectedRecents()
        assertFalse(vm.uiState.value.isRecentsSelectionMode)
        assertEquals(1, vm.uiState.value.recentCalls.size)
        assertEquals("r1", vm.uiState.value.recentCalls.first().id)
        assertEquals(0, vm.uiState.value.selectedRecentIndex)
    }

    @Test
    fun `creating and editing a contact allows toggling favorite with dpad and touch`() = runTest(testDispatcher) {
        val vm = DialerViewModel(contactsRepository = null)
        vm.syncPermissions(hasContacts = true, hasWriteContacts = true, hasCallLog = true, hasCall = true)
        vm.setContactsInternal(sampleContacts)

        // 1. Create a new contact from Keypad and mark it as Favorite via D-Pad
        vm.selectTab(DialerTab.KEYPAD)
        "3291234567".forEach { vm.onDigitPressed(it, playTone = false) }
        vm.openNewContactFromDialer()
        assertEquals(NewContactField.FIRST_NAME, vm.uiState.value.newContactDraft?.activeField)
        assertFalse(vm.uiState.value.newContactDraft!!.isStarred)

        // Type "Zoe" (9 four times -> Z, 6 three times -> o, 3 twice -> e)
        pressKey(vm, KeyEvent.KEYCODE_9) // W
        pressKey(vm, KeyEvent.KEYCODE_9) // X
        pressKey(vm, KeyEvent.KEYCODE_9) // Y
        pressKey(vm, KeyEvent.KEYCODE_9) // Z
        pressKey(vm, KeyEvent.KEYCODE_6) // m
        pressKey(vm, KeyEvent.KEYCODE_6) // n
        pressKey(vm, KeyEvent.KEYCODE_6) // o
        pressKey(vm, KeyEvent.KEYCODE_3) // d
        pressKey(vm, KeyEvent.KEYCODE_3) // e

        // DPAD_DOWN walks FIRST_NAME -> LAST_NAME -> SAVE_ACCOUNT -> FAVORITE; OK toggles isStarred ON
        pressKey(vm, KeyEvent.KEYCODE_DPAD_DOWN)
        assertEquals(NewContactField.LAST_NAME, vm.uiState.value.newContactDraft?.activeField)
        pressKey(vm, KeyEvent.KEYCODE_DPAD_DOWN)
        assertEquals(NewContactField.SAVE_ACCOUNT, vm.uiState.value.newContactDraft?.activeField)
        pressKey(vm, KeyEvent.KEYCODE_DPAD_DOWN)
        assertEquals(NewContactField.FAVORITE, vm.uiState.value.newContactDraft?.activeField)
        pressKey(vm, KeyEvent.KEYCODE_DPAD_CENTER)
        assertTrue(vm.uiState.value.newContactDraft!!.isStarred)

        // DPAD_DOWN moves to ACTIONS (Salva focused) and OK saves
        pressKey(vm, KeyEvent.KEYCODE_DPAD_DOWN)
        assertEquals(NewContactField.ACTIONS, vm.uiState.value.newContactDraft?.activeField)
        pressKey(vm, KeyEvent.KEYCODE_DPAD_CENTER)
        assertNull(vm.uiState.value.newContactDraft)

        // Newly created favorite "Zoe" is pinned at the very top of Contacts despite starting with 'Z'
        vm.selectTab(DialerTab.CONTACTS)
        val created = vm.uiState.value.filteredContacts.first().contact
        assertEquals("Zoe", created.displayName)
        assertTrue(created.isStarred)

        // 2. Edit "Zoe" and unstar it via D-Pad (existing contact skips SAVE_ACCOUNT: FIRST_NAME -> LAST_NAME -> PHONE_NUMBER -> FAVORITE)
        vm.openEditContact(created)
        assertTrue(vm.uiState.value.contactEditDraft!!.isStarred)
        pressKey(vm, KeyEvent.KEYCODE_DPAD_DOWN) // LAST_NAME
        pressKey(vm, KeyEvent.KEYCODE_DPAD_DOWN) // PHONE_NUMBER
        pressKey(vm, KeyEvent.KEYCODE_DPAD_DOWN) // FAVORITE
        assertEquals(EditContactField.FAVORITE, vm.uiState.value.contactEditDraft?.activeField)
        pressKey(vm, KeyEvent.KEYCODE_DPAD_CENTER) // toggle OFF
        assertFalse(vm.uiState.value.contactEditDraft!!.isStarred)
        pressKey(vm, KeyEvent.KEYCODE_DPAD_DOWN) // ACTIONS
        pressKey(vm, KeyEvent.KEYCODE_DPAD_CENTER) // Salva

        assertNull(vm.uiState.value.contactEditDraft)
        assertEquals("Anna Bianchi", vm.uiState.value.filteredContacts.first().contact.displayName)
        assertFalse(vm.uiState.value.allContacts.first { it.displayName == "Zoe" }.isStarred)

        // 3. Edit "Niccolò Verdi" and toggle favorite ON via touch helper
        val niccolo = vm.uiState.value.allContacts.first { it.contactId == 3L }
        vm.openEditContact(niccolo)
        assertFalse(vm.uiState.value.contactEditDraft!!.isStarred)
        vm.toggleEditContactFavorite()
        assertTrue(vm.uiState.value.contactEditDraft!!.isStarred)
        vm.saveEditedContact()

        assertEquals("Niccolò Verdi", vm.uiState.value.filteredContacts.first().contact.displayName)
        assertTrue(vm.uiState.value.allContacts.first { it.contactId == 3L }.isStarred)
    }

    @Test
    fun `new contact supports surname and defaults to google account while allowing destination switching`() = runTest(testDispatcher) {
        val vm = DialerViewModel(contactsRepository = null)
        vm.syncPermissions(hasContacts = true, hasWriteContacts = true, hasCallLog = true, hasCall = true)
        vm.setContactsInternal(sampleContacts)

        val googleTarget = ContactSaveTarget.google("mario@gmail.com")
        val simTarget = ContactSaveTarget(
            id = "sim|SIM1",
            label = "SIM · SIM1",
            accountName = "SIM1",
            accountType = "com.android.sim",
            isGoogle = false,
            isSim = true,
        )
        vm.setSaveTargetsInternal(listOf(googleTarget, simTarget, ContactSaveTarget.device()))

        // 1. Open New Contact from Keypad -> defaults to Google account
        vm.selectTab(DialerTab.KEYPAD)
        "3401122334".forEach { vm.onDigitPressed(it, playTone = false) }
        vm.openNewContactFromDialer()

        val initialDraft = vm.uiState.value.newContactDraft!!
        assertEquals(googleTarget, initialDraft.selectedTarget)
        assertEquals(NewContactField.FIRST_NAME, initialDraft.activeField)

        // Type Nome "Al" (2 -> A, 5x3 -> l)
        pressKey(vm, KeyEvent.KEYCODE_2) // A
        pressKey(vm, KeyEvent.KEYCODE_5) // j
        pressKey(vm, KeyEvent.KEYCODE_5) // k
        pressKey(vm, KeyEvent.KEYCODE_5) // l

        // DPAD_DOWN moves to Cognome and commits 'l'
        pressKey(vm, KeyEvent.KEYCODE_DPAD_DOWN)
        assertEquals(NewContactField.LAST_NAME, vm.uiState.value.newContactDraft?.activeField)
        assertEquals("Al", vm.uiState.value.newContactDraft?.firstNameCommitted)

        // Type Cognome "Bo" (2x2 -> B, 6x3 -> o)
        pressKey(vm, KeyEvent.KEYCODE_2) // A
        pressKey(vm, KeyEvent.KEYCODE_2) // B
        pressKey(vm, KeyEvent.KEYCODE_6) // m
        pressKey(vm, KeyEvent.KEYCODE_6) // n
        pressKey(vm, KeyEvent.KEYCODE_6) // o

        // DPAD_DOWN moves to SAVE_ACCOUNT and commits 'o'
        pressKey(vm, KeyEvent.KEYCODE_DPAD_DOWN)
        assertEquals(NewContactField.SAVE_ACCOUNT, vm.uiState.value.newContactDraft?.activeField)
        assertEquals("Al Bo", vm.uiState.value.newContactDraft?.fullName)
        assertEquals(googleTarget, vm.uiState.value.newContactDraft?.selectedTarget)

        // DPAD_RIGHT cycles Google -> SIM -> Dispositivo -> Google; DPAD_LEFT goes back to Dispositivo
        pressKey(vm, KeyEvent.KEYCODE_DPAD_RIGHT)
        assertEquals(simTarget, vm.uiState.value.newContactDraft?.selectedTarget)
        pressKey(vm, KeyEvent.KEYCODE_DPAD_RIGHT)
        assertEquals(ContactSaveTarget.device(), vm.uiState.value.newContactDraft?.selectedTarget)
        pressKey(vm, KeyEvent.KEYCODE_DPAD_RIGHT)
        assertEquals(googleTarget, vm.uiState.value.newContactDraft?.selectedTarget)
        pressKey(vm, KeyEvent.KEYCODE_DPAD_LEFT)
        assertEquals(ContactSaveTarget.device(), vm.uiState.value.newContactDraft?.selectedTarget)

        // Save to Dispositivo and verify combined Nome + Cognome
        vm.saveNewContact()
        assertNull(vm.uiState.value.newContactDraft)
        assertTrue(vm.uiState.value.allContacts.any { it.displayName == "Al Bo" && it.phoneNumber == "3401122334" })
        assertEquals("Contatto salvato sul dispositivo", vm.uiState.value.statusBanner)

        // 2. Saving an unsaved contact via ContactEditDraft also exposes SAVE_ACCOUNT defaulting to Google
        val unsaved = Contact(
            id = "recent_99",
            contactId = -1L,
            displayName = "3487654321",
            phoneNumber = "3487654321",
            normalizedNumber = "3487654321",
            phoneType = PhoneType.OTHER,
            initials = "#",
        )
        vm.openEditContact(unsaved)
        assertEquals(googleTarget, vm.uiState.value.contactEditDraft?.selectedTarget)
        pressKey(vm, KeyEvent.KEYCODE_DPAD_DOWN) // LAST_NAME
        pressKey(vm, KeyEvent.KEYCODE_DPAD_DOWN) // PHONE_NUMBER
        pressKey(vm, KeyEvent.KEYCODE_DPAD_DOWN) // SAVE_ACCOUNT
        assertEquals(EditContactField.SAVE_ACCOUNT, vm.uiState.value.contactEditDraft?.activeField)
        pressKey(vm, KeyEvent.KEYCODE_DPAD_CENTER) // cycles to SIM
        assertEquals(simTarget, vm.uiState.value.contactEditDraft?.selectedTarget)
    }

    @Test
    fun `holding dpad up or down paces list navigation smoothly while single presses stay instant`() = runTest(testDispatcher) {
        var nowMs = 1_000L
        val vm = DialerViewModel(contactsRepository = null, clockMillis = { nowMs })
        val manyContacts = (1..10).map { i ->
            Contact(
                id = "c$i",
                contactId = i.toLong(),
                displayName = "Contatto ${'A' + (i - 1)}",
                phoneNumber = "333000000$i",
                normalizedNumber = "333000000$i",
                phoneType = PhoneType.MOBILE,
                initials = "C${'A' + (i - 1)}",
            )
        }
        vm.syncPermissions(hasContacts = true, hasCallLog = true, hasCall = true)
        vm.setContactsInternal(manyContacts)
        assertEquals(0, vm.uiState.value.selectedContactIndex)

        // Initial press (repeatCount = 0) moves immediately: 0 -> 1
        vm.handleHardwareKeyEvent(KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.ACTION_DOWN, 0)
        assertEquals(1, vm.uiState.value.selectedContactIndex)

        // Rapid hardware repeats at +50ms and +100ms (< 165ms) are throttled
        nowMs += 50L
        vm.handleHardwareKeyEvent(KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.ACTION_DOWN, 1)
        assertEquals(1, vm.uiState.value.selectedContactIndex)

        nowMs += 50L
        vm.handleHardwareKeyEvent(KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.ACTION_DOWN, 2)
        assertEquals(1, vm.uiState.value.selectedContactIndex)

        // Once 165ms has elapsed, repeat advances cleanly: 1 -> 2
        nowMs += 65L
        vm.handleHardwareKeyEvent(KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.ACTION_DOWN, 3)
        assertEquals(2, vm.uiState.value.selectedContactIndex)

        // Another 50ms later is throttled again; +165ms advances 2 -> 3
        nowMs += 50L
        vm.handleHardwareKeyEvent(KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.ACTION_DOWN, 4)
        assertEquals(2, vm.uiState.value.selectedContactIndex)

        nowMs += 115L
        vm.handleHardwareKeyEvent(KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.ACTION_DOWN, 5)
        assertEquals(3, vm.uiState.value.selectedContactIndex)

        // Releasing key resets timer so a fresh single press moves immediately even 20ms later
        vm.handleHardwareKeyEvent(KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.ACTION_UP, 0)
        nowMs += 20L
        pressKey(vm, KeyEvent.KEYCODE_DPAD_UP)
        assertEquals(2, vm.uiState.value.selectedContactIndex)
    }

    @Test
    fun `starred contact menu exposes reorder option and supports dpad move confirm cancel and touch jump`() = runTest(testDispatcher) {
        val vm = DialerViewModel(contactsRepository = null)
        val contacts = listOf(
            sampleContacts[0].copy(isStarred = true), // Anna Bianchi (fav)
            sampleContacts[1].copy(isStarred = true), // Marco Rossi (fav)
            sampleContacts[2].copy(isStarred = true), // Niccolò Verdi (fav)
            Contact(
                id = "4",
                contactId = 4L,
                displayName = "Giulia Neri",
                phoneNumber = "320 000 1111",
                normalizedNumber = "3200001111",
                phoneType = PhoneType.MOBILE,
                initials = "GN",
                isStarred = false,
            ),
        )
        vm.syncPermissions(hasContacts = true, hasCallLog = true, hasCall = true)
        vm.setContactsInternal(contacts)

        // Initial alphabetical favorite order: Anna, Marco, Niccolò, then non-favorite Giulia
        assertEquals(
            listOf("Anna Bianchi", "Marco Rossi", "Niccolò Verdi", "Giulia Neri"),
            vm.uiState.value.filteredContacts.map { it.contact.displayName },
        )

        // Non-starred contact (Giulia, index 3) does NOT show REORDER_FAVORITE
        vm.openContactMenuAt(3)
        assertFalse(ContactDialogAction.REORDER_FAVORITE in vm.uiState.value.upperDialogActions)
        vm.dismissContactDialog()

        // Starred contact (Niccolò, index 2) shows REORDER_FAVORITE as shortcut '3'
        vm.openContactMenuAt(2)
        assertEquals(
            listOf(
                ContactDialogAction.EDIT,
                ContactDialogAction.REORDER_FAVORITE,
                ContactDialogAction.SEND_SMS,
                ContactDialogAction.DELETE,
            ),
            vm.uiState.value.upperDialogActions,
        )

        // Press '3' to start reordering Niccolò Verdi
        pressKey(vm, KeyEvent.KEYCODE_3)
        assertTrue(vm.uiState.value.isReorderingFavorite)
        assertEquals(2, vm.uiState.value.selectedContactIndex)

        // D-Pad UP twice moves Niccolò from position 2 -> 1 -> 0 (clamped at 0)
        pressKey(vm, KeyEvent.KEYCODE_DPAD_UP)
        assertEquals(1, vm.uiState.value.selectedContactIndex)
        assertEquals(
            listOf("Anna Bianchi", "Niccolò Verdi", "Marco Rossi", "Giulia Neri"),
            vm.uiState.value.filteredContacts.map { it.contact.displayName },
        )
        pressKey(vm, KeyEvent.KEYCODE_DPAD_UP)
        assertEquals(0, vm.uiState.value.selectedContactIndex)
        assertEquals(
            listOf("Niccolò Verdi", "Anna Bianchi", "Marco Rossi", "Giulia Neri"),
            vm.uiState.value.filteredContacts.map { it.contact.displayName },
        )
        // Extra UP stays clamped at 0; D-Pad LEFT/RIGHT do not leave Contacts tab
        pressKey(vm, KeyEvent.KEYCODE_DPAD_UP)
        pressKey(vm, KeyEvent.KEYCODE_DPAD_LEFT)
        pressKey(vm, KeyEvent.KEYCODE_DPAD_RIGHT)
        assertEquals(DialerTab.CONTACTS, vm.uiState.value.activeTab)
        assertEquals(0, vm.uiState.value.selectedContactIndex)

        // Confirm with OK (DPAD_CENTER) -> saves order and exits reorder mode
        pressKey(vm, KeyEvent.KEYCODE_DPAD_CENTER)
        assertFalse(vm.uiState.value.isReorderingFavorite)
        assertEquals("Ordine preferiti salvato", vm.uiState.value.statusBanner)
        assertEquals(0, vm.uiState.value.selectedContactIndex)

        // Refreshing contacts preserves the custom favorite order!
        vm.setContactsInternal(contacts.shuffled())
        assertEquals(
            listOf("Niccolò Verdi", "Anna Bianchi", "Marco Rossi", "Giulia Neri"),
            vm.uiState.value.filteredContacts.map { it.contact.displayName },
        )

        // Start reordering Marco Rossi (index 2), jump via touch to index 1, then press BACK to cancel -> reverts!
        vm.openContactMenuAt(2)
        pressKey(vm, KeyEvent.KEYCODE_DPAD_DOWN) // Focus REORDER_FAVORITE
        assertEquals(ContactDialogAction.REORDER_FAVORITE, vm.uiState.value.selectedDialogAction)
        pressKey(vm, KeyEvent.KEYCODE_DPAD_CENTER)
        assertTrue(vm.uiState.value.isReorderingFavorite)

        vm.moveReorderingFavoriteTo(1)
        assertEquals(
            listOf("Niccolò Verdi", "Marco Rossi", "Anna Bianchi", "Giulia Neri"),
            vm.uiState.value.filteredContacts.map { it.contact.displayName },
        )

        pressKey(vm, KeyEvent.KEYCODE_BACK)
        assertFalse(vm.uiState.value.isReorderingFavorite)
        assertEquals(
            listOf("Niccolò Verdi", "Anna Bianchi", "Marco Rossi", "Giulia Neri"),
            vm.uiState.value.filteredContacts.map { it.contact.displayName },
        )
        assertEquals(2, vm.uiState.value.selectedContactIndex)
    }

    @Test
    fun `reordering with fewer than two favorites shows notice and starting from recents switches to contacts`() = runTest(testDispatcher) {
        val vm = DialerViewModel(contactsRepository = null)
        val oneFavorite = listOf(
            sampleContacts[0].copy(isStarred = false),
            sampleContacts[1].copy(isStarred = true), // Marco Rossi (only favorite)
            sampleContacts[2].copy(isStarred = false),
        )
        vm.syncPermissions(hasContacts = true, hasCallLog = true, hasCall = true)
        vm.setContactsInternal(oneFavorite)
        vm.setRecentCallsInternal(sampleRecents)

        // Only 1 favorite -> selecting REORDER_FAVORITE shows helpful banner without entering reorder mode
        vm.openContactMenuAt(0)
        vm.executeDialogAction(ContactDialogAction.REORDER_FAVORITE)
        assertFalse(vm.uiState.value.isReorderingFavorite)
        assertEquals("Servono almeno 2 preferiti per riordinare", vm.uiState.value.statusBanner)

        // With 2 favorites, opening Marco Rossi from Recents and selecting REORDER_FAVORITE jumps to Contacts in reorder mode
        val twoFavorites = listOf(
            sampleContacts[0].copy(isStarred = true),
            sampleContacts[1].copy(isStarred = true),
            sampleContacts[2].copy(isStarred = false),
        )
        vm.setContactsInternal(twoFavorites)
        vm.selectTab(DialerTab.RECENTS)
        vm.openRecentMenuAt(0) // Marco Rossi
        assertTrue(ContactDialogAction.REORDER_FAVORITE in vm.uiState.value.upperDialogActions)
        vm.executeDialogAction(ContactDialogAction.REORDER_FAVORITE)

        assertEquals(DialerTab.CONTACTS, vm.uiState.value.activeTab)
        assertTrue(vm.uiState.value.isReorderingFavorite)
        assertEquals(1, vm.uiState.value.selectedContactIndex)
    }

    @Test
    fun `app language resolves device locale when supported and falls back to english`() {
        // European languages
        assertEquals(AppLanguage.ENGLISH, AppLanguage.resolveSystemLanguage(listOf(Locale.US)))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.resolveSystemLanguage(listOf(Locale.UK)))
        assertEquals(AppLanguage.ITALIAN, AppLanguage.resolveSystemLanguage(listOf(Locale.ITALY)))
        assertEquals(AppLanguage.ITALIAN, AppLanguage.resolveSystemLanguage(listOf(Locale.forLanguageTag("it-CH"))))
        assertEquals(AppLanguage.SPANISH, AppLanguage.resolveSystemLanguage(listOf(Locale.forLanguageTag("es-ES"))))
        assertEquals(AppLanguage.SPANISH, AppLanguage.resolveSystemLanguage(listOf(Locale.forLanguageTag("es-MX"))))
        assertEquals(AppLanguage.FRENCH, AppLanguage.resolveSystemLanguage(listOf(Locale.FRANCE)))
        assertEquals(AppLanguage.FRENCH, AppLanguage.resolveSystemLanguage(listOf(Locale.CANADA_FRENCH)))
        assertEquals(AppLanguage.GERMAN, AppLanguage.resolveSystemLanguage(listOf(Locale.GERMANY)))
        assertEquals(AppLanguage.GERMAN, AppLanguage.resolveSystemLanguage(listOf(Locale.forLanguageTag("de-AT"))))
        assertEquals(AppLanguage.PORTUGUESE, AppLanguage.resolveSystemLanguage(listOf(Locale.forLanguageTag("pt-PT"))))
        assertEquals(AppLanguage.PORTUGUESE, AppLanguage.resolveSystemLanguage(listOf(Locale.forLanguageTag("pt-BR"))))

        // Asian languages
        assertEquals(AppLanguage.CHINESE_SIMPLIFIED, AppLanguage.resolveSystemLanguage(listOf(Locale.SIMPLIFIED_CHINESE)))
        assertEquals(AppLanguage.CHINESE_SIMPLIFIED, AppLanguage.resolveSystemLanguage(listOf(Locale.forLanguageTag("zh-SG"))))
        assertEquals(AppLanguage.CHINESE_SIMPLIFIED, AppLanguage.resolveSystemLanguage(listOf(Locale.forLanguageTag("zh-Hans"))))
        assertEquals(AppLanguage.JAPANESE, AppLanguage.resolveSystemLanguage(listOf(Locale.JAPAN)))
        assertEquals(AppLanguage.KOREAN, AppLanguage.resolveSystemLanguage(listOf(Locale.KOREA)))

        // Middle East languages (Arabic)
        assertEquals(AppLanguage.ARABIC, AppLanguage.resolveSystemLanguage(listOf(Locale.forLanguageTag("ar"))))
        assertEquals(AppLanguage.ARABIC, AppLanguage.resolveSystemLanguage(listOf(Locale.forLanguageTag("ar-SA"))))
        assertEquals(AppLanguage.ARABIC, AppLanguage.resolveSystemLanguage(listOf(Locale.forLanguageTag("ar-EG"))))
        assertEquals(AppLanguage.ARABIC, AppLanguage.resolveSystemLanguage(listOf(Locale.forLanguageTag("ar-AE"))))

        // Traditional Chinese & unsupported locales fall back to English
        assertEquals(AppLanguage.ENGLISH, AppLanguage.resolveSystemLanguage(listOf(Locale.TRADITIONAL_CHINESE)))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.resolveSystemLanguage(listOf(Locale.forLanguageTag("zh-HK"))))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.resolveSystemLanguage(listOf(Locale.forLanguageTag("zh-Hant"))))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.resolveSystemLanguage(listOf(Locale.forLanguageTag("pl-PL"))))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.resolveSystemLanguage(listOf(Locale.forLanguageTag("ru-RU"))))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.resolveSystemLanguage(emptyList()))

        // Multi-locale preference order picks first supported language
        assertEquals(
            AppLanguage.ITALIAN,
            AppLanguage.resolveSystemLanguage(listOf(Locale.forLanguageTag("pl-PL"), Locale.ITALY, Locale.US)),
        )
        assertEquals(
            AppLanguage.JAPANESE,
            AppLanguage.resolveSystemLanguage(listOf(Locale.forLanguageTag("zh-TW"), Locale.JAPAN)),
        )

        // Ordered options have SYSTEM first, then Europe (6), Asia (3), Middle East (1)
        assertEquals(
            listOf(
                AppLanguage.SYSTEM,
                AppLanguage.ENGLISH,
                AppLanguage.ITALIAN,
                AppLanguage.SPANISH,
                AppLanguage.FRENCH,
                AppLanguage.GERMAN,
                AppLanguage.PORTUGUESE,
                AppLanguage.CHINESE_SIMPLIFIED,
                AppLanguage.JAPANESE,
                AppLanguage.KOREAN,
                AppLanguage.ARABIC,
            ),
            AppLanguage.orderedOptions,
        )

        // Storage keys round-trip safely with SYSTEM as default
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromStorageKey(null))
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromStorageKey("unknown"))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.fromStorageKey("en"))
        assertEquals(AppLanguage.ITALIAN, AppLanguage.fromStorageKey("it"))
        assertEquals(AppLanguage.SPANISH, AppLanguage.fromStorageKey("es"))
        assertEquals(AppLanguage.FRENCH, AppLanguage.fromStorageKey("fr"))
        assertEquals(AppLanguage.GERMAN, AppLanguage.fromStorageKey("de"))
        assertEquals(AppLanguage.PORTUGUESE, AppLanguage.fromStorageKey("pt"))
        assertEquals(AppLanguage.CHINESE_SIMPLIFIED, AppLanguage.fromStorageKey("zh-CN"))
        assertEquals(AppLanguage.JAPANESE, AppLanguage.fromStorageKey("ja"))
        assertEquals(AppLanguage.KOREAN, AppLanguage.fromStorageKey("ko"))
        assertEquals(AppLanguage.ARABIC, AppLanguage.fromStorageKey("ar"))
    }

    @Test
    fun `contacts options menu navigates refresh and language picker via dpad and back`() = runTest(testDispatcher) {
        val vm = DialerViewModel(contactsRepository = null)
        vm.syncPermissions(hasContacts = true, hasCallLog = true, hasCall = true)
        vm.setContactsInternal(sampleContacts)

        // Default language is System
        assertEquals(AppLanguage.SYSTEM, vm.uiState.value.selectedLanguage)
        assertNull(vm.uiState.value.contactsOptionsMenu)

        // Menu key on Contacts opens the options overlay on REFRESH
        pressKey(vm, KeyEvent.KEYCODE_MENU)
        assertEquals(OptionsMenuPage.MAIN, vm.uiState.value.contactsOptionsMenu?.page)
        assertEquals(ContactsOptionsAction.REFRESH, vm.uiState.value.contactsOptionsMenu?.selectedAction)

        // D-Pad DOWN moves REFRESH -> SELECT -> LANGUAGE, OK opens LANGUAGE_PICKER
        pressKey(vm, KeyEvent.KEYCODE_DPAD_DOWN)
        assertEquals(ContactsOptionsAction.SELECT, vm.uiState.value.contactsOptionsMenu?.selectedAction)
        pressKey(vm, KeyEvent.KEYCODE_DPAD_DOWN)
        assertEquals(ContactsOptionsAction.LANGUAGE, vm.uiState.value.contactsOptionsMenu?.selectedAction)
        pressKey(vm, KeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals(OptionsMenuPage.LANGUAGE_PICKER, vm.uiState.value.contactsOptionsMenu?.page)
        assertEquals(0, vm.uiState.value.contactsOptionsMenu?.focusedLanguageIndex) // SYSTEM

        // Numeric keys (1, 2, 0) do NOT select a language or close the language picker
        pressKey(vm, KeyEvent.KEYCODE_1)
        pressKey(vm, KeyEvent.KEYCODE_2)
        pressKey(vm, KeyEvent.KEYCODE_0)
        assertEquals(OptionsMenuPage.LANGUAGE_PICKER, vm.uiState.value.contactsOptionsMenu?.page)
        assertEquals(0, vm.uiState.value.contactsOptionsMenu?.focusedLanguageIndex)
        assertEquals(AppLanguage.SYSTEM, vm.uiState.value.selectedLanguage)

        // BACK from Language Picker returns to Main options menu (not closing completely)
        pressKey(vm, KeyEvent.KEYCODE_BACK)
        assertEquals(OptionsMenuPage.MAIN, vm.uiState.value.contactsOptionsMenu?.page)
        assertEquals(ContactsOptionsAction.LANGUAGE, vm.uiState.value.contactsOptionsMenu?.selectedAction)

        // Open Language Picker again, D-Pad DOWN through Europe, Asia, to Middle East (ARABIC = index 10) and clamp
        pressKey(vm, KeyEvent.KEYCODE_DPAD_CENTER)
        repeat(14) { pressKey(vm, KeyEvent.KEYCODE_DPAD_DOWN) }
        assertEquals(10, vm.uiState.value.contactsOptionsMenu?.focusedLanguageIndex) // ARABIC
        pressKey(vm, KeyEvent.KEYCODE_DPAD_CENTER)

        assertEquals(AppLanguage.ARABIC, vm.uiState.value.selectedLanguage)
        assertNull(vm.uiState.value.contactsOptionsMenu)

        // Re-opening Language Picker pre-focuses currently active language (ARABIC = index 10)
        vm.openContactsOptionsMenu()
        vm.executeOptionsAction(ContactsOptionsAction.LANGUAGE)
        assertEquals(10, vm.uiState.value.contactsOptionsMenu?.focusedLanguageIndex)

        // D-Pad UP moves to KOREAN (index 9), OK selects KOREAN
        pressKey(vm, KeyEvent.KEYCODE_DPAD_UP)
        assertEquals(9, vm.uiState.value.contactsOptionsMenu?.focusedLanguageIndex)
        pressKey(vm, KeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals(AppLanguage.KOREAN, vm.uiState.value.selectedLanguage)
        assertNull(vm.uiState.value.contactsOptionsMenu)

        // Selecting Refresh from Main closes menu and displays refreshed banner
        vm.openContactsOptionsMenu()
        vm.executeOptionsAction(ContactsOptionsAction.REFRESH)
        assertNull(vm.uiState.value.contactsOptionsMenu)
        assertEquals("Contatti aggiornati", vm.uiState.value.statusBanner)
    }

    @Test
    fun `contacts multi-select works from options menu and long-press and deletes selected contacts`() = runTest(testDispatcher) {
        val vm = DialerViewModel(contactsRepository = null)
        vm.syncPermissions(
            hasContacts = true,
            hasWriteContacts = true,
            hasCallLog = true,
            hasWriteCallLog = true,
            hasCall = true,
        )
        vm.setContactsInternal(sampleContacts)
        vm.selectTab(DialerTab.CONTACTS)

        // Open 3-dots options menu and press '2' (SELECT) -> enters Contacts selection mode with 0 selected
        pressKey(vm, KeyEvent.KEYCODE_MENU)
        assertEquals(OptionsMenuPage.MAIN, vm.uiState.value.contactsOptionsMenu?.page)
        pressKey(vm, KeyEvent.KEYCODE_2)
        assertNull(vm.uiState.value.contactsOptionsMenu)
        assertTrue(vm.uiState.value.isContactsSelectionMode)
        assertTrue(vm.uiState.value.selectedContactIdsForDeletion.isEmpty())

        // OK toggles index 0 (Anna, id 1), D-Pad DOWN + OK toggles index 1 (Marco, id 2)
        pressKey(vm, KeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals(setOf(1L), vm.uiState.value.selectedContactIdsForDeletion)
        pressKey(vm, KeyEvent.KEYCODE_DPAD_DOWN)
        pressKey(vm, KeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals(setOf(1L, 2L), vm.uiState.value.selectedContactIdsForDeletion)

        // Select all -> selects all 3; toggle again -> clears all
        vm.toggleSelectAllContacts()
        assertEquals(setOf(1L, 2L, 3L), vm.uiState.value.selectedContactIdsForDeletion)
        vm.toggleSelectAllContacts()
        assertTrue(vm.uiState.value.selectedContactIdsForDeletion.isEmpty())

        // BACK exits selection mode while remaining on Contacts
        pressKey(vm, KeyEvent.KEYCODE_BACK)
        assertFalse(vm.uiState.value.isContactsSelectionMode)
        assertEquals(DialerTab.CONTACTS, vm.uiState.value.activeTab)

        // Long-press OK on row 1 (Marco, id 2) enters selection mode WITHOUT flashing contact menu
        vm.handleHardwareKeyEvent(KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.ACTION_DOWN, 0)
        assertNull(vm.uiState.value.activeContactDialog)
        vm.handleHardwareKeyEvent(KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.ACTION_DOWN, 1)
        assertNull(vm.uiState.value.activeContactDialog)
        assertTrue(vm.uiState.value.isContactsSelectionMode)
        vm.handleHardwareKeyEvent(KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.ACTION_UP, 0)
        assertNull(vm.uiState.value.activeContactDialog)
        assertTrue(vm.uiState.value.isContactsSelectionMode)
        assertEquals(setOf(2L), vm.uiState.value.selectedContactIdsForDeletion)

        // Also select Niccolò (index 2, id 3) and delete via MENU key
        pressKey(vm, KeyEvent.KEYCODE_DPAD_DOWN)
        pressKey(vm, KeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals(setOf(2L, 3L), vm.uiState.value.selectedContactIdsForDeletion)

        pressKey(vm, KeyEvent.KEYCODE_MENU)
        assertFalse(vm.uiState.value.isContactsSelectionMode)
        assertEquals(1, vm.uiState.value.allContacts.size)
        assertEquals(1L, vm.uiState.value.allContacts.first().contactId)
        assertEquals(0, vm.uiState.value.selectedContactIndex)
    }

    @Test
    fun `recents options menu supports refresh select and language picker`() = runTest(testDispatcher) {
        val vm = DialerViewModel(contactsRepository = null)
        vm.syncPermissions(
            hasContacts = true,
            hasWriteContacts = true,
            hasCallLog = true,
            hasWriteCallLog = true,
            hasCall = true,
        )
        vm.setContactsInternal(sampleContacts)
        vm.setRecentCallsInternal(sampleRecents)
        vm.selectTab(DialerTab.RECENTS)

        // MENU key on Recents opens the shared 3-dots options overlay
        pressKey(vm, KeyEvent.KEYCODE_MENU)
        assertEquals(OptionsMenuPage.MAIN, vm.uiState.value.contactsOptionsMenu?.page)
        assertEquals(ContactsOptionsAction.REFRESH, vm.uiState.value.contactsOptionsMenu?.selectedAction)

        // Shortcut '1' refreshes Recents and shows Recents refresh banner
        pressKey(vm, KeyEvent.KEYCODE_1)
        assertNull(vm.uiState.value.contactsOptionsMenu)
        assertEquals("Chiamate recenti aggiornate", vm.uiState.value.statusBanner)

        // Open options menu again and pick SELECT (DPAD_DOWN + OK) -> enters Recents selection mode with 0 selected
        vm.openContactsOptionsMenu()
        pressKey(vm, KeyEvent.KEYCODE_DPAD_DOWN)
        assertEquals(ContactsOptionsAction.SELECT, vm.uiState.value.contactsOptionsMenu?.selectedAction)
        pressKey(vm, KeyEvent.KEYCODE_DPAD_CENTER)
        assertNull(vm.uiState.value.contactsOptionsMenu)
        assertTrue(vm.uiState.value.isRecentsSelectionMode)
        assertTrue(vm.uiState.value.selectedRecentIdsForDeletion.isEmpty())

        // Exit selection mode, re-open menu, shortcut '3' opens language picker
        pressKey(vm, KeyEvent.KEYCODE_BACK)
        assertFalse(vm.uiState.value.isRecentsSelectionMode)
        vm.openContactsOptionsMenu()
        pressKey(vm, KeyEvent.KEYCODE_3)
        assertEquals(OptionsMenuPage.LANGUAGE_PICKER, vm.uiState.value.contactsOptionsMenu?.page)
    }

    @Test
    fun `short center key press opens contact menu on key release without flashing on long press`() = runTest(testDispatcher) {
        val vm = DialerViewModel(contactsRepository = null)
        vm.syncPermissions(
            hasContacts = true,
            hasWriteContacts = true,
            hasCallLog = true,
            hasWriteCallLog = true,
            hasCall = true,
        )
        vm.setContactsInternal(sampleContacts)
        vm.setRecentCallsInternal(sampleRecents)

        // Contacts: ACTION_DOWN does not open menu; ACTION_UP opens contact menu
        vm.selectTab(DialerTab.CONTACTS)
        vm.handleHardwareKeyEvent(KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.ACTION_DOWN, 0)
        assertNull(vm.uiState.value.activeContactDialog)
        vm.handleHardwareKeyEvent(KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.ACTION_UP, 0)
        assertEquals("Anna Bianchi", vm.uiState.value.activeContactDialog?.displayName)
        vm.dismissContactDialog()

        // Recents: ACTION_DOWN does not open menu; ACTION_UP opens contact menu
        vm.selectTab(DialerTab.RECENTS)
        vm.handleHardwareKeyEvent(KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.ACTION_DOWN, 0)
        assertNull(vm.uiState.value.activeContactDialog)
        vm.handleHardwareKeyEvent(KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.ACTION_UP, 0)
        assertEquals("Marco Rossi", vm.uiState.value.activeContactDialog?.displayName)
    }

    @Test
    fun `dpad left and right wrap infinitely across phone contacts and recents tabs`() = runTest(testDispatcher) {
        val vm = DialerViewModel(contactsRepository = null)
        vm.syncPermissions(hasContacts = true, hasCallLog = true, hasCall = true)
        vm.setContactsInternal(sampleContacts)
        vm.setRecentCallsInternal(sampleRecents)

        // Starts on CONTACTS; DPAD_RIGHT wraps RECENTS -> KEYPAD -> CONTACTS
        assertEquals(DialerTab.CONTACTS, vm.uiState.value.activeTab)
        pressKey(vm, KeyEvent.KEYCODE_DPAD_RIGHT)
        assertEquals(DialerTab.RECENTS, vm.uiState.value.activeTab)
        pressKey(vm, KeyEvent.KEYCODE_DPAD_RIGHT)
        assertEquals(DialerTab.KEYPAD, vm.uiState.value.activeTab)
        pressKey(vm, KeyEvent.KEYCODE_DPAD_RIGHT)
        assertEquals(DialerTab.CONTACTS, vm.uiState.value.activeTab)

        // DPAD_LEFT wraps KEYPAD -> RECENTS -> CONTACTS
        pressKey(vm, KeyEvent.KEYCODE_DPAD_LEFT)
        assertEquals(DialerTab.KEYPAD, vm.uiState.value.activeTab)
        pressKey(vm, KeyEvent.KEYCODE_DPAD_LEFT)
        assertEquals(DialerTab.RECENTS, vm.uiState.value.activeTab)
        pressKey(vm, KeyEvent.KEYCODE_DPAD_LEFT)
        assertEquals(DialerTab.CONTACTS, vm.uiState.value.activeTab)
    }

    private fun pressKey(vm: DialerViewModel, keyCode: Int) {
        vm.handleHardwareKeyEvent(keyCode, KeyEvent.ACTION_DOWN, 0)
        vm.handleHardwareKeyEvent(keyCode, KeyEvent.ACTION_UP, 0)
    }
}
