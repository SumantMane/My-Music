package com.mymusic.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.Player
import kotlinx.coroutines.delay
import kotlin.random.Random

object Neon {
    val Cyan = Color(0xFF00E5FF)
    val Magenta = Color(0xFFFF2BD6)
    val Violet = Color(0xFF7C4DFF)
    val Bg = Color(0xFF0B0714)
    val Card = Color(0xFF1A1230)
    val Dim = Color(0xFF8F86A8)
}

@Composable
fun MyMusicTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Neon.Cyan,
            secondary = Neon.Magenta,
            background = Neon.Bg,
            surface = Neon.Card,
            onBackground = Color.White,
            onSurface = Color.White
        ),
        content = { Surface(color = Color.Transparent, contentColor = Color.White, content = content) }
    )
}

private fun fmt(ms: Long): String {
    val s = ms / 1000
    return "%d:%02d".format(s / 60, s % 60)
}

private val neonBrush = Brush.linearGradient(listOf(Neon.Cyan, Neon.Violet, Neon.Magenta))

// ------------------------------------------------------------------ root
@Composable
fun MyMusicApp(vm: MusicVM = viewModel()) {
    val ctx = LocalContext.current
    val audioPerm = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO
    else Manifest.permission.READ_EXTERNAL_STORAGE

    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(ctx, audioPerm) == PackageManager.PERMISSION_GRANTED)
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        granted = res[audioPerm] == true ||
            ContextCompat.checkSelfPermission(ctx, audioPerm) == PackageManager.PERMISSION_GRANTED
    }
    fun askPermissions() {
        val perms = mutableListOf<String>()
        if (!granted) perms += audioPerm
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) perms += Manifest.permission.POST_NOTIFICATIONS
        if (perms.isNotEmpty()) launcher.launch(perms.toTypedArray())
    }
    LaunchedEffect(Unit) { askPermissions() }
    LaunchedEffect(granted) { if (granted) vm.loadSongs() }

    var overlayOk by remember { mutableStateOf(Settings.canDrawOverlays(ctx)) }
    LaunchedEffect(Unit) {
        while (true) {
            overlayOk = Settings.canDrawOverlays(ctx)
            delay(1000)
        }
    }

    var tab by remember { mutableIntStateOf(0) }
    var openPlaylist by remember { mutableStateOf<String?>(null) }
    var addingSong by remember { mutableStateOf<Song?>(null) }
    var showNew by remember { mutableStateOf(false) }
    var searching by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(searching) { if (searching) runCatching { focus.requestFocus() } }

    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF160B2E), Neon.Bg)))
    ) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Row(
                Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "My Music",
                    style = TextStyle(brush = neonBrush, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold),
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = {
                    tab = 0
                    searching = !searching
                    if (!searching) query = ""
                }) {
                    Icon(if (searching) Icons.Rounded.Close else Icons.Rounded.Search, "Search", tint = Neon.Cyan)
                }
                IconButton(onClick = { if (granted) vm.loadSongs() else askPermissions() }) {
                    Icon(Icons.Rounded.Refresh, "Rescan", tint = Neon.Cyan)
                }
            }

            if (searching) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    placeholder = { Text("Search songs or artists") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .focusRequester(focus)
                )
            }

            if (!overlayOk) {
                Text(
                    "Tap here and allow \"Display over other apps\" so the neon toast also shows outside My Music",
                    color = Neon.Magenta,
                    fontSize = 12.sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .background(Neon.Card, RoundedCornerShape(10.dp))
                        .border(1.dp, Neon.Magenta, RoundedCornerShape(10.dp))
                        .clickable {
                            ctx.startActivity(
                                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + ctx.packageName))
                            )
                        }
                        .padding(12.dp)
                )
            }

            TabRow(selectedTabIndex = tab, containerColor = Color.Transparent, contentColor = Neon.Cyan) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Songs") })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Playlists") })
            }

            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (!granted) {
                    Column(
                        Modifier.fillMaxSize().padding(32.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("My Music needs access to your audio files to find MP3s in Downloads.", color = Neon.Dim)
                        Spacer(Modifier.size(16.dp))
                        Button(onClick = { askPermissions() }) { Text("Allow access") }
                    }
                } else if (tab == 0) {
                    SongsTab(vm, query, onAdd = { addingSong = it })
                } else {
                    PlaylistsTab(vm, openPlaylist, { openPlaylist = it }, onNew = { showNew = true })
                }
            }

            NowPlayingBar(vm)
        }

        MusicToast(
            title = vm.toastTitle,
            artist = vm.toastArtist,
            visible = vm.toastVisible,
            modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 8.dp)
        )

        if (showNew) {
            NewPlaylistDialog(
                onDismiss = { showNew = false; addingSong = null },
                onCreate = { name ->
                    if (vm.createPlaylist(name)) {
                        addingSong?.let { vm.addToPlaylist(name.trim(), it.id) }
                        addingSong = null
                        showNew = false
                        true
                    } else false
                }
            )
        } else if (addingSong != null) {
            val song = addingSong!!
            AlertDialog(
                onDismissRequest = { addingSong = null },
                containerColor = Neon.Card,
                title = { Text("Add to playlist") },
                text = {
                    Column {
                        vm.playlists.forEach { p ->
                            TextButton(onClick = { vm.addToPlaylist(p.name, song.id); addingSong = null }) {
                                Text(p.name, color = Color.White)
                            }
                        }
                        TextButton(onClick = { showNew = true }) { Text("+ New playlist", color = Neon.Magenta) }
                    }
                },
                confirmButton = {},
                dismissButton = { TextButton(onClick = { addingSong = null }) { Text("Cancel") } }
            )
        }
    }
}

