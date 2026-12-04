// SPDX-FileCopyrightText: 2026 appstead
// SPDX-License-Identifier: AGPL-3.0-or-later

package app.kilodrop.sync

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** Where the shared copy of the history lives. */
interface RemoteStore {
    /** Contents of every stored backup, newest first. */
    suspend fun read(): List<String>

    /** Replaces the newest backup, or creates the first one. Call after [read]. */
    suspend fun write(content: String)
}

class DriveHttpException(val code: Int, body: String) : IOException("Drive answered $code: ${body.take(300)}")

/**
 * Minimal Google Drive v3 client for one file in the hidden app data folder. The app cannot
 * see any other file on the user's Drive.
 */
class DriveStore(
    private val accessToken: String,
    private val baseUrl: String = "https://www.googleapis.com",
) : RemoteStore {
    private var fileId: String? = null

    override suspend fun read(): List<String> = withContext(Dispatchers.IO) {
        val query = URLEncoder.encode("name = '$FILE_NAME' and trashed = false", "UTF-8")
        val listing = request("GET", "/drive/v3/files?spaces=appDataFolder&orderBy=modifiedTime%20desc&fields=files(id)&q=$query")
        val files = JSONObject(listing).getJSONArray("files")
        val ids = (0 until files.length()).map { files.getJSONObject(it).getString("id") }
        fileId = ids.firstOrNull()
        ids.map { request("GET", "/drive/v3/files/$it?alt=media") }
    }

    override suspend fun write(content: String): Unit = withContext(Dispatchers.IO) {
        val id = fileId
        if (id == null) {
            val boundary = "kilodrop-backup-boundary"
            val metadata = JSONObject()
                .put("name", FILE_NAME)
                .put("parents", org.json.JSONArray().put("appDataFolder"))
            val body = "--$boundary\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n$metadata\r\n" +
                "--$boundary\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n$content\r\n--$boundary--\r\n"
            val created = request("POST", "/upload/drive/v3/files?uploadType=multipart&fields=id", body, "multipart/related; boundary=$boundary")
            fileId = JSONObject(created).getString("id")
        } else {
            // HttpURLConnection does not reliably support PATCH; Google APIs accept the override header.
            request("POST", "/upload/drive/v3/files/$id?uploadType=media", content, "application/json; charset=UTF-8", override = "PATCH")
        }
    }

    private fun request(
        method: String,
        path: String,
        body: String? = null,
        contentType: String? = null,
        override: String? = null,
    ): String {
        val connection = URL(baseUrl + path).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = method
            connection.connectTimeout = 20_000
            connection.readTimeout = 30_000
            connection.setRequestProperty("Authorization", "Bearer $accessToken")
            override?.let { connection.setRequestProperty("X-HTTP-Method-Override", it) }
            if (body != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", contentType)
                connection.outputStream.use { it.write(body.toByteArray()) }
            }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) throw DriveHttpException(code, text)
            return text
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        const val FILE_NAME = "kilodrop-backup.json"
    }
}
