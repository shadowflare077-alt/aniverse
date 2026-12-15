package com.aniverse.app.player

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.aniverse.app.ui.theme.AniVerseTheme

class PlayerActivity : ComponentActivity() {

    companion object {
        const val EXTRA_EPISODE_ID = "episodeId"
    }

    private val viewModel: PlayerViewModel by viewModels {
        PlayerViewModel.factory(intent.getIntExtra(EXTRA_EPISODE_ID, 0))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AniVerseTheme(darkTheme = true) {
                PlayerScreen(vm = viewModel, onBack = { finish() })
            }
        }
    }
}
