package com.aniverse.app.player

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.aniverse.app.data.Repo
import com.aniverse.app.data.model.PlaybackInfo
import kotlinx.coroutines.launch

class PlayerViewModel(initialEpisodeId: Int) : ViewModel() {

    var info by mutableStateOf<PlaybackInfo?>(null); private set
    var loading by mutableStateOf(true); private set
    var error by mutableStateOf<String?>(null); private set

    private var currentEpisodeId: Int = initialEpisodeId

    init { load(initialEpisodeId) }

    fun load(episodeId: Int) {
        currentEpisodeId = episodeId
        loading = true
        error = null
        viewModelScope.launch {
            Repo.play(episodeId)
                .onSuccess { info = it }
                .onFailure { error = it.message ?: "This episode is not available" }
            loading = false
        }
    }

    /** Saved on the app scope, so it still completes after this screen closes. */
    fun saveProgress(positionMs: Long, durationMs: Long) {
        Repo.saveProgressAsync(currentEpisodeId, positionMs, durationMs)
    }

    fun retry() = load(currentEpisodeId)

    fun hasNext(): Boolean = info?.nextEpisode != null

    fun playNext() {
        info?.nextEpisode?.let { load(it.id) }
    }

    companion object {
        fun factory(episodeId: Int) = viewModelFactory {
            initializer { PlayerViewModel(episodeId) }
        }
    }
}
