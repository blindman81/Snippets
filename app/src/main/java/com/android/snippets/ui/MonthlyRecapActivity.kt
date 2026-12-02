package com.android.snippets.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.android.snippets.ui.theme.configurePredictiveBackTransition
import com.android.snippets.viewmodel.SettingsViewModel
import com.android.snippets.viewmodel.SnippetsViewModel
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MonthlyRecapActivity : ComponentActivity() {
    private val viewModel: SnippetsViewModel by viewModels()
    private val settingsViewModel: SettingsViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        configurePredictiveBackTransition()

        val targetMonth = if (intent.hasExtra("month")) intent.getIntExtra("month", -1).takeIf { it != -1 } else null
        val targetYear = if (intent.hasExtra("year")) intent.getIntExtra("year", -1).takeIf { it != -1 } else null

        setContent {
            RecapActivityContent(
                viewModel = viewModel,
                settingsViewModel = settingsViewModel,
                recapKey = targetMonth to targetYear,
                triggerRecap = { viewModel.triggerMonthlyRecap(targetMonth, targetYear) },
                onBack = { onBackPressedDispatcher.onBackPressed() }
            )
        }
    }
}
