// SPDX-FileCopyrightText: 2026 appstead
// SPDX-License-Identifier: AGPL-3.0-or-later

package app.kilodrop.sync

import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.ClearTokenRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.tasks.await

/**
 * Google authorization for the app data folder only. The Android OAuth client is matched by
 * package name and signing certificate, so no client id or secret lives in the code.
 */
object DriveAuth {
    private const val SCOPE = "https://www.googleapis.com/auth/drive.appdata"

    /** Succeeds silently once the user has agreed; otherwise the result carries a consent screen. */
    suspend fun authorize(context: Context): AuthorizationResult {
        val request = AuthorizationRequest.builder().setRequestedScopes(listOf(Scope(SCOPE))).build()
        return Identity.getAuthorizationClient(context).authorize(request).await()
    }

    fun resultFrom(context: Context, data: Intent?): AuthorizationResult =
        Identity.getAuthorizationClient(context).getAuthorizationResultFromIntent(data)

    /** Drops a cached token that Drive rejected. */
    suspend fun forget(context: Context, token: String) {
        Identity.getAuthorizationClient(context).clearToken(ClearTokenRequest.builder().setToken(token).build()).await()
    }
}
