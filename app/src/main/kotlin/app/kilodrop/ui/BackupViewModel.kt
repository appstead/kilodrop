// SPDX-FileCopyrightText: 2026 appstead
// SPDX-License-Identifier: AGPL-3.0-or-later

package app.kilodrop.ui

import android.app.Application
import android.content.Intent
import android.content.IntentSender
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.kilodrop.R
import app.kilodrop.repository
import app.kilodrop.sync.BackupCodec
import app.kilodrop.sync.BackupFormatException
import app.kilodrop.sync.DriveAuth
import app.kilodrop.sync.DriveSync
import app.kilodrop.sync.SyncOutcome
import app.kilodrop.sync.SyncSettings
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class BackupViewModel(application: Application) : AndroidViewModel(application) {
    private val context get() = getApplication<Application>()
    private val settings = SyncSettings(application)

    val status = settings.status.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), settings.current)

    private val _busy = MutableStateFlow(false)
    val busy = _busy.asStateFlow()

    /** String resource describing the result of the last action. */
    private val _message = MutableStateFlow<Int?>(null)
    val message = _message.asStateFlow()

    private val consent = Channel<IntentSender>(Channel.BUFFERED)

    /** Google consent screens the UI has to show. */
    val consentRequests = consent.receiveAsFlow()

    /** Turns sync on, or runs it again: both need a token and possibly the user's consent. */
    fun syncWithDrive() = work {
        val result = DriveAuth.authorize(context)
        val pending = result.pendingIntent
        if (result.hasResolution() && pending != null) {
            consent.send(pending.intentSender)
        } else {
            finishSync(result)
        }
    }

    fun onConsent(data: Intent?) = work { finishSync(DriveAuth.resultFrom(context, data)) }

    fun onConsentCancelled() {
        _message.value = R.string.sync_cancelled
    }

    fun disconnect() {
        settings.setEnabled(false)
        DriveSync.cancel(context)
        _message.value = null
    }

    fun export(uri: Uri) = work {
        val snapshot = context.repository.snapshot()
        withContext(Dispatchers.IO) {
            val text = BackupCodec.encode(snapshot)
            // "wt" truncates, otherwise a shorter backup would keep the tail of the old file.
            checkNotNull(context.contentResolver.openOutputStream(uri, "wt")).use { it.write(text.toByteArray()) }
        }
        _message.value = R.string.export_done
    }

    fun restore(uri: Uri) = work {
        val backup = withContext(Dispatchers.IO) {
            val bytes = checkNotNull(context.contentResolver.openInputStream(uri)).use { it.readBytes() }
            BackupCodec.decode(bytes.decodeToString())
        }
        context.repository.merge(backup)
        DriveSync.requestSync(context)
        _message.value = R.string.restore_done
    }

    private suspend fun finishSync(result: AuthorizationResult) {
        val token = result.accessToken
        if (token == null) {
            _message.value = R.string.sync_needs_login
            return
        }
        val outcome = DriveSync.run(context, token)
        if (outcome == SyncOutcome.DONE) {
            if (!settings.current.enabled) settings.setEnabled(true)
            DriveSync.schedulePeriodic(context)
        }
        _message.value = when (outcome) {
            SyncOutcome.DONE -> R.string.sync_done
            SyncOutcome.NEEDS_LOGIN -> R.string.sync_needs_login
            SyncOutcome.OFFLINE -> R.string.sync_offline
            SyncOutcome.BAD_BACKUP -> R.string.backup_unreadable
            SyncOutcome.FAILED -> R.string.sync_failed
        }
    }

    private fun work(block: suspend () -> Unit) {
        if (_busy.value) return
        _busy.value = true
        _message.value = null
        viewModelScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                _message.value = when (e.statusCode) {
                    CommonStatusCodes.DEVELOPER_ERROR -> R.string.sync_not_configured
                    CommonStatusCodes.NETWORK_ERROR -> R.string.sync_offline
                    CommonStatusCodes.CANCELED -> R.string.sync_cancelled
                    else -> R.string.sync_failed
                }
            } catch (e: BackupFormatException) {
                _message.value = R.string.backup_unreadable
            } catch (e: Exception) {
                _message.value = R.string.action_failed
            } finally {
                _busy.value = false
            }
        }
    }
}
