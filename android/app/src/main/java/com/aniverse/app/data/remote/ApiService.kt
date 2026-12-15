package com.aniverse.app.data.remote

import com.aniverse.app.data.model.*
import retrofit2.http.*

interface ApiService {

    /* auth */
    @POST("api/auth/register")
    suspend fun register(@Body body: RegisterRequest): AuthResponse

    @POST("api/auth/login")
    suspend fun login(@Body body: LoginRequest): AuthResponse

    @POST("api/auth/forgot-password")
    suspend fun forgotPassword(@Body body: ForgotRequest): ForgotResponse

    @POST("api/auth/reset-password")
    suspend fun resetPassword(@Body body: ResetRequest): MessageResponse

    @POST("api/auth/change-password")
    suspend fun changePassword(@Body body: ChangePasswordRequest): MessageResponse

    @HTTP(method = "DELETE", path = "api/auth/account", hasBody = true)
    suspend fun deleteAccount(@Body body: DeleteAccountRequest): MessageResponse

    @GET("api/auth/me")
    suspend fun me(): MeResponse

    @GET("api/auth/profiles")
    suspend fun profiles(): List<Profile>

    @POST("api/auth/profiles")
    suspend fun createProfile(@Body body: CreateProfileRequest): Profile

    /* premium */
    @GET("api/premium/config")
    suspend fun premiumConfig(): PremiumConfig

    @GET("api/premium/status")
    suspend fun premiumStatus(): PremiumStatus

    @POST("api/premium/start")
    suspend fun startPremium(@Body body: StartPremiumRequest): PremiumOrder

    @POST("api/premium/claim")
    suspend fun claimPremium(@Body body: ClaimPremiumRequest): MessageResponse

    /* support */
    @POST("api/support")
    suspend fun sendSupport(@Body body: SupportRequest): MessageResponse

    /* catalog */
    @GET("api/catalog/home")
    suspend fun home(): HomeFeed

    @GET("api/catalog/titles")
    suspend fun browse(
        @Query("q") query: String? = null,
        @Query("genre") genre: String? = null,
        @Query("language") language: String? = null,
        @Query("year") year: Int? = null,
        @Query("type") type: String? = null,
        @Query("sort") sort: String = "popular",
        @Query("page") page: Int = 1,
        @Query("limit") limit: Int = 24,
    ): BrowsePage

    @GET("api/catalog/titles/{id}")
    suspend fun title(@Path("id") id: Int): Title

    @GET("api/catalog/genres")
    suspend fun genres(): List<Genre>

    /* library */
    @GET("api/library/watchlist")
    suspend fun watchlist(): List<Title>

    @POST("api/library/watchlist")
    suspend fun addToWatchlist(@Body body: TitleIdRequest): MessageResponse

    @DELETE("api/library/watchlist/{titleId}")
    suspend fun removeFromWatchlist(@Path("titleId") titleId: Int): MessageResponse

    @GET("api/library/history")
    suspend fun history(): List<Title>

    @POST("api/library/progress")
    suspend fun saveProgress(@Body body: ProgressRequest): MessageResponse

    @GET("api/library/play/{episodeId}")
    suspend fun play(@Path("episodeId") episodeId: Int): PlaybackInfo

    @POST("api/library/ratings")
    suspend fun rate(@Body body: RatingRequest): MessageResponse

    @POST("api/library/reports")
    suspend fun report(@Body body: ReportRequest): MessageResponse

    @GET("api/library/notifications")
    suspend fun notifications(): List<NotificationItem>

    @POST("api/library/notifications/read")
    suspend fun markNotificationsRead(): MessageResponse
}
