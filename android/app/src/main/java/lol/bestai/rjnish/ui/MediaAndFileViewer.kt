package lol.bestai.rjnish.ui

import android.annotation.SuppressLint
import androidx.compose.foundation.border
import androidx.compose.material.icons.outlined.FolderZip
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.pdf.PdfRenderer
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import android.webkit.WebView
import android.widget.MediaController
import android.widget.Toast
import android.widget.VideoView
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material3.TextButton
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import lol.bestai.rjnish.data.CacheStore
import lol.bestai.rjnish.data.DirectoryEntry
import lol.bestai.rjnish.data.DirectoryListing
import lol.bestai.rjnish.data.DirectoryPathException
import lol.bestai.rjnish.data.FileMeta
import lol.bestai.rjnish.data.MediaRef
import lol.bestai.rjnish.data.RjnishClient
import android.util.LruCache
import java.io.File

private val fileMetaCache = LruCache<String, FileMeta>(200)

private val IMAGE_EXTS = setOf("png", "jpg", "jpeg", "webp", "gif", "bmp", "heic", "heif", "avif")
private val KNOWN_FILE_EXTS = IMAGE_EXTS + setOf(
    "pdf", "apk", "html", "htm", "svg", "md", "txt", "json", "csv", "xml", "yaml", "yml",
    "py", "kt", "kts", "js", "ts", "tsx", "jsx", "sh", "bash", "css", "sql", "log",
    "mp4", "webm", "mov", "mp3", "wav", "m4a", "zip", "tar", "gz", "docx", "xlsx"
)

// Only strip matched Markdown wrappers on link labels. File paths remain untouched.
private val trailingFileSize = Regex("""(?i)\s+[·•|–—-]\s*\d+(?:[.,]\d+)?\s*(?:[kmgt]i?)?b\s*$""")

internal fun attachmentTitle(label: String, hasSize: Boolean): String =
    if (hasSize) label.replace(trailingFileSize, "").ifBlank { label } else label

internal fun cleanAttachmentLabel(label: String): String {
    var value = label.trim()
    for (marker in listOf("**", "__", "`", "*")) {
        if (value.length > marker.length * 2 && value.startsWith(marker) && value.endsWith(marker)) {
            value = value.removeSurrounding(marker).trim()
        }
    }
    return value
}

fun extractMediaRefs(content: String, skipInlineMarkdownImages: Boolean = true): List<MediaRef> {
    val found = LinkedHashMap<String, MediaRef>()
    val inlineImgSources = mutableSetOf<String>()

    fun normalize(rawSource: String): String {
        return rawSource.trim()
            .removePrefix("file://")
            .trimEnd('.', ',', ';', ')', ']', '"', '\'', '`')
    }

    fun addCandidate(rawSource: String, explicitLabel: String? = null, allowUnknownExt: Boolean = false) {
        val cleaned = normalize(rawSource)
        if (skipInlineMarkdownImages && cleaned in inlineImgSources) return
        val withoutFragment = cleaned.substringBefore("#").substringBefore("?")
        val ext = withoutFragment.substringAfterLast('.', "").lowercase()
        if (!allowUnknownExt && ext !in KNOWN_FILE_EXTS) return
        val isLocal = cleaned.startsWith("/home/")
        val isRemoteImg = (cleaned.startsWith("http://") || cleaned.startsWith("https://")) && ext in IMAGE_EXTS
        if (!isLocal && !isRemoteImg) return

        val rawName = explicitLabel?.let(::cleanAttachmentLabel)?.takeIf { it.isNotBlank() && !it.startsWith("/") }
            ?: withoutFragment.substringAfterLast('/').ifBlank { "file.${ext.ifBlank { "bin" }}" }
        // Strip leading timestamp prefix added by server uploads (e.g., 1795871549_photo.heic -> photo.heic)
        val prettyName = rawName.replace(Regex("""^\d{10,}_"""), "")
        found.putIfAbsent(
            cleaned,
            MediaRef(
                displayName = prettyName,
                source = cleaned,
                isImage = ext in IMAGE_EXTS,
                ext = ext.ifBlank { "bin" }
            )
        )
    }

    // 0. Explicit user attachments: [Attached file: /home/...] (supports spaces, parentheses, HEIC, any file!)
    Regex("""\[Attached file:\s*([^\]]+)]""").findAll(content).forEach { m ->
        addCandidate(m.groupValues[1], allowUnknownExt = true)
    }

    // 1. Markdown images: ![alt](target) — already rendered inline inside MarkdownText when skipped
    Regex("""!\[([^\]]*)\]\(([^)\s]+)\)""").findAll(content).forEach { m ->
        val norm = normalize(m.groupValues[2])
        if (skipInlineMarkdownImages) {
            inlineImgSources.add(norm)
        } else {
            addCandidate(norm, m.groupValues[1])
        }
    }

    // 2. Markdown file:// links: [label](file:///home/...)
    Regex("""\[([^\]]+)\]\((file:///home/[^)\s]+)\)""").findAll(content).forEach { m ->
        addCandidate(m.groupValues[2], m.groupValues[1])
    }

    // 3. Bare /home/user/... file paths or image URLs
    Regex("""(?:file://)?(/home/[A-Za-z0-9._/\-~+]+\.[A-Za-z0-9]{2,5})""").findAll(content).forEach { m ->
        addCandidate(m.groupValues[1])
    }
    Regex("""(https?://[^\s)\]>"]+\.(?:png|jpe?g|webp|gif|heic|heif|avif)(?:\?[^\s)\]>"]*)?)""", RegexOption.IGNORE_CASE)
        .findAll(content)
        .forEach { m -> addCandidate(m.groupValues[1]) }

    return found.values.toList()
}

