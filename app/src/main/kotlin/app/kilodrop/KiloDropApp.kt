// SPDX-FileCopyrightText: 2026 appstead
// SPDX-License-Identifier: AGPL-3.0-or-later

package app.kilodrop

import android.app.Application
import android.content.Context
import androidx.glance.appwidget.updateAll
import app.kilodrop.data.KiloDatabase
import app.kilodrop.data.WeightRepository
import app.kilodrop.sync.DriveSync
import app.kilodrop.widget.KiloDropWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class KiloDropApp : Application() {
    /** For writes that must finish even if the screen that started them is already gone. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val repository: WeightRepository by lazy {
        WeightRepository(
            KiloDatabase.create(this).dao(),
            onDataChanged = { KiloDropWidget().updateAll(this) },
            onLocalEdit = { DriveSync.requestSync(this) },
        )
    }
}

val Context.repository: WeightRepository
    get() = (applicationContext as KiloDropApp).repository
