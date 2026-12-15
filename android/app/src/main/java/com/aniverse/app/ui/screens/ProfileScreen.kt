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
import androidx.compose.material.icons.filled.ExitToApp
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import com.aniverse.app.data.model.Title
import com.aniverse.app.player.PlayerActivity
import com.aniverse.app.ui.components.ContinueWatchingCard
import com.aniverse.app.ui.components.EmptyState
import com.aniverse.app.ui.components.FullScreenLoading
import com.aniverse.app.ui.nav.AniBottomBar
import com.aniverse.app.ui.theme.AniMuted
import com.aniverse.app.ui.theme.AniOrange
import com.aniverse.app.ui.theme.AniPurple
import com.aniverse.app.ui.viewmodel.ProfileViewModel
import com.aniverse.app.util.initials

@Composable
fun ProfileScreen(nav: NavHostController, vm: ProfileViewModel = viewModel()) {
    val me = vm.me
    var showAddProfile by remember { mutableStateOf(false) }
    val context = LocalContext.current

    Scaffold(
        bottomBar = { AniBottomBar(nav) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        if (me == null && vm.loading) {
            Box(Modifier.padding(padding)) { FullScreenLoading() }
        } else {
            LazyColumn(
                modifier = Modifier
                    .padding(padding)
                    .fillMaxSize(),
                contentPadding = PaddingValues(bottom = 24.dp),
            ) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(84.dp)
                                .clip(CircleShape)
                                .background(Brush.linearGradient(listOf(AniOrange, AniPurple))),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                initials(me?.user?.name ?: me?.user?.email),
                                style = MaterialTheme.typography.headlineMedium,
                                color = androidx.compose.ui.graphics.Color(0xFF0A0A12),
                                fontWeight = FontWeight.Black,
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        Text(
                            me?.user?.name ?: "Brijanime user",
                            style = MaterialTheme.typography.titleLarge,
                        )
                        Text(me?.user?.email.orEmpty(), color = AniMuted, style = MaterialTheme.typography.bodySmall)
                        Spacer(Modifier.height(16.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                            StatBlock("Watchlist", me?.stats?.watchlistCount ?: 0)
                            StatBlock("Watched", me?.stats?.watchedCount ?: 0)
                            StatBlock("Profiles", me?.profiles?.size ?: 0)
                        }
                    }
                }

                item {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Profiles", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                            TextButton(onClick = { showAddProfile = true }) {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Add")
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            me?.profiles?.forEach { profile ->
                                FilterChip(
                                    selected = me.activeProfileId == profile.id,
                                    onClick = {
                                        vm.selectProfile(profile.id)
                                        vm.load()
                                    },
                                    label = { Text(profile.name + if (profile.isKids) " (kids)" else "") },
                                )
                            }
                        }
                    }
                }

                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { nav.navigate("support") }
                            .padding(horizontal = 20.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Filled.Star, contentDescription = null, tint = AniOrange)
                        Spacer(Modifier.width(12.dp))
                        Text("Brijanime Premium", modifier = Modifier.weight(1f))
                        Text("Remove ads", color = AniMuted, fontSize = 12.sp)
                    }
                }

                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { nav.navigate("settings") }
                            .padding(horizontal = 20.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Filled.Settings, contentDescription = null)
                        Spacer(Modifier.width(12.dp))
                        Text("Account settings", modifier = Modifier.weight(1f))
                        Text(">", color = AniMuted)
                    }
                }

                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { nav.navigate("watchlist") }
                            .padding(horizontal = 20.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Filled.Favorite, contentDescription = null)
                        Spacer(Modifier.width(12.dp))
                        Text("My watchlist", modifier = Modifier.weight(1f))
                        Text(">", color = AniMuted)
                    }
                }

                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                vm.logout()
                                nav.navigate("login") { popUpTo(0) { inclusive = true } }
                            }
                            .padding(horizontal = 20.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Filled.ExitToApp, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                        Spacer(Modifier.width(12.dp))
                        Text("Log out", color = MaterialTheme.colorScheme.error, modifier = Modifier.weight(1f))
                    }
                }

                item {
                    Text(
                        "Watch history",
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp),
                    )
                }

                if (vm.history.isEmpty()) {
                    item { EmptyState("Nothing watched yet", "Your history will appear here after you start a video.") }
                } else {
                    item {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            items(vm.history, key = { "h-${it.id}" }) { title: Title ->
                                ContinueWatchingCard(title) {
                                    val episodeId = title.progress?.episodeId
                                    if (episodeId != null) {
                                        context.startActivity(
                                            Intent(context, PlayerActivity::class.java)
                                                .putExtra(PlayerActivity.EXTRA_EPISODE_ID, episodeId)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddProfile) {
        var name by remember { mutableStateOf("") }
        var kids by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { showAddProfile = false },
            title = { Text("New profile") },
            text = {
                Column {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Profile name") },
                        singleLine = true,
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = kids, onCheckedChange = { kids = it })
                        Text("Kids profile")
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        vm.addProfile(name.trim(), kids)
                        showAddProfile = false
                    },
                    enabled = name.isNotBlank(),
                ) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showAddProfile = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun StatBlock(label: String, value: Int) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value.toString(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(label, color = AniMuted, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
    }
}
