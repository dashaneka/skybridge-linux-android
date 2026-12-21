package lol.bestai.rjnish.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.LaptopMac
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import lol.bestai.rjnish.data.CacheStore
import lol.bestai.rjnish.data.ChatMessage
import lol.bestai.rjnish.data.DesktopThreadItem
import lol.bestai.rjnish.data.EngineStatus
import lol.bestai.rjnish.data.MediaRef
import lol.bestai.rjnish.data.RjnishClient

/**
 * Clean Editorial Read-Only viewer for Antigravity Desktop App conversations,
 * with 1-tap "Continue on phone" handoff that leaves the original Desktop chat untouched.
 */
@Composable
fun DesktopThreadScreen(
    thread: DesktopThreadItem,
    messages: List<ChatMessage>,
    loading: Boolean,
    continuing: Boolean,
    engine: EngineStatus,
    client: RjnishClient,
    cache: CacheStore,
    authToken: String,
    onOpenDrawer: () -> Unit,
    onRefresh: () -> Unit,
    onContinueInRjnish: () -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val listState = rememberLazyListState()
    var viewingMedia by remember { mutableStateOf<MediaRef?>(null) }

    LaunchedEffect(thread.id, messages.size) {
        if (messages.isNotEmpty()) {
            listState.scrollToItem(messages.lastIndex)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(DuetCanvas)
    ) {
        // Authentic iOS Contact-Style Header for Desktop Thread
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(DuetCanvas.copy(alpha = 0.96f))
                .padding(horizontal = 8.dp, vertical = 8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onOpenDrawer()
                    }
                    .padding(horizontal = 4.dp, vertical = 4.dp)
            ) {
                Icon(
                    Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                    contentDescription = "Messages",
                    tint = DuetTerracotta,
                    modifier = Modifier.size(26.dp)
                )
                Text("Chats", fontFamily = AnthropicSans, color = DuetTerracotta, fontSize = 15.5.sp)
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 82.dp)
            ) {
                Surface(
                    color = DuetSurfaceMuted,
                    border = BorderStroke(0.7.dp, DuetBorder),
                    shape = CircleShape,
                    modifier = Modifier.size(34.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.LaptopMac, contentDescription = null, tint = DuetTerracotta, modifier = Modifier.size(18.dp))
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = thread.title.ifBlank { "Desktop" },
                    fontFamily = AnthropicSans,
                    fontWeight = FontWeight.Medium,
                    color = DuetInk,
                    fontSize = 13.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (thread.turnCount > 0) "Desktop · ${thread.turnCount} turns" else "Desktop · Read-only",
                    fontFamily = AnthropicSans,
                    color = DuetInkSecondary,
                    fontSize = 11.sp,
                    maxLines = 1
                )
            }

            IconButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onRefresh()
                },
                enabled = engine.online && !loading,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .size(36.dp)
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Refresh", tint = DuetTerracotta, modifier = Modifier.size(20.dp))
            }
        }
        HorizontalDivider(color = DuetBorder.copy(alpha = 0.7f), thickness = 0.6.dp)

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (loading && messages.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        RjnishMark(size = 42.dp, breathing = true)
                        Text("Loading Desktop conversation…", fontFamily = AnthropicSans, color = DuetInkSecondary, fontSize = 13.sp)
                    }
                }
            } else if (messages.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize().padding(28.dp), contentAlignment = Alignment.Center) {
                    Text(
                        "No messages found in this Desktop transcript yet.",
                        fontFamily = AnthropicSans,
                        color = DuetInkSecondary,
                        fontSize = 13.5.sp
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 20.dp, bottom = 112.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    items(messages, key = { it.id }) { msg ->
                        DesktopTranscriptMessage(
                            msg = msg,
                            client = client,
                            cache = cache,
                            baseUrl = engine.activeBaseUrl,
                            authToken = authToken,
                            onCopy = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("rjnish", lol.bestai.rjnish.data.ConversationText.masked(msg.content)))
                                Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
                            },
                            onOpenMedia = { viewingMedia = it }
                        )
                    }
                }
            }

            // Bottom Soft Fade + "Continue on phone" Floating CTA Bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            0.0f to Color.Transparent,
                            0.35f to DuetCanvas.copy(alpha = 0.95f),
                            1.0f to DuetCanvas
                        )
                    )
                    .padding(horizontal = 18.dp, vertical = 14.dp)
            ) {
                Button(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onContinueInRjnish()
                    },
                    enabled = engine.online && !continuing,
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = DuetTerracotta,
                        contentColor = Color.White,
                        disabledContainerColor = DuetBorder
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .shadow(4.dp, RoundedCornerShape(50), ambientColor = Color(0x1C000000))
                ) {
                    if (continuing) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                        Spacer(Modifier.width(10.dp))
                        Text("Opening in rjnish…", fontFamily = AnthropicSans, fontSize = 14.5.sp)
                    } else {
                        Text("Continue on phone", fontFamily = AnthropicSans, fontSize = 14.5.sp)
                        Spacer(Modifier.width(8.dp))
                        Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, modifier = Modifier.size(17.dp))
                    }
                }
            }
        }
    }

    viewingMedia?.let { media ->
        InAppFileViewerDialog(
            ref = media,
            client = client,
            cache = cache,
            baseUrl = engine.activeBaseUrl,
            token = authToken,
            onDismiss = { viewingMedia = null }
        )
    }
}

