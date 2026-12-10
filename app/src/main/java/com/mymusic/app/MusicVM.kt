package com.mymusic.app

import android.app.Application
import android.content.ComponentName
import android.content.ContentUris
import android.net.Uri
import android.provider.MediaStore
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class Song(
    val id: Long,
    val title: String,
    val artist: String,
    val durationMs: Long,
    val uri: Uri
)

data class Playlist(val name: String, val ids: List<Long>)

private fun Song.toItem(): MediaItem = MediaItem.Builder()
    .setMediaId(id.toString())
    .setUri(uri)
    .setMediaMetadata(
        MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .build()
    )
    .build()

class MusicVM(app: Application) : AndroidViewModel(app) {

    var songs by mutableStateOf<List<Song>>(emptyList()); private set
    var playlists by mutableStateOf<List<Playlist>>(emptyList()); private set
    var scanned by mutableStateOf(false); private set

    var currentId by mutableStateOf<Long?>(null); private set
    var isPlaying by mutableStateOf(false); private set
    var shuffle by mutableStateOf(false); private set
    var repeatMode by mutableStateOf(Player.REPEAT_MODE_OFF); private set

    var toastTitle by mutableStateOf(""); private set
    var toastArtist by mutableStateOf(""); private set
    var toastVisible by mutableStateOf(false); private set
    private var toastJob: Job? = null

    private var controller: MediaController? = null
    private val prefs = app.getSharedPreferences("mymusic", 0)

    private val listener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            currentId = mediaItem?.mediaId?.toLongOrNull()
            if (mediaItem != null && reason != Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT) {
                showToast(
                    mediaItem.mediaMetadata.title?.toString().orEmpty(),
                    mediaItem.mediaMetadata.artist?.toString().orEmpty()
                )
            }
        }
        override fun onIsPlayingChanged(isPlaying: Boolean) { this@MusicVM.isPlaying = isPlaying }
        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) { shuffle = shuffleModeEnabled }
        override fun onRepeatModeChanged(repeatMode: Int) { this@MusicVM.repeatMode = repeatMode }
    }

    init {
        loadPlaylists()
        val token = SessionToken(app, ComponentName(app, PlaybackService::class.java))
        val future = MediaController.Builder(app, token).buildAsync()
        future.addListener({
            val c = future.get()
            controller = c
            c.addListener(listener)
            currentId = c.currentMediaItem?.mediaId?.toLongOrNull()
            isPlaying = c.isPlaying
            shuffle = c.shuffleModeEnabled
            repeatMode = c.repeatMode
        }, ContextCompat.getMainExecutor(app))
    }

    // ---------- library (MP3s in Downloads only) ----------
    fun loadSongs() {
        viewModelScope.launch {
            val list = withContext(Dispatchers.IO) { queryDownloads() }
            songs = list
            scanned = true
        }
    }

    private fun queryDownloads(): List<Song> {
        val out = mutableListOf<Song>()
        val base = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val proj = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.DISPLAY_NAME
        )
        val sel = "${MediaStore.Audio.Media.RELATIVE_PATH} LIKE ? AND ${MediaStore.Audio.Media.DISPLAY_NAME} LIKE ?"
        val args = arrayOf("Download/%", "%.mp3")
        getApplication<Application>().contentResolver.query(base, proj, sel, args, null)?.use { c ->
            val iId = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val iTitle = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val iArtist = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val iDur = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            val iName = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
            while (c.moveToNext()) {
                val id = c.getLong(iId)
                val name = c.getString(iName).orEmpty().removeSuffix(".mp3").removeSuffix(".MP3")
                val title = c.getString(iTitle)?.takeIf { it.isNotBlank() } ?: name
                val artist = c.getString(iArtist)?.takeIf { it.isNotBlank() && it != "<unknown>" } ?: "Unknown artist"
                out += Song(id, title, artist, c.getLong(iDur), ContentUris.withAppendedId(base, id))
            }
        }
        return out.sortedBy { it.title.lowercase() }
    }

    // ---------- playback ----------
    fun playSongs(list: List<Song>, index: Int, shuffleOn: Boolean? = null) {
        val c = controller ?: return
        if (list.isEmpty()) return
        shuffleOn?.let { c.shuffleModeEnabled = it }
        c.setMediaItems(list.map { it.toItem() }, index.coerceIn(0, list.lastIndex), 0L)
        c.prepare()
        c.play()
    }

    fun togglePlay() { controller?.let { if (it.isPlaying) it.pause() else it.play() } }
    fun next() { controller?.seekToNext() }
    fun previous() { controller?.seekToPrevious() }
    fun toggleShuffle() { controller?.let { it.shuffleModeEnabled = !it.shuffleModeEnabled } }
    fun cycleRepeat() {
        controller?.let {
            it.repeatMode = when (it.repeatMode) {
                Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                Player.REPEAT_MODE_ONE -> Player.REPEAT_MODE_OFF
                else -> Player.REPEAT_MODE_ALL
            }
        }
    }
    fun seekTo(ms: Long) { controller?.seekTo(ms) }
    fun position(): Long = controller?.currentPosition ?: 0L
    fun duration(): Long = controller?.duration?.takeIf { it > 0 } ?: 0L

    // ---------- in-app toast ----------
    private fun showToast(title: String, artist: String) {
        toastTitle = title
        toastArtist = if (artist == "Unknown artist") "" else artist
        toastVisible = true
        toastJob?.cancel()
        toastJob = viewModelScope.launch {
            delay(3500)
            toastVisible = false
        }
    }

    // ---------- playlists ----------
    private fun loadPlaylists() {
        val raw = prefs.getString("playlists", null) ?: return
        runCatching {
            val arr = JSONArray(raw)
            playlists = (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                val ids = o.getJSONArray("ids")
                Playlist(o.getString("name"), (0 until ids.length()).map { ids.getLong(it) })
            }
        }
    }

    private fun savePlaylists() {
        val arr = JSONArray()
        playlists.forEach { p ->
            arr.put(JSONObject().put("name", p.name).put("ids", JSONArray(p.ids)))
        }
        prefs.edit().putString("playlists", arr.toString()).apply()
    }

    fun createPlaylist(name: String): Boolean {
        val n = name.trim()
        if (n.isEmpty() || playlists.any { it.name.equals(n, true) }) return false
        playlists = playlists + Playlist(n, emptyList())
        savePlaylists()
        return true
    }

    fun deletePlaylist(name: String) {
        playlists = playlists.filterNot { it.name == name }
        savePlaylists()
    }

    fun addToPlaylist(name: String, songId: Long) {
        playlists = playlists.map {
            if (it.name == name && songId !in it.ids) it.copy(ids = it.ids + songId) else it
        }
        savePlaylists()
    }

    fun removeFromPlaylist(name: String, songId: Long) {
        playlists = playlists.map {
            if (it.name == name) it.copy(ids = it.ids - songId) else it
        }
        savePlaylists()
    }

    override fun onCleared() {
        controller?.removeListener(listener)
        controller?.release()
        super.onCleared()
    }
}
