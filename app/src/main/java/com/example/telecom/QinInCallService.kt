package com.example.telecom

import android.content.Intent
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService
import com.example.InCallActivity

/**
 * Android Telecom [InCallService] allowing Qin Dialer to manage outgoing & incoming calls
 * completely inside the app once selected as the Default Phone App.
 */
class QinInCallService : InCallService() {

    override fun onBind(intent: Intent?): android.os.IBinder? {
        CallManager.attachService(this)
        return super.onBind(intent)
    }

    override fun onUnbind(intent: Intent?): Boolean {
        CallManager.detachService(this)
        return super.onUnbind(intent)
    }

    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)
        CallManager.attachService(this)
        CallManager.onCallAdded(applicationContext, call)

        val inCallIntent = Intent(applicationContext, InCallActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        startActivity(inCallIntent)
    }

    override fun onCallRemoved(call: Call) {
        super.onCallRemoved(call)
        CallManager.onCallRemoved(call)
    }

    @Deprecated("Deprecated in API 34 in favor of onCallEndpointChanged; kept for broad minSdk 24+ Qin compatibility")
    override fun onCallAudioStateChanged(audioState: CallAudioState) {
        super.onCallAudioStateChanged(audioState)
        CallManager.onAudioStateChanged(audioState)
    }
}
