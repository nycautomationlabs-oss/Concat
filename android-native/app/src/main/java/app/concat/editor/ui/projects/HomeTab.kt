// SPDX-License-Identifier: AGPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Jareer Abdullah

package app.concat.editor.ui.projects

import android.text.format.Formatter
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.concat.editor.api.ProjectInfo
import app.concat.editor.ui.components.ConcatIcon
import app.concat.editor.ui.components.IconAction
import app.concat.editor.ui.icons.ConcatIcons
import app.concat.editor.ui.secondsLabel
import app.concat.editor.ui.shortTimecode
import app.concat.editor.ui.theme.ConcatColors
import app.concat.editor.ui.theme.ConcatType
import app.concat.editor.ui.theme.Motion
import app.concat.editor.ui.theme.Radii
import app.concat.editor.ui.theme.Spacing
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay

/** Glyphs the desktop set has no match for, drawn the same way (Lucide, 24 grid, 2px strokes). */
internal object HomeIcons {
    val House: ImageVector by lazy {
        ImageVector.Builder("house", 24.dp, 24.dp, 24f, 24f).addPath(
            pathData = addPathNodes(
                "M15 21v-8a1 1 0 0 0-1-1h-4a1 1 0 0 0-1 1v8 " +
                    "M3 10a2 2 0 0 1 .709-1.528l7-5.999a2 2 0 0 1 2.582 0l7 5.999A2 2 0 0 1 21 10v9a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z",
            ),
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ).build()
    }
}

/** The New Project button's sweep: pale gold into Concat's lime. */
private val StartGradient = listOf(Color(0xFFF6D98A), Color(0xFFE3F08C), Color(0xFFCBF53F))

/** One quick tool: a new project that opens with this panel up. */
private class QuickTool(val icon: ImageVector, val label: String, val tool: String)

private val quickTools = listOf(
    QuickTool(ConcatIcons.Rows, "Captions", "captions"),
    QuickTool(ConcatIcons.TextMark, "Text", "text"),
    QuickTool(ConcatIcons.Sticker, "Sticker", "stickers"),
    QuickTool(ConcatIcons.Waveform, "Voice", "speech"),
    QuickTool(ConcatIcons.Mic, "Voiceover", "voiceover"),
    QuickTool(ConcatIcons.Slot, "Background", "background"),
)

/**
 * The fluid entrance: each block fades and rises in turn, [index] steps of
 * 55ms after the screen appears.
 */
@Composable
internal fun Enter(index: Int, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(55L * index)
        progress.animateTo(1f, tween(480, easing = Motion.standard))
    }
    val rise = with(LocalDensity.current) { 22.dp.toPx() }
    Box(
        modifier.graphicsLayer {
            alpha = progress.value
            translationY = (1f - progress.value) * rise
        },
    ) { content() }
}

/** Shrinks a little under the finger and springs back. */
@Composable
internal fun Modifier.pressScale(source: MutableInteractionSource, pressed: Float = 0.96f): Modifier {
    val isPressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) pressed else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "press",
    )
    return this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

