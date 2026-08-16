package com.drparnassus.babybabble

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.drparnassus.babybabble.ui.BabyBabbleRoot
import com.drparnassus.babybabble.ui.BabyBabbleTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val app = application as BabyBabbleApp
        setContent {
            BabyBabbleTheme {
                val viewModel: MainViewModel = viewModel(
                    factory = MainViewModel.factory(app, app.repository),
                )
                BabyBabbleRoot(viewModel)
            }
        }
    }
}
