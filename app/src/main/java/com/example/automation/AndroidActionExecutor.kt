package com.example.automation

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.MediaStore
import android.provider.Settings
import java.net.URLEncoder
import java.util.Calendar

class AndroidActionExecutor(private val context: Context) {

    fun executeSystemAction(action: AgentAction): ActionExecutionOutcome {
        return try {
            when (action) {
                is AgentAction.SetAlarm -> trySyncAlarmWithClock(action)
                is AgentAction.SetTimer -> trySyncTimerWithClock(action)
                is AgentAction.OpenWebSearch -> openWebSearch(action.query)
                is AgentAction.OpenYouTubeSearch -> openYouTubeSearch(action.query)
                is AgentAction.OpenApp -> openApp(action.appKey, action.displayName)
                is AgentAction.OpenInstalledApp -> openInstalledAppByName(action.appName)
                is AgentAction.OpenSystemPanel -> openSystemPanel(action.panelKey, action.displayName)
                is AgentAction.SetTorch -> setFlashlight(action.enabled)
                is AgentAction.SetVolume -> controlVolume(action.mode)
                is AgentAction.DialNumber -> dialNumber(action.phone)
                AgentAction.VibratePhone -> vibratePhone()
                is AgentAction.DraftSms -> draftSms(action.phone, action.body)
                is AgentAction.DraftEmail -> draftEmail(action.recipient, action.subject, action.body)
                is AgentAction.AddCalendarEvent -> addCalendarEvent(action)
                is AgentAction.ShareText -> shareText(action.text)
                else -> ActionExecutionOutcome(true, "Executed locally inside TaskPilot")
            }
        } catch (_: ActivityNotFoundException) {
            ActionExecutionOutcome(false, "No app available on this device for: ${action.label}")
        } catch (e: Exception) {
            ActionExecutionOutcome(false, e.localizedMessage ?: "Unable to launch action")
        }
    }

    private fun startSafely(intent: Intent): Boolean {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun setFlashlight(enabled: Boolean): ActionExecutionOutcome {
        return try {
            val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val cameraId = cameraManager.cameraIdList.firstOrNull { id ->
                cameraManager.getCameraCharacteristics(id)
                    .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
            if (cameraId == null) {
                ActionExecutionOutcome(false, "No flashlight hardware detected on this device/emulator.")
            } else {
                cameraManager.setTorchMode(cameraId, enabled)
                ActionExecutionOutcome(true, if (enabled) "Flashlight turned ON" else "Flashlight turned OFF")
            }
        } catch (_: Exception) {
            ActionExecutionOutcome(false, "Flashlight is unavailable on this device.")
        }
    }

    private fun controlVolume(mode: String): ActionExecutionOutcome {
        return try {
            val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            when (mode.uppercase()) {
                "UP" -> {
                    audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
                    val cur = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
                    val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                    ActionExecutionOutcome(true, "Volume raised ($cur/$max)")
                }
                "DOWN" -> {
                    audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
                    val cur = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
                    val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                    ActionExecutionOutcome(true, "Volume lowered ($cur/$max)")
                }
                "MAX" -> {
                    val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                    audio.setStreamVolume(AudioManager.STREAM_MUSIC, max, AudioManager.FLAG_SHOW_UI)
                    ActionExecutionOutcome(true, "Media volume set to MAX ($max/$max)")
                }
                "MUTE" -> {
                    audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_MUTE, AudioManager.FLAG_SHOW_UI)
                    ActionExecutionOutcome(true, "Media volume muted")
                }
                "UNMUTE" -> {
                    audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, AudioManager.FLAG_SHOW_UI)
                    ActionExecutionOutcome(true, "Media volume unmuted")
                }
                else -> ActionExecutionOutcome(false, "Unknown volume command: $mode")
            }
        } catch (_: Exception) {
            ActionExecutionOutcome(false, "Unable to adjust volume on this device.")
        }
    }