@Composable
internal fun HomeTabContent(
    ui: ProjectsUi,
    actions: ProjectActions,
    onSettings: () -> Unit,
    onSearch: () -> Unit,
    onNew: (String) -> Unit,
    onSeeAll: () -> Unit,
) {
    val recent = ui.projects.sortedByDescending { it.info.openedAt }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = Spacing.xl),
    ) {
        item(key = "hero") {
            Hero(ui = ui, cover = recent.firstOrNull(), onSettings = onSettings, onSearch = onSearch, onNew = { onNew("") })
        }
        item(key = "tools") {
            Enter(2) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = Spacing.xl),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                    modifier = Modifier.padding(top = Spacing.xl),
                ) {
                    items(quickTools, key = { it.tool }) { tool -> ToolChip(tool) { onNew(tool.tool) } }
                }
            }
        }
        item(key = "recent-title") {
            Enter(3) {
                Row(
                    Modifier.fillMaxWidth().padding(start = Spacing.xl, end = Spacing.md, top = Spacing.xxl, bottom = Spacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Recent Projects", style = ConcatType.title.copy(fontSize = 20.sp), color = ConcatColors.fg, modifier = Modifier.weight(1f))
                    if (recent.size > 4) {
                        Text(
                            "See all",
                            style = ConcatType.label.copy(fontSize = 13.sp),
                            color = ConcatColors.accent,
                            modifier = Modifier.clip(RoundedCornerShape(Radii.md))
                                .clickable(role = Role.Button, onClick = onSeeAll)
                                .padding(horizontal = Spacing.md, vertical = Spacing.sm),
                        )
                    }
                }
            }
        }
        if (!ui.loading && recent.isEmpty()) {
            item(key = "empty") {
                Enter(4) {
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = Spacing.xl, vertical = Spacing.lg)
                            .clip(RoundedCornerShape(Radii.xl)).background(ConcatColors.launchPanel)
                            .border(1.dp, ConcatColors.line, RoundedCornerShape(Radii.xl)).padding(Spacing.xl),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        ConcatIcon(ConcatIcons.Film, tint = ConcatColors.fgDim, size = 32.dp)
                        Spacer(Modifier.height(Spacing.md))
                        Text("No projects yet", style = ConcatType.heading, color = ConcatColors.fg)
                        Spacer(Modifier.height(Spacing.xs))
                        Text("Tap New Project to start your first edit.", style = ConcatType.body, color = ConcatColors.fgMuted)
                    }
                }
            }
        }
        val rows = recent.take(8)
        for ((i, card) in rows.withIndex()) {
            item(key = card.info.path) {
                Enter(4 + i.coerceAtMost(6)) { ProjectRow(card, actions) }
            }
        }
    }
}

/** The top of Home: a full-bleed picture fading into the page, Let's start, and the New Project button. */
@Composable
private fun Hero(ui: ProjectsUi, cover: ProjectCard?, onSettings: () -> Unit, onSearch: () -> Unit, onNew: () -> Unit) {
    val drift = rememberInfiniteTransition(label = "hero")
    // A slow Ken Burns push on the picture.
    val zoom by drift.animateFloat(
        initialValue = 1.04f,
        targetValue = 1.14f,
        animationSpec = infiniteRepeatable(tween(14_000, easing = LinearEasing), RepeatMode.Reverse),
        label = "zoom",
    )
    Box(Modifier.fillMaxWidth().height(420.dp)) {
        Box(Modifier.fillMaxWidth().height(330.dp)) {
            val picture = cover?.thumbnail
            if (picture != null) {
                Image(
                    picture,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().graphicsLayer {
                        scaleX = zoom
                        scaleY = zoom
                    },
                )
            } else {
                Aurora(Modifier.fillMaxSize())
            }
            // Darker under the status bar, gone into the page at the bottom.
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.45f),
                        0.35f to Color.Transparent,
                        0.72f to ConcatColors.page.copy(alpha = 0.55f),
                        1f to ConcatColors.page,
                    ),
                ),
            )
        }
        Enter(0, Modifier.statusBarsPadding().padding(horizontal = Spacing.lg, vertical = Spacing.sm)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                GlassButton(ConcatIcons.Settings, "Settings", onSettings)
                Spacer(Modifier.weight(1f))
                if (ui.fake) {
                    Text(
                        "Preview engine",
                        style = ConcatType.badge,
                        color = ConcatColors.fg,
                        modifier = Modifier.clip(CircleShape).background(Color.Black.copy(alpha = 0.4f))
                            .padding(horizontal = Spacing.md, vertical = 6.dp),
                    )
                    Spacer(Modifier.width(Spacing.sm))
                }
                GlassButton(ConcatIcons.Search, "Search projects", onSearch)
            }
        }
        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(horizontal = Spacing.xl)) {
            Enter(1) {
                Text(
                    "Let's start",
                    style = ConcatType.display.copy(fontSize = 22.sp, fontWeight = FontWeight.SemiBold),
                    color = Color.White,
                )
            }
            Spacer(Modifier.height(Spacing.md))
            Enter(1) { NewProjectButton(onNew) }
        }
    }
}

