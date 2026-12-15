package com.aniverse.app.ui.viewmodel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aniverse.app.data.Repo
import com.aniverse.app.data.model.MeResponse
import com.aniverse.app.data.model.Title
import kotlinx.coroutines.launch

class ProfileViewModel : ViewModel() {

    var me by mutableStateOf<MeResponse?>(null); private set
    var history by mutableStateOf<List<Title>>(emptyList()); private set
    var loading by mutableStateOf(true); private set
    var error by mutableStateOf<String?>(null); private set

    init { load() }

    fun load() {
        loading = true
        viewModelScope.launch {
            Repo.me().onSuccess { me = it }.onFailure { error = it.message }
            Repo.history().onSuccess { history = it }
            loading = false
        }
    }

    fun selectProfile(id: Int) {
        Repo.onProfileSelected(id)
        load()
    }

    fun addProfile(name: String, isKids: Boolean) {
        viewModelScope.launch {
            Repo.createProfile(name, isKids).onSuccess { load() }.onFailure { error = it.message }
        }
    }

    fun logout() = Repo.logout()
}

class LibraryViewModel : ViewModel() {

    var items by mutableStateOf<List<Title>>(emptyList()); private set
    var loading by mutableStateOf(true); private set
    var error by mutableStateOf<String?>(null); private set

    init { load() }

    fun load() {
        loading = true
        viewModelScope.launch {
            Repo.watchlist()
                .onSuccess { items = it }
                .onFailure { error = it.message }
            loading = false
        }
    }

    fun remove(titleId: Int) {
        viewModelScope.launch {
            Repo.removeFromWatchlist(titleId).onSuccess { items = items.filterNot { it.id == titleId } }
        }
    }
}

class SettingsViewModel : ViewModel() {

    var message by mutableStateOf<String?>(null); private set
    var error by mutableStateOf<String?>(null); private set
    var busy by mutableStateOf(false); private set
    var accountDeleted by mutableStateOf(false); private set

    fun setDarkTheme(dark: Boolean) = Repo.session.setDarkTheme(dark)

    fun setServerUrl(url: String) {
        if (!url.startsWith("http")) {
            error = "Server URL must start with http:// or https://"
            return
        }
        Repo.setServerUrl(url.trim())
        message = "Server URL saved"
    }

    fun changePassword(current: String, new: String) {
        if (new.length < 8) { error = "New password must be at least 8 characters"; return }
        busy = true
        error = null
        viewModelScope.launch {
            Repo.changePassword(current, new)
                .onSuccess { message = it.message }
                .onFailure { error = it.message }
            busy = false
        }
    }

    fun deleteAccount(password: String) {
        if (password.isBlank()) { error = "Enter your password to delete the account"; return }
        busy = true
        error = null
        message = null
        viewModelScope.launch {
            Repo.deleteAccount(password)
                .onSuccess {
                    Repo.logout()
                    accountDeleted = true
                }
                .onFailure { error = it.message }
            busy = false
        }
    }
}