// Only suppress a standalone download when its exact target has a file card.
internal fun withoutFileCardLinks(content: String, refs: List<MediaRef>): String {
    val files = refs.filterNot { it.isImage }.mapTo(hashSetOf()) { it.source }
    if (files.isEmpty()) return content
    val link = Regex("""\s*(?:\*\*)?\[[^\]]+]\(file://(/home/[^)\s]+)\)(?:\*\*)?\s*""")
    var fenced = false
    return content.lineSequence().filter { line ->
        if (line.trimStart().startsWith("```")) fenced = !fenced
        fenced || link.matchEntire(line)?.groupValues?.get(1) !in files
    }.joinToString("\n").trim()
}

fun decodeSampledBitmap(file: File, maxDim: Int = 1440): Bitmap? {
    // Use Android ImageDecoder on API 28+ for full hardware HEIC/HEIF/AVIF & EXIF rotation support!
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        try {
            val source = ImageDecoder.createSource(file)
            return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val w = info.size.width
                val h = info.size.height
                val largest = maxOf(w, h)
                if (largest > maxDim && largest > 0) {
                    val scale = maxDim.toFloat() / largest.toFloat()
                    decoder.setTargetSize(
                        (w * scale).toInt().coerceAtLeast(1),
                        (h * scale).toInt().coerceAtLeast(1)
                    )
                }
            }
        } catch (_: Exception) {
            // Fall through to BitmapFactory
        }
    }
    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, opts)
    var sample = 1
    val largest = maxOf(opts.outWidth, opts.outHeight)
    while (largest / sample > maxDim) sample *= 2
    val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
    return BitmapFactory.decodeFile(file.absolutePath, decodeOpts)
}