/** Three soft lights drifting over the page when there is no project picture yet. */
@Composable
private fun Aurora(modifier: Modifier) {
    val drift = rememberInfiniteTransition(label = "aurora")
    val a by drift.animateFloat(0f, 1f, infiniteRepeatable(tween(9_000, easing = LinearEasing), RepeatMode.Reverse), label = "a")
    val b by drift.animateFloat(0f, 1f, infiniteRepeatable(tween(12_000, easing = LinearEasing), RepeatMode.Reverse), label = "b")
    val c by drift.animateFloat(0f, 1f, infiniteRepeatable(tween(15_000, easing = LinearEasing), RepeatMode.Reverse), label = "c")
    Canvas(modifier.background(Color(0xFF0B1113))) {
        val r = size.maxDimension * 0.62f
        fun light(color: Color, x: Float, y: Float, radius: Float) {
            val centre = Offset(size.width * x, size.height * y)
            drawCircle(Brush.radialGradient(listOf(color, Color.Transparent), center = centre, radius = radius), radius = radius, center = centre)
        }
        light(Color(0xFFE07A2E).copy(alpha = 0.55f), 0.15f + 0.25f * a, 0.25f + 0.2f * b, r * 0.8f)
        light(Color(0xFF1E8A8F).copy(alpha = 0.6f), 0.85f - 0.3f * b, 0.35f + 0.25f * c, r)
        light(ConcatColors.accent.copy(alpha = 0.35f), 0.4f + 0.3f * c, 0.7f - 0.2f * a, r * 0.7f)
    }
}

/** A round see-through button over the hero. */
@Composable
private fun GlassButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(40.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.35f))
            .border(1.dp, Color.White.copy(alpha = 0.12f), CircleShape),
        contentAlignment = Alignment.Center,
    ) { IconAction(icon, label, onClick, tint = Color.White, size = 20.dp) }
}

/** The big gradient button, with a light that sweeps across it now and then. */
@Composable
private fun NewProjectButton(onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val haptics = LocalHapticFeedback.current
    val sweep = rememberInfiniteTransition(label = "sweep")
    val shine by sweep.animateFloat(
        initialValue = -0.6f,
        targetValue = 1.6f,
        animationSpec = infiniteRepeatable(tween(3_200, easing = Motion.standard), RepeatMode.Restart),
        label = "shine",
    )
    val shape = RoundedCornerShape(28.dp)
    Box(
        Modifier.fillMaxWidth().height(104.dp).pressScale(source).clip(shape)
            .background(Brush.linearGradient(StartGradient, start = Offset(0f, Float.POSITIVE_INFINITY), end = Offset(Float.POSITIVE_INFINITY, 0f)))
            .clickable(
                interactionSource = source,
                indication = null,
                role = Role.Button,
                onClickLabel = "New project",
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val x = size.width * shine
            drawRect(
                Brush.linearGradient(
                    listOf(Color.Transparent, Color.White.copy(alpha = 0.38f), Color.Transparent),
                    start = Offset(x - size.width * 0.25f, 0f),
                    end = Offset(x + size.width * 0.05f, size.height),
                ),
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(30.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFF111111)), contentAlignment = Alignment.Center) {
                ConcatIcon(ConcatIcons.Plus, tint = Color.White, size = 20.dp)
            }
            Spacer(Modifier.width(Spacing.md))
            Text("New Project", style = ConcatType.title.copy(fontSize = 19.sp), color = Color(0xFF111111))
        }
    }
}

