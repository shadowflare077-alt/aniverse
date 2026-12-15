package com.aniverse.app.ui.viewmodel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aniverse.app.data.Repo
import kotlinx.coroutines.launch

class AuthViewModel : ViewModel() {

    var loading by mutableStateOf(false); private set
    var error by mutableStateOf<String?>(null); private set
    var notice by mutableStateOf<String?>(null); private set
    var resetToken by mutableStateOf<String?>(null); private set
    var loggedIn by mutableStateOf(false); private set

    fun clearError() { error = null }

    fun login(email: String, password: String) {
        if (!email.contains("@")) { error = "Enter a valid email address"; return }
        if (password.length < 8) { error = "Password must be at least 8 characters"; return }
        loading = true
        error = null
        viewModelScope.launch {
            val result = Repo.login(email.trim(), password)
            if (result.isSuccess) {
                Repo.onLogin(result.getOrThrow())
                Repo.me().onSuccess { me -> Repo.onProfileSelected(me.activeProfileId) }
                loggedIn = true
            } else {
                error = result.exceptionOrNull()?.message ?: "Could not log in"
            }
            loading = false
        }
    }

    fun register(name: String, email: String, password: String) {
        if (name.isBlank()) { error = "Enter your name"; return }
        if (!email.contains("@")) { error = "Enter a valid email address"; return }
        if (password.length < 8) { error = "Password must be at least 8 characters"; return }
        loading = true
        error = null
        viewModelScope.launch {
            val result = Repo.register(email.trim(), password, name.trim())
            if (result.isSuccess) {
                Repo.onLogin(result.getOrThrow())
                Repo.me().onSuccess { me -> Repo.onProfileSelected(me.activeProfileId) }
                loggedIn = true
            } else {
                error = result.exceptionOrNull()?.message ?: "Could not create the account"
            }
            loading = false
        }
    }

    fun forgotPassword(email: String) {
        if (!email.contains("@")) { error = "Enter a valid email address"; return }
        loading = true
        error = null
        notice = null
        viewModelScope.launch {
            val result = Repo.forgotPassword(email.trim())
            result.onSuccess { res ->
                resetToken = res.resetToken
                notice = if (res.resetToken != null) {
                    "Test mode: use the code below to set a new password."
                } else {
                    "Check your email for the reset link."
                }
            }
            result.onFailure { error = it.message }
            loading = false
        }
    }

    fun resetPassword(token: String, newPassword: String) {
        if (token.isBlank()) { error = "Enter the reset code"; return }
        if (newPassword.length < 8) { error = "Password must be at least 8 characters"; return }
        loading = true
        error = null
        viewModelScope.launch {
            val result = Repo.resetPassword(token.trim(), newPassword)
            result.onSuccess {
                notice = "Password updated. Please log in."
                resetToken = null
            }
            result.onFailure { error = it.message }
            loading = false
        }
    }
}
