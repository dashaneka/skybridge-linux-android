package lol.bestai.rjnish.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import lol.bestai.rjnish.data.ProjectItem

@Composable
fun ProjectWorktreeDialog(
    projects: List<ProjectItem>,
    loading: Boolean,
    creating: Boolean,
    onDismiss: () -> Unit,
    onSelectProject: (project: ProjectItem, useWorktree: Boolean) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    var query by remember { mutableStateOf("") }
    var useWorktree by remember { mutableStateOf(true) }

    val filtered = remember(projects, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) projects else projects.filter {
            it.name.lowercase().contains(q) ||
                it.group.lowercase().contains(q) ||
                it.branch.lowercase().contains(q)
        }
    }

    Dialog(
        onDismissRequest = { if (!creating) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = DuetCard,
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(1.dp, DuetBorder),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 24.dp)
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                // Header
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        color = DuetTerracotta.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.AccountTree, contentDescription = null, tint = DuetTerracotta, modifier = Modifier.size(19.dp))
                        }
                    }
                    Spacer(Modifier.width(11.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Projects",
                            fontFamily = AnthropicSerif,
                            color = DuetInk,
                            fontSize = 28.sp
                        )
                        Text(
                            "Choose a folder on Linux",
                            fontFamily = AnthropicSans,
                            color = DuetInkSecondary,
                            fontSize = 12.5.sp
                        )
                    }
                    IconButton(onClick = { if (!creating) onDismiss() }, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = DuetInkSecondary)
                    }
                }

                Spacer(Modifier.height(14.dp))

                // Git Worktree Isolation Toggle Card
                Surface(
                    color = DuetSurfaceMuted,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 13.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Isolate in Git worktree",
                                fontFamily = AnthropicSans,
                                fontWeight = FontWeight.SemiBold,
                                color = DuetInk,
                                fontSize = 14.sp
                            )
                            Text(
                                "Creates its own branch so parallel chats never conflict",
                                fontFamily = AnthropicSans,
                                color = DuetInkSecondary,
                                fontSize = 12.sp,
                                lineHeight = 16.sp
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Switch(
                            checked = useWorktree,
                            onCheckedChange = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                useWorktree = it
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = DuetTerracotta,
                                uncheckedThumbColor = Color.White,
                                uncheckedTrackColor = DuetBorder
                            )
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))

                // Search bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(DuetSurfaceMuted)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Search, contentDescription = null, tint = DuetInkMuted, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(8.dp))
                    Box(modifier = Modifier.weight(1f)) {
                        if (query.isEmpty()) {
                            Text("Search projects", fontFamily = AnthropicSans, color = DuetInkMuted, fontSize = 14.sp)
                        }
                        BasicTextField(
                            value = query,
                            onValueChange = { query = it },
                            singleLine = true,
                            textStyle = TextStyle(color = DuetInk, fontSize = 14.sp, fontFamily = AnthropicSans),
                            cursorBrush = SolidColor(DuetTerracotta),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (query.isNotEmpty()) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = "Clear",
                            tint = DuetInkMuted,
                            modifier = Modifier.size(16.dp).clickable { query = "" }
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))
                HorizontalDivider(color = DuetBorder, thickness = 0.8.dp)
                Spacer(Modifier.height(8.dp))

                when {
                    creating -> {
                        Box(
                            modifier = Modifier.fillMaxWidth().height(180.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                CircularProgressIndicator(color = DuetTerracotta, modifier = Modifier.size(26.dp), strokeWidth = 2.5.dp)
                                Spacer(Modifier.height(12.dp))
                                Text(
                                    if (useWorktree) "Spinning up isolated Git worktree…" else "Opening project workspace…",
                                    fontFamily = AnthropicSans,
                                    color = DuetInkSecondary,
                                    fontSize = 13.5.sp
                                )
                            }
                        }
                    }
                    loading && projects.isEmpty() -> {
                        Box(
                            modifier = Modifier.fillMaxWidth().height(180.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = DuetTerracotta, modifier = Modifier.size(24.dp), strokeWidth = 2.5.dp)
                        }
                    }
                    filtered.isEmpty() -> {
                        Box(
                            modifier = Modifier.fillMaxWidth().height(140.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("No matching projects on Linux", fontFamily = AnthropicSans, color = DuetInkMuted, fontSize = 14.sp)
                        }
                    }
                    else -> {
                        LazyColumn(
                            modifier = Modifier.fillMaxWidth().heightIn(max = 380.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(filtered, key = { it.path }) { proj ->
                                val willWorktree = useWorktree && proj.isGit
                                Surface(
                                    color = DuetCanvas,
                                    border = BorderStroke(0.8.dp, DuetBorder),
                                    shape = RoundedCornerShape(13.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(13.dp))
                                        .clickable {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onSelectProject(proj, willWorktree)
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            if (proj.isGit) Icons.Rounded.AccountTree else Icons.Rounded.Folder,
                                            contentDescription = null,
                                            tint = if (proj.isGit) DuetTerracotta else DuetInkSecondary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = proj.name,
                                                fontFamily = AnthropicSans,
                                                fontWeight = FontWeight.Medium,
                                                color = DuetInk,
                                                fontSize = 14.5.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            val sub = buildString {
                                                if (proj.group.isNotBlank()) append(proj.group)
                                                if (proj.branch.isNotBlank()) {
                                                    if (isNotEmpty()) append(" · ")
                                                    append(proj.branch)
                                                }
                                                if (proj.dirty) append(" •")
                                            }
                                            if (sub.isNotBlank()) {
                                                Text(
                                                    text = sub,
                                                    fontFamily = AnthropicMono,
                                                    color = DuetInkSecondary,
                                                    fontSize = 11.5.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        if (willWorktree) {
                                            Surface(
                                                color = DuetTerracotta.copy(alpha = 0.12f),
                                                shape = RoundedCornerShape(50)
                                            ) {
                                                Text(
                                                    "Worktree",
                                                    fontFamily = AnthropicSans,
                                                    color = DuetTerracotta,
                                                    fontSize = 11.sp,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
