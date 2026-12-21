package lol.bestai.rjnish.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.MediaStore
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Launch
import androidx.compose.material.icons.automirrored.rounded.Message
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Locale

data class PhoneAction(
    val id: String,
    val type: String,
    val raw: JSONObject,
    val auto: Boolean
)

private val PHONE_ACTION_REGEX = Regex("""\[\[PHONE_ACTION:(\{.*?\})\]\]""")

fun parsePhoneActions(content: String): Pair<String, List<PhoneAction>> {
    val actions = mutableListOf<PhoneAction>()
    var idx = 0
    val cleaned = PHONE_ACTION_REGEX.replace(content) { match ->
        val jsonStr = match.groupValues[1]
        try {
            val obj = JSONObject(jsonStr)
            val type = obj.optString("type").lowercase().trim()
            if (type.isNotBlank()) {
                actions.add(
                    PhoneAction(
                        id = "${type}_${idx}_${jsonStr.hashCode()}",
                        type = type,
                        raw = obj,
                        auto = obj.optBoolean("auto", false)
                    )
                )
                idx++
            }
        } catch (_: Exception) {
        }
        ""
    }.trim()
    return cleaned to actions
}

fun phoneActionDisplayMeta(action: PhoneAction): Triple<String, String, ImageVector> {
    val o = action.raw
    return when (action.type) {
        "alarm" -> {
            val h = o.optInt("hour", 7).coerceIn(0, 23)
            val m = o.optInt("minute", 0).coerceIn(0, 59)
            val ampm = if (h < 12) "AM" else "PM"
            val h12 = when {
                h == 0 -> 12
                h > 12 -> h - 12
                else -> h
            }
            val timeStr = String.format(Locale.US, "%d:%02d %s", h12, m, ampm)
            val lbl = o.optString("label").ifBlank { "Alarm" }
            Triple("Set alarm · $timeStr", lbl, Icons.Rounded.Alarm)
        }
        "timer" -> {
            val secs = o.optInt("seconds", 60).coerceAtLeast(1)
            val dur = when {
                secs >= 3600 -> "${secs / 3600}h ${(secs % 3600) / 60}m"
                secs >= 60 -> "${secs / 60}m" + if (secs % 60 > 0) " ${secs % 60}s" else ""
                else -> "${secs}s"
            }
            val lbl = o.optString("label").ifBlank { "Timer" }
            Triple("Start timer · $dur", lbl, Icons.Rounded.Timer)
        }
        "open_app" -> {
            val app = o.optString("app").ifBlank { o.optString("package", "App") }
            Triple("Open $app", "Launch on Android", Icons.AutoMirrored.Rounded.Launch)
        }
        "calendar" -> {
            val title = o.optString("title").ifBlank { "Calendar Event" }
            val start = o.optString("start_iso").replace("T", " ").ifBlank { "Tap to schedule" }
            Triple(title, "Calendar · $start", Icons.Rounded.Event)
        }
        "maps" -> {
            val q = o.optString("query").ifBlank { "Location" }
            Triple("Maps · $q", "Open directions on phone", Icons.Rounded.LocationOn)
        }
        "dial" -> {
            val phone = o.optString("phone")
            Triple("Call $phone", "Open phone dialer", Icons.Rounded.Call)
        }
        "sms" -> {
            val phone = o.optString("phone")
            val body = o.optString("body")
            Triple("Text $phone", body.ifBlank { "Open Messages draft" }, Icons.AutoMirrored.Rounded.Message)
        }
        "whatsapp" -> {
            val phone = o.optString("phone").ifBlank { "Contact" }
            val txt = o.optString("text")
            Triple("WhatsApp · $phone", txt.ifBlank { "Open WhatsApp draft" }, Icons.AutoMirrored.Rounded.Message)
        }
        "copy" -> {
            val lbl = o.optString("label").ifBlank { "Copy to clipboard" }
            val txt = o.optString("text")
            Triple(lbl, txt.take(60), Icons.Rounded.ContentCopy)
        }
        "url" -> {
            val lbl = o.optString("label").ifBlank { "Open Link" }
            val url = o.optString("url")
            Triple(lbl, url, Icons.AutoMirrored.Rounded.OpenInNew)
        }
        else -> Triple("Phone Action", action.type, Icons.AutoMirrored.Rounded.Launch)
    }
}

