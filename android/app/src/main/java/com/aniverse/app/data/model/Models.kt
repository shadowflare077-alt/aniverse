package com.aniverse.app.data.model

/* ------------------------------- auth & user ------------------------------ */
data class User(
    val id: Int = 0,
    val email: String = "",
    val name: String? = null,
    val role: String = "USER",
    val avatar: String? = null,
)

data class AuthResponse(val token: String = "", val user: User = User())

data class Profile(
    val id: Int = 0,
    val name: String = "",
    val avatar: String? = null,
    val isKids: Boolean = false,
    val isDefault: Boolean = false,
)

data class UserStats(val watchlistCount: Int = 0, val watchedCount: Int = 0)

data class MeResponse(
    val user: User = User(),
    val profiles: List<Profile> = emptyList(),
    val activeProfileId: Int = 0,
    val stats: UserStats = UserStats(),
)

data class ForgotResponse(val message: String = "", val resetToken: String? = null)

data class MessageResponse(val message: String = "", val error: String? = null)

/* --------------------------------- premium -------------------------------- */
data class PremiumOrder(
    val id: Int = 0,
    val plan: String = "",
    val amountInr: Int = 0,
    val reference: String = "",
    val status: String = "PENDING",
    val utr: String? = null,
    val createdAt: String? = null,
    val premiumUntil: String? = null,
)

data class PremiumStatus(
    val supporter: Boolean = false,
    val premiumUntil: String? = null,
    val pendingOrder: PremiumOrder? = null,
)

data class StartPremiumRequest(val plan: String)

data class ClaimPremiumRequest(val utr: String, val reference: String? = null)

data class PlanInfo(val id: String = "", val name: String = "", val amountInr: Int = 0, val days: Int = 0)

data class PremiumConfig(
    val upiId: String = "",
    val upiName: String = "",
    val email: String = "",
    val plans: List<PlanInfo> = emptyList(),
)

/* --------------------------------- catalog -------------------------------- */
data class Genre(val id: Int = 0, val name: String = "")

data class Progress(
    val episodeId: Int = 0,
    val episodeName: String? = null,
    val episodeNumber: Int = 0,
    val thumbnailUrl: String? = null,
    val positionSec: Double = 0.0,
    val durationSec: Double = 0.0,
    val percent: Int = 0,
    val updatedAt: String? = null,
)

data class Subtitle(val lang: String = "en", val label: String? = null, val url: String = "")

data class AudioTrack(val lang: String = "ja", val label: String? = null)

data class Episode(
    val id: Int = 0,
    val titleId: Int = 0,
    val seasonId: Int? = null,
    val seasonNumber: Int? = null,
    val number: Int = 1,
    val name: String = "",
    val description: String? = null,
    val thumbnailUrl: String? = null,
    val durationSec: Int = 0,
    val videoUrl: String? = null,
    val hlsUrl: String? = null,
    val subtitles: List<Subtitle> = emptyList(),
    val audios: List<AudioTrack> = emptyList(),
    val views: Int = 0,
    val published: Boolean = true,
)

data class Season(
    val id: Int = 0,
    val number: Int = 1,
    val name: String? = null,
    val episodes: List<Episode> = emptyList(),
)

data class Title(
    val id: Int = 0,
    val type: String = "ANIME",
    val title: String = "",
    val description: String? = null,
    val posterUrl: String? = null,
    val bannerUrl: String? = null,
    val year: Int? = null,
    val language: String? = null,
    val rating: Double = 0.0,
    val ageRating: String? = null,
    val status: String? = null,
    val featured: Boolean = false,
    val views: Int = 0,
    val genres: List<String> = emptyList(),
    val episodeCount: Int = 0,
    val progress: Progress? = null,
    val seasons: List<Season> = emptyList(),
    val episodes: List<Episode> = emptyList(),
    val similar: List<Title> = emptyList(),
    val ratingCount: Int = 0,
    val userRating: Double? = null,
)

data class HomeFeed(
    val featured: List<Title> = emptyList(),
    val trending: List<Title> = emptyList(),
    val recentlyAdded: List<Title> = emptyList(),
    val popularMovies: List<Title> = emptyList(),
    val anime: List<Title> = emptyList(),
    val genres: List<Genre> = emptyList(),
    val continueWatching: List<Title> = emptyList(),
    val recommended: List<Title> = emptyList(),
)

data class BrowsePage(
    val total: Int = 0,
    val page: Int = 1,
    val pageSize: Int = 20,
    val items: List<Title> = emptyList(),
)

/* --------------------------------- playback -------------------------------- */
data class NextEpisode(val id: Int = 0, val name: String? = null, val number: Int = 0)

data class PlaybackInfo(
    val titleId: Int = 0,
    val titleName: String = "",
    val episodeId: Int = 0,
    val episodeName: String? = null,
    val episodeNumber: Int = 0,
    val seasonNumber: Int? = null,
    val videoUrl: String? = null,
    val hlsUrl: String? = null,
    val durationSec: Int = 0,
    val subtitles: List<Subtitle> = emptyList(),
    val audios: List<AudioTrack> = emptyList(),
    val resumeAtSec: Double = 0.0,
    val nextEpisode: NextEpisode? = null,
    val autoplay: Boolean = true,
)

data class NotificationItem(
    val id: Int = 0,
    val title: String = "",
    val body: String? = null,
    val read: Int = 0,
    val createdAt: String? = null,
)

/* -------------------------------- request DTOs ----------------------------- */
data class RegisterRequest(val email: String, val password: String, val name: String)
data class LoginRequest(val email: String, val password: String)
data class ForgotRequest(val email: String)
data class ResetRequest(val token: String, val password: String)
data class ChangePasswordRequest(val currentPassword: String, val newPassword: String)
data class DeleteAccountRequest(val password: String)
data class TitleIdRequest(val titleId: Int)
data class ProgressRequest(val episodeId: Int, val positionSec: Double, val durationSec: Double)
data class RatingRequest(val titleId: Int, val score: Int)
data class ReportRequest(val titleId: Int, val reason: String)
data class CreateProfileRequest(val name: String, val isKids: Boolean = false)
data class SupportRequest(val name: String = "", val email: String = "", val subject: String = "Brijanime support", val message: String)