@Composable
fun MessageAttachmentsRow(
    refs: List<MediaRef>,
    client: RjnishClient,
    cache: CacheStore,
    baseUrl: String,
    token: String,
    isUser: Boolean = false,
    onOpenRef: (MediaRef) -> Unit
) {
    if (refs.isEmpty()) return
    val images = refs.filter { it.isImage }
    val files = refs.filter { !it.isImage }
    val align = if (isUser) Alignment.End else Alignment.Start

    Column(
        modifier = Modifier.padding(top = 4.dp),
        horizontalAlignment = align,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (images.size == 1 && isUser) {
            InlineCachedImageCard(
                ref = images.first(),
                client = client,
                cache = cache,
                baseUrl = baseUrl,
                token = token,
                fullWidth = false,
                isSingleBubble = true,
                onClick = { onOpenRef(images.first()) }
            )
        } else if (images.isNotEmpty()) {
            // Bound decoding and the number of live bitmaps even for very large galleries.
            val pageSize = 4
            val lastPage = (images.size - 1).coerceAtLeast(0) / pageSize
            var requestedPage by rememberSaveable(images.firstOrNull()?.source) { mutableIntStateOf(0) }
            val page = requestedPage.coerceIn(0, lastPage)
            val start = page * pageSize
            images.subList(start, minOf(start + pageSize, images.size)).chunked(2).forEachIndexed { row, pair ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    pair.forEachIndexed { column, ref ->
                        Box(Modifier.weight(1f)) {
                            InlineCachedImageCard(
                                ref = ref, client = client, cache = cache, baseUrl = baseUrl,
                                token = token, fullWidth = true, onClick = { onOpenRef(ref) }
                            )
                            if (images.size > 1) {
                                Box(Modifier.padding(8.dp).size(23.dp)
                                    .background(Color.Black.copy(alpha = .66f), CircleShape)
                                    .border(0.7.dp, Color.White.copy(alpha = .38f), CircleShape),
                                    contentAlignment = Alignment.Center) {
                                    Text((start + row * 2 + column + 1).toString(), color = Color.White, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                    if (pair.size == 1 && images.size > 1) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }

            if (lastPage > 0) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { requestedPage = page - 1 }, enabled = page > 0) {
                        Text("Previous", color = if (page > 0) GlassAction else DuetInkSecondary)
                    }
                    Text("Page " + (page + 1) + " of " + (lastPage + 1), color = DuetInk)
                    TextButton(onClick = { requestedPage = page + 1 }, enabled = page < lastPage) {
                        Text("Next", color = if (page < lastPage) GlassAction else DuetInkSecondary)
                    }
                }
            }
        }

        if (files.isNotEmpty()) {
            Column(
                horizontalAlignment = align,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                files.forEach { ref ->
                    DuetFileCard(
                        ref = ref,
                        client = client,
                        cache = cache,
                        baseUrl = baseUrl,
                        token = token,
                        isUser = isUser,
                        onClick = { onOpenRef(ref) }
                    )
                }
            }
        }
    }
}

@Composable
fun InlineCachedImageCard(
    ref: MediaRef,
    client: RjnishClient,
    cache: CacheStore,
    baseUrl: String,
    token: String,
    fullWidth: Boolean = false,
    isSingleBubble: Boolean = false,
    onClick: () -> Unit
) {
    var bitmap by remember(ref.source) { mutableStateOf(CacheStore.bitmapCache.get(ref.source)) }
    var loading by remember(ref.source) { mutableStateOf(false) }
    var failed by remember(ref.source) { mutableStateOf(false) }
    var retryTick by remember(ref.source) { mutableIntStateOf(0) }

    LaunchedEffect(ref.source, baseUrl, retryTick) {
        if (bitmap != null) return@LaunchedEffect
        // Check disk cache even while offline!
        val cachedFile = cache.mediaCacheFile(ref.source, ref.ext)
        if (cachedFile.exists() && cachedFile.length() > 0) {
            val bmp = withContext(Dispatchers.IO) { decodeSampledBitmap(cachedFile, 1024) }
            if (bmp != null) {
                CacheStore.bitmapCache.put(ref.source, bmp)
                bitmap = bmp
                failed = false
                loading = false
                return@LaunchedEffect
            }
        }
        if (!ref.source.startsWith("http") && baseUrl.isBlank()) {
            loading = false
            failed = true
            return@LaunchedEffect
        }
        loading = true
        failed = false
        try {
            val file = client.downloadMedia(cache, baseUrl, token, ref.source, ref.ext)
            val bmp = withContext(Dispatchers.IO) { decodeSampledBitmap(file, 1024) }
            if (bmp != null) {
                CacheStore.bitmapCache.put(ref.source, bmp)
                bitmap = bmp
                failed = false
            } else {
                failed = true
            }
        } catch (_: Exception) {
            failed = true
        } finally {
            loading = false
        }
    }

    val cardMod = when {
        fullWidth -> Modifier
            .fillMaxWidth()
            .then(bitmap?.let { image ->
                Modifier.aspectRatio((image.width.toFloat() / image.height).coerceIn(0.67f, 3f))
            } ?: Modifier.heightIn(min = if (failed) 60.dp else 156.dp, max = 290.dp))
            .padding(vertical = 2.dp)
        isSingleBubble -> Modifier
            .fillMaxWidth()
            .then(if(failed) Modifier.height(60.dp) else Modifier.aspectRatio(1.65f))
        else -> Modifier
            .width(172.dp)
            .height(172.dp)
    }

    Surface(
        color = if (failed) DuetSurfaceMuted else DuetCard,
        border = BorderStroke(0.6.dp, DuetBorder.copy(alpha = 0.55f)),
        shape = RoundedCornerShape(19.dp),
        modifier = cardMod
            .clip(RoundedCornerShape(19.dp))
            .clickable {
                if (failed) retryTick++ else onClick()
            }
    ) {
        val stateKey = when {
            bitmap != null -> "loaded"
            loading -> "loading"
            else -> "failed"
        }
        Crossfade(targetState = stateKey, animationSpec = tween(220), label = "img_fade") { st ->
            when (st) {
                "loaded" -> {
                    bitmap?.let { bmp ->
                        Box(Modifier.fillMaxSize()) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = ref.displayName,
                                contentScale = if (fullWidth) ContentScale.Fit else ContentScale.Crop,
                                alignment = if(isSingleBubble) Alignment.TopCenter else Alignment.Center,
                                modifier = Modifier.fillMaxSize()
                            )
                            if (ref.source in PhoneSaves.saved || ref.source in PhoneSaves.active) {
                                Box(Modifier.align(Alignment.TopEnd).padding(8.dp)
                                    .background(Color.Black.copy(alpha = .65f), CircleShape)) {
                                    SaveControl(ref, Color.White)
                                }
                            }
                            if (fullWidth || isSingleBubble) {
                                Icon(
                                    Icons.Rounded.OpenInFull, "Expand image", tint = Color.White,
                                    modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp)
                                        .background(Color.Black.copy(alpha = 0.54f), CircleShape)
                                        .padding(6.dp).size(16.dp)
                                )
                            }
                        }
                    }
                }
                "loading" -> {
                    Box(
                        modifier = Modifier.fillMaxWidth().height(160.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp, color = DuetTerracotta)
                    }
                }
                else -> {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                ref.displayName,
                                fontFamily = AnthropicSans,
                                color = DuetInk,
                                fontSize = 14.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                "Couldn’t load image · Tap to retry",
                                fontFamily = AnthropicSans,
                                color = DuetInkSecondary,
                                fontSize = 12.5.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

fun saveFileToPhoneStorage(context: Context, file: File, displayName: String, extRaw: String, checkActive: () -> Unit): android.net.Uri {
    val ext = extRaw.lowercase()
    val safeName = displayName.replace(Regex("[^A-Za-z0-9._-]+"), "_").ifBlank { "rjnish_file.$ext" }
    val finalName = if (safeName.contains(".")) safeName else "$safeName.$ext"
    val mime = when (ext) {
        "png" -> "image/png"
        "jpg", "jpeg" -> "image/jpeg"
        "webp" -> "image/webp"
        "gif" -> "image/gif"
        "heic" -> "image/heic"
        "heif" -> "image/heif"
        "avif" -> "image/avif"
        "mp4" -> "video/mp4"
        "webm" -> "video/webm"
        "mov" -> "video/quicktime"
        "mp3" -> "audio/mpeg"
        "wav" -> "audio/wav"
        "pdf" -> "application/pdf"
        "apk" -> "application/vnd.android.package-archive"
        "html", "htm" -> "text/html"
        else -> "application/octet-stream"
    }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val (collection, relPath, destLabel) = when {
            mime.startsWith("image/") -> Triple(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, "${Environment.DIRECTORY_PICTURES}/rjnish", "Gallery")
            mime.startsWith("video/") -> Triple(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, "${Environment.DIRECTORY_MOVIES}/rjnish", "Gallery")
            else -> Triple(MediaStore.Downloads.EXTERNAL_CONTENT_URI, "${Environment.DIRECTORY_DOWNLOADS}/rjnish", "Downloads")
        }
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, finalName)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, relPath)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = context.contentResolver.insert(collection, values)
            ?: throw IllegalStateException("Could not create MediaStore entry")
        try {
            context.contentResolver.openOutputStream(uri)?.use { out ->
                file.inputStream().use { inp ->
                    val buffer = ByteArray(128 * 1024)
                    var bytes = 0L
                    while (true) {
                        checkActive()
                        val count = inp.read(buffer)
                        if (count < 0) break
                        out.write(buffer, 0, count)
                        bytes += count
                    }
                    check(bytes == file.length())
                    checkActive()
                }
            } ?: error("Could not write file")
            val ready = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
            check(context.contentResolver.update(uri, ready, null, null) > 0) { "Could not publish file" }
        } catch (e: Exception) {
            runCatching { context.contentResolver.delete(uri, null, null) }
            throw e
        }
        return uri
    } else {
        val destDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        destDir.mkdirs()
        file.copyTo(File(destDir, finalName), overwrite = true)
        return android.net.Uri.fromFile(File(destDir, finalName))
    }
}

/**
 * Authentic Apple iOS folded dog-ear document icon with colored extension badge.
 */
@Composable
fun IosDocumentIcon(
    extRaw: String,
    isDir: Boolean = false,
    modifier: Modifier = Modifier.size(width = 34.dp, height = 40.dp)
) {
    val ext = extRaw.lowercase().take(4)
    if (isDir) {
        Surface(
            color = DuetTerracotta.copy(alpha = 0.14f),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.size(36.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    Icons.Rounded.Folder,
                    contentDescription = null,
                    tint = DuetTerracotta,
                    modifier = Modifier.size(21.dp)
                )
            }
        }
        return
    }

    val badgeColor = when (ext) {
        "apk", "pdf", "html", "htm", "svg" -> DuetTerracotta
        "csv", "xlsx" -> DuetSage
        "zip", "tar", "gz" -> DuetAmber
        else -> if (DuetIsDark) Color(0xFF8E8A82) else Color(0xFF6B675E)
    }
    val pageFill = if (DuetIsDark) Color(0xFF29395F) else Color(0xFFFFFFFF)
    val foldFill = if (DuetIsDark) Color(0xFF405078) else Color(0xFFE2E6F1)
    val pageStroke = if (DuetIsDark) Color(0xFF465479) else Color(0xFFD3DCEF)
    val lineColor = if (DuetIsDark) Color(0xFF5A574E) else Color(0xFFE0DDD2)

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val fold = w * 0.30f
            val r = 4.dp.toPx()

            val body = Path().apply {
                moveTo(r, 0f)
                lineTo(w - fold, 0f)
                lineTo(w, fold)
                lineTo(w, h - r)
                quadraticTo(w, h, w - r, h)
                lineTo(r, h)
                quadraticTo(0f, h, 0f, h - r)
                lineTo(0f, r)
                quadraticTo(0f, 0f, r, 0f)
                close()
            }
            drawPath(body, color = pageFill)
            drawPath(body, color = pageStroke, style = Stroke(width = 1.dp.toPx()))

            val dogEar = Path().apply {
                moveTo(w - fold, 0f)
                lineTo(w, fold)
                lineTo(w - fold + 1.5.dp.toPx(), fold)
                quadraticTo(w - fold, fold, w - fold, fold - 1.5.dp.toPx())
                close()
            }
            drawPath(dogEar, color = foldFill)

            // Subtle document text lines
            val lx = w * 0.18f
            val rx1 = w * 0.56f
            val rx2 = w * 0.78f
            drawLine(lineColor, Offset(lx, h * 0.31f), Offset(rx1, h * 0.31f), strokeWidth = 1.3.dp.toPx())
            drawLine(lineColor, Offset(lx, h * 0.44f), Offset(rx2, h * 0.44f), strokeWidth = 1.3.dp.toPx())
        }

        if (ext.isNotBlank()) {
            Surface(
                color = badgeColor,
                shape = RoundedCornerShape(4.dp),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 5.dp, start = 3.dp, end = 3.dp)
            ) {
                Text(
                    text = ext.uppercase(),
                    fontFamily = AnthropicSans,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    fontSize = 7.5.sp,
                    lineHeight = 8.sp,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 3.5.dp, vertical = 1.dp)
                )
            }
        }
    }
}

