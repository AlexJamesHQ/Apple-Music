/*
 * Apple-Music (2026)
 * © cognitiveshadows03 — github.com/cognitiveshadows03
 * © 2026 ΛLΞX JΛMΞS — github.com/AlexJamesHQ (fork modifications, GPL-3.0)
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package dev.citali.lunartune.widget

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.media.MediaRouter2
import android.os.Build
import android.provider.Settings
import android.widget.Toast

/**
 * Invisible screen opened by the widget, so the output picker is launched from the foreground.
 * Order: Vivo screen, then the Android output dialog, then Bluetooth settings.
 */
class OutputSwitcherActivity : Activity() {
    private var handled = false

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus || handled) return
        handled = true
        // Temporary test feedback: shows which step opened, so the next test tells us what works.
        val step =
            when {
                openVivoOutput() -> "Vivo"
                openAndroidOutput() -> "Android"
                tryStart(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) -> "Bluetooth"
                else -> "none"
            }
        Toast.makeText(this, "Output screen: $step", Toast.LENGTH_LONG).show()
        finish()
    }

    private fun openVivoOutput(): Boolean {
        if (!Build.MANUFACTURER.equals("vivo", ignoreCase = true)) return false
        val component = VIVO_OUTPUT_COMPONENT ?: return false
        return tryStart(Intent().setComponent(component))
    }

    private fun openAndroidOutput(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            return runCatching { MediaRouter2.getInstance(this).showSystemOutputSwitcher() }
                .getOrDefault(false)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            // Android 12 and 13 expose the dialog through a SystemUI broadcast receiver.
            val dialog =
                Intent("com.android.systemui.action.LAUNCH_MEDIA_OUTPUT_DIALOG")
                    .setPackage("com.android.systemui")
                    .putExtra("package_name", packageName)
            if (packageManager.queryBroadcastReceivers(dialog, 0).isNotEmpty()) {
                return runCatching { sendBroadcast(dialog) }.isSuccess
            }
        }
        return tryStart(
            Intent("com.android.settings.panel.action.MEDIA_OUTPUT")
                .putExtra("com.android.settings.panel.extra.PACKAGE_NAME", packageName),
        )
    }

    private fun tryStart(intent: Intent): Boolean = runCatching { startActivity(intent) }.isSuccess

    private companion object {
        /**
         * Vivo does not publish its output screen. Read the name from your phone with
         * adb (dumpsys activity activities) while that screen is open, then set it here.
         */
        val VIVO_OUTPUT_COMPONENT: ComponentName? = null
    }
}
