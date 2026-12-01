package com.example

import android.Manifest
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.data.ContactsRepository
import com.example.data.PhoneCallHelper
import com.example.i18n.AppLanguageManager
import com.example.telecom.CallManager
import com.example.ui.DialerEvent
import com.example.ui.DialerTab
import com.example.ui.DialerViewModel
import com.example.ui.QinDialerApp
import com.example.ui.theme.QinDialerTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val viewModel: DialerViewModel by viewModels {
        DialerViewModel.Factory(ContactsRepository(applicationContext))
    }

    private var toneGenerator: ToneGenerator? = null
    private var pendingCallTarget: Pair<String, String>? = null
    private var promptedDefaultDialerOnce = false
    private var expectingExternalReturn = false

    private val defaultDialerLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        val isDefault = PhoneCallHelper.isDefaultDialer(this)
        viewModel.updateDefaultDialerStatus(isDefault)
        if (!PhoneCallHelper.hasContactsPermission(this) ||
            !PhoneCallHelper.hasCallLogPermission(this) ||
            !PhoneCallHelper.hasCallPermission(this)
        ) {
            requestRequiredPermissions()
        }
    }

    private val permissionsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val hasContacts = results[Manifest.permission.READ_CONTACTS]
            ?: PhoneCallHelper.hasContactsPermission(this)
        val hasWriteContacts = results[Manifest.permission.WRITE_CONTACTS]
            ?: PhoneCallHelper.hasWriteContactsPermission(this)
        val hasCallLog = results[Manifest.permission.READ_CALL_LOG]
            ?: PhoneCallHelper.hasCallLogPermission(this)
        val hasWriteCallLog = results[Manifest.permission.WRITE_CALL_LOG]
            ?: PhoneCallHelper.hasWriteCallLogPermission(this)
        val hasCall = results[Manifest.permission.CALL_PHONE]
            ?: PhoneCallHelper.hasCallPermission(this)
        val isDefault = PhoneCallHelper.isDefaultDialer(this)

        viewModel.syncPermissions(
            hasContacts = hasContacts,
            hasWriteContacts = hasWriteContacts,
            hasCallLog = hasCallLog,
            hasWriteCallLog = hasWriteCallLog,
            hasCall = hasCall,
            isDefaultDialer = isDefault,
        )

        pendingCallTarget?.let { (number, label) ->
            pendingCallTarget = null
            executePhoneCall(number, label, directAllowed = hasCall)
        }
    }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLanguageManager.wrapBaseContext(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )

        toneGenerator = try {
            ToneGenerator(AudioManager.STREAM_DTMF, 55)
        } catch (_: Exception) {
            null
        }

        handleIncomingIntent(intent)
        observeEvents()

        val hasContacts = PhoneCallHelper.hasContactsPermission(this)
        val hasWriteContacts = PhoneCallHelper.hasWriteContactsPermission(this)
        val hasCallLog = PhoneCallHelper.hasCallLogPermission(this)
        val hasWriteCallLog = PhoneCallHelper.hasWriteCallLogPermission(this)
        val hasCall = PhoneCallHelper.hasCallPermission(this)
        val isDefault = PhoneCallHelper.isDefaultDialer(this)

        viewModel.syncPermissions(
            hasContacts = hasContacts,
            hasWriteContacts = hasWriteContacts,
            hasCallLog = hasCallLog,
            hasWriteCallLog = hasWriteCallLog,
            hasCall = hasCall,
            isDefaultDialer = isDefault,
        )

        // Prompt to become Default Phone App first so Android Telecom binds QinInCallService
        if (!isDefault && !promptedDefaultDialerOnce) {
            promptedDefaultDialerOnce = true
            val roleIntent = PhoneCallHelper.createRequestDefaultDialerIntent(this)
            if (roleIntent != null) {
                expectingExternalReturn = true
                defaultDialerLauncher.launch(roleIntent)
            } else if (!hasContacts || !hasWriteContacts || !hasCallLog || !hasWriteCallLog || !hasCall) {
                requestRequiredPermissions()
            }
        } else if (!hasContacts || !hasWriteContacts || !hasCallLog || !hasWriteCallLog || !hasCall) {
            requestRequiredPermissions()
        }

        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val selectedLanguage = uiState.selectedLanguage
            val localizedContext = remember(selectedLanguage) {
                AppLanguageManager.createLocalizedContext(this@MainActivity, selectedLanguage)
            }
            CompositionLocalProvider(
                LocalContext provides localizedContext,
                LocalConfiguration provides localizedContext.resources.configuration,
                LocalLayoutDirection provides LayoutDirection.Ltr,
            ) {
                QinDialerTheme(darkTheme = true) {
                    QinDialerApp(viewModel = viewModel)
                }
            }
        }
        disableViewTreeFocusTraversal()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            disableViewTreeFocusTraversal()
        }
    }

    override fun onRestart() {
        super.onRestart()
        val returningFromFlow = expectingExternalReturn
        expectingExternalReturn = false
        if (!returningFromFlow) {
            val state = viewModel.uiState.value
            val hasWorkInProgress = state.dialedNumber.isNotEmpty() ||
                state.contactFilterQuery.isNotEmpty() ||
                state.activeContactDialog != null ||
                state.contactEditDraft != null ||
                state.newContactDraft != null ||
                state.deleteContactConfirmation != null ||
                state.contactsOptionsMenu != null ||
                state.isContactsSelectionMode ||
                state.isRecentsSelectionMode ||
                state.isReorderingFavorite
            if (!hasWorkInProgress && state.activeTab != DialerTab.CONTACTS) {
                viewModel.selectTab(DialerTab.CONTACTS)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        expectingExternalReturn = false
        val hasContacts = PhoneCallHelper.hasContactsPermission(this)
        val hasWriteContacts = PhoneCallHelper.hasWriteContactsPermission(this)
        val hasCallLog = PhoneCallHelper.hasCallLogPermission(this)
        val hasWriteCallLog = PhoneCallHelper.hasWriteCallLogPermission(this)
        val hasCall = PhoneCallHelper.hasCallPermission(this)
        val isDefault = PhoneCallHelper.isDefaultDialer(this)

        viewModel.syncPermissions(
            hasContacts = hasContacts,
            hasWriteContacts = hasWriteContacts,
            hasCallLog = hasCallLog,
            hasWriteCallLog = hasWriteCallLog,
            hasCall = hasCall,
            isDefaultDialer = isDefault,
        )
        viewModel.refreshAllData()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onDestroy() {
        toneGenerator?.release()
        toneGenerator = null
        super.onDestroy()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (viewModel.handleHardwareKeyEvent(event.keyCode, event.action, event.repeatCount)) {
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) {
            viewModel.selectTab(DialerTab.CONTACTS)
            return
        }
        val action = intent.action
        val data = intent.data

        if (data != null && data.scheme.equals("tel", ignoreCase = true)) {
            val number = data.schemeSpecificPart.orEmpty()
            if (number.isNotBlank()) {
                viewModel.setInitialDialNumber(number)
                return
            }
        }

        if (action == Intent.ACTION_CALL_BUTTON && CallManager.callState.value.hasCall) {
            expectingExternalReturn = true
            val callIntent = Intent(this, InCallActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            startActivity(callIntent)
            return
        }

        // Always open directly on Contatti when launching the app (launcher icon, green Call key,
        // empty DIAL, or phone/call-log shortcuts).
        viewModel.selectTab(DialerTab.CONTACTS)
    }

    private fun observeEvents() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.events.collect { event ->
                    when (event) {
                        is DialerEvent.PlaceCall -> {
                            executePhoneCall(
                                phoneNumber = event.phoneNumber,
                                displayLabel = event.displayLabel,
                                directAllowed = PhoneCallHelper.hasCallPermission(this@MainActivity),
                            )
                        }
                        is DialerEvent.RequestCallPermissionThenCall -> {
                            pendingCallTarget = event.phoneNumber to event.displayLabel
                            expectingExternalReturn = true
                            permissionsLauncher.launch(arrayOf(Manifest.permission.CALL_PHONE))
                        }
                        is DialerEvent.OpenSms -> {
                            expectingExternalReturn = true
                            val opened = PhoneCallHelper.openSms(this@MainActivity, event.phoneNumber)
                            if (!opened) {
                                expectingExternalReturn = false
                                viewModel.showStatusBanner(
                                    resId = R.string.status_sms_unavailable,
                                    fallback = getString(R.string.status_sms_unavailable),
                                )
                            }
                        }
                        is DialerEvent.PlayDtmf -> {
                            playDtmfTone(event.digit)
                        }
                        DialerEvent.RequestAllPermissions -> {
                            requestRequiredPermissions()
                        }
                        DialerEvent.RequestWriteContactsPermission -> {
                            expectingExternalReturn = true
                            permissionsLauncher.launch(arrayOf(Manifest.permission.WRITE_CONTACTS))
                        }
                        DialerEvent.RequestWriteCallLogPermission -> {
                            expectingExternalReturn = true
                            permissionsLauncher.launch(arrayOf(Manifest.permission.WRITE_CALL_LOG))
                        }
                        DialerEvent.RequestDefaultDialer -> {
                            PhoneCallHelper.createRequestDefaultDialerIntent(this@MainActivity)?.let {
                                expectingExternalReturn = true
                                defaultDialerLauncher.launch(it)
                            }
                        }
                        DialerEvent.OpenActiveCall -> {
                            expectingExternalReturn = true
                            val intent = Intent(this@MainActivity, InCallActivity::class.java).apply {
                                addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
                            }
                            startActivity(intent)
                        }
                    }
                }
            }
        }
    }

    private fun requestRequiredPermissions() {
        expectingExternalReturn = true
        permissionsLauncher.launch(
            arrayOf(
                Manifest.permission.READ_CONTACTS,
                Manifest.permission.WRITE_CONTACTS,
                Manifest.permission.READ_CALL_LOG,
                Manifest.permission.WRITE_CALL_LOG,
                Manifest.permission.CALL_PHONE,
                Manifest.permission.READ_PHONE_STATE,
            )
        )
    }

    private fun executePhoneCall(phoneNumber: String, displayLabel: String, directAllowed: Boolean) {
        expectingExternalReturn = true
        val started = PhoneCallHelper.placeCall(
            context = this,
            rawNumber = phoneNumber,
            allowDialFallback = true,
        )
        if (started) {
            if (directAllowed) {
                viewModel.showStatusBanner(
                    resId = R.string.status_calling,
                    displayLabel,
                    fallback = getString(R.string.status_calling, displayLabel),
                )
            } else {
                viewModel.showStatusBanner(
                    resId = R.string.status_dialer_fallback,
                    fallback = getString(R.string.status_dialer_fallback),
                )
            }
        } else {
            expectingExternalReturn = false
            viewModel.showStatusBanner(
                resId = R.string.status_no_number,
                fallback = getString(R.string.status_no_number),
            )
        }
    }

    private fun playDtmfTone(digit: Char) {
        val toneType = when (digit) {
            '0' -> ToneGenerator.TONE_DTMF_0
            '1' -> ToneGenerator.TONE_DTMF_1
            '2' -> ToneGenerator.TONE_DTMF_2
            '3' -> ToneGenerator.TONE_DTMF_3
            '4' -> ToneGenerator.TONE_DTMF_4
            '5' -> ToneGenerator.TONE_DTMF_5
            '6' -> ToneGenerator.TONE_DTMF_6
            '7' -> ToneGenerator.TONE_DTMF_7
            '8' -> ToneGenerator.TONE_DTMF_8
            '9' -> ToneGenerator.TONE_DTMF_9
            '*' -> ToneGenerator.TONE_DTMF_S
            '#' -> ToneGenerator.TONE_DTMF_P
            else -> return
        }
        try {
            toneGenerator?.startTone(toneType, 90)
        } catch (_: Exception) {
            // Ignore audio focus / device DTMF failures
        }
    }

    /**
     * Prevents Android's View/Compose focus system from intercepting the first physical D-Pad
     * press to exit touch mode and highlight stray buttons (e.g., refresh). All hardware D-Pad
     * and keypad events are handled directly in [dispatchKeyEvent], while touch taps continue
     * to work normally through Compose pointer input.
     */
    private fun disableViewTreeFocusTraversal() {
        val contentRoot = findViewById<ViewGroup>(android.R.id.content) ?: return
        contentRoot.isFocusable = false
        contentRoot.isFocusableInTouchMode = false
        contentRoot.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            contentRoot.defaultFocusHighlightEnabled = false
        }
        for (i in 0 until contentRoot.childCount) {
            val child = contentRoot.getChildAt(i)
            child.isFocusable = false
            child.isFocusableInTouchMode = false
            if (child is ViewGroup) {
                child.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                child.defaultFocusHighlightEnabled = false
            }
        }
        contentRoot.clearFocus()
    }
}
