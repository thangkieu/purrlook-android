package com.thangkieu.purrlook.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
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
 * Purr Widgets' backups in your Google Drive, in a folder you can see. The permission (drive.file) covers only what
 * Purr Widgets made itself: it can't see any other file in the Drive. Its files are found by the label on them, so
 * they still work after you rename or move the folder, and another Purr app's files are never taken for its own.
 *
 * With [hidden] it is the folder that versions up to 1.3 used instead, which Drive doesn't show. It is only read from.
 */
class Drive(private val token: String, private val hidden: Boolean = false, private val base: String = "https://www.googleapis.com") : Vault {

    override suspend fun list(): List<VaultFile> =
        search(if (hidden) "spaces=appDataFolder" else "spaces=drive&q=" + enc("$MINE and mimeType != '$FOLDER_TYPE'")).map { file ->
            VaultFile(
                file.getValue("id").jsonPrimitive.content,
                file.getValue("name").jsonPrimitive.content,
                file["createdTime"]?.jsonPrimitive?.content.orEmpty(),
                file["appProperties"]?.jsonObject.orEmpty().mapValues { it.value.jsonPrimitive.content },
            )
        }

    private suspend fun search(where: String): List<JsonObject> {
        val out = mutableListOf<JsonObject>()
        var page: String? = null
        do {
            val next = page?.let { "&pageToken=" + enc(it) }.orEmpty()
            val body = call("GET", "/drive/v3/files?$where&pageSize=1000&fields=nextPageToken,files(id,name,createdTime,appProperties)$next", read = ::text)
            val o = Json.parseToJsonElement(body).jsonObject
            o["files"]?.jsonArray?.forEach { out += it.jsonObject }
            page = o["nextPageToken"]?.jsonPrimitive?.content
        } while (page != null)
        return out
    }

    /** The folder the backups go in, once it has been found or made. */
    private var folder: String? = null

    private suspend fun folder(): String = folder ?: run {
        val found = search("spaces=drive&orderBy=createdTime&q=" + enc("$MINE and mimeType = '$FOLDER_TYPE'")).firstOrNull()
        (found?.get("id")?.jsonPrimitive?.content ?: makeFolder()).also { folder = it }
    }

    private suspend fun makeFolder(): String {
        val about = buildJsonObject {
            put("name", FOLDER)
            put("mimeType", FOLDER_TYPE)
            put("appProperties", labels(emptyMap()))
        }.toString().encodeToByteArray()
        val body = call("POST", "/drive/v3/files?fields=id", { c -> c.sendJson(about) }, ::text)
        return Json.parseToJsonElement(body).jsonObject.getValue("id").jsonPrimitive.content
    }

    private fun labels(more: Map<String, String>) = buildJsonObject {
        put("app", APP)
        more.forEach { (k, v) -> put(k, v) }
    }

    /** Whose Drive this is. The permission for its own files is enough to ask. */
    suspend fun account(): Account {
        val body = call("GET", "/drive/v3/about?fields=user(displayName,emailAddress)", read = ::text)
        val user = Json.parseToJsonElement(body).jsonObject["user"]?.jsonObject
        fun field(name: String) = user?.get(name)?.jsonPrimitive?.contentOrNull.orEmpty()
        return Account(field("displayName"), field("emailAddress"))
    }

    override suspend fun get(id: String): ByteArray =
        call("GET", "/drive/v3/files/$id?alt=media") { it.inputStream.use { s -> s.readBytes() } }

    /** Google takes up to 5 MB in one go with its name. Anything bigger, such as a cover video, asks for a place first. */
    override suspend fun put(name: String, type: String, bytes: ByteArray, labels: Map<String, String>) {
        check(!hidden) { "The old folder is only read from" }
        val parent = folder()
        val about = buildJsonObject {
            put("name", name)
            put("parents", buildJsonArray { add(JsonPrimitive(parent)) })
            put("appProperties", labels(labels))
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
            c.setRequestProperty("X-Upload-Content-Type", type)
            c.setRequestProperty("X-Upload-Content-Length", bytes.size.toString())
            c.sendJson(about)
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

    private fun HttpURLConnection.sendJson(body: ByteArray) {
        doOutput = true
        setRequestProperty("Content-Type", "application/json; charset=UTF-8")
        setFixedLengthStreamingMode(body.size)
        outputStream.use { it.write(body) }
    }

    private fun text(c: HttpURLConnection): String = c.inputStream.use { it.readBytes().decodeToString() }

    /** Google's own word for why it refused, such as "storageQuotaExceeded", or nothing. */
    private fun reason(c: HttpURLConnection): String = runCatching {
        val error = Json.parseToJsonElement(c.errorStream.use { it.readBytes().decodeToString() }).jsonObject.getValue("error").jsonObject
        error.getValue("errors").jsonArray.first().jsonObject.getValue("reason").jsonPrimitive.content
    }.getOrDefault("")

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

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
            if (code !in 200..299) throw HttpException(code, "HTTP $code", reason(conn))
            read(conn)
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        const val FOLDER = "Purr Widgets backups"
        private const val APP = "purr-widgets"
        private const val MINE = "trashed = false and appProperties has { key='app' and value='$APP' }"
        private const val FOLDER_TYPE = "application/vnd.google-apps.folder"
        private const val SMALL = 5 * 1024 * 1024
    }
}
