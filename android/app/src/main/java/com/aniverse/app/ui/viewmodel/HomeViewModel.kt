package com.aniverse.app.ui.viewmodel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aniverse.app.data.Repo
import com.aniverse.app.data.model.HomeFeed
import com.aniverse.app.data.model.NotificationItem
import kotlinx.coroutines.launch

class HomeViewModel : ViewModel() {

    var feed by mutableStateOf<HomeFeed?>(null); private set
    var loading by mutableStateOf(true); private set
    var error by mutableStateOf<String?>(null); private set
    var notifications by mutableStateOf<List<NotificationItem>>(emptyList()); private set

    init { load() }

    fun load() {
        loading = true
        error = null
        viewModelScope.launch {
            Repo.home()
                .onSuccess { feed = it }
                .onFailure { error = it.message ?: "Could not load the catalog" }
            Repo.notifications().onSuccess { notifications = it }
            loading = false
        }
    }

    fun markNotificationsRead() {
        viewModelScope.launch {
            Repo.markNotificationsRead()
            notifications = notifications.map { it.copy(read = 1) }
        }
    }

    val unreadCount: Int get() = notifications.count { it.read == 0 }
}
