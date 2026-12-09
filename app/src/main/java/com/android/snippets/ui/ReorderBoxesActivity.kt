package com.android.snippets.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.android.snippets.model.ThemePreference
import com.android.snippets.ui.theme.SnippetsTheme
import com.android.snippets.ui.theme.configurePredictiveBackTransition
import com.android.snippets.viewmodel.ReorderBoxesViewModel
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class ReorderBoxesActivity : ComponentActivity() {
    private val viewModel: ReorderBoxesViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        configurePredictiveBackTransition()

        setContent {
            val isDarkTheme = when (viewModel.themePreference) {
                ThemePreference.LIGHT -> false
                ThemePreference.DARK -> true
                ThemePreference.SYSTEM -> isSystemInDarkTheme()
            }

            SnippetsTheme(darkTheme = isDarkTheme) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.surfaceContainer
                ) {
                    ReorderBoxesScreen(
                        orderedBoxes = viewModel.orderedBoxes,
                        userBoxes = viewModel.userBoxes,
                        boxIcons = viewModel.boxIcons,
                        boxNames = viewModel.boxNames,
                        isLoaded = viewModel.isLoaded,
                        onReorderFinished = { newOrder ->
                            viewModel.saveBoxOrder(newOrder)
                        },
                        onNavigateBack = { finish() }
                    )
                }
            }
        }
    }
}
