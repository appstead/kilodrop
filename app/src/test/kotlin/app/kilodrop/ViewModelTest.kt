// SPDX-FileCopyrightText: 2026 appstead
// SPDX-License-Identifier: AGPL-3.0-or-later

package app.kilodrop

import android.app.Application
import android.os.Looper
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import app.kilodrop.domain.WeightEntry
import app.kilodrop.ui.KiloViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class ViewModelTest {
    @Test
    fun `a weigh-in is saved even if the quick entry window closes at once`() {
        val app: Application = ApplicationProvider.getApplicationContext()
        val store = ViewModelStore()
        val model = ViewModelProvider(store, ViewModelProvider.AndroidViewModelFactory.getInstance(app))[KiloViewModel::class.java]

        model.saveEntry(WeightEntry(Sample.today, 84.6))
        store.clear()

        var saved = emptyList<WeightEntry>()
        val deadline = System.currentTimeMillis() + 10_000
        while (saved.isEmpty() && System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            saved = runBlocking { app.repository.state.first().entries }
            Thread.sleep(20)
        }
        assertEquals(listOf(84.6), saved.map { it.weightKg })
    }
}
