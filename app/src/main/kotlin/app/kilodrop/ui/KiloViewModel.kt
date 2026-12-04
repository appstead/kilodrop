// SPDX-FileCopyrightText: 2026 appstead
// SPDX-License-Identifier: AGPL-3.0-or-later

package app.kilodrop.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.kilodrop.KiloDropApp
import app.kilodrop.domain.AppState
import app.kilodrop.domain.Setup
import app.kilodrop.domain.WeightEntry
import app.kilodrop.repository
import java.time.LocalDate
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class KiloViewModel(application: Application) : AndroidViewModel(application), KiloActions {
    private val repository = application.repository
    private val writes = (application as KiloDropApp).scope

    /** Null until the first read from the database. */
    val state: StateFlow<AppState?> =
        repository.state.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    override fun saveSetup(setup: Setup, todayWeight: WeightEntry?) {
        writes.launch { repository.save(setup, listOfNotNull(todayWeight)) }
    }

    override fun saveEntry(entry: WeightEntry) {
        writes.launch { repository.saveEntry(entry) }
    }

    override fun saveHistory(setup: Setup?, entries: List<WeightEntry>) {
        writes.launch { repository.save(setup, entries) }
    }

    override fun deleteEntry(date: LocalDate) {
        writes.launch { repository.deleteEntry(date) }
    }
}
