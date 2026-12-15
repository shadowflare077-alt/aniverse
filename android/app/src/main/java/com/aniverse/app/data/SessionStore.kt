package com.aniverse.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "aniverse_session")

data class SessionState(
    val token: String? = null,
    val profileId: Int = 0,
    val darkTheme: Boolean = true,
    val serverUrl: String = com.aniverse.app.BuildConfig.API_BASE_URL,
    /** True only when the server says the paid period is running. Ads are hidden while it is true. */
    val isSupporter: Boolean = false,
) {
    val isLoggedIn: Boolean get() = !token.isNullOrBlank()
}

/**
 * Stores the login token, active profile, theme and server URL.
 * Reading and writing happen off the main thread so the UI never blocks.
 */
class SessionStore(private val context: Context) {

    private object Keys {
        val TOKEN = stringPreferencesKey("token")
        val PROFILE_ID = intPreferencesKey("profile_id")
        val DARK_THEME = booleanPreferencesKey("dark_theme")
        val SERVER_URL = stringPreferencesKey("server_url")
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow(SessionState())
    val state: StateFlow<SessionState> = _state.asStateFlow()

    /** False until the saved session has been read from disk. */
    private val _ready = MutableStateFlow(false)
    val ready: StateFlow<Boolean> = _ready.asStateFlow()

    init {
        scope.launch {
            val prefs = runCatching { context.dataStore.data.first() }.getOrNull()
            val loaded = SessionState(
                token = prefs?.get(Keys.TOKEN),
                profileId = prefs?.get(Keys.PROFILE_ID) ?: 0,
                darkTheme = prefs?.get(Keys.DARK_THEME) ?: true,
                serverUrl = prefs?.get(Keys.SERVER_URL) ?: com.aniverse.app.BuildConfig.API_BASE_URL,
                // Premium is never restored from the device. Repo.refreshSupporter() asks the server.
                isSupporter = false,
            )
            _state.value = loaded
            Repo.applyLoaded(loaded)
            _ready.value = true
        }
    }

    /** Update memory immediately, persist in the background. */
    fun save(state: SessionState) {
        _state.value = state
        Repo.token = state.token
        Repo.profileId = state.profileId
        scope.launch {
            runCatching {
                context.dataStore.edit { prefs ->
                    if (state.token == null) prefs.remove(Keys.TOKEN) else prefs[Keys.TOKEN] = state.token
                    prefs[Keys.PROFILE_ID] = state.profileId
                    prefs[Keys.DARK_THEME] = state.darkTheme
                    prefs[Keys.SERVER_URL] = state.serverUrl
                }
            }
        }
    }

    fun login(token: String, profileId: Int) =
        save(state.value.copy(token = token, profileId = profileId))

    fun setProfile(profileId: Int) = save(state.value.copy(profileId = profileId))

    fun setDarkTheme(dark: Boolean) = save(state.value.copy(darkTheme = dark))

    fun setServerUrl(url: String) = save(state.value.copy(serverUrl = url))

    fun setSupporter(value: Boolean) = save(state.value.copy(isSupporter = value))

    fun logout() = save(state.value.copy(token = null, profileId = 0, isSupporter = false))
}
