package com.aniverse.app.ui.nav

import androidx.compose.runtime.Composable
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.aniverse.app.data.SessionState
import com.aniverse.app.ui.screens.*

@Composable
fun AniVerseNavHost(nav: NavHostController, session: SessionState) {
    NavHost(navController = nav, startDestination = "splash") {

        composable("splash") {
            SplashScreen(loggedIn = session.isLoggedIn) { loggedIn ->
                nav.navigate(if (loggedIn) "home" else "login") {
                    popUpTo("splash") { inclusive = true }
                }
            }
        }

        composable("login") {
            LoginScreen(
                onLoggedIn = {
                    nav.navigate("home") { popUpTo("login") { inclusive = true } }
                },
                onRegister = { nav.navigate("register") },
                onForgot = { nav.navigate("forgot") },
            )
        }

        composable("register") {
            RegisterScreen(
                onRegistered = { nav.navigate("home") { popUpTo("login") { inclusive = true } } },
                onBack = { nav.popBackStack() },
            )
        }

        composable("forgot") {
            ForgotScreen(onBack = { nav.popBackStack() })
        }

        composable("home") { HomeScreen(nav) }
        composable("explore") { ExploreScreen(nav) }
        composable("watchlist") { WatchlistScreen(nav) }
        composable("profile") { ProfileScreen(nav) }
        composable("settings") { SettingsScreen(nav) }
        composable("support") { SupportScreen(nav) }

        composable(
            route = "details/{id}",
            arguments = listOf(navArgument("id") { type = NavType.IntType }),
        ) {
            DetailsScreen(nav, onBack = { nav.popBackStack() })
        }
    }
}
