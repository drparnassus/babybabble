package com.drparnassus.babybabble

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.drparnassus.babybabble.data.BabyBabbleRepository
import com.drparnassus.babybabble.data.Child
import com.drparnassus.babybabble.data.Session
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HomeState(
    val child: Child,
    val sessions: List<Session>,
)

sealed interface AppUiState {
    data object Loading : AppUiState
    data object FirstLaunch : AppUiState
    data class Home(val home: HomeState) : AppUiState
}

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(
    private val repository: BabyBabbleRepository,
) : ViewModel() {

    val uiState: StateFlow<AppUiState> = repository.observeChildren()
        .flatMapLatest { children ->
            val child = children.firstOrNull()
            if (child == null) {
                flowOf(AppUiState.FirstLaunch)
            } else {
                repository.observeSessions(child.id).map { sessions ->
                    AppUiState.Home(HomeState(child, sessions))
                }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = AppUiState.Loading,
        )

    fun createChild(displayName: String, birthDateEpochDay: Long?) {
        val name = displayName.trim()
        if (name.isEmpty()) return
        viewModelScope.launch {
            repository.createChild(name, birthDateEpochDay)
        }
    }

    companion object {
        fun factory(repository: BabyBabbleRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return MainViewModel(repository) as T
                }
            }
    }
}
