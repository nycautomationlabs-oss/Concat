// SPDX-License-Identifier: AGPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Jareer Abdullah

package app.concat.editor.ui.projects

import android.app.Application
import android.content.ActivityNotFoundException
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.format.Formatter
import android.util.Size
import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import app.concat.editor.ui.components.ConcatIcon
import app.concat.editor.ui.components.IconAction
import app.concat.editor.ui.icons.ConcatIcons
import app.concat.editor.ui.shortTimecode
import app.concat.editor.ui.theme.ConcatColors
import app.concat.editor.ui.theme.ConcatType
import app.concat.editor.ui.theme.Radii
import app.concat.editor.ui.theme.Spacing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** One export in Movies/Concat. */
data class ExportedVideo(
    val uri: Uri,
    val name: String,
    val durationMs: Long,
    val bytes: Long,
    val addedAt: Long,
    val thumbnail: ImageBitmap?,
)

data class VideosUi(val videos: List<ExportedVideo> = emptyList(), val loading: Boolean = true)

/** Reads the app's exports back from the media store, newest first. */
class VideosViewModel(application: Application) : AndroidViewModel(application) {
    private val _ui = MutableStateFlow(VideosUi())
    val ui: StateFlow<VideosUi> = _ui

    fun reload() {
        viewModelScope.launch {
            val found = withContext(Dispatchers.IO) {
                try {
                    query(getApplication<Application>())
                } catch (_: Exception) {
                    emptyList()
                }
            }
            _ui.value = VideosUi(found, loading = false)
        }
    }

    private fun query(context: Context): List<ExportedVideo> {
        val resolver = context.contentResolver
        val collection = MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            "duration",
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.DATE_ADDED,
        )
        val (selection, args) = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?" to arrayOf("${Environment.DIRECTORY_MOVIES}/Concat%")
        } else {
            "${MediaStore.MediaColumns.DATA} LIKE ?" to arrayOf("%/${Environment.DIRECTORY_MOVIES}/Concat/%")
        }
        val out = mutableListOf<ExportedVideo>()
        resolver.query(collection, projection, selection, args, "${MediaStore.MediaColumns.DATE_ADDED} DESC")?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
            val nameCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
            val durationCol = cursor.getColumnIndex("duration")
            val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)
            val addedCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_ADDED)
            while (cursor.moveToNext() && out.size < 200) {
                val id = cursor.getLong(idCol)
                val uri = ContentUris.withAppendedId(collection, id)
                out += ExportedVideo(
                    uri = uri,
                    name = cursor.getString(nameCol) ?: "Video",
                    durationMs = if (durationCol >= 0) cursor.getLong(durationCol) else 0L,
                    bytes = cursor.getLong(sizeCol),
                    addedAt = cursor.getLong(addedCol),
                    thumbnail = thumbnail(context, uri, id)?.asImageBitmap(),
                )
            }
        }
        return out
    }

    private fun thumbnail(context: Context, uri: Uri, id: Long): Bitmap? = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            context.contentResolver.loadThumbnail(uri, Size(360, 360), null)
        } else {
            @Suppress("DEPRECATION")
            MediaStore.Video.Thumbnails.getThumbnail(context.contentResolver, id, MediaStore.Video.Thumbnails.MINI_KIND, null)
        }
    } catch (_: Exception) {
        null
    }
}

