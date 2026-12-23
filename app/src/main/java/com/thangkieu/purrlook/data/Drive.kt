package com.thangkieu.purrlook.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.UUID

/**
 * Purrlook's hidden folder in your Google Drive (appDataFolder). The permission covers only this
 * folder: Purrlook can't see any other file in the Drive.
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

    override suspend fun text(id: String): String =
        call("GET", "/drive/v3/files/$id?alt=media") { it.inputStream.use { s -> s.readBytes().decodeToString() } }

    override suspend fun download(id: String, to: File) {
        call("GET", "/drive/v3/files/$id?alt=media") { c ->
            c.inputStream.use { from -> to.outputStream().use { from.copyTo(it) } }
        }
    }

    override suspend fun put(name: String, type: String, bytes: ByteArray) {
        val about = buildJsonObject {
            put("name", name)
            put("parents", buildJsonArray { add(kotlinx.serialization.json.JsonPrimitive("appDataFolder")) })
        }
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

    override suspend fun delete(id: String) {
        call("DELETE", "/drive/v3/files/$id") { }
    }

    private suspend fun <T> call(
        method: String,
        path: String,
        send: (HttpURLConnection) -> Unit = {},
        read: (HttpURLConnection) -> T,
    ): T = withContext(Dispatchers.IO) {
        val conn = URL(base + path).openConnection() as HttpURLConnection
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
}
