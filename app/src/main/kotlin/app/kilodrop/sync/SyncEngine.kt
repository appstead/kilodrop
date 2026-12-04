// SPDX-FileCopyrightText: 2026 appstead
// SPDX-License-Identifier: AGPL-3.0-or-later

package app.kilodrop.sync

import app.kilodrop.data.WeightRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object SyncEngine {
    /**
     * Two way sync. Remote changes are merged into the database first, then the combined
     * history is uploaded. A backup that cannot be read stops the sync, so it is never
     * overwritten.
     */
    suspend fun sync(repository: WeightRepository, remote: RemoteStore): Unit = withContext(Dispatchers.Default) {
        // Years of history take a while to parse, so none of this runs on the caller's thread.
        val stored = remote.read().map(BackupCodec::decode)
        val shared = stored.fold(Snapshot.empty, Snapshot::merge)
        repository.merge(shared)
        val local = repository.snapshot()
        if (stored.isEmpty() || local != stored.first()) remote.write(BackupCodec.encode(local))
    }
}
