package com.example.telecom

import android.content.Context
import android.net.Uri
import android.provider.ContactsContract
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class CallPhase {
    IDLE,
    CONNECTING,
    DIALING,
    RINGING,
    ACTIVE,
    HOLDING,
    DISCONNECTING,
    DISCONNECTED,
}

data class ActiveCallUiState(
    val hasCall: Boolean = false,
    val phoneNumber: String = "",
    val callerName: String = "",
    val phase: CallPhase = CallPhase.IDLE,
    val connectTimeMillis: Long = 0L,
    val isSpeakerOn: Boolean = false,
    val isMuted: Boolean = false,
    val isKeypadVisible: Boolean = false,
    val dtmfDigits: String = "",
    val focusedControlIndex: Int = 2, // 0=Muto, 1=Tastierino, 2=Vivavoce
)

/**
 * Process-wide singleton bridge between Android's Telecom [QinInCallService] and [InCallActivity].
 * Manages the active [Call], audio routing (speaker/earpiece), mute, and real DTMF tones.
 */
object CallManager {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var inCallService: InCallService? = null
    private var currentCall: Call? = null

    private val _callState = MutableStateFlow(ActiveCallUiState())
    val callState: StateFlow<ActiveCallUiState> = _callState.asStateFlow()

    private val callCallback = object : Call.Callback() {
        override fun onStateChanged(call: Call, state: Int) {
            if (call != currentCall) return
            updateFromCall(call, state)
        }

        override fun onDetailsChanged(call: Call, details: Call.Details) {
            if (call != currentCall) return
            updateFromCall(call, call.details.stateCompat(call))
        }
    }

    fun attachService(service: InCallService) {
        inCallService = service
        service.callAudioState?.let { onAudioStateChanged(it) }
    }

    fun detachService(service: InCallService) {
        if (inCallService == service) {
            inCallService = null
        }
    }

    fun onCallAdded(context: Context, call: Call) {
        // Detach listener from any stale call
        currentCall?.unregisterCallback(callCallback)
        currentCall = call
        call.registerCallback(callCallback)

        val rawNumber = extractPhoneNumber(call)
        val cachedDisplayName = call.details?.callerDisplayName?.trim().orEmpty()
        val initialPhase = mapTelecomState(call.details.stateCompat(call))
        val connectTime = call.details?.connectTimeMillis ?: 0L

        val audioState = inCallService?.callAudioState
        val isSpeaker = audioState?.route == CallAudioState.ROUTE_SPEAKER
        val isMuted = audioState?.isMuted == true

        _callState.value = ActiveCallUiState(
            hasCall = true,
            phoneNumber = rawNumber,
            callerName = cachedDisplayName.ifBlank { rawNumber },
            phase = initialPhase,
            connectTimeMillis = connectTime,
            isSpeakerOn = isSpeaker,
            isMuted = isMuted,
            isKeypadVisible = false,
            dtmfDigits = "",
            focusedControlIndex = 2,
        )

        // Resolve full contact name asynchronously from ContactsContract
        if (rawNumber.isNotBlank()) {
            scope.launch(Dispatchers.IO) {
                val resolved = lookupContactName(context, rawNumber)
                if (!resolved.isNullOrBlank()) {
                    _callState.update { state ->
                        if (state.phoneNumber == rawNumber) {
                            state.copy(callerName = resolved)
                        } else {
                            state
                        }
                    }
                }
            }
        }
    }

    fun onCallRemoved(call: Call) {
        if (call != currentCall) return
        call.unregisterCallback(callCallback)
        currentCall = null
        _callState.update {
            it.copy(
                hasCall = false,
                phase = CallPhase.DISCONNECTED,
            )
        }
    }

    fun onAudioStateChanged(audioState: CallAudioState) {
        _callState.update {
            it.copy(
                isSpeakerOn = audioState.route == CallAudioState.ROUTE_SPEAKER,
                isMuted = audioState.isMuted,
            )
        }
    }

    fun answer() {
        val call = currentCall ?: return
        try {
            call.answer(call.details?.videoState ?: 0)
        } catch (_: Exception) {
            // Ignore if call state already changed
        }
    }

    fun hangUp() {
        val call = currentCall ?: return
        val phase = _callState.value.phase
        try {
            if (phase == CallPhase.RINGING) {
                call.reject(false, null)
            } else {
                call.disconnect()
            }
        } catch (_: Exception) {
            try {
                call.disconnect()
            } catch (_: Exception) {
                // Ignore
            }
        }
    }

