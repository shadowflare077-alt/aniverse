package com.aniverse.app.data

import android.content.Context
import com.aniverse.app.data.model.*
import com.aniverse.app.data.remote.ApiClient
import com.aniverse.app.data.remote.ApiService
import com.google.gson.JsonParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import retrofit2.HttpException
import java.io.IOException

/** Single application-wide container. Initialised from AniVerseApp. */
object Repo {

    lateinit var session: SessionStore
        private set

    @Volatile var token: String? = null
    @Volatile var profileId: Int = 0

    /** Outlives screens and ViewModels, so a last progress save is never lost. */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var _api: ApiService = ApiClient.create()
    val api: ApiService get() = _api

    fun init(context: Context) {
        session = SessionStore(context.applicationContext)
        _api = ApiClient.rebuild(com.aniverse.app.BuildConfig.API_BASE_URL)
    }

    /** Called once the saved session has been read from disk. */
    fun applyLoaded(loaded: SessionState) {
        token = loaded.token
        profileId = loaded.profileId
        if (loaded.serverUrl != ApiClient.baseUrl) {
            _api = ApiClient.rebuild(loaded.serverUrl)
        }
        if (token != null) appScope.launch { refreshSupporter() }
    }

    fun setServerUrl(url: String) {
        session.setServerUrl(url)
        _api = ApiClient.rebuild(url)
    }

    fun onLogin(auth: AuthResponse) {
        token = auth.token
        session.login(auth.token, 0)
        appScope.launch { refreshSupporter() }
    }

    fun onProfileSelected(id: Int) {
        session.setProfile(id)
    }

    fun logout() {
        token = null
        profileId = 0
        session.logout()
    }

    /* ------------------------------- calls ---------------------------------- */

    private fun httpError(e: Throwable): Throwable {
        return when (e) {
            is HttpException -> {
                val message = runCatching {
                    val body = e.response()?.errorBody()?.string().orEmpty()
                    JsonParser.parseString(body).asJsonObject.get("error")?.asString
                }.getOrNull()
                Exception(
                    when (e.code()) {
                        401 -> {
                            if (token != null) logout()
                            "Session expired. Please log in again."
                        }
                        403 -> "You do not have access to this content."
                        429 -> "Too many requests. Try again in a minute."
                        else -> message ?: "Server error (${e.code()})"
                    }
                )
            }
            is IOException -> Exception("Cannot reach the server. Check your connection and the server URL in Settings.")
            else -> e
        }
    }

    private suspend fun <T> call(block: suspend () -> T): Result<T> = try {
        Result.success(block())
    } catch (e: Exception) {
        Result.failure(httpError(e))
    }

    suspend fun me() = call { api.me() }
    suspend fun login(email: String, password: String) = call { api.login(LoginRequest(email, password)) }
    suspend fun register(email: String, password: String, name: String) =
        call { api.register(RegisterRequest(email, password, name)) }
    suspend fun forgotPassword(email: String) = call { api.forgotPassword(ForgotRequest(email)) }
    suspend fun resetPassword(token: String, password: String) =
        call { api.resetPassword(ResetRequest(token, password)) }
    suspend fun changePassword(current: String, new: String) =
        call { api.changePassword(ChangePasswordRequest(current, new)) }
    suspend fun deleteAccount(password: String) = call { api.deleteAccount(DeleteAccountRequest(password)) }
    suspend fun createProfile(name: String, isKids: Boolean) =
        call { api.createProfile(CreateProfileRequest(name, isKids)) }

    suspend fun home() = call { api.home() }
    suspend fun genres() = call { api.genres() }
    suspend fun title(id: Int) = call { api.title(id) }
    suspend fun browse(query: String?, genre: String?, year: Int?, sort: String, type: String? = null) =
        call { api.browse(query = query, genre = genre, year = year, sort = sort, type = type) }

    suspend fun watchlist() = call { api.watchlist() }
    suspend fun addToWatchlist(titleId: Int) = call { api.addToWatchlist(TitleIdRequest(titleId)) }
    suspend fun removeFromWatchlist(titleId: Int) = call { api.removeFromWatchlist(titleId) }
    suspend fun history() = call { api.history() }
    suspend fun play(episodeId: Int) = call { api.play(episodeId) }
    suspend fun saveProgress(episodeId: Int, position: Double, duration: Double) =
        call { api.saveProgress(ProgressRequest(episodeId, position, duration)) }

    /** Fire-and-forget save that survives the player screen closing. */
    fun saveProgressAsync(episodeId: Int, positionMs: Long, durationMs: Long) {
        if (episodeId <= 0 || durationMs <= 5_000) return
        appScope.launch { saveProgress(episodeId, positionMs / 1000.0, durationMs / 1000.0) }
    }
    suspend fun rate(titleId: Int, score: Int) = call { api.rate(RatingRequest(titleId, score)) }
    suspend fun report(titleId: Int, reason: String) = call { api.report(ReportRequest(titleId, reason)) }
    suspend fun notifications() = call { api.notifications() }
    suspend fun markNotificationsRead() = call { api.markNotificationsRead() }

    /* ------------------------------- premium -------------------------------- */

    suspend fun premiumConfig() = call { api.premiumConfig() }
    suspend fun premiumStatus() = call { api.premiumStatus() }
    suspend fun startPremium(plan: String) = call { api.startPremium(StartPremiumRequest(plan)) }
    suspend fun claimPremium(utr: String, reference: String?) =
        call { api.claimPremium(ClaimPremiumRequest(utr, reference)) }

    suspend fun sendSupport(name: String, email: String, message: String) =
        call { api.sendSupport(SupportRequest(name = name, email = email, message = message)) }

    /**
     * The server is the only source of truth for premium. The app never turns it
     * on by itself, so a local tap cannot unlock the ad-free state.
     */
    suspend fun refreshSupporter(): Result<PremiumStatus> {
        if (token == null) {
            if (session.state.value.isSupporter) session.setSupporter(false)
            return Result.failure(Exception("Log in to use premium."))
        }
        val result = premiumStatus()
        result.onSuccess { session.setSupporter(it.supporter) }
        return result
    }
}
