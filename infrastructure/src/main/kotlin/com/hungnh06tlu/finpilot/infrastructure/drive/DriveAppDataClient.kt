package com.hungnh06tlu.finpilot.infrastructure.drive

import com.hungnh06tlu.finpilot.infrastructure.auth.AuthDiagnosticLogger
import com.hungnh06tlu.finpilot.infrastructure.auth.FinPilotOAuthConstants
import com.hungnh06tlu.finpilot.infrastructure.auth.NoOpAuthDiagnosticLogger
import java.io.IOException
import java.text.ParseException
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okio.Buffer
import org.json.JSONArray
import org.json.JSONObject

data class DriveAppDataFileMetadata(
  val id: String,
  val name: String,
  val parents: List<String> = emptyList(),
  val version: Long? = null,
  val headRevisionId: String? = null,
  val md5Checksum: String? = null,
  val modifiedTimeIso: String? = null,
  val modifiedTimeEpochMillis: Long? = null,
  val mimeType: String? = null,
  val appProperties: Map<String, String> = emptyMap(),
)

data class DriveAppDataFileContent(
  val metadata: DriveAppDataFileMetadata,
  val content: String,
)

sealed interface DriveApiOutcome<out T> {
  data class Success<out T>(val data: T) : DriveApiOutcome<T>

  data class HttpError(
    val httpCode: Int,
    val errorReason: String?,
    val message: String,
  ) : DriveApiOutcome<Nothing>

  data class NetworkError(
    val message: String,
    val isTimeout: Boolean = false,
  ) : DriveApiOutcome<Nothing>

  data class ProtocolError(val message: String) : DriveApiOutcome<Nothing>
}

interface DriveAppDataClient {
  suspend fun listFiles(
    exactFileName: String,
    accessToken: String,
  ): DriveApiOutcome<List<DriveAppDataFileMetadata>>

  suspend fun getFileMetadata(
    fileId: String,
    accessToken: String,
  ): DriveApiOutcome<DriveAppDataFileMetadata>

  suspend fun downloadFileContent(
    fileId: String,
    accessToken: String,
    maxBytes: Long = DriveAppDataConstants.MAX_SPACE_JSON_BYTES,
  ): DriveApiOutcome<String>

  suspend fun createJsonFile(
    fileName: String,
    jsonContent: String,
    parents: List<String> = listOf(DriveAppDataConstants.APP_DATA_FOLDER),
    appProperties: Map<String, String> = emptyMap(),
    accessToken: String,
  ): DriveApiOutcome<DriveAppDataFileMetadata>

  suspend fun updateJsonFile(
    fileId: String,
    fileName: String,
    jsonContent: String,
    ifMatchVersionOrEtag: String? = null,
    appProperties: Map<String, String> = emptyMap(),
    accessToken: String,
  ): DriveApiOutcome<DriveAppDataFileMetadata>

  suspend fun deleteFile(
    fileId: String,
    accessToken: String,
  ): DriveApiOutcome<Unit>
}

object DriveAppDataConstants {
  const val APP_DATA_FOLDER: String = "appDataFolder"
  const val DRIVE_FILES_URL: String = "https://www.googleapis.com/drive/v3/files"
  const val DRIVE_UPLOAD_FILES_URL: String = "https://www.googleapis.com/upload/drive/v3/files"
  const val DRIVE_FILES_PATH: String = "/drive/v3/files"
  const val DRIVE_UPLOAD_FILES_PATH: String = "/upload/drive/v3/files"
  const val FILE_METADATA_FIELDS: String =
    "id,name,parents,version,headRevisionId,md5Checksum,modifiedTime,mimeType,appProperties"
  const val FILE_LIST_FIELDS: String = "nextPageToken,files($FILE_METADATA_FIELDS)"
  const val MAX_MANIFEST_JSON_BYTES: Long = 1L * 1024L * 1024L
  const val MAX_SPACE_JSON_BYTES: Long = 10L * 1024L * 1024L
  const val MAX_RESPONSE_ERROR_BYTES: Long = 64L * 1024L

  private val validFileIdRegex = Regex("^[A-Za-z0-9._-]{1,256}$")
  private val validFileNameRegex = Regex("^[A-Za-z0-9._-]{1,160}$")

