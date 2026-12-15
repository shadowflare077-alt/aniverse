package com.aniverse.app.ui.screens

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import coil.compose.AsyncImage
import com.aniverse.app.BuildConfig
import com.aniverse.app.data.model.HomeFeed
import com.aniverse.app.data.model.Title
import com.aniverse.app.player.PlayerActivity
import com.aniverse.app.ui.components.*
import com.aniverse.app.ui.nav.AniBottomBar
import com.aniverse.app.ui.theme.AniMuted
import com.aniverse.app.ui.theme.AniOrange
import com.aniverse.app.ui.theme.AniPurple
import com.aniverse.app.ui.viewmodel.HomeViewModel
import com.aniverse.app.util.mediaUrl
import kotlinx.coroutines.delay

@Composable
fun HomeScreen(nav: NavHostController, vm: HomeViewModel = viewModel()) {
    val feed = vm.feed
    var showNotifications by remember { mutableStateOf(false) }

    Scaffold(
        bottomBar = { AniBottomBar(nav) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        when {
            feed == null && vm.loading -> Box(Modifier.padding(padding)) { FullScreenLoading() }
            feed == null && vm.error != null -> Box(Modifier.padding(padding)) { ErrorState(vm.error!!) { vm.load() } }
            feed != null -> HomeContent(
                feed = feed,
                unread = vm.unreadCount,
                onNotifications = {
                    showNotifications = true
                    vm.markNotificationsRead()
                },
                onOpen = { nav.navigate("details/${it.id}") },
                modifier = Modifier.padding(padding),
            )
        }
    }

    if (showNotifications) {
        AlertDialog(
            onDismissRequest = { showNotifications = false },
            title = { Text("Notifications") },
            text = {
                if (vm.notifications.isEmpty()) {
                    Text("No notifications yet.", color = AniMuted)
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        vm.notifications.take(8).forEach { n ->
                            Column {
                                Text(n.title, fontWeight = FontWeight.SemiBold)
                                n.body?.let { Text(it, color = AniMuted, fontSize = 12.sp) }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showNotifications = false }) { Text("Close") } },
        )
    }
}

@Composable
private fun HomeContent(
    feed: HomeFeed,
    unread: Int,
    onNotifications: () -> Unit,
    onOpen: (Title) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    LazyColumn(modifier = modifier.fillMaxSize()) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 8.dp, top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    BuildConfig.APP_NAME,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Black,
                    letterSpacing = (-0.5).sp,
                )
                Spacer(Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(Brush.linearGradient(listOf(AniOrange, AniPurple)))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Text("HD", fontSize = 9.sp, fontWeight = FontWeight.Black, color = Color.White)
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onNotifications) {
                    Box {
                        Icon(Icons.Filled.Notifications, contentDescription = "Notifications")
                        if (unread > 0) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(AniOrange)
                                    .align(Alignment.TopEnd),
                            )
                        }
                    }
                }
            }
        }

        if (feed.featured.isNotEmpty()) {
            item {
                FeaturedCarousel(feed.featured, onOpen)
            }
        }

        item {
            ContinueWatchingRow(feed.continueWatching) { title ->
                val episodeId = title.progress?.episodeId
                if (episodeId != null && episodeId > 0) {
                    context.startActivity(
                        Intent(context, PlayerActivity::class.java)
                            .putExtra(PlayerActivity.EXTRA_EPISODE_ID, episodeId)
                    )
                } else {
                    onOpen(title)
                }
            }
        }

        item { SectionRow("Trending now", feed.trending, onOpen) }
        item { SectionRow("Recommended for you", feed.recommended, onOpen) }
        item { SectionRow("New releases", feed.recentlyAdded, onOpen) }
        item { SectionRow("Popular movies", feed.popularMovies, onOpen) }
        item { AdBanner(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) }
        item { SectionRow("Top anime", feed.anime, onOpen) }
        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun FeaturedCarousel(items: List<Title>, onOpen: (Title) -> Unit) {
    val pager = rememberPagerState(pageCount = { items.size })

    LaunchedEffect(items.size) {
        if (items.size > 1) {
            while (true) {
                delay(6000)
                // Do not move the banner while the user is swiping it.
                if (!pager.isScrollInProgress) {
                    pager.animateScrollToPage((pager.currentPage + 1) % items.size)
                }
            }
        }
    }

    val heroHeight = if (LocalConfiguration.current.screenHeightDp < 700) 360.dp else 430.dp

    Box {
        HorizontalPager(state = pager, modifier = Modifier
            .fillMaxWidth()
            .height(heroHeight)) { page ->
            val title = items[page]
            Box(Modifier.fillMaxSize()) {
                AsyncImage(
                    model = mediaUrl(title.bannerUrl ?: title.posterUrl),
                    contentDescription = title.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0f to Color.Transparent,
                                0.45f to Color.Black.copy(alpha = 0.35f),
                                1f to MaterialTheme.colorScheme.background,
                            )
                        ),
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(16.dp)
                        .fillMaxWidth(),
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (title.type == "MOVIE") "FEATURED MOVIE" else "FEATURED SERIES",
                            color = AniOrange,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.5.sp,
                        )
                        title.ageRating?.let {
                            Text("· $it", color = AniMuted, fontSize = 11.sp)
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        title.title,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Black,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = title.description.orEmpty(),
                        color = AniMuted,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { onOpen(title) },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp),
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Watch now", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = { onOpen(title) },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp),
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Details", maxLines = 1)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        repeat(items.size) { i ->
                            Box(
                                modifier = Modifier
                                    .size(if (i == page) 18.dp else 6.dp, 5.dp)
                                    .clip(CircleShape)
                                    .background(if (i == page) AniOrange else Color.White.copy(alpha = 0.35f)),
                            )
                        }
                    }
                }
            }
        }
    }
}
