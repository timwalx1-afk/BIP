package com.example.device

import android.Manifest
import android.annotation.SuppressLint
import android.app.role.RoleManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.location.Geocoder
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.Settings
import android.view.KeyEvent
import androidx.core.content.ContextCompat
import com.example.data.model.AssistantAction
import com.example.service.NotificationBridge
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.coroutines.resume

data class BatteryTelemetry(
    val levelPercent: Int,
    val isCharging: Boolean,
    val source: String,
    val temperatureC: Float
)

data class CalendarEventInfo(
    val id: Long,
    val title: String,
    val startMillis: Long,
    val location: String
)

data class DeviceLocationInfo(
    val latitude: Double,
    val longitude: Double,
    val label: String
)

data class PermissionStatusSnapshot(
    val microphone: Boolean,
    val notifications: Boolean,
    val location: Boolean,
    val readCalendar: Boolean,
    val writeCalendar: Boolean,
    val notificationListener: Boolean,
    val ignoringBatteryOptimizations: Boolean,
    val isDefaultAssistant: Boolean = false
)

class AndroidDeviceBridge(context: Context) {
    private val appContext = context.applicationContext

    fun getPermissionSnapshot(): PermissionStatusSnapshot {
        val pm = appContext.getSystemService(PowerManager::class.java)
        val batteryIgnored = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            pm?.isIgnoringBatteryOptimizations(appContext.packageName) == true
        } else true
        val notifGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            hasPermission(Manifest.permission.POST_NOTIFICATIONS)
        } else true

        return PermissionStatusSnapshot(
            microphone = hasPermission(Manifest.permission.RECORD_AUDIO),
            notifications = notifGranted,
            location = hasPermission(Manifest.permission.ACCESS_COARSE_LOCATION) ||
                hasPermission(Manifest.permission.ACCESS_FINE_LOCATION),
            readCalendar = hasPermission(Manifest.permission.READ_CALENDAR),
            writeCalendar = hasPermission(Manifest.permission.WRITE_CALENDAR),
            notificationListener = NotificationBridge.isAccessGranted(appContext),
            ignoringBatteryOptimizations = batteryIgnored,
            isDefaultAssistant = isDefaultAssistantApp()
        )
    }

    fun isDefaultAssistantApp(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = appContext.getSystemService(RoleManager::class.java)
            if (roleManager?.isRoleHeld(RoleManager.ROLE_ASSISTANT) == true) {
                return true
            }
        }
        val configuredAssistant = runCatching {
            Settings.Secure.getString(appContext.contentResolver, "assistant")
        }.getOrNull().orEmpty()
        return configuredAssistant.startsWith("${appContext.packageName}/")
    }

    fun createDefaultAssistantIntent(): Intent {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = appContext.getSystemService(RoleManager::class.java)
            if (roleManager != null &&
                roleManager.isRoleAvailable(RoleManager.ROLE_ASSISTANT) &&
                !roleManager.isRoleHeld(RoleManager.ROLE_ASSISTANT)
            ) {
                return roleManager.createRequestRoleIntent(RoleManager.ROLE_ASSISTANT)
            }
        }
        return Intent(Settings.ACTION_VOICE_INPUT_SETTINGS).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
    }

    fun hasPermission(permission: String): Boolean =
        ContextCompat.checkSelfPermission(appContext, permission) == PackageManager.PERMISSION_GRANTED

    fun getBatteryTelemetry(): BatteryTelemetry {
        val intent = appContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val pct = if (level >= 0 && scale > 0) ((level * 100f) / scale).toInt() else -1
        val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        val plugged = intent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        val source = when (plugged) {
            BatteryManager.BATTERY_PLUGGED_AC -> "AC Charger"
            BatteryManager.BATTERY_PLUGGED_USB -> "USB"
            BatteryManager.BATTERY_PLUGGED_WIRELESS -> "Wireless"
            else -> "Battery"
        }
        val tempTenths = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
        return BatteryTelemetry(
            levelPercent = pct,
            isCharging = charging,
            source = source,
            temperatureC = tempTenths / 10f
        )
    }

    @SuppressLint("MissingPermission")
    suspend fun getCurrentLocation(): Result<DeviceLocationInfo> {
        if (!hasPermission(Manifest.permission.ACCESS_COARSE_LOCATION) &&
            !hasPermission(Manifest.permission.ACCESS_FINE_LOCATION)
        ) {
            return Result.failure(SecurityException("Location permission has not been granted."))
        }

        val client = LocationServices.getFusedLocationProviderClient(appContext)
        val cts = CancellationTokenSource()
        val loc = suspendCancellableCoroutine<android.location.Location?> { cont ->
            cont.invokeOnCancellation { cts.cancel() }
            client.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, cts.token)
                .addOnSuccessListener { current ->
                    if (current != null) {
                        cont.resume(current)
                    } else {
                        client.lastLocation
                            .addOnSuccessListener { last -> cont.resume(last) }
                            .addOnFailureListener { cont.resume(null) }
                    }
                }
                .addOnFailureListener {
                    client.lastLocation
                        .addOnSuccessListener { last -> cont.resume(last) }
                        .addOnFailureListener { cont.resume(null) }
                }
        } ?: return Result.failure(IllegalStateException("Unable to acquire device location right now."))

        val label = withContext(Dispatchers.IO) {
            try {
                @Suppress("DEPRECATION")
                val addresses = Geocoder(appContext, Locale.getDefault())
                    .getFromLocation(loc.latitude, loc.longitude, 1)
                val first = addresses?.firstOrNull()
                listOfNotNull(first?.locality, first?.adminArea, first?.countryName)
                    .distinct()
                    .joinToString(", ")
                    .ifBlank { "%.4f, %.4f".format(loc.latitude, loc.longitude) }
            } catch (_: Exception) {
                "%.4f, %.4f".format(loc.latitude, loc.longitude)
            }
        }

        return Result.success(DeviceLocationInfo(loc.latitude, loc.longitude, label))
    }

    suspend fun getUpcomingCalendarEvents(limit: Int = 8): Result<List<CalendarEventInfo>> =
        withContext(Dispatchers.IO) {
            if (!hasPermission(Manifest.permission.READ_CALENDAR)) {
                return@withContext Result.failure(SecurityException("Calendar read permission is required."))
            }
            try {
                val now = System.currentTimeMillis()
                val weekAhead = now + 7L * 24 * 60 * 60 * 1000
                val builder = CalendarContract.Instances.CONTENT_URI.buildUpon()
                android.content.ContentUris.appendId(builder, now)
                android.content.ContentUris.appendId(builder, weekAhead)

                val projection = arrayOf(
                    CalendarContract.Instances.EVENT_ID,
                    CalendarContract.Instances.TITLE,
                    CalendarContract.Instances.BEGIN,
                    CalendarContract.Instances.EVENT_LOCATION
                )
                val events = mutableListOf<CalendarEventInfo>()
                appContext.contentResolver.query(
                    builder.build(),
                    projection,
                    null,
                    null,
                    "${CalendarContract.Instances.BEGIN} ASC"
                )?.use { cursor ->
                    while (cursor.moveToNext() && events.size < limit) {
                        val id = cursor.getLong(0)
                        val title = cursor.getString(1).orEmpty().ifBlank { "Untitled Event" }
                        val begin = cursor.getLong(2)
                        val location = cursor.getString(3).orEmpty()
                        events.add(CalendarEventInfo(id, title, begin, location))
                    }
                }
                Result.success(events)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun insertCalendarEvent(
        title: String,
        description: String,
        startOffsetMinutes: Int,
        durationMinutes: Int
    ): Result<String> = withContext(Dispatchers.IO) {
        if (!hasPermission(Manifest.permission.WRITE_CALENDAR) ||
            !hasPermission(Manifest.permission.READ_CALENDAR)
        ) {
            return@withContext Result.failure(SecurityException("Calendar read/write permissions are required."))
        }
        try {
            val calId = findPrimaryCalendarId()
                ?: return@withContext Result.failure(IllegalStateException("No writable calendar account found on device."))
            val startMs = System.currentTimeMillis() + startOffsetMinutes.coerceAtLeast(1) * 60_000L
            val endMs = startMs + durationMinutes.coerceIn(15, 480) * 60_000L
            val values = ContentValues().apply {
                put(CalendarContract.Events.DTSTART, startMs)
                put(CalendarContract.Events.DTEND, endMs)
                put(CalendarContract.Events.TITLE, title.take(160))
                put(CalendarContract.Events.DESCRIPTION, description.take(500))
                put(CalendarContract.Events.CALENDAR_ID, calId)
                put(CalendarContract.Events.EVENT_TIMEZONE, TimeZone.getDefault().id)
            }
            val uri = appContext.contentResolver.insert(CalendarContract.Events.CONTENT_URI, values)
            if (uri != null) {
                val fmt = SimpleDateFormat("EEE h:mm a", Locale.getDefault())
                Result.success("Added \"$title\" for ${fmt.format(Date(startMs))}.")
            } else {
                Result.failure(IllegalStateException("Calendar provider rejected event creation."))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun findPrimaryCalendarId(): Long? {
        val projection = arrayOf(
            CalendarContract.Calendars._ID,
            CalendarContract.Calendars.IS_PRIMARY
        )
        appContext.contentResolver.query(
            CalendarContract.Calendars.CONTENT_URI,
            projection,
            "${CalendarContract.Calendars.VISIBLE} = 1",
            null,
            null
        )?.use { cursor ->
            var fallbackId: Long? = null
            while (cursor.moveToNext()) {
                val id = cursor.getLong(0)
                val primary = cursor.getInt(1) == 1
                if (primary) return id
                if (fallbackId == null) fallbackId = id
            }
            return fallbackId
        }
        return null
    }

    fun executeAction(action: AssistantAction): Result<String> {
        return try {
            when (action) {
                is AssistantAction.DialPhone -> {
                    val clean = action.phoneNumber.filter { it.isDigit() || it == '+' || it == '*' || it == '#' }
                    if (clean.isBlank()) {
                        return Result.failure(IllegalArgumentException("No phone number provided."))
                    }
                    val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$clean")).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK
                    }
                    appContext.startActivity(intent)
                    Result.success("Opened Dialer for ${action.contactLabel.ifBlank { clean }}.")
                }

                is AssistantAction.SendSms -> {
                    val clean = action.phoneNumber.filter { it.isDigit() || it == '+' }
                    val uri = if (clean.isNotBlank()) Uri.parse("smsto:$clean") else Uri.parse("smsto:")
                    val intent = Intent(Intent.ACTION_SENDTO, uri).apply {
                        putExtra("sms_body", action.messageBody)
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK
                    }
                    appContext.startActivity(intent)
                    Result.success("Opened Messages with your drafted text.")
                }

                is AssistantAction.OpenApp -> launchInstalledApp(action.appName)

                is AssistantAction.SetAlarm -> {
                    val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                        putExtra(AlarmClock.EXTRA_HOUR, action.hour.coerceIn(0, 23))
                        putExtra(AlarmClock.EXTRA_MINUTES, action.minute.coerceIn(0, 59))
                        putExtra(AlarmClock.EXTRA_MESSAGE, action.label.ifBlank { "BIP Alarm" })
                        putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK
                    }
                    appContext.startActivity(intent)
                    Result.success("Opened Clock to confirm your %02d:%02d alarm.".format(action.hour, action.minute))
                }

                is AssistantAction.SetTimer -> {
                    val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
                        putExtra(AlarmClock.EXTRA_LENGTH, action.seconds.coerceIn(1, 86400))
                        putExtra(AlarmClock.EXTRA_MESSAGE, action.label.ifBlank { "BIP Timer" })
                        putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK
                    }
                    appContext.startActivity(intent)
                    Result.success("Opened Clock to start a ${action.seconds}-second timer.")
                }

                is AssistantAction.AdjustVolume -> adjustDeviceVolume(action.stream, action.direction, action.percent)

                is AssistantAction.OpenSettingsPanel -> openSettingsScreen(action.panel)

                is AssistantAction.MediaControl -> dispatchMediaCommand(action.command)

                is AssistantAction.OpenUrl -> {
                    val normalized = if (action.url.startsWith("http://") || action.url.startsWith("https://")) {
                        action.url
                    } else {
                        "https://${action.url}"
                    }
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(normalized)).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK
                    }
                    appContext.startActivity(intent)
                    Result.success("Opened $normalized in your browser.")
                }

                is AssistantAction.WebSearch -> {
                    val url = "https://www.google.com/search?q=${Uri.encode(action.query)}"
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK
                    }
                    appContext.startActivity(intent)
                    Result.success("Opened web search for \"${action.query}\".")
                }

                else -> Result.failure(UnsupportedOperationException("Action handled asynchronously."))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun launchInstalledApp(appName: String): Result<String> {
        val pm = appContext.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val apps = pm.queryIntentActivities(mainIntent, 0)
        val query = appName.trim().lowercase()
        val bestMatch = apps.firstOrNull {
            pm.getApplicationLabel(it.activityInfo.applicationInfo).toString().equals(appName, ignoreCase = true)
        } ?: apps.firstOrNull {
            pm.getApplicationLabel(it.activityInfo.applicationInfo).toString().lowercase().contains(query)
        }

        if (bestMatch == null) {
            return Result.failure(IllegalStateException("Could not find an installed app matching \"$appName\"."))
        }
        val pkg = bestMatch.activityInfo.packageName
        val label = pm.getApplicationLabel(bestMatch.activityInfo.applicationInfo).toString()
        val launchIntent = pm.getLaunchIntentForPackage(pkg)?.apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        } ?: return Result.failure(IllegalStateException("$label cannot be launched directly."))
        appContext.startActivity(launchIntent)
        return Result.success("Launched $label.")
    }

    private fun adjustDeviceVolume(stream: String, direction: String, percent: Int?): Result<String> {
        val am = appContext.getSystemService(AudioManager::class.java)
            ?: return Result.failure(IllegalStateException("AudioManager unavailable"))
        val streamType = when (stream.lowercase()) {
            "ring", "ringer" -> AudioManager.STREAM_RING
            "alarm" -> AudioManager.STREAM_ALARM
            "call", "voice" -> AudioManager.STREAM_VOICE_CALL
            else -> AudioManager.STREAM_MUSIC
        }
        val dir = direction.lowercase()
        when {
            "mute" in dir -> am.adjustStreamVolume(streamType, AudioManager.ADJUST_MUTE, AudioManager.FLAG_SHOW_UI)
            "unmute" in dir -> am.adjustStreamVolume(streamType, AudioManager.ADJUST_UNMUTE, AudioManager.FLAG_SHOW_UI)
            percent != null -> {
                val max = am.getStreamMaxVolume(streamType)
                val target = ((percent.coerceIn(0, 100) / 100f) * max).toInt().coerceIn(0, max)
                am.setStreamVolume(streamType, target, AudioManager.FLAG_SHOW_UI)
            }
            "down" in dir || "lower" in dir || "decrease" in dir ->
                am.adjustStreamVolume(streamType, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
            else ->
                am.adjustStreamVolume(streamType, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
        }
        val current = am.getStreamVolume(streamType)
        val max = am.getStreamMaxVolume(streamType)
        return Result.success("Adjusted $stream volume ($current/$max).")
    }

    private fun openSettingsScreen(panel: String): Result<String> {
        val p = panel.lowercase()
        val intent = when {
            "wifi" in p || "wi-fi" in p || "internet" in p -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY)
                } else {
                    Intent(Settings.ACTION_WIFI_SETTINGS)
                }
            }
            "bluetooth" in p -> Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
            "display" in p || "brightness" in p -> Intent(Settings.ACTION_DISPLAY_SETTINGS)
            "sound" in p || "volume" in p -> Intent(Settings.ACTION_SOUND_SETTINGS)
            "battery" in p -> Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS)
            else -> Intent(Settings.ACTION_SETTINGS)
        }.apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK }
        appContext.startActivity(intent)
        return Result.success("Opened $panel settings.")
    }

    private fun dispatchMediaCommand(command: String): Result<String> {
        val am = appContext.getSystemService(AudioManager::class.java)
            ?: return Result.failure(IllegalStateException("AudioManager unavailable"))
        val keyCode = when (command.lowercase()) {
            "next", "skip" -> KeyEvent.KEYCODE_MEDIA_NEXT
            "previous", "prev", "back" -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
            "pause" -> KeyEvent.KEYCODE_MEDIA_PAUSE
            "play", "resume" -> KeyEvent.KEYCODE_MEDIA_PLAY
            "stop" -> KeyEvent.KEYCODE_MEDIA_STOP
            else -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
        }
        val now = android.os.SystemClock.uptimeMillis()
        am.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0))
        am.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0))
        return Result.success("Sent media $command command.")
    }

    fun openAppDetailsSettings() {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", appContext.packageName, null)
        ).apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK }
        appContext.startActivity(intent)
    }

    fun openBatteryOptimizationSettings() {
        val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        appContext.startActivity(intent)
    }
}
