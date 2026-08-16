package com.drparnassus.babybabble.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drparnassus.babybabble.AppUiState
import com.drparnassus.babybabble.MainViewModel

@Composable
fun BabyBabbleRoot(viewModel: MainViewModel) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    when (val state = uiState) {
        AppUiState.Loading -> {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }
        AppUiState.FirstLaunch -> {
            FirstLaunchScreen(onContinue = viewModel::createChild)
        }
        is AppUiState.Home -> {
            HomeScreen(state.home)
        }
    }
}