@Composable
fun NewPlaylistDialog(onDismiss: () -> Unit, onCreate: (String) -> Boolean) {
    var name by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Neon.Card,
        title = { Text("New playlist") },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it; error = false },
                singleLine = true,
                isError = error,
                label = { Text(if (error) "Name empty or already used" else "Name") }
            )
        },
        confirmButton = { TextButton(onClick = { if (!onCreate(name)) error = true }) { Text("Create") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

// ------------------------------------------------------------------ tabs
@Composable
fun SongRow(song: Song, playing: Boolean, onClick: () -> Unit, trailing: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(42.dp).background(if (playing) neonBrush else Brush.linearGradient(listOf(Neon.Card, Neon.Card)), RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.Center
        ) { Icon(Icons.Rounded.MusicNote, null, tint = if (playing) Color.White else Neon.Dim) }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(song.title, color = if (playing) Neon.Cyan else Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
            Text("${song.artist} • ${fmt(song.durationMs)}", color = Neon.Dim, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        trailing()
    }
}

@Composable
fun PlayShuffleButtons(onPlay: () -> Unit, onShuffle: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Button(onClick = onPlay, colors = ButtonDefaults.buttonColors(containerColor = Neon.Cyan, contentColor = Color.Black)) {
            Icon(Icons.Rounded.PlayArrow, null); Text(" Play all")
        }
        OutlinedButton(onClick = onShuffle) {
            Icon(Icons.Rounded.Shuffle, null, tint = Neon.Magenta); Text(" Shuffle", color = Neon.Magenta)
        }
    }
}

@Composable
fun SongsTab(vm: MusicVM, query: String, onAdd: (Song) -> Unit) {
    val list = if (query.isBlank()) vm.songs else vm.songs.filter {
        it.title.contains(query, ignoreCase = true) || it.artist.contains(query, ignoreCase = true)
    }
    if (vm.scanned && vm.songs.isEmpty()) {
        Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
            Text("No MP3 files found in your Downloads folder.\nDrop some in and tap refresh.", color = Neon.Dim)
        }
        return
    }
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            PlayShuffleButtons(
                onPlay = { vm.playSongs(list, 0) },
                onShuffle = { vm.playSongs(list, Random.nextInt(maxOf(list.size, 1)), true) }
            )
        }
        if (list.isEmpty()) {
            item { Text("No matches", color = Neon.Dim, modifier = Modifier.padding(20.dp)) }
        }
        items(list, key = { it.id }) { song ->
            SongRow(song, vm.currentId == song.id, onClick = {
                vm.playSongs(list, list.indexOf(song))
            }) {
                IconButton(onClick = { onAdd(song) }) { Icon(Icons.Rounded.PlaylistAdd, "Add to playlist", tint = Neon.Dim) }
            }
        }
    }
}