internal fun transferLabel(done: Long, total: Long): String =
    if (total > 0) "Downloading · " + (done * 100 / total) + "%"
    else "Downloading · " + (done / 1048576) + " MiB"

/**
 * Pure iOS iMessage File Attachment Bubble — compact width, Apple folded document icon,
 * crisp metadata, 1-tap Install pill for APKs, and whisper-clean download orb.
 */
@Composable
private fun DuetFileCard(
    ref: MediaRef,
    client: RjnishClient,
    cache: CacheStore,
    baseUrl: String,
    token: String,
    isUser: Boolean = false,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val transfer = PhoneSaves.active[ref.source]
    var meta by remember(ref.source) { mutableStateOf(fileMetaCache.get(ref.source)) }
    var videoThumb by remember(ref.source) { mutableStateOf<Bitmap?>(null) }

    val ext = ref.ext.lowercase()
    val isVideo = ext in setOf("mp4", "webm", "mov")
    val isApk = ext == "apk"

    LaunchedEffect(ref.source, baseUrl) {
        if (meta == null && ref.source.startsWith("/home/") && baseUrl.isNotBlank()) {
            try {
                val fetched = client.getFileMeta(baseUrl, token, ref.source)
                fileMetaCache.put(ref.source, fetched)
                meta = fetched
            } catch (_: Exception) {
            }
        }
        if (isVideo && videoThumb == null) {
            val cached = cache.mediaCacheFile(ref.source, ext)
            if (cached.exists() && cached.length() > 0) {
                videoThumb = withContext(Dispatchers.IO) {
                    val mmr = MediaMetadataRetriever()
                    try {
                        mmr.setDataSource(cached.absolutePath)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                            mmr.getScaledFrameAtTime(
                                500_000L,
                                MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                                480,
                                480
                            )
                        } else {
                            mmr.getFrameAtTime(500_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        }
                    } catch (_: Throwable) {
                        null
                    } finally {
                        try { mmr.release() } catch (_: Exception) {}
                    }
                }
            }
        }
    }

    val sizePart = meta?.sizeHuman?.takeIf { it.isNotBlank() }
    val kindLabel = when {
        meta?.isDir == true -> "Folder"
        isApk -> "Android App"
        ext == "pdf" -> "PDF"
        ext in setOf("kt", "kts") -> "Kotlin"
        ext == "py" -> "Python"
        ext in setOf("js", "jsx") -> "JavaScript"
        ext in setOf("ts", "tsx") -> "TypeScript"
        ext == "md" -> "Markdown"
        ext == "json" -> "JSON"
        ext in setOf("html", "htm") -> "Web Page"
        ext == "csv" -> "CSV"
        ext == "xlsx" -> "Spreadsheet"
        ext == "zip" -> "ZIP"
        ext in setOf("tar", "gz") -> "Archive"
        isVideo -> "Video"
        ext in setOf("mp3", "wav", "m4a") -> "Audio"
        else -> if (ext.isBlank()) "Document" else ext.uppercase()
    }
    val subtitle = if (sizePart != null && meta?.isDir != true) "$kindLabel · $sizePart" else kindLabel

    Surface(
        color = Color.Transparent,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlass(RoundedCornerShape(18.dp))
            .clickable {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isVideo) {
                Surface(
                    color = Color(0xFF1F1E1C),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (videoThumb != null) {
                            Image(
                                bitmap = videoThumb!!.asImageBitmap(),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.28f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.PlayCircleOutline, contentDescription = null, tint = Color.White, modifier = Modifier.size(21.dp))
                        }
                    }
                }
            } else if (ext == "zip" && meta?.isDir != true) {
                Icon(Icons.Outlined.FolderZip, null, tint = GlassAction, modifier = Modifier.size(29.dp))
                Spacer(Modifier.width(10.dp))
                GlassDivider()
            } else {
                IosDocumentIcon(
                    extRaw = ext,
                    isDir = meta?.isDir == true
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = attachmentTitle(ref.displayName, sizePart != null && meta?.isDir != true),
                    fontFamily = AnthropicSans,
                    fontWeight = FontWeight.Medium,
                    color = DuetInk,
                    fontSize = 13.5.sp,
                    lineHeight = 18.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(1.5.dp))
                Text(
                    text = transfer?.label ?: subtitle,
                    fontFamily = AnthropicSans,
                    color = DuetInkSecondary,
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                transfer?.let { TransferBar(it.percent) }
            }
            Spacer(Modifier.width(8.dp))
            when {
                meta?.isDir == true -> {
                    Icon(
                        Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = "Browse folder",
                        tint = DuetInkMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
                isApk -> {
                    Surface(
                        color = DuetTerracotta,
                        shape = RoundedCornerShape(50)
                    ) {
                        Text(
                            text = "Install",
                            fontFamily = AnthropicSans,
                            fontWeight = FontWeight.Medium,
                            color = dotContrastInk(DuetTerracotta),
                            fontSize = 11.5.sp,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
                else -> SaveControl(ref, GlassAction)
            }
        }
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun InAppFileViewerDialog(
    ref: MediaRef,
    client: RjnishClient,
    cache: CacheStore,
    baseUrl: String,
    token: String,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var history by remember(ref.source) { mutableStateOf(listOf(ref)) }
    val activeRef = history.last()

    var localFile by remember(activeRef.source) { mutableStateOf<File?>(null) }
    var dirListing by remember(activeRef.source) { mutableStateOf<DirectoryListing?>(null) }
    var loading by remember(activeRef.source) { mutableStateOf(true) }
    var errorMsg by remember(activeRef.source) { mutableStateOf<String?>(null) }

    var retry by remember(activeRef.source) { mutableIntStateOf(0) }
    var progress by remember(activeRef.source) { mutableStateOf("") }
    LaunchedEffect(activeRef.source, retry) {
        progress = ""
        loading = true
        errorMsg = null
        localFile = null
        dirListing = null
        try {
            val isRemote = activeRef.source.startsWith("http://") || activeRef.source.startsWith("https://")
            if (!isRemote && activeRef.ext.isBlank()) {
                // Path has no extension -> check metadata first so folders open instantly!
                val meta = try { client.getFileMeta(baseUrl, token, activeRef.source) } catch (_: Exception) { null }
                if (meta?.isDir == true) {
                    dirListing = client.listDirectory(baseUrl, token, meta.path)
                    loading = false
                    return@LaunchedEffect
                }
            }
            localFile = client.downloadMedia(cache, baseUrl, token, activeRef.source, activeRef.ext.ifBlank { "txt" }) { done, total -> progress = transferLabel(done, total) }
        } catch (_: DirectoryPathException) {
            try {
                dirListing = client.listDirectory(baseUrl, token, activeRef.source)
            } catch (e: Exception) {
                errorMsg = e.message ?: "Could not list folder"
            }
        } catch (e: Exception) {
            errorMsg = e.message ?: "Could not load file"
        } finally {
            loading = false
        }
    }

    val haptic = LocalHapticFeedback.current

    fun saveToPhone() {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        PhoneSaves.start(context, activeRef)
    }

    fun openExternal(file: File) {
        try {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val extLow = activeRef.ext.lowercase()
            val mime = when (extLow) {
                "apk" -> "application/vnd.android.package-archive"
                "pdf" -> "application/pdf"
                "png", "jpg", "jpeg", "webp", "gif", "heic", "heif" -> "image/*"
                "mp4", "webm", "mov" -> "video/*"
                "mp3", "wav", "m4a" -> "audio/*"
                "html", "htm" -> "text/html"
                else -> "*/*"
            }
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mime)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (extLow == "apk") {
                context.startActivity(intent)
            } else {
                context.startActivity(Intent.createChooser(intent, activeRef.displayName))
            }
        } catch (e: Exception) {
            Toast.makeText(context, e.message ?: "No app available to open this file", Toast.LENGTH_LONG).show()
        }
    }

    Dialog(
        onDismissRequest = {
            if (history.size > 1) history = history.dropLast(1) else onDismiss()
        },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        val isDarkCanvas = dirListing == null && (activeRef.isImage || activeRef.ext.lowercase() in setOf("mp4", "webm", "mov"))
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(if (isDarkCanvas) Color(0xFF10182D) else DuetCanvas)
                .statusBarsPadding()
        ) {
            // Viewer Header
            Surface(color = if (isDarkCanvas) Color(0xFF202A46) else DuetCard) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = {
                        if (history.size > 1) history = history.dropLast(1) else onDismiss()
                    }) {
                        Icon(
                            if (history.size > 1) Icons.AutoMirrored.Rounded.ArrowBack else Icons.Rounded.Close,
                            contentDescription = if (history.size > 1) "Back" else "Close",
                            tint = if (isDarkCanvas) Color.White else DuetInk
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        if (dirListing != null) Icons.Rounded.Folder else Icons.Rounded.Description,
                        contentDescription = null,
                        tint = if (dirListing != null) DuetTerracotta else if (isDarkCanvas) Color.White.copy(alpha = 0.7f) else DuetInkSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = activeRef.displayName,
                            fontFamily = AnthropicSans,
                            color = if (isDarkCanvas) Color.White else DuetInk,
                            fontSize = 15.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        dirListing?.let { dl ->
                            Text(
                                text = "${dl.entries.size} ${if (dl.entries.size == 1) "item" else "items"} on Linux",
                                fontFamily = AnthropicSans,
                                color = DuetInkSecondary,
                                fontSize = 11.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (localFile != null) {
                        SaveControl(activeRef, if (isDarkCanvas) Color.White else GlassAction)
                    }
                    localFile?.let { f ->
                        IconButton(onClick = { openExternal(f) }) {
                            Icon(
                                Icons.AutoMirrored.Rounded.OpenInNew,
                                contentDescription = "Open externally",
                                tint = if (isDarkCanvas) Color.White else DuetTerracotta
                            )
                        }
                    }
                }
            }

            // Viewer Body
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                when {
                    loading -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = DuetTerracotta)
                        Text(progress.ifBlank { "Loading…" },
                            color = if (isDarkCanvas) Color.White else DuetInk, modifier = Modifier.padding(12.dp))
                    }
                    errorMsg != null -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(errorMsg.orEmpty(), fontFamily = AnthropicSans, color = DuetDanger, modifier = Modifier.padding(24.dp))
                        TextButton(onClick = { retry++ }) { Text("Retry", color = DuetTerracotta) }
                    }
                    dirListing != null -> {
                        val listing = dirListing!!
                        if (listing.entries.isEmpty()) {
                            Text("This folder is empty.", fontFamily = AnthropicSans, color = DuetInkSecondary)
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(listing.entries, key = { it.path }) { entry ->
                                    FolderEntryRow(
                                        entry = entry,
                                        onOpen = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            val isImg = !entry.isDir && entry.ext.lowercase() in IMAGE_EXTS
                                            history = history + MediaRef(
                                                displayName = entry.name,
                                                source = entry.path,
                                                isImage = isImg,
                                                ext = if (entry.isDir) "" else entry.ext.lowercase()
                                            )
                                        },
                                        onSave = if (!entry.isDir) {
                                            { PhoneSaves.start(context, MediaRef(entry.name, entry.path,
                                                entry.ext.lowercase() in IMAGE_EXTS, entry.ext.ifBlank { "bin" })) }
                                        } else null
                                    )
                                }
                            }
                        }
                    }
                    localFile != null -> {
                        val file = localFile!!
                        when {
                            activeRef.isImage -> ZoomableImageContent(file)
                            activeRef.ext.equals("pdf", ignoreCase = true) -> PdfPagesContent(file)
                            activeRef.ext.lowercase() in setOf("html", "htm", "svg") -> {
                                var htmlDoc by remember(file.absolutePath) { mutableStateOf<String?>(null) }
                                LaunchedEffect(file.absolutePath) {
                                    htmlDoc = withContext(Dispatchers.IO) {
                                        runCatching {
                                            file.inputStream().use { input ->
                                                val maxBytes = 2 * 1024 * 1024
                                                val buf = ByteArray(maxBytes)
                                                var total = 0
                                                while (total < maxBytes) {
                                                    val n = input.read(buf, total, maxBytes - total)
                                                    if (n <= 0) break
                                                    total += n
                                                }
                                                String(buf, 0, total, Charsets.UTF_8)
                                            }
                                        }.getOrDefault("<html><body>Unable to read HTML preview.</body></html>")
                                    }
                                }
                                val loadedHtml = htmlDoc
                                if (loadedHtml == null) {
                                    CircularProgressIndicator(color = DuetTerracotta)
                                } else {
                                    AndroidView(
                                        modifier = Modifier.fillMaxSize(),
                                        factory = { ctx ->
                                            WebView(ctx).apply {
                                                settings.javaScriptEnabled = true
                                                settings.domStorageEnabled = false
                                                settings.allowFileAccess = false
                                                settings.allowContentAccess = false
                                                settings.builtInZoomControls = true
                                                settings.displayZoomControls = false
                                                webViewClient = object : android.webkit.WebViewClient() {
                                                    override fun shouldOverrideUrlLoading(view: WebView?, request: android.webkit.WebResourceRequest?): Boolean = true
                                                    override fun shouldInterceptRequest(view: WebView?, request: android.webkit.WebResourceRequest?): android.webkit.WebResourceResponse? {
                                                        val host = request?.url?.host?.lowercase()
                                                        return if (host == "rjnish.local") null
                                                        else android.webkit.WebResourceResponse("text/plain", "utf-8", java.io.ByteArrayInputStream(ByteArray(0)))
                                                    }
                                                }
                                                tag = loadedHtml
                                                loadDataWithBaseURL("https://rjnish.local/", loadedHtml, "text/html", "utf-8", null)
                                            }
                                        },
                                        update = { wv ->
                                            if (wv.tag != loadedHtml) {
                                                wv.tag = loadedHtml
                                                wv.loadDataWithBaseURL("https://rjnish.local/", loadedHtml, "text/html", "utf-8", null)
                                            }
                                        },
                                        onRelease = { wv ->
                                            wv.stopLoading()
                                            wv.destroy()
                                        }
                                    )
                                }
                            }
                            activeRef.ext.lowercase() in setOf("mp4", "webm", "mov", "mp3", "wav", "m4a") -> {
                                AndroidView(
                                    modifier = Modifier.fillMaxSize(),
                                    factory = { ctx ->
                                        val vv = VideoView(ctx)
                                        val mc = MediaController(ctx)
                                        mc.setAnchorView(vv)
                                        vv.setMediaController(mc)
                                        vv.setVideoURI(Uri.fromFile(file))
                                        vv.setOnPreparedListener { mp ->
                                            mp.isLooping = true
                                            vv.start()
                                        }
                                        vv
                                    },
                                    onRelease = { vv ->
                                        vv.stopPlayback()
                                    }
                                )
                            }
                            activeRef.ext.lowercase() in setOf("apk", "zip", "tar", "gz", "tgz", "7z", "rar", "bin", "exe", "dmg", "aab", "jar", "dex", "so", "db", "sqlite") -> {
                                BinaryOrApkCard(
                                    file = file,
                                    displayName = activeRef.displayName,
                                    ext = activeRef.ext.lowercase(),
                                    onPrimaryAction = { openExternal(file) },
                                    onSave = { saveToPhone() }
                                )
                            }
                            else -> TextFileContent(file, context, onOpenExternal = { openExternal(file) }, onSave = { saveToPhone() })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FolderEntryRow(
    entry: DirectoryEntry,
    onOpen: () -> Unit,
    onSave: (() -> Unit)?
) {
    val ext = entry.ext.lowercase()
    val (icon, tint, bg) = when {
        entry.isDir -> Triple(Icons.Rounded.Folder, DuetTerracotta, DuetTerracotta.copy(alpha = 0.12f))
        ext in IMAGE_EXTS -> Triple(Icons.Rounded.Image, DuetSage, DuetSage.copy(alpha = 0.12f))
        ext in setOf("mp4", "webm", "mov", "mp3", "wav", "m4a") -> Triple(Icons.Rounded.PlayCircleOutline, DuetTerracotta, DuetTerracotta.copy(alpha = 0.12f))
        ext in setOf("html", "htm", "svg") -> Triple(Icons.Rounded.Language, DuetTerracotta, DuetTerracotta.copy(alpha = 0.12f))
        ext in setOf("py", "kt", "js", "ts", "json", "sh", "md", "css", "sql", "yaml", "yml") -> Triple(Icons.Rounded.Code, DuetInk, DuetSurfaceMuted)
        else -> Triple(Icons.Rounded.Description, DuetInkSecondary, DuetSurfaceMuted)
    }

    Surface(
        color = DuetCard,
        border = BorderStroke(0.8.dp, DuetBorder),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable { onOpen() }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(color = bg, shape = RoundedCornerShape(10.dp), modifier = Modifier.size(38.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.name,
                    fontFamily = AnthropicSans,
                    color = DuetInk,
                    fontSize = 14.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (entry.isDir) "Folder" else listOfNotNull(ext.uppercase().takeIf { it.isNotBlank() }, entry.sizeHuman.takeIf { it.isNotBlank() }).joinToString(" · "),
                    fontFamily = AnthropicSans,
                    color = DuetInkSecondary,
                    fontSize = 12.sp
                )
            }
            if (onSave != null) {
                IconButton(onClick = onSave, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Rounded.Download, contentDescription = "Save", tint = DuetInkSecondary, modifier = Modifier.size(19.dp))
                }
            } else {
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = DuetInkMuted, modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable
private fun ZoomableImageContent(file: File) {
    var bmp by remember(file.absolutePath) { mutableStateOf<Bitmap?>(null) }
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    LaunchedEffect(file.absolutePath) {
        bmp = withContext(Dispatchers.IO) { decodeSampledBitmap(file, 2048) }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ ->
                    val newScale = (scale * zoom).coerceIn(1f, 5f)
                    scale = newScale
                    offset = if (newScale > 1f) offset + pan else Offset.Zero
                }
            }
            .pointerInput(Unit) {
                detectTapGestures(onDoubleTap = {
                    scale = if (scale > 1.2f) 1f else 2.5f
                    offset = Offset.Zero
                })
            },
        contentAlignment = Alignment.Center
    ) {
        if (bmp != null) {
            Image(
                bitmap = bmp!!.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(
                        scaleX = scale,
                        scaleY = scale,
                        translationX = offset.x,
                        translationY = offset.y
                    )
            )
        } else {
            CircularProgressIndicator(color = DuetTerracotta)
        }
    }
}

@Composable
private fun PdfPagesContent(file: File) {
    // Lazy on-demand PDF rendering (keeps RAM <50MB instead of eagerly rendering 30 pages at once!)
    val holder = remember(file.absolutePath) {
        try {
            val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            val renderer = PdfRenderer(pfd)
            Triple(pfd, renderer, renderer.pageCount)
        } catch (_: Exception) {
            null
        }
    }
    val renderMutex = remember(file.absolutePath) { kotlinx.coroutines.sync.Mutex() }
    var closed by remember(file.absolutePath) { mutableStateOf(false) }

    DisposableEffect(file.absolutePath) {
        onDispose {
            closed = true
            runCatching { holder?.second?.close() }
            runCatching { holder?.first?.close() }
        }
    }

    val pageCount = holder?.third ?: 0
    if (holder == null || pageCount <= 0) {
        Text("Unable to render PDF pages.", fontFamily = AnthropicSans, color = DuetInkSecondary)
    } else {
        val renderer = holder.second
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(pageCount, key = { idx -> "${file.absolutePath}:$idx" }) { idx ->
                var pageBmp by remember(file.absolutePath, idx) { mutableStateOf<Bitmap?>(null) }
                LaunchedEffect(file.absolutePath, idx) {
                    val rendered = withContext(Dispatchers.IO) {
                        renderMutex.lock()
                        try {
                            if (closed) return@withContext null
                            renderer.openPage(idx).use { page ->
                                val w = (page.width * 2).coerceIn(400, 1280)
                                val h = (page.height.toFloat() / page.width.toFloat() * w).toInt().coerceAtLeast(100)
                                val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                                bmp.eraseColor(android.graphics.Color.WHITE)
                                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                bmp
                            }
                        } catch (_: Exception) {
                            null
                        } finally {
                            renderMutex.unlock()
                        }
                    }
                    if (!closed) pageBmp = rendered else rendered?.recycle()
                }
                DisposableEffect(file.absolutePath, idx) {
                    onDispose {
                        pageBmp?.let { if (!it.isRecycled) it.recycle() }
                        pageBmp = null
                    }
                }
                Surface(
                    color = Color.White,
                    border = BorderStroke(1.dp, DuetBorder),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 240.dp)
                ) {
                    val bmp = pageBmp
                    if (bmp != null && !bmp.isRecycled) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Page ${idx + 1}",
                            contentScale = ContentScale.FillWidth,
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        Box(
                            modifier = Modifier.fillMaxWidth().height(260.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = DuetTerracotta, modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BinaryOrApkCard(
    file: File,
    displayName: String,
    ext: String,
    onPrimaryAction: () -> Unit,
    onSave: () -> Unit
) {
    val isApk = ext == "apk"
    val sizeLabel = remember(file.length()) {
        val bytes = file.length()
        when {
            bytes >= 1024 * 1024 -> String.format(java.util.Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0))
            bytes >= 1024 -> "${bytes / 1024} KB"
            else -> "$bytes B"
        }
    }
    Surface(
        color = DuetCard,
        border = BorderStroke(0.9.dp, DuetBorder),
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                color = if (isApk) DuetTerracotta.copy(alpha = 0.14f) else DuetSurfaceMuted,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.size(62.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        if (isApk) Icons.Rounded.Android else Icons.Rounded.Description,
                        contentDescription = null,
                        tint = if (isApk) DuetTerracotta else DuetInkSecondary,
                        modifier = Modifier.size(32.dp)
                    )
                }
            }
            Text(
                text = displayName,
                fontFamily = AnthropicSans,
                fontWeight = FontWeight.SemiBold,
                color = DuetInk,
                fontSize = 17.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = if (isApk) "Android App Package · $sizeLabel" else "${ext.uppercase().ifBlank { "Binary" }} file · $sizeLabel",
                fontFamily = AnthropicSans,
                color = DuetInkSecondary,
                fontSize = 13.5.sp
            )
            Spacer(Modifier.height(4.dp))
            Surface(
                color = DuetTerracotta,
                shape = RoundedCornerShape(50),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(50))
                    .clickable { onPrimaryAction() }
            ) {
                Row(
                    modifier = Modifier.padding(vertical = 13.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        if (isApk) Icons.Rounded.Android else Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (isApk) "Install App" else "Open in App",
                        fontFamily = AnthropicSans,
                        fontWeight = FontWeight.Medium,
                        color = Color.White,
                        fontSize = 15.sp
                    )
                }
            }
            Surface(
                color = DuetSurfaceMuted,
                shape = RoundedCornerShape(50),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(50))
                    .clickable { onSave() }
            ) {
                Row(
                    modifier = Modifier.padding(vertical = 12.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null, tint = DuetInk, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Save to Downloads",
                        fontFamily = AnthropicSans,
                        color = DuetInk,
                        fontSize = 14.5.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun TextFileContent(
    file: File,
    context: Context,
    onOpenExternal: () -> Unit = {},
    onSave: () -> Unit = {}
) {
    val isBinary = remember(file.absolutePath) {
        try {
            val probe = ByteArray(512)
            val n = file.inputStream().use { it.read(probe) }
            (0 until n).any { probe[it].toInt() == 0 }
        } catch (_: Exception) {
            false
        }
    }
    if (isBinary) {
        BinaryOrApkCard(
            file = file,
            displayName = file.name,
            ext = file.extension.lowercase(),
            onPrimaryAction = onOpenExternal,
            onSave = onSave
        )
        return
    }
    var content by remember(file.absolutePath) { mutableStateOf<String?>(null) }
    LaunchedEffect(file.absolutePath) {
        content = withContext(Dispatchers.IO) {
            try {
                val maxBytes = 128 * 1024
                val buf = ByteArray(maxBytes)
                var total = 0
                file.inputStream().use { input ->
                    while (total < maxBytes) {
                        val n = input.read(buf, total, maxBytes - total)
                        if (n <= 0) break
                        total += n
                    }
                }
                val raw = String(buf, 0, total, Charsets.UTF_8)
                if (file.length() > maxBytes || raw.length > 60_000) raw.take(60_000) + "\n\n… (truncated)" else raw
            } catch (_: Exception) {
                "Binary file (${file.length()} bytes). Tap the open icon in the top-right to view in another app."
            }
        }
    }

    val loadedContent = content
    if (loadedContent == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = DuetTerracotta)
        }
        return
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .horizontalScroll(rememberScrollState())
                .padding(16.dp)
        ) {
            Text(
                text = loadedContent,
                fontFamily = AnthropicMono,
                color = DuetInk,
                fontSize = 12.5.sp,
                lineHeight = 18.sp
            )
        }
        Surface(
            color = DuetInk,
            shape = RoundedCornerShape(50),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
                .clickable {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText(file.name, loadedContent))
                    Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
                }
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy", tint = DuetOnInk, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(6.dp))
                Text("Copy", fontFamily = AnthropicSans, color = DuetOnInk, fontSize = 12.5.sp)
            }
        }
    }
}