@Composable
private fun DesktopTranscriptMessage(
    msg: ChatMessage,
    client: RjnishClient,
    cache: CacheStore,
    baseUrl: String,
    authToken: String,
    onCopy: () -> Unit,
    onOpenMedia: (MediaRef) -> Unit
) {
    val isUser = msg.role == "user"
    var showSteps by remember { mutableStateOf(false) }
    val mediaRefs = remember(msg.content, isUser) {
        extractMediaRefs(msg.content, skipInlineMarkdownImages = !isUser)
    }

    if (isUser) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            Surface(
                color = DuetBubbleUser,
                shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 6.dp),
                modifier = Modifier.defaultMinSize(minWidth = 52.dp).fillMaxWidth(0.84f)
            ) {
                Text(
                    text = lol.bestai.rjnish.data.ConversationText.masked(msg.content),
                    fontFamily = AnthropicSans,
                    color = DuetBubbleUserInk,
                    fontSize = 14.5.sp,
                    lineHeight = 20.sp,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                )
            }
        }
    } else {
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RjnishMark(size = 18.dp)
                if (msg.steps.isNotEmpty()) {
                    Surface(
                        color = DuetSurfaceMuted,
                        border = BorderStroke(0.8.dp, DuetBorder),
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable { showSteps = !showSteps }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Used ${msg.steps.size} tools", fontFamily = AnthropicSans, color = DuetInkSecondary, fontSize = 11.5.sp)
                            Spacer(Modifier.width(3.dp))
                            Icon(
                                if (showSteps) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                                contentDescription = null,
                                tint = DuetInkMuted,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.weight(1f))
                Icon(
                    Icons.Rounded.ContentCopy,
                    contentDescription = "Copy",
                    tint = DuetInkMuted,
                    modifier = Modifier
                        .size(15.dp)
                        .clickable { onCopy() }
                )
            }

            AnimatedVisibility(visible = showSteps && msg.steps.isNotEmpty()) {
                Surface(
                    color = DuetCard,
                    border = BorderStroke(1.dp, DuetBorder),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(11.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        msg.steps.forEach { st ->
                            Text(st, fontFamily = AnthropicMono, color = DuetInkSecondary, fontSize = 11.sp)
                        }
                    }
                }
            }

            MarkdownText(
                markdown = lol.bestai.rjnish.data.ConversationText.masked(msg.content),
                client = client,
                cache = cache,
                baseUrl = baseUrl,
                authToken = authToken,
                onOpenMedia = onOpenMedia,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp)
            )

            MessageAttachmentsRow(
                refs = mediaRefs,
                client = client,
                cache = cache,
                baseUrl = baseUrl,
                token = authToken,
                onOpenRef = onOpenMedia
            )
        }
    }
}
