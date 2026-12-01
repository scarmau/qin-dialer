package com.example

import android.content.Context
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.ViewGroup
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.i18n.AppLanguageManager
import com.example.telecom.CallManager
import com.example.telecom.CallPhase
import com.example.ui.screens.InCallScreen
import com.example.ui.theme.QinDialerTheme
import kotlinx.coroutines.delay

/**
 * Full-screen In-Call UI Activity managed by [com.example.telecom.QinInCallService].
 * Supports physical Qin F25 hardware keys:
 * - Physical Red End Call key (KEYCODE_ENDCALL): hangs up / rejects immediately
 * - Physical Green Call key (KEYCODE_CALL): answers ringing call
 * - Physical 0-9, *, #: sends live DTMF tones over the voice channel
 * - Physical D-Pad Left/Right + OK: navigates & toggles Vivavoce / Tastierino / Muto
 */
class InCallActivity : ComponentActivity() {

    private val consumedDownKeys = mutableSetOf<Int>()

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLanguageManager.wrapBaseContext(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )

        configureLockScreenDisplay()

        setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                QinDialerTheme(darkTheme = true) {
                    val callState by CallManager.callState.collectAsStateWithLifecycle()

                    // Keep "Chiamata terminata" visible clearly before closing
                    LaunchedEffect(callState.phase) {
                        if (callState.phase == CallPhase.DISCONNECTED || callState.phase == CallPhase.IDLE) {
                            delay(2600L)
                            CallManager.resetIfDisconnected()
                            finish()
                        }
                    }

                    InCallScreen(
                        state = callState,
                        onAnswer = CallManager::answer,
                        onHangUp = CallManager::hangUp,
                        onToggleSpeaker = CallManager::toggleSpeaker,
                        onToggleKeypad = CallManager::toggleKeypad,
                        onToggleMute = CallManager::toggleMute,
                        onSendDtmf = CallManager::sendDtmfTone,
                    )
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

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val keyCode = event.keyCode
        if (event.action == KeyEvent.ACTION_UP) {
            return if (consumedDownKeys.remove(keyCode)) true else super.dispatchKeyEvent(event)
        }
        if (event.action != KeyEvent.ACTION_DOWN) {
            return super.dispatchKeyEvent(event)
        }

        val state = CallManager.callState.value
        val handled = when (keyCode) {
            // Physical Red End Call button -> hang up immediately, or close ended screen
            KeyEvent.KEYCODE_ENDCALL -> {
                if (event.repeatCount == 0) {
                    if (state.phase == CallPhase.DISCONNECTED || state.phase == CallPhase.IDLE) {
                        CallManager.resetIfDisconnected()
                        finish()
                    } else {
                        CallManager.hangUp()
                    }
                }
                true
            }

            // Physical Green Call button -> answer incoming ringing call
            KeyEvent.KEYCODE_CALL -> {
                if (event.repeatCount == 0 && state.phase == CallPhase.RINGING) {
                    CallManager.answer()
                }
                true
            }

            // D-Pad controls for Vivavoce / Tastierino / Muto without touching screen
            KeyEvent.KEYCODE_DPAD_LEFT -> {
                if (event.repeatCount == 0) CallManager.moveFocusedControl(-1)
                true
            }
            KeyEvent.KEYCODE_DPAD_RIGHT -> {
                if (event.repeatCount == 0) CallManager.moveFocusedControl(1)
                true
            }
            KeyEvent.KEYCODE_DPAD_CENTER,
            KeyEvent.KEYCODE_ENTER,
            KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                if (event.repeatCount == 0) {
                    if (state.phase == CallPhase.RINGING) {
                        CallManager.answer()
                    } else {
                        CallManager.activateFocusedControl()
                    }
                }
                true
            }

            // Physical Back button: closes DTMF keypad if open, otherwise stays on active call
            KeyEvent.KEYCODE_BACK -> {
                if (event.repeatCount == 0 && state.isKeypadVisible) {
                    CallManager.setKeypadVisible(false)
                    true
                } else {
                    // Do not accidentally dismiss active call UI on stray Back press
                    state.hasCall
                }
            }

            // Physical numeric keys send real DTMF tones immediately during call
            KeyEvent.KEYCODE_0, KeyEvent.KEYCODE_NUMPAD_0 -> sendDtmfOnce('0', event.repeatCount)
            KeyEvent.KEYCODE_1, KeyEvent.KEYCODE_NUMPAD_1 -> sendDtmfOnce('1', event.repeatCount)
            KeyEvent.KEYCODE_2, KeyEvent.KEYCODE_NUMPAD_2 -> sendDtmfOnce('2', event.repeatCount)
            KeyEvent.KEYCODE_3, KeyEvent.KEYCODE_NUMPAD_3 -> sendDtmfOnce('3', event.repeatCount)
            KeyEvent.KEYCODE_4, KeyEvent.KEYCODE_NUMPAD_4 -> sendDtmfOnce('4', event.repeatCount)
            KeyEvent.KEYCODE_5, KeyEvent.KEYCODE_NUMPAD_5 -> sendDtmfOnce('5', event.repeatCount)
            KeyEvent.KEYCODE_6, KeyEvent.KEYCODE_NUMPAD_6 -> sendDtmfOnce('6', event.repeatCount)
            KeyEvent.KEYCODE_7, KeyEvent.KEYCODE_NUMPAD_7 -> sendDtmfOnce('7', event.repeatCount)
            KeyEvent.KEYCODE_8, KeyEvent.KEYCODE_NUMPAD_8 -> sendDtmfOnce('8', event.repeatCount)
            KeyEvent.KEYCODE_9, KeyEvent.KEYCODE_NUMPAD_9 -> sendDtmfOnce('9', event.repeatCount)
            KeyEvent.KEYCODE_STAR, KeyEvent.KEYCODE_NUMPAD_MULTIPLY -> sendDtmfOnce('*', event.repeatCount)
            KeyEvent.KEYCODE_POUND -> sendDtmfOnce('#', event.repeatCount)

            else -> false
        }

        if (handled) {
            consumedDownKeys.add(keyCode)
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    private fun sendDtmfOnce(digit: Char, repeatCount: Int): Boolean {
        if (repeatCount == 0) {
            CallManager.sendDtmfTone(digit)
        }
        return true
    }

    @Suppress("DEPRECATION")
    private fun configureLockScreenDisplay() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
    }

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
