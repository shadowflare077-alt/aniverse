# AniVerse API reference

Base URL: `http://localhost:4000` (or your server).

All authenticated requests need:

```
Authorization: Bearer <token>
X-Profile-Id: <profileId>   (optional; defaults to the account's default profile)
```

Errors return `{ "error": "message" }` with status 400, 401, 403, 404, 409, 429 or 500.

---

## Auth

| Method | Path | Body | Notes |
| --- | --- | --- | --- |
| POST | `/api/auth/register` | `{email, password, name}` | Returns `{token, user}`. Password ≥ 8 characters. |
| POST | `/api/auth/login` | `{email, password}` | Returns `{token, user}` |
| POST | `/api/auth/logout` | — | Client discards the token |
| POST | `/api/auth/forgot-password` | `{email}` | Returns `{message, resetToken?}` (token only when `EXPOSE_RESET_TOKEN=true`) |
| POST | `/api/auth/reset-password` | `{token, password}` | Sets a new password |
| POST | `/api/auth/change-password` | `{currentPassword, newPassword}` | Auth required |
| GET | `/api/auth/me` | — | `{user, profiles, activeProfileId, stats}` |
| PATCH | `/api/auth/me` | `{name?, avatar?}` | Update profile |
| GET | `/api/auth/profiles` | — | List profiles |
| POST | `/api/auth/profiles` | `{name, isKids?}` | Max 5 profiles |
| DELETE | `/api/auth/profiles/{id}` | — | Default profile cannot be deleted |
| DELETE | `/api/auth/account` | `{password}` | Auth required. Deletes the account and all its data |

## Catalog (public)

| Method | Path | Notes |
| --- | --- | --- |
| GET | `/api/catalog/home` | Featured, trending, recently added, popular movies, anime, genres, continue watching, recommendations |
| GET | `/api/catalog/titles` | Query: `q`, `genre`, `language`, `year`, `type` (`ANIME`/`MOVIE`), `sort` (`popular`/`latest`/`rating`), `page`, `limit` |
| GET | `/api/catalog/titles/{id}` | Full detail: seasons, episodes, subtitles, similar titles |
| GET | `/api/catalog/titles/{id}` (draft) | `404` for normal users |
| GET | `/api/catalog/search/suggest?q=` | Quick search titles + genres |
| GET | `/api/catalog/genres` | All genres |
| POST | `/api/catalog/titles/{id}/view` | Increment view count |

## Library (auth required)

| Method | Path | Body / Notes |
| --- | --- | --- |
| GET | `/api/library/watchlist` | List of titles |
| POST | `/api/library/watchlist` | `{titleId}` |
| DELETE | `/api/library/watchlist/{titleId}` | — |
| GET | `/api/library/history` | Continue watching, newest first |
| DELETE | `/api/library/history` | Clear history for the active profile |
| POST | `/api/library/progress` | `{episodeId, positionSec, durationSec}` |
| GET | `/api/library/play/{episodeId}` | Playback info: `videoUrl`, `hlsUrl`, `subtitles`, `audios`, `resumeAtSec`, `nextEpisode`, `autoplay` |
| POST | `/api/library/ratings` | `{titleId, score}` (1–10) |
| POST | `/api/library/reports` | `{titleId, reason}` |
| GET | `/api/library/notifications` | Personal + broadcast notifications |
| POST | `/api/library/notifications/read` | Mark all read |

`GET /api/library/play/{episodeId}` also increments the episode and title view counters.

## Admin (role `ADMIN` required)

| Method | Path | Notes |
| --- | --- | --- |
| GET | `/api/admin/stats` | Users, titles, episodes, views, open reports, top titles |
| GET | `/api/admin/titles?q=` | All titles, drafts included |
| POST | `/api/admin/titles` | `{title, type, description, posterUrl, bannerUrl, year, language, rating, ageRating, status, featured, genreIds[]}` |
| PATCH | `/api/admin/titles/{id}` | Any field from POST |
| DELETE | `/api/admin/titles/{id}` | Cascades to seasons, episodes, history |
| POST | `/api/admin/titles/{id}/seasons` | `{number, name}` |
| DELETE | `/api/admin/seasons/{id}` | — |
| GET | `/api/admin/titles/{id}/episodes` | Raw episode rows |
| POST | `/api/admin/episodes` | `{titleId, seasonId, number, name, description, videoUrl, hlsUrl, thumbnailUrl, durationSec, subtitles[], audios[], published}` |
| PATCH | `/api/admin/episodes/{id}` | Any field |
| DELETE | `/api/admin/episodes/{id}` | — |
| GET | `/api/admin/genres` | List |
| POST | `/api/admin/genres` | `{name}` |
| DELETE | `/api/admin/genres/{id}` | — |
| POST | `/api/admin/upload?kind=video\|image` | multipart field `file`. Video → `{assetId, url}` |
| GET | `/api/admin/media` | Uploaded assets with HLS status |
| GET | `/api/admin/media/{id}` | Single asset (poll while transcoding) |
| POST | `/api/admin/media/{id}/transcode` | Starts FFmpeg HLS job, returns `202` + `hlsUrl` |
| DELETE | `/api/admin/media/{id}` | Delete file + record |
| GET | `/api/admin/users?q=` | User list |
| PATCH | `/api/admin/users/{id}/role` | `{role: "ADMIN"\|"USER"}` |
| DELETE | `/api/admin/users/{id}` | Cannot delete yourself |
| GET | `/api/admin/reports` | Content reports |
| PATCH | `/api/admin/reports/{id}` | `{status: "OPEN"\|"REVIEWED"\|"DISMISSED"}` |
| POST | `/api/admin/notifications` | `{title, body}` broadcast to all users |

## Media endpoints

| Path | Content |
| --- | --- |
| `/images/{file}` | Demo content images |
| `/media/images/{file}` | Uploaded images |
| `/media/videos/{file}` | Uploaded videos (HTTP range requests supported) |
| `/hls/{assetId}/master.m3u8` | Adaptive HLS master playlist |
| `/hls/{assetId}/{rendition}/index.m3u8` | 360p/480p/720p/1080p variants |

## Example: register, browse, play

```bash
curl -s -X POST localhost:4000/api/auth/register \
  -H 'Content-Type: application/json' \
  -d '{"email":"me@example.com","password":"StrongPass123","name":"Me"}'

curl -s localhost:4000/api/catalog/titles?genre=Action -H "Authorization: Bearer $TOKEN"
curl -s localhost:4000/api/library/play/1 -H "Authorization: Bearer $TOKEN"
```