/** The exports: tap plays one in the phone's player, ⋯ shares it. */
@Composable
internal fun VideosTab(model: VideosViewModel = viewModel()) {
    val ui by model.ui.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { model.reload() }
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(horizontal = Spacing.lg, vertical = Spacing.md),
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        verticalArrangement = Arrangement.spacedBy(Spacing.lg),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }, key = "title") {
            Enter(0) {
                Row(Modifier.padding(top = Spacing.sm, bottom = Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
                    Text("My Videos", style = ConcatType.display, color = ConcatColors.fg)
                    if (ui.videos.isNotEmpty()) Text("  ${ui.videos.size}", style = ConcatType.title, color = ConcatColors.fgDim)
                }
            }
        }
        if (!ui.loading && ui.videos.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "empty") {
                Enter(1) {
                    Column(
                        Modifier.fillMaxWidth().padding(top = Spacing.lg).clip(RoundedCornerShape(Radii.xl))
                            .background(ConcatColors.launchPanel).padding(Spacing.xl),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        ConcatIcon(ConcatIcons.Export, tint = ConcatColors.fgDim, size = 32.dp)
                        Spacer(Modifier.height(Spacing.md))
                        Text("No exports yet", style = ConcatType.heading, color = ConcatColors.fg)
                        Spacer(Modifier.height(Spacing.xs))
                        Text("Videos you export land here and in Movies/Concat.", style = ConcatType.body, color = ConcatColors.fgMuted)
                    }
                }
            }
        }
        itemsIndexed(ui.videos, key = { _, video -> video.uri.toString() }) { index, video ->
            Enter(1 + index.coerceAtMost(8)) { VideoTile(video) }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun VideoTile(video: ExportedVideo) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val source = remember { MutableInteractionSource() }
    var menu by remember { mutableStateOf(false) }
    Column(
        Modifier.pressScale(source).clip(RoundedCornerShape(Radii.xl)).combinedClickable(
            interactionSource = source,
            indication = null,
            onClick = { play(context, video.uri) },
            onLongClick = {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                menu = true
            },
            onLongClickLabel = "More",
        ),
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(0.86f).clip(RoundedCornerShape(Radii.xl)).background(ConcatColors.launchPanel)) {
            val picture = video.thumbnail
            if (picture != null) {
                Image(picture, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                ConcatIcon(ConcatIcons.Film, tint = ConcatColors.fgDim, size = 28.dp, modifier = Modifier.align(Alignment.Center))
            }
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.55f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.6f))))
            Box(
                Modifier.align(Alignment.Center).size(44.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.4f)),
                contentAlignment = Alignment.Center,
            ) { ConcatIcon(ConcatIcons.Play, tint = Color.White, size = 20.dp) }
            if (video.durationMs > 0) {
                Text(
                    shortTimecode(video.durationMs / 1000.0),
                    style = ConcatType.badge.copy(fontFeatureSettings = "tnum"),
                    color = Color.White,
                    modifier = Modifier.align(Alignment.BottomStart).padding(Spacing.md),
                )
            }
            Box(Modifier.align(Alignment.TopEnd).padding(Spacing.xs)) {
                IconAction(ConcatIcons.More, "More", { menu = true }, tint = Color.White, size = 18.dp, box = 36.dp)
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, containerColor = ConcatColors.launchRaised) {
                    DropdownMenuItem(text = { Text("Play") }, leadingIcon = { ConcatIcon(ConcatIcons.Play, size = 18.dp) }, onClick = {
                        menu = false
                        play(context, video.uri)
                    })
                    DropdownMenuItem(text = { Text("Share") }, leadingIcon = { ConcatIcon(ConcatIcons.ArrowUpRight, size = 18.dp) }, onClick = {
                        menu = false
                        share(context, video.uri)
                    })
                }
            }
        }
        Spacer(Modifier.height(Spacing.sm))
        Text(video.name, style = ConcatType.heading, color = ConcatColors.fg, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = Spacing.xs))
        Text(
            listOf(openedDate(video.addedAt), Formatter.formatShortFileSize(context, video.bytes)).filter { it.isNotEmpty() }.joinToString("  •  "),
            style = ConcatType.caption,
            color = ConcatColors.fgDim,
            modifier = Modifier.padding(horizontal = Spacing.xs, vertical = 2.dp),
        )
    }
}

private fun play(context: Context, uri: Uri) {
    val intent = Intent(Intent.ACTION_VIEW).setDataAndType(uri, "video/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, "No video player found", Toast.LENGTH_SHORT).show()
    }
}

private fun share(context: Context, uri: Uri) {
    val send = Intent(Intent.ACTION_SEND).setType("video/*").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    try {
        context.startActivity(Intent.createChooser(send, "Share video"))
    } catch (_: ActivityNotFoundException) {
    }
}
