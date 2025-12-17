package com.example.gramofonapp.data.audio

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.example.gramofonapp.data.repository.AudioRepository
import com.example.gramofonapp.ui.artists.ArtistsAdapter
import com.example.gramofonapp.ui.songs.SongsAdapter

open class AudioViewModel(
    application: Application,
    audioRepository: AudioRepository
): AndroidViewModel(application) {
    var songs: MutableList<AudioFile> = audioRepository.getAudioFiles(application.applicationContext)
    var songsAdapter: SongsAdapter = SongsAdapter(songs)
    var artistsAdapter: ArtistsAdapter = ArtistsAdapter(getArtists())

    fun getArtists(): List<String> {
        return songs
            .map { it.artist.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .sorted()
    }
}
