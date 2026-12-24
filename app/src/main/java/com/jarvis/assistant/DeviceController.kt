package com.jarvis.assistant

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import android.provider.Settings
import android.view.KeyEvent

class DeviceController(private val context: Context) {

    fun handleCommand(command: String): String? {
        val lower = command.lowercase().trim()

        return when {
            lower.startsWith("open ") -> {
                val appName = lower.removePrefix("open ").trim()
                if (openAppByName(appName)) "$appName open chestunnanu."
                else "$appName app mee phone lo kanipinchaledhu."
            }
            lower.contains("wifi settings") -> {
                openIntent(Intent(Settings.ACTION_WIFI_SETTINGS))
                "Wi-Fi settings open chestunnanu."
            }
            lower.contains("bluetooth settings") -> {
                openIntent(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
                "Bluetooth settings open chestunnanu."
            }
            lower.contains("pause music") || lower.contains("play music") -> {
                sendMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
                "Music play/pause chesanu."
            }
            lower.contains("next song") -> {
                sendMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT)
                "Next song ki marchanu."
            }
            lower.startsWith("call ") -> {
                val number = lower.removePrefix("call ").replace("[^0-9+]".toRegex(), "")
                if (number.length >= 10) {
                    val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$number")).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent)
                    "$number ki dialer open chesanu. Confirm chesi call cheyyandi."
                } else {
                    "Correct phone number cheppandi."
                }
            }
            else -> null
        }
    }

    private fun openAppByName(name: String): Boolean {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = pm.queryIntentActivities(intent, 0)
        val match = apps.firstOrNull {
            it.loadLabel(pm).toString().lowercase().contains(name)
        } ?: return false
        val launchIntent = pm.getLaunchIntentForPackage(match.activityInfo.packageName) ?: return false
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(launchIntent)
        return true
    }

    private fun openIntent(intent: Intent) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    private fun sendMediaKey(keyCode: Int) {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
    }
}
