package com.aniverse.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import com.aniverse.app.ui.components.EmptyState
import com.aniverse.app.ui.components.ErrorState
import com.aniverse.app.ui.components.FullScreenLoading
import com.aniverse.app.ui.components.PosterCard
import com.aniverse.app.ui.nav.AniBottomBar
import com.aniverse.app.ui.viewmodel.ExploreViewModel

@Composable
fun ExploreScreen(nav: NavHostController, vm: ExploreViewModel = viewModel()) {
    Scaffold(
        bottomBar = { AniBottomBar(nav) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .padding(horizontal = 12.dp),
        ) {
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = vm.query,
                onValueChange = vm::onQueryChange,
                placeholder = { Text("Search anime and movies") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (vm.query.isNotEmpty()) {
                        IconButton(onClick = { vm.onQueryChange("") }) {
                            Icon(Icons.Filled.Clear, contentDescription = "Clear")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                modifier = Modifier.fillMaxWidth(),
            )

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 8.dp)) {
                item {
                    FilterChip(
                        selected = vm.genre == null,
                        onClick = { vm.selectGenre(null) },
                        label = { Text("All", fontSize = 12.sp) },
                    )
                }
                items(vm.genres) { genre ->
                    FilterChip(
                        selected = vm.genre == genre.name,
                        onClick = { vm.selectGenre(if (vm.genre == genre.name) null else genre.name) },
                        label = { Text(genre.name, fontSize = 12.sp) },
                    )
                }
            }

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 8.dp)) {
                item { FilterChip(vm.sort == "popular", { vm.selectSort("popular") }, label = { Text("Popular", fontSize = 12.sp) }) }
                item { FilterChip(vm.sort == "latest", { vm.selectSort("latest") }, label = { Text("Latest", fontSize = 12.sp) }) }
                item { FilterChip(vm.sort == "rating", { vm.selectSort("rating") }, label = { Text("Top rated", fontSize = 12.sp) }) }
                item { FilterChip(vm.type == "ANIME", { vm.selectType(if (vm.type == "ANIME") null else "ANIME") }, label = { Text("Anime", fontSize = 12.sp) }) }
                item { FilterChip(vm.type == "MOVIE", { vm.selectType(if (vm.type == "MOVIE") null else "MOVIE") }, label = { Text("Movies", fontSize = 12.sp) }) }
            }

            Box(modifier = Modifier.weight(1f)) {
                when {
                    vm.loading && vm.results.isEmpty() -> FullScreenLoading("Searching...")
                    vm.error != null -> ErrorState(vm.error!!) { vm.search() }
                    vm.results.isEmpty() -> EmptyState("No results", "Try another title, genre or year.")
                    else -> LazyVerticalGrid(
                        columns = GridCells.Adaptive(110.dp),
                        contentPadding = PaddingValues(top = 4.dp, bottom = 24.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        items(vm.results, key = { it.id }) { title ->
                            PosterCard(title, onClick = { nav.navigate("details/${title.id}") }, width = 112)
                        }
                    }
                }
                if (vm.loading && vm.results.isNotEmpty()) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.TopCenter),
                    )
                }
            }
        }
    }
}
