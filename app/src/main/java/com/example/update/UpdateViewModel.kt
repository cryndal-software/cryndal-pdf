/*
 * Copyright (c) 2026 Cryndal Software
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */

package com.example.update

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class UpdateUiState(
    val result: UpdateCheckResult = UpdateCheckResult.Idle,
    val bannerDismissed: Boolean = false,
    val lastCheckedAtMillis: Long? = null
)

class UpdateViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(UpdateUiState())
    val uiState: StateFlow<UpdateUiState> = _uiState.asStateFlow()

    private var hasRunStartupCheck = false

    fun runStartupBackgroundCheck() {
        if (hasRunStartupCheck) return
        hasRunStartupCheck = true
        checkForUpdates(isManual = false)
    }

    fun checkForUpdates(isManual: Boolean = true) {
        if (_uiState.value.result is UpdateCheckResult.Checking) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    result = UpdateCheckResult.Checking,
                    bannerDismissed = if (isManual) false else it.bannerDismissed
                )
            }
            val result = GitHubUpdateChecker.checkForUpdates()
            _uiState.update {
                it.copy(
                    result = result,
                    lastCheckedAtMillis = System.currentTimeMillis()
                )
            }
        }
    }

    fun dismissUpdateBanner() {
        _uiState.update { it.copy(bannerDismissed = true) }
    }
}