    fun toggleSpeaker() {
        val service = inCallService ?: return
        val nextSpeaker = !_callState.value.isSpeakerOn
        val targetRoute = if (nextSpeaker) {
            CallAudioState.ROUTE_SPEAKER
        } else {
            CallAudioState.ROUTE_WIRED_OR_EARPIECE
        }
        try {
            service.setAudioRoute(targetRoute)
            _callState.update { it.copy(isSpeakerOn = nextSpeaker) }
        } catch (_: Exception) {
            // Ignore audio routing failure
        }
    }

    fun toggleMute() {
        val service = inCallService ?: return
        val nextMuted = !_callState.value.isMuted
        try {
            service.setMuted(nextMuted)
            _callState.update { it.copy(isMuted = nextMuted) }
        } catch (_: Exception) {
            // Ignore
        }
    }

    fun toggleKeypad() {
        _callState.update { it.copy(isKeypadVisible = !it.isKeypadVisible) }
    }

    fun setKeypadVisible(visible: Boolean) {
        _callState.update { it.copy(isKeypadVisible = visible) }
    }

    fun sendDtmfTone(digit: Char) {
        if (digit !in "0123456789*#") return
        val call = currentCall
        if (call != null) {
            try {
                call.playDtmfTone(digit)
                scope.launch {
                    delay(180L)
                    try {
                        call.stopDtmfTone()
                    } catch (_: Exception) {
                        // Ignore
                    }
                }
            } catch (_: Exception) {
                // Ignore
            }
        }
        _callState.update { state ->
            val nextDigits = (state.dtmfDigits + digit).takeLast(28)
            state.copy(dtmfDigits = nextDigits)
        }
    }

    fun moveFocusedControl(delta: Int) {
        _callState.update { state ->
            val next = (state.focusedControlIndex + delta).coerceIn(0, 2)
            state.copy(focusedControlIndex = next)
        }
    }

    fun activateFocusedControl() {
        when (_callState.value.focusedControlIndex) {
            0 -> toggleMute()
            1 -> toggleKeypad()
            2 -> toggleSpeaker()
        }
    }

    /**
     * Resets state after InCallActivity finishes cleanly.
     */
    fun resetIfDisconnected() {
        if (currentCall == null) {
            _callState.value = ActiveCallUiState()
        }
    }

    private fun updateFromCall(call: Call, telecomState: Int) {
        val phase = mapTelecomState(telecomState)
        val connectMillis = call.details?.connectTimeMillis ?: 0L
        val rawNumber = extractPhoneNumber(call)
        _callState.update { state ->
            state.copy(
                hasCall = phase != CallPhase.DISCONNECTED && phase != CallPhase.IDLE,
                phoneNumber = rawNumber.ifBlank { state.phoneNumber },
                callerName = state.callerName.ifBlank { rawNumber },
                phase = phase,
                connectTimeMillis = if (connectMillis > 0L) connectMillis else state.connectTimeMillis,
            )
        }
    }

    private fun extractPhoneNumber(call: Call): String {
        val handle = call.details?.handle ?: return ""
        return Uri.decode(handle.schemeSpecificPart.orEmpty()).trim()
    }

    @Suppress("DEPRECATION")
    private fun Call.Details?.stateCompat(call: Call): Int {
        return if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            this?.state ?: call.state
        } else {
            call.state
        }
    }

    private fun mapTelecomState(state: Int): CallPhase = when (state) {
        Call.STATE_CONNECTING, Call.STATE_SELECT_PHONE_ACCOUNT -> CallPhase.CONNECTING
        Call.STATE_DIALING -> CallPhase.DIALING
        Call.STATE_RINGING -> CallPhase.RINGING
        Call.STATE_ACTIVE -> CallPhase.ACTIVE
        Call.STATE_HOLDING -> CallPhase.HOLDING
        Call.STATE_DISCONNECTING -> CallPhase.DISCONNECTING
        Call.STATE_DISCONNECTED -> CallPhase.DISCONNECTED
        else -> CallPhase.CONNECTING
    }

    private fun lookupContactName(context: Context, phoneNumber: String): String? {
        return try {
            val lookupUri = Uri.withAppendedPath(
                ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
                Uri.encode(phoneNumber),
            )
            context.contentResolver.query(
                lookupUri,
                arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0)?.trim() else null
            }
        } catch (_: Exception) {
            null
        }
    }
}
