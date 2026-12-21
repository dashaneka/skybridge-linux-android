package lol.bestai.rjnish.widgets

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.*
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.view.View
import android.widget.RemoteViews
import lol.bestai.rjnish.MainActivity
import lol.bestai.rjnish.R
import lol.bestai.rjnish.ui.NotificationHelper
import java.util.UUID

internal fun Context.storage() = getSharedPreferences("home_widgets", Context.MODE_PRIVATE)
internal fun Context.ids() = AppWidgetManager.getInstance(this).getAppWidgetIds(ComponentName(this, HomeWidget::class.java))
internal fun Context.spec(id: Int) = storage().getString("s$id", null)?.let(WidgetSpec::decode)
internal fun Context.save(id: Int, spec: WidgetSpec) {
    if (id !in ids()) return
    val changed = spec(id)?.feeds != spec.feeds
    val edit = storage().edit().putString("s$id", spec.encode())
    if (changed) {
        edit.remove("stamp$id").remove("data$id").remove("meters$id")
        fileStreamPathForPin(id).delete()
    }
    edit.apply()
    if (spec.live && "pins" !in spec.feeds) applyReadings(id) else render(id)
    if (spec.live && changed) refreshWidgets()
}

internal fun Context.pin(spec: WidgetSpec): Boolean {
    val manager = AppWidgetManager.getInstance(this)
    if (!manager.isRequestPinAppWidgetSupported) return false
    // The launcher supplies only the assigned ID. Keep the approved spec in our own process.
    val key = UUID.randomUUID().toString()
    val now = System.currentTimeMillis()
    val edit = storage().edit()
    storage().all.keys.filter { it.startsWith("expiry:") && storage().getLong(it,0) < now }.forEach {
        edit.remove(it).remove(it.removePrefix("expiry:"))
    }
    edit.putLong("expiry:$key", now + 600000).putString(key, spec.encode()).apply()
    val intent = Intent(this, HomeWidget::class.java).setAction("pin").setData(Uri.parse("rjnish://pin/$key"))
    val callback = PendingIntent.getBroadcast(this, 0, intent, PendingIntent.FLAG_ONE_SHOT or
        (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0))
    return manager.requestPinAppWidget(ComponentName(this, HomeWidget::class.java), null, callback)
}

class HomeWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { id ->
            val current = context.spec(id)
            if (current?.live == true && "pins" !in current.feeds) context.applyReadings(id)
            else context.render(id)
        }
        if (ids.any { context.spec(it)?.live == true }) context.refreshWidgets()
    }
    override fun onDeleted(context: Context, ids: IntArray) {
        ids.forEach { id ->
            context.storage().edit().remove("s$id").remove("stamp$id").remove("data$id").remove("meters$id").apply()
            context.fileStreamPathForPin(id).delete()
        }
    }
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in setOf("pin","refresh","a","b","toggle")) {
            super.onReceive(context,intent)
            return
        }
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1)
        if (id !in context.ids()) return
        if (intent.action == "pin") {
            val key = intent.data?.lastPathSegment ?: return
            val storage = context.storage()
            if (storage.getLong("expiry:$key",0) < System.currentTimeMillis() || context.spec(id) != null) return
            val draft = WidgetSpec.decode(storage.getString(key,null) ?: return) ?: return
            storage.edit().remove(key).remove("expiry:$key").apply()
            context.save(id,draft)
            return
        }
        val spec = context.spec(id) ?: return
        when (intent.action) {
            "refresh" -> context.refreshWidgets(immediate = true)
            "a" -> context.save(id, spec.copy(a = (spec.a + 1).coerceAtMost(999)))
            "b" -> context.save(id, spec.copy(b = (spec.b + 1).coerceAtMost(999)))
            "toggle" -> if ("tasks" in spec.feeds) context.save(id,spec.toggle(intent.getIntExtra("index",-1)))
        }
    }
}

private val pinDecodeExecutor by lazy { java.util.concurrent.Executors.newSingleThreadExecutor() }

