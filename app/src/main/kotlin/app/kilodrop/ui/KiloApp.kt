// SPDX-FileCopyrightText: 2026 appstead
// SPDX-License-Identifier: AGPL-3.0-or-later

package app.kilodrop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.kilodrop.domain.AppState
import app.kilodrop.domain.ProgressCalculator
import app.kilodrop.domain.Setup
import app.kilodrop.domain.WeightEntry
import java.time.LocalDate

enum class Screen { PROGRESS, DIARY, INSIGHTS, BODY, DATA, DAYS, BACKUP }

interface KiloActions {
    fun saveSetup(setup: Setup, todayWeight: WeightEntry?)
    fun saveEntry(entry: WeightEntry)
    /** A changed start, if any, together with the days typed in. */
    fun saveHistory(setup: Setup?, entries: List<WeightEntry>)
    fun deleteEntry(date: LocalDate)
}

/** "Today" that stays correct when the app is resumed on another day. */
@Composable
fun rememberToday(): LocalDate {
    var today by rememberSaveable { mutableStateOf(LocalDate.now().toEpochDay()) }
    LifecycleResumeEffect(Unit) {
        today = LocalDate.now().toEpochDay()
        onPauseOrDispose { }
    }
    return LocalDate.ofEpochDay(today)
}

@Composable
fun KiloApp(
    state: AppState?,
    today: LocalDate,
    actions: KiloActions,
    screen: Screen,
    onScreen: (Screen) -> Unit,
    backup: @Composable (onBack: () -> Unit) -> Unit,
    settings: @Composable (onBackup: () -> Unit) -> Unit,
) {
    var editingDay by rememberSaveable { mutableStateOf<Long?>(null) }

    Box(Modifier.fillMaxSize().background(colors.background).safeDrawingPadding()) {
        if (state == null) return@Box
        val setup = state.setup
        if (setup == null) {
            if (screen == Screen.BACKUP) {
                backup { onScreen(Screen.PROGRESS) }
                return@Box
            }
            SetupScreen(
                initial = null, currentWeightKg = null, entries = state.entries, today = today, onClose = null,
                onRestore = { onScreen(Screen.BACKUP) },
                onSave = { new, weight, fillDays ->
                    // A start in the past needs today's weigh-in as the second point of the chart.
                    val entry = weight?.takeIf { new.goal.startDate < today && state.entries.none { it.date == today } }
                    actions.saveSetup(new, entry?.let { WeightEntry(today, it) })
                    onScreen(if (fillDays) Screen.DAYS else Screen.PROGRESS)
                },
            )
            return@Box
        }
        val currentKg = remember(setup.goal, state.entries) { ProgressCalculator.series(setup.goal, state.entries).last().weightKg }
        when (screen) {
            Screen.PROGRESS, Screen.DIARY, Screen.INSIGHTS -> Column(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f)) {
                    val edit: (LocalDate) -> Unit = { editingDay = it.toEpochDay() }
                    val home = { onScreen(Screen.PROGRESS) }
                    when (screen) {
                        Screen.DIARY -> DiaryScreen(setup.goal, state.entries, today, onEdit = edit, onBack = home)
                        Screen.INSIGHTS -> InsightsScreen(setup.goal, state.entries, onBack = home)
                        else -> ProgressScreen(
                            setup, state.entries, today,
                            onEdit = edit,
                            onBody = { onScreen(Screen.BODY) },
                            onDays = { onScreen(Screen.DAYS) },
                        )
                    }
                }
                BottomBar(screen, onScreen, onAdd = { editingDay = today.toEpochDay() })
            }

            Screen.BODY -> BodyScreen(
                setup, currentKg, today,
                onBack = { onScreen(Screen.PROGRESS) },
                onEditProfile = { onScreen(Screen.DATA) },
                onShowCategoryOnWidget = { show ->
                    actions.saveSetup(setup.copy(profile = setup.profile.copy(showBmiCategoryOnWidget = show)), null)
                },
            )

            Screen.BACKUP -> backup { onScreen(Screen.DATA) }

            Screen.DATA -> SetupScreen(
                initial = setup, currentWeightKg = currentKg, entries = state.entries, today = today,
                settings = { settings { onScreen(Screen.BACKUP) } },
                onClose = { onScreen(Screen.PROGRESS) },
                onSave = { new, _, fillDays ->
                    actions.saveSetup(new, null)
                    onScreen(if (fillDays) Screen.DAYS else Screen.PROGRESS)
                },
            )

            Screen.DAYS -> DaysScreen(
                setup.goal, state.entries, today,
                onSave = { goal, days ->
                    actions.saveHistory(goal?.let { setup.copy(goal = it) }, days)
                    onScreen(Screen.PROGRESS)
                },
                onBack = { onScreen(Screen.PROGRESS) },
            )
        }
        editingDay?.let { day ->
            EntrySheet(
                setup.goal, state.entries, LocalDate.ofEpochDay(day), today,
                onSave = { actions.saveEntry(it); editingDay = null },
                onDelete = { actions.deleteEntry(it); editingDay = null },
                onDismiss = { editingDay = null },
            )
        }
    }
}