private val COMMON_APP_PACKAGES = mapOf(
    "spotify" to "com.spotify.music",
    "whatsapp" to "com.whatsapp",
    "instagram" to "com.instagram.android",
    "youtube" to "com.google.android.youtube",
    "youtube music" to "com.google.android.apps.youtube.music",
    "yt music" to "com.google.android.apps.youtube.music",
    "chrome" to "com.android.chrome",
    "gmail" to "com.google.android.gm",
    "maps" to "com.google.android.apps.maps",
    "google maps" to "com.google.android.apps.maps",
    "telegram" to "org.telegram.messenger",
    "x" to "com.twitter.android",
    "twitter" to "com.twitter.android",
    "pinterest" to "com.pinterest",
    "discord" to "com.discord",
    "reddit" to "com.reddit.frontpage",
    "photos" to "com.google.android.apps.photos",
    "gallery" to "com.sec.android.gallery3d",
    "clock" to "com.sec.android.app.clockpackage",
    "calendar" to "com.samsung.android.calendar",
    "notes" to "com.samsung.android.app.notes",
    "samsung notes" to "com.samsung.android.app.notes",
    "calculator" to "com.sec.android.app.popupcalculator",
    "files" to "com.sec.android.app.myfiles",
    "messages" to "com.google.android.apps.messaging"
)

private fun launchInstalledApp(context: Context, appName: String, explicitPkg: String): String {
    val pm = context.packageManager
    val key = appName.trim().lowercase()

    // System shortcuts first
    when (key) {
        "settings" -> {
            context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return "Opened Settings"
        }
        "wifi", "wi-fi" -> {
            context.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return "Opened Wi-Fi settings"
        }
        "bluetooth" -> {
            context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return "Opened Bluetooth settings"
        }
        "camera" -> {
            context.startActivity(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return "Opened Camera"
        }
    }

    val candidates = mutableListOf<String>()
    if (explicitPkg.isNotBlank()) candidates.add(explicitPkg.trim())
    COMMON_APP_PACKAGES[key]?.let { candidates.add(it) }

    for (pkg in candidates) {
        val intent = pm.getLaunchIntentForPackage(pkg)
        if (intent != null) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            return "Opened ${appName.ifBlank { pkg }}"
        }
    }

    // Dynamic fuzzy lookup across all installed launcher apps on Android
    val mainIntent = Intent(Intent.ACTION_MAIN, null).addCategory(Intent.CATEGORY_LAUNCHER)
    val apps = pm.queryIntentActivities(mainIntent, 0)
    val match = apps.firstOrNull { it.loadLabel(pm).toString().equals(key, ignoreCase = true) }
        ?: apps.firstOrNull { it.loadLabel(pm).toString().lowercase().startsWith(key) }
        ?: apps.firstOrNull { it.loadLabel(pm).toString().lowercase().contains(key) }

    if (match != null) {
        val pkg = match.activityInfo.packageName
        val launch = pm.getLaunchIntentForPackage(pkg)
        if (launch != null) {
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(launch)
            return "Opened ${match.loadLabel(pm)}"
        }
    }
    throw IllegalStateException("App '$appName' not found on phone")
}

private fun parseIsoToMillis(iso: String): Long? {
    if (iso.isBlank()) return null
    val patterns = listOf(
        "yyyy-MM-dd'T'HH:mm:ss",
        "yyyy-MM-dd'T'HH:mm",
        "yyyy-MM-dd HH:mm"
    )
    for (pat in patterns) {
        try {
            val sdf = SimpleDateFormat(pat, Locale.US)
            return sdf.parse(iso.trim())?.time
        } catch (_: Exception) {
        }
    }
    return null
}

