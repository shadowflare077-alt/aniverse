package com.aniverse.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import com.aniverse.app.ui.components.EmptyState
import com.aniverse.app.ui.components.ErrorState
import com.aniverse.app.ui.components.FullScreenLoading
import com.aniverse.app.ui.components.PosterCard
import com.aniverse.app.ui.nav.AniBottomBar
import com.aniverse.app.ui.viewmodel.LibraryViewModel

@Composable
fun WatchlistScreen(nav: NavHostController, vm: LibraryViewModel = viewModel()) {
    Scaffold(
        bottomBar = { AniBottomBar(nav) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .padding(horizontal = 16.dp),
        ) {
            Spacer(Modifier.height(12.dp))
            Text("My list", style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(12.dp))
            when {
                vm.loading -> FullScreenLoading()
                vm.error != null -> ErrorState(vm.error!!) { vm.load() }
                vm.items.isEmpty() -> EmptyState("Your list is empty", "Open a title and tap Watchlist to save it here.")
                else -> LazyVerticalGrid(
                    columns = GridCells.Adaptive(110.dp),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    items(vm.items, key = { it.id }) { title ->
                        PosterCard(
                            title = title,
                            onClick = { nav.navigate("details/${title.id}") },
                            width = 112,
                        )
                    }
                }
            }
        }
    }
}