  fun validateDriveFilesBaseUrl(rawUrl: String): HttpUrl =
    validateGoogleDriveEndpoint(rawUrl, "driveFilesBaseUrl", DRIVE_FILES_PATH)

  fun validateDriveUploadBaseUrl(rawUrl: String): HttpUrl =
    validateGoogleDriveEndpoint(rawUrl, "driveUploadBaseUrl", DRIVE_UPLOAD_FILES_PATH)

  fun validateAppDataParentOnly(parents: List<String>) {
    require(parents.size == 1 && parents[0] == APP_DATA_FOLDER) {
      "Drive AppDataFolder restriction violated: parents must strictly equal ['$APP_DATA_FOLDER'], was $parents."
    }
  }

  fun validateFileId(fileId: String): String {
    val trimmed = fileId.trim()
    require(trimmed.isNotBlank() && !trimmed.contains("..") && validFileIdRegex.matches(trimmed)) {
      "Invalid Drive fileId format."
    }
    return trimmed
  }

  fun validateSafeFileName(fileName: String): String {
    val trimmed = fileName.trim()
    require(trimmed.isNotBlank() && !trimmed.contains("..") && validFileNameRegex.matches(trimmed)) {
      "Invalid Drive AppData file name: '$fileName'."
    }
    return trimmed
  }

  private fun validateGoogleDriveEndpoint(
    rawUrl: String,
    label: String,
    requiredPath: String,
  ): HttpUrl {
    val trimmed = rawUrl.trim()
    require(trimmed.isNotBlank()) { "$label must not be blank." }
    val parsed =
      trimmed.toHttpUrlOrNull()
        ?: throw IllegalArgumentException("$label is not a valid HTTP/HTTPS URL.")
    require(parsed.scheme.equals("https", ignoreCase = true)) {
      "$label must use HTTPS."
    }
    require(parsed.host.equals(FinPilotOAuthConstants.GOOGLE_API_HOST, ignoreCase = true)) {
      "$label host must be ${FinPilotOAuthConstants.GOOGLE_API_HOST}."
    }
    require(parsed.port == 443) {
      "$label must use standard HTTPS port 443."
    }
    require(parsed.username.isEmpty() && parsed.password.isEmpty()) {
      "$label must not embed userinfo credentials."
    }
    require(parsed.encodedPath == requiredPath) {
      "$label path must be $requiredPath."
    }
    require(parsed.encodedQuery == null && parsed.fragment == null) {
      "$label must not include base query or fragment parameters."
    }
    return parsed
  }
}

/**
 * OkHttp implementation of Google Drive API v3 `AppDataFolder` operations (`P01-005`).
 *
 * Security & boundary invariants:
 * - Strictly pinned to `https://www.googleapis.com/drive/v3/files` and
 *   `https://www.googleapis.com/upload/drive/v3/files`.
 * - Disables redirects so bearer tokens are never forwarded to unexpected hosts.
 * - Enforces `spaces=appDataFolder` + `'appDataFolder' in parents` on every list query and
 *   `parents=["appDataFolder"]` on every file creation.
 * - NEVER logs `Authorization` headers, tokens, or file contents.
 */