internal fun Context.fileStreamPathForPin(id: Int) = java.io.File(cacheDir,"widget-$id.jpg")
internal fun Context.render(id: Int, photo: Bitmap? = null, allowDiskDecode: Boolean = true) {
    val spec = spec(id)
    val feeds = spec?.feeds.orEmpty()
    if ("pins" in feeds && photo == null && allowDiskDecode) {
        val file = fileStreamPathForPin(id)
        if (file.isFile) {
            val appCtx = applicationContext
            pinDecodeExecutor.execute {
                val decoded = runCatching { android.graphics.BitmapFactory.decodeFile(file.path) }.getOrNull()
                android.os.Handler(android.os.Looper.getMainLooper()).post {
                    appCtx.render(id, photo = decoded, allowDiskDecode = false)
                }
            }
            return
        }
    }
    val views = RemoteViews(packageName, R.layout.home_widget)
    val storage = storage()
    fun event(action: String): PendingIntent {
        val intent = Intent(this,HomeWidget::class.java).setAction(action)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,id)
        val mutable = action == "toggle" && Build.VERSION.SDK_INT >= 31
        return PendingIntent.getBroadcast(this,id,intent,PendingIntent.FLAG_UPDATE_CURRENT or
            if (mutable) PendingIntent.FLAG_MUTABLE else PendingIntent.FLAG_IMMUTABLE)
    }
    val editor = PendingIntent.getActivity(this,id,Intent(this,WidgetStudio::class.java)
        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,id),PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    val app = Intent(this,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    if ("chat" in feeds) app.action = MainActivity.ACTION_NEW_CHAT
    else if (feeds.any { it=="codex" || it=="gemini" || it=="cursor" }) app.putExtra(NotificationHelper.EXTRA_CHAT_ID,"__usage__")
    val open = PendingIntent.getActivity(this,id,app,PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    val listTapTemplate = PendingIntent.getActivity(
        this,
        id + 100_000,
        if (spec == null || "note" in feeds) Intent(this, WidgetStudio::class.java).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id) else app,
        PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
    )
    val rows = mutableListOf<String>()
    val data = storage.getString("data$id",null)
    val panels = readBars(storage.getString("meters$id",null)).panels()
    val tasks = if ("tasks" in feeds) spec?.items.orEmpty() else emptyList()
    rows.addAll(tasks.map { if (it.startsWith("✓ ")) it else "○  $it" })
    if ("tasks" in feeds && tasks.isEmpty()) rows.add("Tap Edit to add tasks")
    if ("score" in feeds && spec != null) rows.add(
        spec.items.getOrNull(0).orEmpty().ifBlank { "A" }.take(14) + "   " + spec.a + "   —   " + spec.b +
            "   " + spec.items.getOrNull(1).orEmpty().ifBlank { "B" }.take(14))
    if ("note" in feeds && tasks.isEmpty()) rows.addAll(spec?.items.orEmpty())
    if (spec?.live == true) rows.addAll(data?.lines()?.filter { it.isNotBlank() } ?: listOf("Waiting for an update…"))
    if (rows.isEmpty() && panels.isEmpty()) rows.add(if (spec == null) "Tap to design your widget" else "What’s on your mind?")
    val picture = if ("pins" in feeds) photo else null
    val useList = picture == null && Build.VERSION.SDK_INT >= 31 && (panels.isNotEmpty() || rows.size > 1 || tasks.isNotEmpty() || rows.first().length > 65)
    with(views) {
        setInt(R.id.widget_panel,"setBackgroundResource", when(spec?.style) {
            "ocean" -> R.drawable.glass_ocean
            "moss" -> R.drawable.glass_moss
            else -> R.drawable.glass_ember
        })
        setTextViewText(R.id.widget_heading,spec?.title ?: "rjnish")
        setOnClickPendingIntent(R.id.widget_edit,editor)
        setOnClickPendingIntent(R.id.widget_heading,if (spec==null) editor else open)
        setViewVisibility(R.id.widget_refresh,if (spec?.live == true) View.VISIBLE else View.GONE)
        setOnClickPendingIntent(R.id.widget_refresh,event("refresh"))
        setViewVisibility(R.id.widget_body,if (picture==null && !useList) View.VISIBLE else View.GONE)
        setTextViewText(R.id.widget_body,rows.joinToString("\n"))
        setOnClickPendingIntent(R.id.widget_body,if (spec==null || "note" in feeds || "tasks" in feeds) editor else open)
        setViewVisibility(R.id.widget_photo,if (picture != null) View.VISIBLE else View.GONE)
        if (picture != null) {
            setImageViewBitmap(R.id.widget_photo,picture)
            setOnClickPendingIntent(R.id.widget_photo,open)
        }
        setViewVisibility(R.id.widget_list,if (useList) View.VISIBLE else View.GONE)
        if (Build.VERSION.SDK_INT >= 31 && useList) {
            val list = RemoteViews.RemoteCollectionItems.Builder().setViewTypeCount(2)
            val isTaskList = tasks.isNotEmpty()
            panels.forEachIndexed { index, panel ->
                list.addItem(index.toLong(),meterRow(panel, clickable = !isTaskList))
            }
            rows.forEachIndexed { i, line ->
                val row = RemoteViews(packageName,R.layout.widget_line)
                row.setTextViewText(R.id.widget_item,line)
                if (isTaskList) {
                    if (i < tasks.size) row.setOnClickFillInIntent(R.id.widget_item, Intent().putExtra("index",i))
                } else {
                    row.setOnClickFillInIntent(R.id.widget_item, Intent())
                }
                list.addItem((i + panels.size).toLong(),row)
            }
            setPendingIntentTemplate(R.id.widget_list, if (isTaskList) event("toggle") else listTapTemplate)
            setRemoteAdapter(R.id.widget_list,list.build())
        }
        val score = "score" in feeds
        val editable = spec==null || "tasks" in feeds || "note" in feeds
        setViewVisibility(R.id.widget_left,if (score) View.VISIBLE else View.GONE)
        setViewVisibility(R.id.widget_stamp,if (score) View.GONE else View.VISIBLE)
        setTextViewText(R.id.widget_stamp,when {
            spec?.live == true -> storage.getString("stamp$id","Updating…")
            tasks.isNotEmpty() -> tasks.count { it.startsWith("✓ ") }.toString() + " / " + tasks.size + " done"
            else -> "rjnish"
        })
        setTextViewText(R.id.widget_left,"+1  A")
        setOnClickPendingIntent(R.id.widget_left,event("a"))
        setTextViewText(R.id.widget_action,when {
            score -> "+1  B"
            spec==null -> "Set up  ↗"
            editable -> "Edit  ↗"
            "chat" in feeds -> "Ask rjnish  ↗"
            else -> "Open  ↗"
        })
        setOnClickPendingIntent(R.id.widget_action,when {
            score -> event("b")
            editable -> editor
            else -> open
        })
    }
    AppWidgetManager.getInstance(this).updateAppWidget(id,views)
}
