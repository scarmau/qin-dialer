package com.example

import android.view.KeyEvent
import com.example.data.CallDirection
import com.example.data.Contact
import com.example.data.PhoneType
import com.example.data.RecentCall
import com.example.data.T9Matcher
import com.example.ui.ContactDialogAction
import com.example.ui.DialerEvent
import com.example.ui.DialerTab
import com.example.ui.DialerViewModel
import com.example.ui.EditContactField
import com.example.ui.NewContactField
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
        assertEquals("Lu", vm.uiState.value.newContactDraft?.committedName)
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
        vm.openContactMenuAt(0)
        pressKey(vm, KeyEvent.KEYCODE_4)
        assertEquals(5, vm.uiState.value.deleteContactConfirmation?.secondsRemaining)

        // After 2 seconds, countdown shows 3s and dialog is still open
        advanceTimeBy(2050L)
        assertEquals(3, vm.uiState.value.deleteContactConfirmation?.secondsRemaining)

        // After 3 more seconds (total 5s), dialog auto-closes without deleting the contact
        advanceTimeBy(3100L)
        assertNull(vm.uiState.value.deleteContactConfirmation)
        assertEquals(3, vm.uiState.value.allContacts.size)

        // Open delete confirmation again and confirm with OK -> deletes contact
        vm.openContactMenuAt(0)
        pressKey(vm, KeyEvent.KEYCODE_4)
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

        // Physical long-press OK on row 1 enters selection mode with r2 selected, then delete removes only r2
        vm.handleHardwareKeyEvent(KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.ACTION_DOWN, 0)
        vm.handleHardwareKeyEvent(KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.ACTION_DOWN, 1)
        vm.handleHardwareKeyEvent(KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.ACTION_UP, 0)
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
        assertEquals(NewContactField.NAME, vm.uiState.value.newContactDraft?.activeField)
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

        // DPAD_DOWN commits 'e' and moves focus to FAVORITE; OK toggles isStarred ON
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

        // 2. Edit "Zoe" and unstar it via D-Pad (FIRST_NAME -> LAST_NAME -> PHONE_NUMBER -> FAVORITE -> OK)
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

    private fun pressKey(vm: DialerViewModel, keyCode: Int) {
        vm.handleHardwareKeyEvent(keyCode, KeyEvent.ACTION_DOWN, 0)
        vm.handleHardwareKeyEvent(keyCode, KeyEvent.ACTION_UP, 0)
    }
}