@Composable
fun PlaylistsTab(vm: MusicVM, open: String?, setOpen: (String?) -> Unit, onNew: () -> Unit) {
    BackHandler(enabled = open != null) { setOpen(null) }
    val pl = vm.playlists.firstOrNull { it.name == open }

    if (pl == null) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${vm.playlists.size} playlists", color = Neon.Dim, modifier = Modifier.weight(1f))
                Button(onClick = onNew, colors = ButtonDefaults.buttonColors(containerColor = Neon.Magenta)) { Text("+ New") }
            }
            if (vm.playlists.isEmpty()) {
                Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                    Text("No playlists yet. Create one, then add songs from the Songs tab.", color = Neon.Dim)
                }
            }
            LazyColumn(Modifier.fillMaxSize()) {
                items(vm.playlists, key = { it.name }) { p ->
                    Row(
                        Modifier.fillMaxWidth().clickable { setOpen(p.name) }.padding(horizontal = 20.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.MusicNote, null, tint = Neon.Magenta)
                        Spacer(Modifier.width(14.dp))
                        Column {
                            Text(p.name, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
                            Text("${p.ids.size} songs", color = Neon.Dim, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    } else {
        val items = pl.ids.mapNotNull { id -> vm.songs.firstOrNull { it.id == id } }
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { setOpen(null) }) { Icon(Icons.Rounded.ArrowBack, "Back", tint = Neon.Cyan) }
                Text(pl.name, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                IconButton(onClick = { vm.deletePlaylist(pl.name); setOpen(null) }) { Icon(Icons.Rounded.Delete, "Delete playlist", tint = Neon.Magenta) }
            }
            if (items.isEmpty()) {
                Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                    Text("Empty. Add songs with the playlist button in the Songs tab.", color = Neon.Dim)
                }
            } else {
                LazyColumn(Modifier.fillMaxSize()) {
                    item {
                        PlayShuffleButtons(
                            onPlay = { vm.playSongs(items, 0) },
                            onShuffle = { vm.playSongs(items, Random.nextInt(items.size), true) }
                        )
                    }
                    items(items, key = { it.id }) { song ->
                        SongRow(song, vm.currentId == song.id, onClick = { vm.playSongs(items, items.indexOf(song)) }) {
                            IconButton(onClick = { vm.removeFromPlaylist(pl.name, song.id) }) {
                                Icon(Icons.Rounded.Close, "Remove", tint = Neon.Dim)
                            }
                        }
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------------ player bar
@Composable
fun NowPlayingBar(vm: MusicVM) {
    val song = vm.songs.firstOrNull { it.id == vm.currentId } ?: return

    var pos by remember { mutableLongStateOf(0L) }
    var dur by remember { mutableLongStateOf(0L) }
    var dragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableStateOf(0f) }

    LaunchedEffect(vm.currentId) {
        while (true) {
            if (!dragging) pos = vm.position()
            dur = vm.duration()
            delay(500)
        }
    }

    val max = maxOf(dur, 1L).toFloat()
    Column(
        Modifier
            .fillMaxWidth()
            .background(Neon.Card, RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
            .border(1.dp, Brush.horizontalGradient(listOf(Neon.Cyan, Neon.Magenta)), RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
            .padding(horizontal = 20.dp, vertical = 12.dp)
    ) {
        Text(song.title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(song.artist, color = Neon.Dim, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Slider(
            value = (if (dragging) dragValue else pos.toFloat()).coerceIn(0f, max),
            onValueChange = { dragging = true; dragValue = it },
            onValueChangeFinished = { vm.seekTo(dragValue.toLong()); pos = dragValue.toLong(); dragging = false },
            valueRange = 0f..max,
            colors = SliderDefaults.colors(thumbColor = Neon.Cyan, activeTrackColor = Neon.Magenta, inactiveTrackColor = Neon.Bg)
        )
        Row(Modifier.fillMaxWidth()) {
            Text(fmt(if (dragging) dragValue.toLong() else pos), color = Neon.Dim, fontSize = 11.sp, modifier = Modifier.weight(1f))
            Text(fmt(dur), color = Neon.Dim, fontSize = 11.sp)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { vm.toggleShuffle() }) {
                Icon(Icons.Rounded.Shuffle, "Shuffle", tint = if (vm.shuffle) Neon.Cyan else Neon.Dim)
            }
            IconButton(onClick = { vm.previous() }) { Icon(Icons.Rounded.SkipPrevious, "Previous", Modifier.size(32.dp)) }
            IconButton(
                onClick = { vm.togglePlay() },
                modifier = Modifier.size(58.dp).background(neonBrush, CircleShape)
            ) {
                Icon(if (vm.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "Play/Pause", Modifier.size(34.dp), tint = Color.White)
            }
            IconButton(onClick = { vm.next() }) { Icon(Icons.Rounded.SkipNext, "Next", Modifier.size(32.dp)) }
            IconButton(onClick = { vm.cycleRepeat() }) {
                Icon(
                    if (vm.repeatMode == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                    "Repeat",
                    tint = if (vm.repeatMode == Player.REPEAT_MODE_OFF) Neon.Dim else Neon.Cyan
                )
            }
        }
    }
}

// ------------------------------------------------------------------ the toast
@Composable
fun MusicToast(title: String, artist: String, visible: Boolean, modifier: Modifier = Modifier) {
    val t = rememberInfiniteTransition(label = "marble")
    val shift by t.animateFloat(
        initialValue = 0f, targetValue = 900f,
        animationSpec = infiniteRepeatable(tween(7000, easing = LinearEasing), RepeatMode.Reverse),
        label = "shift"
    )
    val shape = RoundedCornerShape(6.dp)
    val marble = Brush.linearGradient(
        colors = listOf(Color(0xFF1B0B3A), Color(0xFF5B21B6), Color(0xFF0E7490), Color(0xFFBE185D), Color(0xFF1B0B3A)),
        start = Offset(shift, 0f), end = Offset(shift + 500f, 260f), tileMode = TileMode.Mirror
    )
    val veins = Brush.linearGradient(
        colors = listOf(Color.Transparent, Color.White.copy(alpha = 0.22f), Color.Transparent, Color.White.copy(alpha = 0.12f), Color.Transparent),
        start = Offset(0f, shift / 3f), end = Offset(180f, shift / 3f + 120f), tileMode = TileMode.Mirror
    )

    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = slideInVertically(initialOffsetY = { -it * 2 }) + fadeIn(),
        exit = slideOutVertically(targetOffsetY = { -it * 2 }) + fadeOut()
    ) {
        Row(
            Modifier
                .widthIn(min = 230.dp, max = 340.dp)
                .shadow(18.dp, shape, ambientColor = Neon.Cyan, spotColor = Neon.Magenta)
                .background(marble, shape)
                .background(veins, shape)
                .border(2.dp, Brush.horizontalGradient(listOf(Neon.Cyan, Neon.Magenta)), shape)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier.size(42.dp).background(Color.Black.copy(alpha = 0.4f), RoundedCornerShape(4.dp))
                    .border(1.dp, Neon.Cyan, RoundedCornerShape(4.dp)),
                contentAlignment = Alignment.Center
            ) { Icon(Icons.Rounded.MusicNote, null, tint = Neon.Cyan) }
            Spacer(Modifier.width(12.dp))
            Column {
                Text("NOW PLAYING", color = Neon.Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                Text(title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (artist.isNotBlank()) {
                    Text(artist, color = Color.White.copy(alpha = 0.75f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
