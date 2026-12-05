package com.example.ui.about

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.updates.UpdateChecker
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class AboutUiState(
    val updateInfo: com.example.updates.UpdateInfo? = null,
    val isChecking: Boolean = false
)

class AboutViewModel(application: Application) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(AboutUiState())
    val uiState: StateFlow<AboutUiState> = _uiState.asStateFlow()

    fun checkForUpdate() {
        viewModelScope.launch {
            _uiState.update { it.copy(isChecking = true) }
            val info = UpdateChecker.checkForUpdate(application)
            _uiState.update { it.copy(isChecking = false, updateInfo = info) }
        }
    }
}
