package lol.bestai.rjnish.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import lol.bestai.rjnish.data.ChatTopic

@Composable
private fun TopicGlyph(topic: ChatTopic, tint: Color) {
    val glyph = when (topic) {
        ChatTopic.Analytics -> Icons.Outlined.BarChart
        ChatTopic.Reading -> Icons.Outlined.MenuBook
        ChatTopic.Type -> {
            Text("Aa", color = tint, fontFamily = RjnishEditorialDisplay, fontSize = 19.sp,
                lineHeight = 21.sp, maxLines = 1)
            return
        }
        ChatTopic.Saved -> Icons.Outlined.BookmarkBorder
        ChatTopic.News -> Icons.Outlined.Article
        ChatTopic.Code -> Icons.Outlined.Code
        ChatTopic.Image -> Icons.Outlined.Image
        ChatTopic.Video -> Icons.Outlined.Movie
        ChatTopic.Audio -> Icons.Outlined.Headphones
        ChatTopic.Travel -> Icons.Outlined.Explore
        ChatTopic.Tasks -> Icons.Outlined.Event
        ChatTopic.Writing -> Icons.Outlined.Edit
        ChatTopic.Files -> Icons.Outlined.Folder
        ChatTopic.Money -> Icons.Outlined.AccountBalanceWallet
        ChatTopic.Food -> Icons.Outlined.Restaurant
        ChatTopic.Chat -> Icons.Outlined.ChatBubbleOutline
    }
    Icon(glyph, null, Modifier.size(20.dp), tint = tint)
}

@Composable
internal fun InboxGlyph(topic: ChatTopic, accent: Color, unread: Boolean, pinned: Boolean, custom: Boolean) {
    val tone = when (topic) {
        ChatTopic.Code, ChatTopic.Analytics -> Color(0xFF739AC4)
        ChatTopic.Video -> Color(0xFFDC7156)
        ChatTopic.News -> Color(0xFFD49239)
        ChatTopic.Saved, ChatTopic.Image, ChatTopic.Type -> Color(0xFFC88497)
        ChatTopic.Travel, ChatTopic.Tasks -> Color(0xFF5BA18D)
        ChatTopic.Reading, ChatTopic.Writing -> Color(0xFFC69B5C)
        else -> accent
    }
    val tint = lerp(tone, DuetInk, if (DuetIsDark) .18f else .24f)
    val description = (if (pinned) "Pinned. " else "") + (if (unread) "Unread. " else "") +
        if (pinned && !custom) "" else topic.label
    Box(Modifier.size(42.dp).semantics { contentDescription = description }, contentAlignment = Alignment.Center) {
        if (pinned && !custom) {
            Icon(Icons.Rounded.PushPin, null, Modifier.size(25.dp).rotate(38f), tint = tint)
        } else {
            Box(Modifier.fillMaxSize().background(tone.copy(alpha = .17f), RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
                TopicGlyph(topic, tint)
            }
            if (pinned) Icon(Icons.Rounded.PushPin, null, Modifier.align(Alignment.BottomEnd)
                .background(DuetCard, CircleShape).size(14.dp), tint = tint)
        }
        if (unread) Box(Modifier.align(Alignment.TopEnd).size(9.dp).background(DuetCanvas, CircleShape)
            .padding(1.dp).background(accent, CircleShape))
    }
}

@Composable
internal fun TopicPicker(selected: ChatTopic?, accent: Color, dismiss: () -> Unit, choose: (ChatTopic?) -> Unit) {
    Dialog(onDismissRequest = dismiss) {
        Surface(shape = RoundedCornerShape(24.dp), color = DuetCard) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(18.dp)) {
                Text("Chat icon", fontFamily = RjnishEditorialDisplay, fontSize = 28.sp, color = DuetInk)
                Spacer(Modifier.height(10.dp))
                ChatTopic.entries.chunked(4).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        row.forEach { topic ->
                            Box(Modifier.weight(1f).height(56.dp).clip(RoundedCornerShape(14.dp))
                                .background(if (selected == topic) accent.copy(alpha = .24f) else Color.Transparent)
                                .clickable(onClickLabel = topic.label) { choose(topic) },
                                contentAlignment = Alignment.Center) {
                                InboxGlyph(topic, accent, false, false, false)
                            }
                        }
                    }
                }
                Text(if (selected == null) "✓ Automatic" else "Use automatic icon",
                    Modifier.fillMaxWidth().clickable { choose(null) }.padding(vertical = 14.dp),
                    color = DuetInk, fontFamily = AnthropicSans, fontWeight = FontWeight.Medium)
            }
        }
    }
}