class OkHttpDriveAppDataClient(
  okHttpClient: OkHttpClient = defaultHttpClient(),
  filesBaseUrl: String = DriveAppDataConstants.DRIVE_FILES_URL,
  uploadFilesBaseUrl: String = DriveAppDataConstants.DRIVE_UPLOAD_FILES_URL,
  private val logger: AuthDiagnosticLogger = NoOpAuthDiagnosticLogger,
) : DriveAppDataClient {

  private val validatedFilesUrl = DriveAppDataConstants.validateDriveFilesBaseUrl(filesBaseUrl)
  private val validatedUploadUrl = DriveAppDataConstants.validateDriveUploadBaseUrl(uploadFilesBaseUrl)
  private val hardenedClient: OkHttpClient =
    okHttpClient
      .newBuilder()
      .followRedirects(false)
      .followSslRedirects(false)
      .connectTimeout(okHttpClient.connectTimeoutMillis.toLong().coerceIn(1L, MAX_TIMEOUT_MILLIS), TimeUnit.MILLISECONDS)
      .readTimeout(okHttpClient.readTimeoutMillis.toLong().coerceIn(1L, MAX_TIMEOUT_MILLIS), TimeUnit.MILLISECONDS)
      .writeTimeout(okHttpClient.writeTimeoutMillis.toLong().coerceIn(1L, MAX_TIMEOUT_MILLIS), TimeUnit.MILLISECONDS)
      .callTimeout(
        if (okHttpClient.callTimeoutMillis > 0) {
          okHttpClient.callTimeoutMillis.toLong().coerceIn(1L, MAX_CALL_TIMEOUT_MILLIS)
        } else {
          DEFAULT_CALL_TIMEOUT_MILLIS
        },
        TimeUnit.MILLISECONDS,
      )
      .build()

  override suspend fun listFiles(
    exactFileName: String,
    accessToken: String,
  ): DriveApiOutcome<List<DriveAppDataFileMetadata>> {
    if (accessToken.isBlank()) {
      return DriveApiOutcome.HttpError(401, "authError", "Drive access token is blank.")
    }
    val safeName =
      try {
        DriveAppDataConstants.validateSafeFileName(exactFileName)
      } catch (ex: IllegalArgumentException) {
        return DriveApiOutcome.ProtocolError(ex.message ?: "Invalid file name.")
      }

    val escapedName = safeName.replace("\\", "\\\\").replace("'", "\\'")
    val queryExpression =
      "'${DriveAppDataConstants.APP_DATA_FOLDER}' in parents and name = '$escapedName' and trashed = false"

    val collected = ArrayList<DriveAppDataFileMetadata>()
    var pageToken: String? = null
    var pages = 0

    while (true) {
      pages += 1
      if (pages > MAX_LIST_PAGES) {
        return DriveApiOutcome.ProtocolError("Exceeded maximum pagination depth while listing AppDataFolder.")
      }

      val urlBuilder =
        validatedFilesUrl
          .newBuilder()
          .addQueryParameter("spaces", DriveAppDataConstants.APP_DATA_FOLDER)
          .addQueryParameter("q", queryExpression)
          .addQueryParameter("fields", DriveAppDataConstants.FILE_LIST_FIELDS)
          .addQueryParameter("pageSize", "100")
      if (!pageToken.isNullOrBlank()) {
        urlBuilder.addQueryParameter("pageToken", pageToken)
      }

      val request =
        Request.Builder()
          .url(urlBuilder.build())
          .get()
          .header("Authorization", "Bearer $accessToken")
          .header("Accept", "application/json")
          .build()

      when (val rawOutcome = executeTextRequest(request, DriveAppDataConstants.MAX_MANIFEST_JSON_BYTES)) {
        is DriveApiOutcome.HttpError -> return rawOutcome
        is DriveApiOutcome.NetworkError -> return rawOutcome
        is DriveApiOutcome.ProtocolError -> return rawOutcome
        is DriveApiOutcome.Success -> {
          val parsedPage =
            try {
              parseFileListPage(rawOutcome.data, expectedFileName = safeName)
            } catch (ex: Exception) {
              return DriveApiOutcome.ProtocolError("Malformed Drive files.list response: ${ex.message}")
            }
          collected.addAll(parsedPage.files)
          val nextToken = parsedPage.nextPageToken
          if (nextToken.isNullOrBlank()) {
            logger.logEvent("drive_appdata_list_completed")
            return DriveApiOutcome.Success(collected)
          }
          pageToken = nextToken
        }
      }
    }
  }

  override suspend fun getFileMetadata(
    fileId: String,
    accessToken: String,
  ): DriveApiOutcome<DriveAppDataFileMetadata> {
    if (accessToken.isBlank()) {
      return DriveApiOutcome.HttpError(401, "authError", "Drive access token is blank.")
    }
    val safeId =
      try {
        DriveAppDataConstants.validateFileId(fileId)
      } catch (ex: IllegalArgumentException) {
        return DriveApiOutcome.ProtocolError(ex.message ?: "Invalid fileId.")
      }

    val url =
      validatedFilesUrl
        .newBuilder()
        .addPathSegment(safeId)
        .addQueryParameter("fields", DriveAppDataConstants.FILE_METADATA_FIELDS)
        .build()

    val request =
      Request.Builder()
        .url(url)
        .get()
        .header("Authorization", "Bearer $accessToken")
        .header("Accept", "application/json")
        .build()

    return when (val raw = executeTextRequest(request, DriveAppDataConstants.MAX_MANIFEST_JSON_BYTES)) {
      is DriveApiOutcome.Success -> {
        try {
          val meta = parseFileMetadata(JSONObject(raw.data))
          validateReturnedParents(meta.parents)
          DriveApiOutcome.Success(meta)
        } catch (ex: Exception) {
          DriveApiOutcome.ProtocolError("Malformed Drive file metadata response: ${ex.message}")
        }
      }
      is DriveApiOutcome.HttpError -> raw
      is DriveApiOutcome.NetworkError -> raw
      is DriveApiOutcome.ProtocolError -> raw
    }
  }

  override suspend fun downloadFileContent(
    fileId: String,
    accessToken: String,
    maxBytes: Long,
  ): DriveApiOutcome<String> {
    if (accessToken.isBlank()) {
      return DriveApiOutcome.HttpError(401, "authError", "Drive access token is blank.")
    }
    val safeId =
      try {
        DriveAppDataConstants.validateFileId(fileId)
      } catch (ex: IllegalArgumentException) {
        return DriveApiOutcome.ProtocolError(ex.message ?: "Invalid fileId.")
      }

    val url =
      validatedFilesUrl
        .newBuilder()
        .addPathSegment(safeId)
        .addQueryParameter("alt", "media")
        .build()

    val request =
      Request.Builder()
        .url(url)
        .get()
        .header("Authorization", "Bearer $accessToken")
        .header("Accept", "application/json")
        .build()

    return executeTextRequest(request, maxBytes)
  }

  override suspend fun createJsonFile(
    fileName: String,
    jsonContent: String,
    parents: List<String>,
    appProperties: Map<String, String>,
    accessToken: String,
  ): DriveApiOutcome<DriveAppDataFileMetadata> {
    if (accessToken.isBlank()) {
      return DriveApiOutcome.HttpError(401, "authError", "Drive access token is blank.")
    }
    val safeName: String
    try {
      safeName = DriveAppDataConstants.validateSafeFileName(fileName)
      DriveAppDataConstants.validateAppDataParentOnly(parents)
    } catch (ex: IllegalArgumentException) {
      return DriveApiOutcome.ProtocolError(ex.message ?: "Invalid Drive create parameters.")
    }

    val metadataJson =
      JSONObject().apply {
        put("name", safeName)
        put("mimeType", JSON_MIME)
        put("parents", JSONArray(parents))
        if (appProperties.isNotEmpty()) {
          val props = JSONObject()
          for ((k, v) in appProperties.toSortedMap()) {
            props.put(k, v)
          }
          put("appProperties", props)
        }
      }.toString()

    val multipartBody = buildMultipartRelatedBody(metadataJson, jsonContent)
    val url =
      validatedUploadUrl
        .newBuilder()
        .addQueryParameter("uploadType", "multipart")
        .addQueryParameter("fields", DriveAppDataConstants.FILE_METADATA_FIELDS)
        .build()

    val request =
      Request.Builder()
        .url(url)
        .post(multipartBody)
        .header("Authorization", "Bearer $accessToken")
        .header("Accept", "application/json")
        .build()

    return when (val raw = executeTextRequest(request, DriveAppDataConstants.MAX_MANIFEST_JSON_BYTES)) {
      is DriveApiOutcome.Success -> {
        try {
          val meta = parseFileMetadata(JSONObject(raw.data))
          validateReturnedParents(meta.parents)
          logger.logEvent("drive_appdata_file_created")
          DriveApiOutcome.Success(meta)
        } catch (ex: Exception) {
          DriveApiOutcome.ProtocolError("Malformed Drive create response: ${ex.message}")
        }
      }
      is DriveApiOutcome.HttpError -> raw
      is DriveApiOutcome.NetworkError -> raw
      is DriveApiOutcome.ProtocolError -> raw
    }
  }

  override suspend fun updateJsonFile(
    fileId: String,
    fileName: String,
    jsonContent: String,
    ifMatchVersionOrEtag: String?,
    appProperties: Map<String, String>,
    accessToken: String,
  ): DriveApiOutcome<DriveAppDataFileMetadata> {
    if (accessToken.isBlank()) {
      return DriveApiOutcome.HttpError(401, "authError", "Drive access token is blank.")
    }
    val safeId: String
    val safeName: String
    try {
      safeId = DriveAppDataConstants.validateFileId(fileId)
      safeName = DriveAppDataConstants.validateSafeFileName(fileName)
    } catch (ex: IllegalArgumentException) {
      return DriveApiOutcome.ProtocolError(ex.message ?: "Invalid Drive update parameters.")
    }

    val metadataJson =
      JSONObject().apply {
        put("name", safeName)
        put("mimeType", JSON_MIME)
        if (appProperties.isNotEmpty()) {
          val props = JSONObject()
          for ((k, v) in appProperties.toSortedMap()) {
            props.put(k, v)
          }
          put("appProperties", props)
        }
      }.toString()

    val multipartBody = buildMultipartRelatedBody(metadataJson, jsonContent)
    val url =
      validatedUploadUrl
        .newBuilder()
        .addPathSegment(safeId)
        .addQueryParameter("uploadType", "multipart")
        .addQueryParameter("fields", DriveAppDataConstants.FILE_METADATA_FIELDS)
        .build()

    val requestBuilder =
      Request.Builder()
        .url(url)
        .patch(multipartBody)
        .header("Authorization", "Bearer $accessToken")
        .header("Accept", "application/json")
    if (!ifMatchVersionOrEtag.isNullOrBlank()) {
      requestBuilder.header("If-Match", ifMatchVersionOrEtag.trim())
    }

    return when (val raw = executeTextRequest(requestBuilder.build(), DriveAppDataConstants.MAX_MANIFEST_JSON_BYTES)) {
      is DriveApiOutcome.Success -> {
        try {
          val meta = parseFileMetadata(JSONObject(raw.data))
          validateReturnedParents(meta.parents)
          logger.logEvent("drive_appdata_file_updated")
          DriveApiOutcome.Success(meta)
        } catch (ex: Exception) {
          DriveApiOutcome.ProtocolError("Malformed Drive update response: ${ex.message}")
        }
      }
      is DriveApiOutcome.HttpError -> raw
      is DriveApiOutcome.NetworkError -> raw
      is DriveApiOutcome.ProtocolError -> raw
    }
  }

  override suspend fun deleteFile(
    fileId: String,
    accessToken: String,
  ): DriveApiOutcome<Unit> {
    if (accessToken.isBlank()) {
      return DriveApiOutcome.HttpError(401, "authError", "Drive access token is blank.")
    }
    val safeId =
      try {
        DriveAppDataConstants.validateFileId(fileId)
      } catch (ex: IllegalArgumentException) {
        return DriveApiOutcome.ProtocolError(ex.message ?: "Invalid fileId.")
      }

    val url =
      validatedFilesUrl
        .newBuilder()
        .addPathSegment(safeId)
        .build()

    val request =
      Request.Builder()
        .url(url)
        .delete()
        .header("Authorization", "Bearer $accessToken")
        .build()

    return when (val raw = executeTextRequest(request, DriveAppDataConstants.MAX_RESPONSE_ERROR_BYTES)) {
      is DriveApiOutcome.Success -> {
        logger.logEvent("drive_appdata_file_deleted")
        DriveApiOutcome.Success(Unit)
      }
      is DriveApiOutcome.HttpError -> raw
      is DriveApiOutcome.NetworkError -> raw
      is DriveApiOutcome.ProtocolError -> raw
    }
  }

  private fun buildMultipartRelatedBody(
    metadataJson: String,
    contentJson: String,
  ): MultipartBody =
    MultipartBody.Builder("finpilot_${UUID.randomUUID()}")
      .setType("multipart/related".toMediaType())
      .addPart(metadataJson.toRequestBody(JSON_UTF8_MEDIA_TYPE))
      .addPart(contentJson.toRequestBody(JSON_UTF8_MEDIA_TYPE))
      .build()

  private suspend fun executeTextRequest(
    request: Request,
    maxBytes: Long,
  ): DriveApiOutcome<String> =
    suspendCancellableCoroutine { continuation ->
      val call = hardenedClient.newCall(request)
      continuation.invokeOnCancellation { call.cancel() }

      call.enqueue(
        object : Callback {
          override fun onFailure(call: Call, e: IOException) {
            if (continuation.isActive) {
              val isTimeout =
                e is java.net.SocketTimeoutException ||
                  (e.message?.contains("timeout", ignoreCase = true) == true)
              continuation.resume(
                DriveApiOutcome.NetworkError(
                  message = e.message ?: "Network error during Google Drive AppData request.",
                  isTimeout = isTimeout,
                ),
              )
            }
          }

          override fun onResponse(call: Call, response: Response) {
            response.use { res ->
              val outcome =
                if (res.isRedirect || res.code in 300..399) {
                  DriveApiOutcome.ProtocolError(
                    "Google Drive API returned disallowed redirect (HTTP ${res.code}).",
                  )
                } else {
                  val body = res.body
                  val readResult = readBoundedBody(body, if (res.isSuccessful) maxBytes else DriveAppDataConstants.MAX_RESPONSE_ERROR_BYTES)
                  when {
                    readResult == null ->
                      DriveApiOutcome.ProtocolError("Google Drive response exceeded maximum allowed payload size.")
                    res.isSuccessful -> DriveApiOutcome.Success(readResult)
                    else -> parseDriveHttpError(res.code, readResult)
                  }
                }
              if (continuation.isActive) {
                continuation.resume(outcome)
              }
            }
          }
        },
      )
    }

  private fun readBoundedBody(
    body: okhttp3.ResponseBody?,
    maxBytes: Long,
  ): String? {
    if (body == null) return ""
    val declaredLength = body.contentLength()
    if (declaredLength > maxBytes) {
      return null
    }
    val source = body.source()
    val buffer = Buffer()
    var totalRead = 0L
    while (true) {
      val read = source.read(buffer, 8192L)
      if (read == -1L) break
      totalRead += read
      if (totalRead > maxBytes) {
        return null
      }
    }
    return buffer.readUtf8()
  }

  private fun parseDriveHttpError(
    code: Int,
    rawBody: String,
  ): DriveApiOutcome.HttpError {
    var reason: String? = null
    var message = "Google Drive API returned HTTP $code."
    if (rawBody.isNotBlank()) {
      try {
        val root = JSONObject(rawBody)
        val errorObj = root.optJSONObject("error")
        if (errorObj != null) {
          val msg = errorObj.optString("message", "").trim()
          if (msg.isNotBlank()) {
            message = msg
          }
          val errors = errorObj.optJSONArray("errors")
          if (errors != null && errors.length() > 0) {
            val first = errors.optJSONObject(0)
            reason = first?.optString("reason", "")?.trim()?.ifBlank { null }
          }
        }
      } catch (_: Exception) {
        // Keep safe HTTP-code fallback message when body is non-JSON.
      }
    }
    return DriveApiOutcome.HttpError(httpCode = code, errorReason = reason, message = message)
  }

  private data class ParsedFileListPage(
    val files: List<DriveAppDataFileMetadata>,
    val nextPageToken: String?,
  )

  private fun parseFileListPage(
    rawBody: String,
    expectedFileName: String,
  ): ParsedFileListPage {
    val root = JSONObject(rawBody)
    val filesArray = root.optJSONArray("files") ?: JSONArray()
    val items = ArrayList<DriveAppDataFileMetadata>(filesArray.length())
    for (i in 0 until filesArray.length()) {
      val obj = filesArray.getJSONObject(i)
      val meta = parseFileMetadata(obj)
      validateReturnedParents(meta.parents)
      if (meta.name == expectedFileName) {
        items.add(meta)
      }
    }
    val nextPageToken =
      if (root.has("nextPageToken") && !root.isNull("nextPageToken")) {
        root.getString("nextPageToken").trim().ifBlank { null }
      } else {
        null
      }
    return ParsedFileListPage(files = items, nextPageToken = nextPageToken)
  }

  private fun parseFileMetadata(obj: JSONObject): DriveAppDataFileMetadata {
    val id = obj.optString("id", "").trim()
    require(id.isNotBlank()) { "Drive metadata missing 'id'." }
    val name = obj.optString("name", "").trim()
    require(name.isNotBlank()) { "Drive metadata missing 'name'." }

    val parentsList = ArrayList<String>()
    val parentsArray = obj.optJSONArray("parents")
    if (parentsArray != null) {
      for (i in 0 until parentsArray.length()) {
        val parent = parentsArray.optString(i, "").trim()
        if (parent.isNotBlank()) {
          parentsList.add(parent)
        }
      }
    }

    val version =
      when {
        !obj.has("version") || obj.isNull("version") -> null
        else -> {
          val rawVersion = obj.opt("version")
          if (rawVersion is Number) {
            rawVersion.toLong()
          } else if (rawVersion is String) {
            rawVersion.trim().toLongOrNull()
          } else {
            null
          }
        }
      }

    val headRevisionId =
      if (obj.has("headRevisionId") && !obj.isNull("headRevisionId")) {
        obj.optString("headRevisionId", "").trim().ifBlank { null }
      } else {
        null
      }
    val md5Checksum =
      if (obj.has("md5Checksum") && !obj.isNull("md5Checksum")) {
        obj.optString("md5Checksum", "").trim().ifBlank { null }
      } else {
        null
      }
    val modifiedTimeIso =
      if (obj.has("modifiedTime") && !obj.isNull("modifiedTime")) {
        obj.optString("modifiedTime", "").trim().ifBlank { null }
      } else {
        null
      }
    val modifiedEpoch = modifiedTimeIso?.let(::parseIso8601UtcMillisOrNull)
    val mimeType =
      if (obj.has("mimeType") && !obj.isNull("mimeType")) {
        obj.optString("mimeType", "").trim().ifBlank { null }
      } else {
        null
      }

    val props = LinkedHashMap<String, String>()
    val propsObj = obj.optJSONObject("appProperties")
    if (propsObj != null) {
      val keys = propsObj.keys()
      while (keys.hasNext()) {
        val key = keys.next()
        if (!propsObj.isNull(key)) {
          props[key] = propsObj.optString(key, "")
        }
      }
    }

    return DriveAppDataFileMetadata(
      id = id,
      name = name,
      parents = parentsList,
      version = version,
      headRevisionId = headRevisionId,
      md5Checksum = md5Checksum,
      modifiedTimeIso = modifiedTimeIso,
      modifiedTimeEpochMillis = modifiedEpoch,
      mimeType = mimeType,
      appProperties = props,
    )
  }

  private fun validateReturnedParents(parents: List<String>) {
    if ("root" in parents || "MyDrive" in parents) {
      throw IllegalArgumentException("Drive file parent points outside AppDataFolder: $parents")
    }
  }

  companion object {
    private const val JSON_MIME = "application/json"
    private val JSON_UTF8_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    private const val MAX_LIST_PAGES = 20
    private const val MAX_TIMEOUT_MILLIS = 15_000L
    private const val MAX_CALL_TIMEOUT_MILLIS = 30_000L
    private const val DEFAULT_CALL_TIMEOUT_MILLIS = 20_000L

    fun defaultHttpClient(): OkHttpClient =
      OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .callTimeout(20, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    internal fun parseIso8601UtcMillisOrNull(raw: String): Long? {
      val trimmed = raw.trim()
      if (trimmed.isBlank()) return null
      val patterns =
        listOf(
          "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
          "yyyy-MM-dd'T'HH:mm:ss'Z'",
          "yyyy-MM-dd'T'HH:mm:ss.SSSZ",
          "yyyy-MM-dd'T'HH:mm:ssZ",
        )
      val normalized =
        if (trimmed.endsWith("+00:00")) {
          trimmed.removeSuffix("+00:00") + "Z"
        } else {
          trimmed
        }
      for (pattern in patterns) {
        val sdf =
          SimpleDateFormat(pattern, Locale.US).apply {
            isLenient = false
            timeZone = TimeZone.getTimeZone("UTC")
          }
        try {
          return sdf.parse(normalized)?.time
        } catch (_: ParseException) {
          // Try next ISO-8601 format
        }
      }
      return null
    }
  }
}
