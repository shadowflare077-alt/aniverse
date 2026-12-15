package com.aniverse.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.rememberNavController
import com.aniverse.app.data.Repo
import com.aniverse.app.ui.nav.AniVerseNavHost
import com.aniverse.app.ui.theme.AniVerseTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val session by Repo.session.state.collectAsStateWithLifecycle()
            val ready by Repo.session.ready.collectAsStateWithLifecycle()

            AniVerseTheme(darkTheme = session.darkTheme) {
                Surface(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    if (!ready) {
                        // Reading the saved session from disk; show the app background.
                        Box(
                            Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.background)
                        )
                    } else {
                        val nav = rememberNavController()
                        AniVerseNavHost(nav = nav, session = session)
                    }
                }
            }
        }
    }
}
