package com.thangkieu.purrlook.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.UUID

/**
 * Purr Widgets' hidden folder in your Google Drive (appDataFolder). The permission covers only this
 * folder: Purr Widgets can't see any other file in the Drive.
 */
class Drive(private val token: String, private val base: String = "https://www.googleapis.com") : Vault {

    override suspend fun list(): List<VaultFile> {
        val out = mutableListOf<VaultFile>()
        var page: String? = null
        do {
            val next = page?.let { "&pageToken=" + URLEncoder.encode(it, "UTF-8") }.orEmpty()
            val body = call("GET", "/drive/v3/files?spaces=appDataFolder&pageSize=1000&fields=nextPageToken,files(id,name,createdTime)$next") {
                it.inputStream.use { s -> s.readBytes().decodeToString() }
            }
            val o = Json.parseToJsonElement(body).jsonObject
            o["files"]?.jsonArray?.forEach { f ->
                val file = f.jsonObject
                out += VaultFile(
                    file.getValue("id").jsonPrimitive.content,
                    file.getValue("name").jsonPrimitive.content,
                    file["createdTime"]?.jsonPrimitive?.content.orEmpty(),
                )
            }
            page = o["nextPageToken"]?.jsonPrimitive?.content
        } while (page != null)
        return out
    }

    /** Whose Drive this is. The permission for the hidden folder is enough to ask. */
    suspend fun account(): Account {
        val body = call("GET", "/drive/v3/about?fields=user(displayName,emailAddress)") {
            it.inputStream.use { s -> s.readBytes().decodeToString() }
        }
        val user = Json.parseToJsonElement(body).jsonObject["user"]?.jsonObject
        fun field(name: String) = user?.get(name)?.jsonPrimitive?.contentOrNull.orEmpty()
        return Account(field("displayName"), field("emailAddress"))
    }

    override suspend fun get(id: String): ByteArray =
        call("GET", "/drive/v3/files/$id?alt=media") { it.inputStream.use { s -> s.readBytes() } }

    /** Google takes up to 5 MB in one go with its name. Anything bigger, such as a cover video, asks for a place first. */
    override suspend fun put(name: String, type: String, bytes: ByteArray) {
        val about = buildJsonObject {
            put("name", name)
            put("parents", buildJsonArray { add(kotlinx.serialization.json.JsonPrimitive("appDataFolder")) })
        }
        if (bytes.size > SMALL) return putBig(about.toString().encodeToByteArray(), type, bytes)
        val edge = "purrlook-" + UUID.randomUUID()
        val head = ("--$edge\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n$about\r\n" +
            "--$edge\r\nContent-Type: $type\r\n\r\n").encodeToByteArray()
        val tail = "\r\n--$edge--\r\n".encodeToByteArray()
        call("POST", "/upload/drive/v3/files?uploadType=multipart&fields=id", { c ->
            c.doOutput = true
            c.setRequestProperty("Content-Type", "multipart/related; boundary=$edge")
            c.setFixedLengthStreamingMode(head.size + bytes.size + tail.size)
            c.outputStream.use { it.write(head); it.write(bytes); it.write(tail) }
        }) { }
    }

    private suspend fun putBig(about: ByteArray, type: String, bytes: ByteArray) {
        val place = call("POST", "/upload/drive/v3/files?uploadType=resumable&fields=id", { c ->
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            c.setRequestProperty("X-Upload-Content-Type", type)
            c.setRequestProperty("X-Upload-Content-Length", bytes.size.toString())
            c.setFixedLengthStreamingMode(about.size)
            c.outputStream.use { it.write(about) }
        }) { it.getHeaderField("Location") } ?: throw IOException("Google Drive gave no place to upload to")
        call("PUT", place, { c ->
            c.doOutput = true
            c.setRequestProperty("Content-Type", type)
            c.setFixedLengthStreamingMode(bytes.size)
            c.outputStream.use { it.write(bytes) }
        }) { }
    }

    override suspend fun delete(id: String) {
        try {
            call("DELETE", "/drive/v3/files/$id") { }
        } catch (e: HttpException) {
            // Already gone, perhaps from a delete that was cut off.
            if (e.code != 404) throw e
        }
    }

    private suspend fun <T> call(
        method: String,
        path: String,
        send: (HttpURLConnection) -> Unit = {},
        read: (HttpURLConnection) -> T,
    ): T = withContext(Dispatchers.IO) {
        val conn = URL(if (path.startsWith("/")) base + path else path).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = method
            conn.connectTimeout = 15_000
            conn.readTimeout = 60_000
            conn.setRequestProperty("Authorization", "Bearer $token")
            send(conn)
            val code = conn.responseCode
            if (code !in 200..299) throw HttpException(code, "HTTP $code")
            read(conn)
        } finally {
            conn.disconnect()
        }
    }

    private companion object {
        const val SMALL = 5 * 1024 * 1024
    }
}