/** A square tool tile on the row under the hero. */
@Composable
private fun ToolChip(tool: QuickTool, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    Column(
        Modifier.size(width = 78.dp, height = 84.dp).pressScale(source, 0.92f).clip(RoundedCornerShape(20.dp))
            .background(ConcatColors.launchRaised)
            .border(1.dp, ConcatColors.line, RoundedCornerShape(20.dp))
            .clickable(interactionSource = source, indication = null, role = Role.Button, onClickLabel = tool.label, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        ConcatIcon(tool.icon, tint = ConcatColors.fg, size = 22.dp)
        Spacer(Modifier.height(Spacing.sm))
        Text(tool.label, style = ConcatType.caption, color = ConcatColors.fgMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** "Aug 12, 2024": recents give milliseconds (the in-memory engine) or seconds (the engine). */
internal fun openedDate(openedAt: Long): String {
    if (openedAt <= 0) return ""
    val ms = if (openedAt < 100_000_000_000L) openedAt * 1000 else openedAt
    return SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date(ms))
}

/** One recent project: frame, name, and date, length and size underneath. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ProjectRow(card: ProjectCard, actions: ProjectActions) {
    var menu by remember { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current
    val context = LocalContext.current
    val source = remember { MutableInteractionSource() }
    val project = card.info
    val details = listOfNotNull(
        openedDate(project.openedAt).ifEmpty { null },
        card.duration?.let { shortTimecode(it) },
        card.bytes.takeIf { it > 0 }?.let { Formatter.formatShortFileSize(context, it) },
    ).joinToString("  •  ")
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Spacing.md, vertical = 2.dp).pressScale(source, 0.98f)
            .clip(RoundedCornerShape(Radii.xl))
            .combinedClickable(
                interactionSource = source,
                indication = null,
                onClick = { actions.open(project) },
                onLongClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    menu = true
                },
                onLongClickLabel = "More",
            )
            .padding(horizontal = Spacing.md, vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ProjectThumb(card, Modifier.size(60.dp).clip(RoundedCornerShape(14.dp)))
        Spacer(Modifier.width(Spacing.lg))
        Column(Modifier.weight(1f)) {
            Text(project.name, style = ConcatType.heading.copy(fontSize = 16.sp), color = ConcatColors.fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(3.dp))
            Text(details, style = ConcatType.label, color = ConcatColors.fgDim, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        ProjectMenu(project, actions, menu, onShow = { menu = it }, tint = ConcatColors.fgMuted)
    }
}

/** A project's frame, or a soft colour of its own until it has one. */
@Composable
internal fun ProjectThumb(card: ProjectCard, modifier: Modifier, content: @Composable BoxScope.() -> Unit = {}) {
    Box(modifier.background(ConcatColors.launchPanel)) {
        if (card.thumbnail != null) {
            Image(card.thumbnail, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            val hue = (card.info.name.hashCode() and 0xff) * 360f / 256f
            Box(
                Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color.hsv(hue, 0.35f, 0.42f), Color.hsv((hue + 40) % 360f, 0.4f, 0.16f)))),
                contentAlignment = Alignment.Center,
            ) { ConcatIcon(ConcatIcons.Film, tint = Color.White.copy(alpha = 0.55f), size = 22.dp) }
        }
        content()
    }
}

/** The ⋯ button and its menu: rename, duplicate, delete. */
@Composable
internal fun ProjectMenu(project: ProjectInfo, actions: ProjectActions, shown: Boolean, onShow: (Boolean) -> Unit, tint: Color) {
    Box {
        IconAction(ConcatIcons.More, "More", { onShow(true) }, tint = tint, size = 18.dp, box = 36.dp)
        DropdownMenu(expanded = shown, onDismissRequest = { onShow(false) }, containerColor = ConcatColors.launchRaised) {
            DropdownMenuItem(text = { Text("Rename") }, leadingIcon = { ConcatIcon(ConcatIcons.TextMark, size = 18.dp) }, onClick = {
                onShow(false)
                actions.rename(project)
            })
            DropdownMenuItem(text = { Text("Duplicate") }, leadingIcon = { ConcatIcon(ConcatIcons.Copy, size = 18.dp) }, onClick = {
                onShow(false)
                actions.duplicate(project)
            })
            DropdownMenuItem(text = { Text("Delete", color = ConcatColors.danger) }, leadingIcon = { ConcatIcon(ConcatIcons.Trash, tint = ConcatColors.danger, size = 18.dp) }, onClick = {
                onShow(false)
                actions.delete(project)
            })
        }
    }
}

/** Every project, newest first, as a grid with search. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun DraftsTab(ui: ProjectsUi, startSearching: Boolean, actions: ProjectActions, onNew: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val all = ui.projects.sortedByDescending { it.info.openedAt }
    val shown = all.filter { query.isBlank() || it.info.name.contains(query.trim(), ignoreCase = true) }
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(horizontal = Spacing.lg, vertical = Spacing.md),
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        verticalArrangement = Arrangement.spacedBy(Spacing.lg),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }, key = "title") {
            Enter(0) {
                Row(Modifier.padding(top = Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                    Text("Drafts", style = ConcatType.display, color = ConcatColors.fg)
                    if (all.isNotEmpty()) Text("  ${all.size}", style = ConcatType.title, color = ConcatColors.fgDim)
                    Spacer(Modifier.weight(1f))
                    Box(
                        Modifier.size(40.dp).clip(CircleShape).background(ConcatColors.accent),
                        contentAlignment = Alignment.Center,
                    ) { IconAction(ConcatIcons.Plus, "New project", onNew, tint = ConcatColors.onAccent, size = 20.dp) }
                }
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }, key = "search") {
            Enter(1) { SearchField(query, autoFocus = startSearching) { query = it } }
        }
        if (!ui.loading && shown.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "empty") {
                Text(
                    if (all.isEmpty()) "No drafts yet. Start one from Home." else "Nothing matches \"$query\".",
                    style = ConcatType.body,
                    color = ConcatColors.fgMuted,
                    modifier = Modifier.padding(vertical = Spacing.xl),
                )
            }
        }
        itemsIndexed(shown, key = { _, card -> card.info.path }) { index, card ->
            Enter(2 + index.coerceAtMost(8)) { DraftTile(card, actions) }
        }
    }
}

@Composable
private fun SearchField(query: String, autoFocus: Boolean, onChange: (String) -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(autoFocus) {
        if (autoFocus) {
            delay(350)
            try {
                focus.requestFocus()
            } catch (_: Exception) {
            }
        }
    }
    BasicTextField(
        value = query,
        onValueChange = onChange,
        singleLine = true,
        textStyle = ConcatType.body.copy(color = ConcatColors.fg),
        cursorBrush = SolidColor(ConcatColors.accent),
        modifier = Modifier.fillMaxWidth().focusRequester(focus),
        decorationBox = { field ->
            Row(
                Modifier.fillMaxWidth().height(48.dp).clip(CircleShape).background(ConcatColors.launchRaised)
                    .border(1.dp, ConcatColors.line, CircleShape).padding(horizontal = Spacing.lg),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ConcatIcon(ConcatIcons.Search, tint = ConcatColors.fgDim, size = 18.dp)
                Spacer(Modifier.width(Spacing.md))
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) Text("Search drafts", style = ConcatType.body, color = ConcatColors.fgDim)
                    field()
                }
                if (query.isNotEmpty()) IconAction(ConcatIcons.Close, "Clear", { onChange("") }, tint = ConcatColors.fgMuted, size = 16.dp, box = 32.dp)
            }
        },
    )
}

/** A project as a tile: frame with its length and size, the name and the date. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DraftTile(card: ProjectCard, actions: ProjectActions) {
    var menu by remember { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current
    val source = remember { MutableInteractionSource() }
    val project = card.info
    Column(
        Modifier.pressScale(source).clip(RoundedCornerShape(Radii.xl)).combinedClickable(
            interactionSource = source,
            indication = null,
            onClick = { actions.open(project) },
            onLongClick = {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                menu = true
            },
            onLongClickLabel = "More",
        ),
    ) {
        ProjectThumb(card, Modifier.fillMaxWidth().aspectRatio(0.86f).clip(RoundedCornerShape(Radii.xl))) {
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.55f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.6f))))
            card.duration?.let {
                Text(
                    secondsLabel(it),
                    style = ConcatType.badge.copy(fontFeatureSettings = "tnum"),
                    color = Color.White,
                    modifier = Modifier.align(Alignment.BottomStart).padding(Spacing.md),
                )
            }
            Box(Modifier.align(Alignment.TopEnd).padding(Spacing.xs)) {
                ProjectMenu(project, actions, menu, onShow = { menu = it }, tint = Color.White)
            }
        }
        Spacer(Modifier.height(Spacing.sm))
        Text(project.name, style = ConcatType.heading, color = ConcatColors.fg, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = Spacing.xs))
        Text(openedDate(project.openedAt), style = ConcatType.caption, color = ConcatColors.fgDim, modifier = Modifier.padding(horizontal = Spacing.xs, vertical = 2.dp))
    }
}
