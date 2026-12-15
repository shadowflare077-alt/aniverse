package com.aniverse.app.ui.viewmodel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aniverse.app.data.Repo
import com.aniverse.app.data.model.Genre
import com.aniverse.app.data.model.Title
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class ExploreViewModel : ViewModel() {

    var query by mutableStateOf(""); private set
    var genre by mutableStateOf<String?>(null); private set
    var year by mutableStateOf<Int?>(null); private set
    var sort by mutableStateOf("popular"); private set
    var type by mutableStateOf<String?>(null); private set

    var results by mutableStateOf<List<Title>>(emptyList()); private set
    var genres by mutableStateOf<List<Genre>>(emptyList()); private set
    var loading by mutableStateOf(true); private set
    var error by mutableStateOf<String?>(null); private set

    private var job: Job? = null

    init {
        viewModelScope.launch { Repo.genres().onSuccess { genres = it } }
        search()
    }

    fun onQueryChange(value: String) {
        query = value
        job?.cancel()
        job = viewModelScope.launch {
            delay(300)
            fetch()
        }
    }

    fun selectGenre(value: String?) { genre = value; search() }
    fun selectYear(value: Int?) { year = value; search() }
    fun selectSort(value: String) { sort = value; search() }
    fun selectType(value: String?) { type = value; search() }

    fun search() {
        job?.cancel()
        job = viewModelScope.launch { fetch() }
    }

    private suspend fun fetch() {
        loading = true
        error = null
        Repo.browse(
            query = query.takeIf { it.isNotBlank() },
            genre = genre,
            year = year,
            sort = sort,
            type = type,
        ).onSuccess { results = it.items }
            .onFailure { error = it.message ?: "Search failed" }
        loading = false
    }
}
