package com.aniverse.app.ui.screens

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import coil.compose.AsyncImage
import com.aniverse.app.data.model.Episode
import com.aniverse.app.data.model.Title
import com.aniverse.app.player.PlayerActivity
import com.aniverse.app.ui.components.ErrorState
import com.aniverse.app.ui.components.FullScreenLoading
import com.aniverse.app.ui.components.PosterCard
import com.aniverse.app.ui.theme.AniMuted
import com.aniverse.app.ui.theme.AniOrange
import com.aniverse.app.ui.viewmodel.DetailsViewModel
import com.aniverse.app.util.formatDuration
import com.aniverse.app.util.mediaUrl
import kotlinx.coroutines.delay

@Composable
fun DetailsScreen(
    nav: NavHostController,
    onBack: () -> Unit,
    vm: DetailsViewModel = viewModel(),
) {
    val context = LocalContext.current
    val title = vm.title
    var showRating by remember { mutableStateOf(false) }
    var showReport by remember { mutableStateOf(false) }

    LaunchedEffect(vm.message) {
        if (vm.message != null) {
            delay(2500)
            vm.clearMessage()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        when {
            title == null && vm.loading -> FullScreenLoading()
            title == null -> ErrorState(vm.error ?: "Title not found") { vm.load() }
            else -> {
                val episodes: List<Episode> = title.seasons.flatMap { it.episodes } + title.episodes
                val resumeId = vm.continueEpisodeId?.takeIf { id -> episodes.any { it.id == id } }
                val startEpisode = episodes.firstOrNull { it.id == resumeId } ?: episodes.firstOrNull()
                // Edge to edge: the last row must sit above the system bars.
                LazyColumn(modifier = Modifier.fillMaxSize().navigationBarsPadding()) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(320.dp),
                        ) {
                            AsyncImage(
                                model = mediaUrl(title.bannerUrl ?: title.posterUrl),
                                contentDescription = title.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(
                                            0f to Color.Black.copy(alpha = 0.5f),
                                            0.5f to Color.Transparent,
                                            1f to MaterialTheme.colorScheme.background,
                                        )
                                    )
                            )
                            IconButton(
                                onClick = onBack,
                                modifier = Modifier
                                    .padding(12.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.45f)),
                            ) {
                                Icon(Icons.Filled.ArrowBack, contentDescription = "Back")
                            }
                        }
                    }

                    item {
                        Column(Modifier.padding(horizontal = 16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    title.title,
                                    style = MaterialTheme.typography.headlineMedium,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    "★ %.1f".format(title.rating),
                                    color = AniOrange,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                listOfNotNull(
                                    title.year?.toString(),
                                    title.type.lowercase().replaceFirstChar { it.uppercase() },
                                    title.language,
                                    title.ageRating,
                                    if (title.episodeCount > 0) "${title.episodeCount} episodes" else null,
                                ).joinToString(" · "),
                                color = AniMuted,
                                style = MaterialTheme.typography.bodySmall,
                            )
                            Spacer(Modifier.height(12.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = {
                                        val episodeId = startEpisode?.id
                                        if (episodeId != null) {
                                            context.startActivity(
                                                Intent(context, PlayerActivity::class.java)
                                                    .putExtra(PlayerActivity.EXTRA_EPISODE_ID, episodeId)
                                            )
                                        }
                                    },
                                    enabled = startEpisode != null,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        when {
                                            resumeId != null -> "Resume"
                                            title.type == "MOVIE" -> "Watch movie"
                                            else -> "Watch now"
                                        }
                                    )
                                }
                                OutlinedButton(
                                    onClick = vm::toggleWatchlist,
                                    shape = RoundedCornerShape(10.dp),
                                ) {
                                    Icon(
                                        if (vm.inWatchlist) Icons.Filled.Check else Icons.Filled.Add,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (vm.inWatchlist) "In list" else "Watchlist")
                                }
                            }
                            Spacer(Modifier.height(16.dp))
                            Text(
                                title.description.orEmpty(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                            )
                            Spacer(Modifier.height(12.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(title.genres) { genre ->
                                    SuggestionChip(onClick = {}, label = { Text(genre, fontSize = 11.sp) })
                                }
                                item {
                                    SuggestionChip(
                                        onClick = { showRating = true },
                                        label = { Text("Rate this", fontSize = 11.sp) },
                                        icon = { Icon(Icons.Filled.Star, contentDescription = null, modifier = Modifier.size(14.dp)) },
                                    )
                                }
                                item {
                                    SuggestionChip(
                                        onClick = { showReport = true },
                                        label = { Text("Report", fontSize = 11.sp) },
                                    )
                                }
                            }
                            Spacer(Modifier.height(20.dp))
                        }
                    }

                    if (title.seasons.isNotEmpty()) {
                        items(title.seasons) { season ->
                            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                                Text(
                                    season.name ?: "Season ${season.number}",
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                Spacer(Modifier.height(6.dp))
                                season.episodes.forEach { episode ->
                                    EpisodeRow(episode) {
                                        context.startActivity(
                                            Intent(context, PlayerActivity::class.java)
                                                .putExtra(PlayerActivity.EXTRA_EPISODE_ID, episode.id)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (title.episodes.isNotEmpty()) {
                        item {
                            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                                Text("Episodes", style = MaterialTheme.typography.titleMedium)
                                title.episodes.forEach { episode ->
                                    EpisodeRow(episode) {
                                        context.startActivity(
                                            Intent(context, PlayerActivity::class.java)
                                                .putExtra(PlayerActivity.EXTRA_EPISODE_ID, episode.id)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (title.similar.isNotEmpty()) {
                        item {
                            Column(Modifier.padding(vertical = 16.dp)) {
                                Text(
                                    "More like this",
                                    style = MaterialTheme.typography.titleLarge,
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                )
                                Spacer(Modifier.height(8.dp))
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    items(title.similar, key = { it.id }) { similar ->
                                        PosterCard(similar, onClick = { nav.navigate("details/${similar.id}") })
                                    }
                                }
                            }
                        }
                    }

                    item { Spacer(Modifier.height(40.dp)) }
                }
            }
        }

        vm.message?.let { message ->
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(20.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            ) {
                Text(message, style = MaterialTheme.typography.bodySmall)
            }
        }
    }

    if (showRating) {
        AlertDialog(
            onDismissRequest = { showRating = false },
            title = { Text("Rate this title") },
            text = {
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    (1..5).forEach { star ->
                        IconButton(onClick = {
                            vm.rate(star * 2)
                            showRating = false
                        }) {
                            Icon(
                                Icons.Filled.Star,
                                contentDescription = "$star stars",
                                tint = if ((vm.myRating ?: 0) >= star * 2) AniOrange else AniMuted,
                                modifier = Modifier.size(28.dp),
                            )
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showRating = false }) { Text("Cancel") } },
        )
    }

    if (showReport) {
        var reason by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showReport = false },
            title = { Text("Report content") },
            text = {
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    placeholder = { Text("What is wrong? (for example: broken video)") },
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.report(reason)
                    showReport = false
                }, enabled = reason.isNotBlank()) { Text("Send") }
            },
            dismissButton = { TextButton(onClick = { showReport = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun EpisodeRow(episode: Episode, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(112.dp)
                .height(64.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            AsyncImage(
                model = mediaUrl(episode.thumbnailUrl),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.5f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                "E${episode.number} · ${episode.name}",
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                formatDuration(episode.durationSec) + if (episode.hlsUrl != null) " · HLS" else "",
                color = AniMuted,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}
