package lol.bestai.rjnish.ui

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import lol.bestai.rjnish.MainActivity
import lol.bestai.rjnish.R
import java.util.concurrent.ConcurrentHashMap

object NotificationHelper {
    private const val CHANNEL_DONE_ID = "rjnish_agent_done_v2"
    private const val CHANNEL_WORKING_ID = "rjnish_agent_working"
    const val EXTRA_CHAT_ID = "extra_chat_id"
    const val ONGOING_NOTIF_ID = 8787
    private val lastNotifiedAt = ConcurrentHashMap<String, Long>()

    fun ensureChannels(context: Context) {
        val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        // High-importance heads-up channel for finished agent replies (pops over any app on phone!)
        if (mgr.getNotificationChannel(CHANNEL_DONE_ID) == null) {
            val doneCh = NotificationChannel(
                CHANNEL_DONE_ID,
                "Agent Replies",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Heads-up alerts when rjnish finishes a task on Linux."
                enableVibration(true)
                setShowBadge(true)
            }
            mgr.createNotificationChannel(doneCh)
        }

        // Silent, unobtrusive ongoing channel while a background Linux task is actively running
        if (mgr.getNotificationChannel(CHANNEL_WORKING_ID) == null) {
            val workCh = NotificationChannel(
                CHANNEL_WORKING_ID,
                "Active Linux Tasks",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shows while rjnish is actively running a task so Android delivers completion alerts."
                setShowBadge(false)
                setSound(null, null)
            }
            mgr.createNotificationChannel(workCh)
        }
    }

    fun ensureChannel(context: Context) = ensureChannels(context)

    fun canPost(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun buildOngoingNotification(
        context: Context,
        activeCount: Int,
        label: String,
        titleOverride: String? = null,
        startedAtMs: Long = 0L
    ): Notification {
        ensureChannels(context)
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val title = titleOverride?.takeIf { it.isNotBlank() }
            ?: if (activeCount > 1) "rjnish · $activeCount tasks running" else "rjnish · Working on Linux"
        return NotificationCompat.Builder(context, CHANNEL_WORKING_ID)
            .setSmallIcon(R.drawable.ic_stat_rjnish)
            .setColor(0xFFD6684E.toInt())
            .setContentTitle(title)
            .setContentText(label.ifBlank { "Running on your Linux workstation…" })
            .setOngoing(true)
            .setShowWhen(startedAtMs > 0L)
            .setWhen(startedAtMs)
            .setUsesChronometer(startedAtMs > 0L)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(pi)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    fun notifyResult(context: Context, chatId: String, title: String, msg: lol.bestai.rjnish.data.ChatMessage) {
        val end = msg.content.trim().takeLast(600)
        val build = msg.steps.lastOrNull { it == "Build succeeded" || it == "Build failed" }
        val label = when {
            msg.status == "error" -> "Task failed"
            msg.status == "stopped" -> return
            "Approval requested by Codex" in msg.steps -> "Approval requested"
            "Question from Codex" in msg.steps -> "Question"
            Regex("(?i)(confirm|approve|permission to|approval required)").containsMatchIn(end) && end.endsWith("?") -> "Approval requested"
            end.endsWith("?") -> "Question"
            build != null -> build
            end.contains("BUILD FAILED") -> "Build failed"
            end.contains("BUILD SUCCESSFUL") -> "Build succeeded"
            else -> ""
        }
        val snippet = if (label == "Question" || label == "Approval requested") end.takeLast(200) else msg.content
        notifyAgentDone(context, chatId, if (label.isEmpty()) title else "$label · $title", snippet)
    }

    fun notifyAgentDone(context: Context, chatId: String, chatTitle: String, preview: String) {
        if (!canPost(context)) return
        val now = System.currentTimeMillis()
        val key = chatId.ifBlank { chatTitle }
        val prev = lastNotifiedAt[key] ?: 0L
        if (now - prev < 10_000L) return
        lastNotifiedAt[key] = now
        ensureChannels(context)
        val cleanPreview = lol.bestai.rjnish.data.ConversationText.masked(preview)
            .replace(Regex("""\[\[PHONE_ACTION:\{.*?\}\]\]"""), "")
            .replace(Regex("""!\[[^\]]*]\([^)]+\)"""), "[Image]")
            .replace(Regex("""\[([^\]]+)]\([^)]+\)"""), "$1")
            .replace(Regex("""[#*_`>]"""), "")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .take(220)
            .ifBlank { "Response ready on Linux." }

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_CHAT_ID, chatId.ifBlank { "__usage__" })
        }
        val pi = PendingIntent.getActivity(
            context,
            key.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notif = NotificationCompat.Builder(context, CHANNEL_DONE_ID)
            .setSmallIcon(R.drawable.ic_stat_rjnish)
            .setColor(0xFFD6684E.toInt())
            .setContentTitle(chatTitle.ifBlank { "rjnish" })
            .setContentText(cleanPreview)
            .setStyle(NotificationCompat.BigTextStyle().bigText(cleanPreview))
            .setAutoCancel(true)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setContentIntent(pi)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()

        val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        mgr.notify(key.hashCode() and 0x7FFFFFFF, notif)
    }
}
