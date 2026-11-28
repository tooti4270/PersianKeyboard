package ir.keyboard.persian

import android.app.Activity
import android.app.KeyguardManager
import android.os.Bundle

/**
 * Transparent trampoline that asks for the device lock (PIN/pattern/
 * fingerprint) and, on success, unlocks the app + clipboard for 5 minutes.
 * Used by the keyboard service, which cannot show the prompt itself.
 */
class LockActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = Prefs(this)
        val km = getSystemService(KEYGUARD_SERVICE) as? KeyguardManager
        if (km == null || !km.isKeyguardSecure) {
            // no device lock set right now: nothing to ask for. Only a short
            // grace period — a permanent unlock here used to keep the app
            // lock disabled forever even after the user set a PIN later.
            prefs.unlockedUntil = System.currentTimeMillis() + 5 * 60_000L
            finish()
            return
        }
        if (System.currentTimeMillis() <= prefs.unlockedUntil) {
            finish()
            return
        }
        val intent = km.createConfirmDeviceCredentialIntent(
            "کیبورد فارسی", "برای باز کردن کلیپ‌بورد، قفل گوشی را باز کن",
        )
        if (intent == null) {
            prefs.unlockedUntil = System.currentTimeMillis() + 5 * 60_000L
            finish()
            return
        }
        @Suppress("DEPRECATION")
        startActivityForResult(intent, 7)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: android.content.Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 7 && resultCode == RESULT_OK) {
            Prefs(this).unlockedUntil = System.currentTimeMillis() + 5 * 60_000L
        }
        finish()
    }
}
