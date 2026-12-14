package com.android.snippets.ui

import android.graphics.Color as AndroidColor
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.core.view.WindowCompat
import com.android.snippets.ui.theme.SnippetsTheme
import com.android.snippets.ui.theme.configurePredictiveBackTransition
import com.android.snippets.viewmodel.ShotsViewModel
import com.android.snippets.model.ThemePreference
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class ShotActivity : ComponentActivity() {
    private val viewModel: ShotsViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        configurePredictiveBackTransition(AndroidColor.BLACK)
        window.setBackgroundDrawable(ColorDrawable(AndroidColor.BLACK))

        val photoId = intent.getStringExtra("photo_id")
        val shotIds = intent.getStringArrayListExtra("shot_ids")
        val shotIndex = intent.getIntExtra("shot_index", 0)
        val playlistKey = intent.getStringExtra("playlist_key")

        if (!shotIds.isNullOrEmpty()) {
            viewModel.openPlaylistByIds(shotIds, shotIndex)
        } else if (photoId != null) {
            viewModel.openShotForPhoto(photoId)
        } else if (viewModel.photos.isNotEmpty()) {
            viewModel.openShot(viewModel.photos, 0)
        }

        setContent {
            val isDarkTheme = when (viewModel.themePreference) {
                ThemePreference.LIGHT -> false
                ThemePreference.DARK -> true
                ThemePreference.SYSTEM -> isSystemInDarkTheme()
            }

            SideEffect {
                val insetsController = WindowCompat.getInsetsController(window, window.decorView)
                insetsController.isAppearanceLightStatusBars = false
                insetsController.isAppearanceLightNavigationBars = false
            }

            LaunchedEffect(viewModel.photos, photoId, shotIds) {
                if (!shotIds.isNullOrEmpty()) {
                    if (viewModel.activeShotsSnapshot.isEmpty()) {
                        viewModel.openPlaylistByIds(shotIds, shotIndex)
                    }
                } else if (photoId != null) {
                    viewModel.openShotForPhoto(photoId)
                } else if (viewModel.photos.isNotEmpty()) {
                    viewModel.openShot(viewModel.photos, 0)
                }
            }

            SnippetsTheme(
                darkTheme = isDarkTheme
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = Color.Black
                ) {
                    ShotScreen(
                        viewModel = viewModel,
                        playlistKey = playlistKey
                    )
                }
            }
        }
    }
}