    @Suppress("DEPRECATION")
    private fun vibratePhone(): ActionExecutionOutcome {
        return try {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                vm.defaultVibrator
            } else {
                context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            if (!vibrator.hasVibrator()) {
                return ActionExecutionOutcome(false, "Device does not have a vibrator motor.")
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createOneShot(350L, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                vibrator.vibrate(350L)
            }
            ActionExecutionOutcome(true, "Vibrated phone!")
        } catch (_: Exception) {
            ActionExecutionOutcome(false, "Vibration unavailable.")
        }
    }

    private fun openSystemPanel(panelKey: String, displayName: String): ActionExecutionOutcome {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            when (panelKey.lowercase()) {
                "internet", "wifi" -> Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY)
                "volume" -> Intent(Settings.Panel.ACTION_VOLUME)
                "nfc" -> Intent(Settings.Panel.ACTION_NFC)
                "bluetooth" -> Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
                "display", "brightness" -> Intent(Settings.ACTION_DISPLAY_SETTINGS)
                "battery" -> Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS)
                "airplane" -> Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS)
                "hotspot" -> Intent(Settings.ACTION_WIRELESS_SETTINGS)
                "storage" -> Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS)
                "apps" -> Intent(Settings.ACTION_APPLICATION_SETTINGS)
                else -> Intent(Settings.ACTION_SETTINGS)
            }
        } else {
            when (panelKey.lowercase()) {
                "internet", "wifi" -> Intent(Settings.ACTION_WIFI_SETTINGS)
                "bluetooth" -> Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
                "display", "brightness" -> Intent(Settings.ACTION_DISPLAY_SETTINGS)
                "volume" -> Intent(Settings.ACTION_SOUND_SETTINGS)
                else -> Intent(Settings.ACTION_SETTINGS)
            }
        }
        return if (startSafely(intent)) {
            ActionExecutionOutcome(true, "Opened $displayName")
        } else {
            val fallback = startSafely(Intent(Settings.ACTION_SETTINGS))
            if (fallback) ActionExecutionOutcome(true, "Opened Settings")
            else ActionExecutionOutcome(false, "$displayName is unavailable.")
        }
    }

    private fun openInstalledAppByName(requestedName: String): ActionExecutionOutcome {
        val needle = requestedName.trim().lowercase().replace(Regex("\\s+"), " ")
        val needleCompact = needle.replace(" ", "")
        if (needle.isBlank()) return ActionExecutionOutcome(false, "App name missing.")
        return try {
            val pm = context.packageManager
            val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val apps = pm.queryIntentActivities(launcherIntent, 0)
            val bestMatch = apps.firstOrNull { info ->
                val label = info.loadLabel(pm).toString().lowercase().trim()
                val compact = label.replace(" ", "")
                label == needle || compact == needleCompact || label.contains(needle) || compact.contains(needleCompact) || needle.contains(label)
            }
            if (bestMatch != null) {
                val pkg = bestMatch.activityInfo.packageName
                val label = bestMatch.loadLabel(pm).toString()
                val launch = pm.getLaunchIntentForPackage(pkg)
                if (launch != null && startSafely(launch)) {
                    ActionExecutionOutcome(true, "Launched $label")
                } else {
                    ActionExecutionOutcome(false, "Found $label, but Android blocked launch.")
                }
            } else {
                ActionExecutionOutcome(false, "App \"$requestedName\" is not installed on this mobile.")
            }
        } catch (_: Exception) {
            ActionExecutionOutcome(false, "Unable to scan installed apps on this device.")
        }
    }

    private fun dialNumber(phone: String): ActionExecutionOutcome {
        val clean = phone.filter { it.isDigit() || it == '+' }
        val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${Uri.encode(clean)}"))
        return if (startSafely(intent)) {
            ActionExecutionOutcome(true, if (clean.isBlank()) "Opened Phone Dialer" else "Opened Dialer with $clean")
        } else {
            ActionExecutionOutcome(false, "Phone dialer unavailable.")
        }
    }

    private fun trySyncAlarmWithClock(action: AgentAction.SetAlarm): ActionExecutionOutcome {
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, action.hour.coerceIn(0, 23))
            putExtra(AlarmClock.EXTRA_MINUTES, action.minute.coerceIn(0, 59))
            putExtra(AlarmClock.EXTRA_MESSAGE, action.message)
            putExtra(AlarmClock.EXTRA_SKIP_UI, true)
        }
        val synced = startSafely(intent)
        return ActionExecutionOutcome(
            true,
            if (synced) "Alarm active in TaskPilot & Clock app (%02d:%02d)".format(action.hour, action.minute)
            else "Alarm saved in TaskPilot (%02d:%02d)".format(action.hour, action.minute)
        )
    }

    private fun trySyncTimerWithClock(action: AgentAction.SetTimer): ActionExecutionOutcome {
        val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
            putExtra(AlarmClock.EXTRA_LENGTH, action.seconds.coerceAtLeast(1))
            putExtra(AlarmClock.EXTRA_MESSAGE, action.message)
            putExtra(AlarmClock.EXTRA_SKIP_UI, true)
        }
        val synced = startSafely(intent)
        return ActionExecutionOutcome(
            true,
            if (synced) "Live timer running (${formatDuration(action.seconds)}) — synced with Clock"
            else "Live timer running inside TaskPilot (${formatDuration(action.seconds)})"
        )
    }

    private fun openWebSearch(query: String): ActionExecutionOutcome {
        val encoded = URLEncoder.encode(query.ifBlank { "today news" }, "UTF-8")
        val uri = Uri.parse("https://www.google.com/search?q=$encoded")
        return if (startSafely(Intent(Intent.ACTION_VIEW, uri))) {
            ActionExecutionOutcome(true, "Opened Google search for \"$query\"")
        } else {
            ActionExecutionOutcome(false, "Browser unavailable on this device.")
        }
    }

    private fun openYouTubeSearch(query: String): ActionExecutionOutcome {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val url = if (query.isBlank()) "https://www.youtube.com" else "https://www.youtube.com/results?search_query=$encoded"
        return if (startSafely(Intent(Intent.ACTION_VIEW, Uri.parse(url)))) {
            ActionExecutionOutcome(true, if (query.isBlank()) "Opened YouTube" else "Opened YouTube search: \"$query\"")
        } else {
            ActionExecutionOutcome(false, "YouTube/Browser unavailable on this device.")
        }
    }

    private fun openApp(appKey: String, displayName: String): ActionExecutionOutcome {
        val intent = when (appKey.lowercase()) {
            "camera" -> Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
            "settings" -> Intent(Settings.ACTION_SETTINGS)
            "wifi" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY) else Intent(Settings.ACTION_WIFI_SETTINGS)
            "bluetooth" -> Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
            "clock" -> Intent(AlarmClock.ACTION_SHOW_ALARMS)
            "calendar" -> Intent(Intent.ACTION_VIEW, CalendarContract.CONTENT_URI.buildUpon().appendPath("time").build())
            "maps" -> Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q="))
            "youtube" -> Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com"))
            "browser" -> Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com"))
            "dialer" -> Intent(Intent.ACTION_DIAL)
            else -> Intent(Settings.ACTION_SETTINGS)
        }
        return if (startSafely(intent)) {
            ActionExecutionOutcome(true, "Launched $displayName")
        } else {
            ActionExecutionOutcome(false, "$displayName is not available on this device.")
        }
    }

    private fun draftSms(phone: String, body: String): ActionExecutionOutcome {
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${Uri.encode(phone)}")).apply {
            putExtra("sms_body", body)
        }
        return if (startSafely(intent)) {
            ActionExecutionOutcome(true, "Opened SMS draft — review and tap Send.")
        } else {
            ActionExecutionOutcome(false, "Messages app unavailable.")
        }
    }

    private fun draftEmail(recipient: String, subject: String, body: String): ActionExecutionOutcome {
        val intent = Intent(Intent.ACTION_SENDTO).apply {
            data = Uri.parse("mailto:")
            if (recipient.isNotBlank()) putExtra(Intent.EXTRA_EMAIL, arrayOf(recipient))
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, body)
        }
        return if (startSafely(intent)) {
            ActionExecutionOutcome(true, "Opened Email draft for review.")
        } else {
            ActionExecutionOutcome(false, "No Email app available.")
        }
    }

    private fun addCalendarEvent(action: AgentAction.AddCalendarEvent): ActionExecutionOutcome {
        val start = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, action.startHour.coerceIn(0, 23))
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            if (timeInMillis < System.currentTimeMillis()) add(Calendar.DAY_OF_YEAR, 1)
        }
        val intent = Intent(Intent.ACTION_INSERT).apply {
            data = CalendarContract.Events.CONTENT_URI
            putExtra(CalendarContract.Events.TITLE, action.title)
            putExtra(CalendarContract.Events.DESCRIPTION, action.description)
            putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, start.timeInMillis)
            putExtra(CalendarContract.EXTRA_EVENT_END_TIME, start.timeInMillis + 60 * 60 * 1000L)
        }
        return if (startSafely(intent)) {
            ActionExecutionOutcome(true, "Opened Calendar event draft: \"${action.title}\"")
        } else {
            ActionExecutionOutcome(false, "Calendar app unavailable — added to TaskPilot queue.")
        }
    }

    private fun shareText(text: String): ActionExecutionOutcome {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        return if (startSafely(Intent.createChooser(sendIntent, "Share via TaskPilot"))) {
            ActionExecutionOutcome(true, "Opened Share sheet.")
        } else {
            ActionExecutionOutcome(false, "Unable to open Share sheet.")
        }
    }
}
