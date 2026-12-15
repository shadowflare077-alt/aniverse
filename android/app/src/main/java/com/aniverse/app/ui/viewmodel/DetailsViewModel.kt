package com.aniverse.app.ui.viewmodel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aniverse.app.data.Repo
import com.aniverse.app.data.model.Title
import kotlinx.coroutines.launch

class DetailsViewModel(savedStateHandle: SavedStateHandle) : ViewModel() {

    private val titleId: Int = savedStateHandle.get<Int>("id") ?: 0

    var title by mutableStateOf<Title?>(null); private set
    var loading by mutableStateOf(true); private set
    var error by mutableStateOf<String?>(null); private set
    var inWatchlist by mutableStateOf(false); private set
    var message by mutableStateOf<String?>(null); private set
    var myRating by mutableStateOf<Int?>(null); private set

    /** Episode this user stopped at, if any. "Watch now" resumes it. */
    var continueEpisodeId by mutableStateOf<Int?>(null); private set

    init {
        load()
        refreshWatchlist()
        loadResumePoint()
    }

    private fun loadResumePoint() {
        viewModelScope.launch {
            Repo.history().onSuccess { list ->
                continueEpisodeId = list.firstOrNull { it.id == titleId }?.progress?.episodeId
            }
        }
    }

    fun load() {
        loading = true
        error = null
        viewModelScope.launch {
            Repo.title(titleId)
                .onSuccess { title = it }
                .onFailure { error = it.message ?: "Could not load this title" }
            loading = false
        }
    }

    private fun refreshWatchlist() {
        viewModelScope.launch {
            Repo.watchlist().onSuccess { list -> inWatchlist = list.any { it.id == titleId } }
        }
    }

    fun toggleWatchlist() {
        viewModelScope.launch {
            if (inWatchlist) {
                Repo.removeFromWatchlist(titleId).onSuccess {
                    inWatchlist = false
                    message = "Removed from watchlist"
                }
            } else {
                Repo.addToWatchlist(titleId).onSuccess {
                    inWatchlist = true
                    message = "Added to watchlist"
                }
            }
        }
    }

    fun rate(score: Int) {
        viewModelScope.launch {
            Repo.rate(titleId, score).onSuccess {
                myRating = score
                message = "Thanks for rating!"
            }.onFailure { message = it.message }
        }
    }

    fun report(reason: String) {
        viewModelScope.launch {
            Repo.report(titleId, reason).onSuccess { message = it.message }.onFailure { message = it.message }
        }
    }

    fun clearMessage() { message = null }
}
