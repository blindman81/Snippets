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
import com.android.snippets.viewmodel.SettingsViewModel
import com.android.snippets.viewmodel.SnippetsViewModel
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class GroupActivity : ComponentActivity() {
    private val settingsViewModel: SettingsViewModel by viewModels()
    private val snippetsViewModel: SnippetsViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        configurePredictiveBackTransition()

        val groupId = intent.getStringExtra(EXTRA_GROUP_ID) ?: "group_1"
        val previewName = intent.getStringExtra(EXTRA_GROUP_NAME)
        val previewRegion = intent.getStringExtra(EXTRA_GROUP_REGION)
        val previewIsPublic = intent.getBooleanExtra(EXTRA_GROUP_IS_PUBLIC, false)

        setContent {
            val isDarkTheme = when (settingsViewModel.themePreference) {
                ThemePreference.LIGHT -> false
                ThemePreference.DARK -> true
                ThemePreference.SYSTEM -> isSystemInDarkTheme()
            }

            SnippetsTheme(
                darkTheme = isDarkTheme
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.surfaceContainer
                ) {
                    GroupScreen(
                        groupId = groupId,
                        previewName = previewName,
                        previewRegion = previewRegion,
                        previewIsPublic = previewIsPublic,
                        snippetsViewModel = snippetsViewModel,
                        settingsViewModel = settingsViewModel
                    )
                }
            }
        }
    }

    companion object {
        const val EXTRA_GROUP_ID = "group_id"
        const val EXTRA_GROUP_NAME = "group_name"
        const val EXTRA_GROUP_REGION = "group_region"
        const val EXTRA_GROUP_IS_PUBLIC = "group_is_public"
    }
}