fun executePhoneAction(context: Context, action: PhoneAction): String {
    val o = action.raw
    return when (action.type) {
        "alarm" -> {
            val h = o.optInt("hour", 7).coerceIn(0, 23)
            val m = o.optInt("minute", 0).coerceIn(0, 59)
            val label = o.optString("label").ifBlank { "rjnish" }
            val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                putExtra(AlarmClock.EXTRA_HOUR, h)
                putExtra(AlarmClock.EXTRA_MINUTES, m)
                putExtra(AlarmClock.EXTRA_MESSAGE, label)
                putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            String.format(Locale.US, "Alarm set for %02d:%02d", h, m)
        }

        "timer" -> {
            val secs = o.optInt("seconds", 60).coerceAtLeast(1)
            val label = o.optString("label").ifBlank { "rjnish timer" }
            val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
                putExtra(AlarmClock.EXTRA_LENGTH, secs)
                putExtra(AlarmClock.EXTRA_MESSAGE, label)
                putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            "Timer started"
        }

        "open_app" -> {
            launchInstalledApp(context, o.optString("app"), o.optString("package"))
        }

        "calendar" -> {
            val startMs = parseIsoToMillis(o.optString("start_iso")) ?: (System.currentTimeMillis() + 3600_000L)
            val durMin = o.optInt("duration_minutes", 60).coerceAtLeast(15)
            val intent = Intent(Intent.ACTION_INSERT).apply {
                data = CalendarContract.Events.CONTENT_URI
                putExtra(CalendarContract.Events.TITLE, o.optString("title", "Event"))
                putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, startMs)
                putExtra(CalendarContract.EXTRA_EVENT_END_TIME, startMs + durMin * 60_000L)
                o.optString("location").takeIf { it.isNotBlank() }?.let { putExtra(CalendarContract.Events.EVENT_LOCATION, it) }
                o.optString("description").takeIf { it.isNotBlank() }?.let { putExtra(CalendarContract.Events.DESCRIPTION, it) }
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            "Opened Calendar"
        }

        "maps" -> {
            val q = Uri.encode(o.optString("query"))
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=$q")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            "Opened Maps"
        }

        "dial" -> {
            val phone = o.optString("phone").trim()
            val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            "Opened Dialer"
        }

        "sms" -> {
            val phone = o.optString("phone").trim()
            val body = o.optString("body")
            val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$phone")).apply {
                putExtra("sms_body", body)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            "Opened Messages"
        }

        "whatsapp" -> {
            val phone = o.optString("phone").replace(Regex("[^0-9]"), "")
            val txt = Uri.encode(o.optString("text"))
            val url = if (phone.isNotBlank()) "https://wa.me/$phone?text=$txt" else "https://wa.me/?text=$txt"
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            "Opened WhatsApp"
        }

        "copy" -> {
            val txt = o.optString("text")
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("rjnish", txt))
            "Copied to phone clipboard"
        }

        "url" -> {
            val url = o.optString("url").trim()
            val scheme = runCatching { Uri.parse(url).scheme?.lowercase() }.getOrNull()
            if (scheme != "https" && scheme != "http") {
                throw IllegalArgumentException("Blocked unsafe URL scheme")
            }
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            "Opened link"
        }

        else -> "Unsupported action: ${action.type}"
    }
}

@Composable
fun PhoneActionCardsColumn(
    actions: List<PhoneAction>,
    alreadyTriggeredIds: Set<String>
) {
    if (actions.isEmpty()) return
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current

    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        actions.forEach { action ->
            var ranManually by remember(action.id) { mutableStateOf(false) }
            val done = ranManually || action.id in alreadyTriggeredIds
            val (title, subtitle, icon) = remember(action.id) { phoneActionDisplayMeta(action) }

            Surface(
                color = DuetCard,
                border = BorderStroke(1.dp, if (done) DuetSage.copy(alpha = 0.45f) else DuetTerracotta.copy(alpha = 0.42f)),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(2.dp, RoundedCornerShape(16.dp), ambientColor = Color(0x10000000))
                    .clip(RoundedCornerShape(16.dp))
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        try {
                            val msg = executePhoneAction(context, action)
                            ranManually = true
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        } catch (e: Exception) {
                            Toast.makeText(context, e.message ?: "Action failed", Toast.LENGTH_LONG).show()
                        }
                    }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = if (done) DuetSage.copy(alpha = 0.13f) else DuetTerracotta.copy(alpha = 0.13f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (done) Icons.Rounded.Check else icon,
                                contentDescription = null,
                                tint = if (done) DuetSage else DuetTerracotta,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Spacer(Modifier.width(11.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            fontFamily = AnthropicSans,
                            color = DuetInk,
                            fontSize = 13.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (subtitle.isNotBlank()) {
                            Text(
                                text = subtitle,
                                fontFamily = AnthropicSans,
                                color = DuetInkSecondary,
                                fontSize = 11.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Surface(
                        color = if (done) DuetSage.copy(alpha = 0.13f) else DuetInk,
                        shape = RoundedCornerShape(50)
                    ) {
                        Text(
                            text = if (done) "Done" else "Run",
                            fontFamily = AnthropicSans,
                            color = if (done) DuetSage else DuetOnInk,
                            fontSize = 11.5.sp,
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }
    }
}
