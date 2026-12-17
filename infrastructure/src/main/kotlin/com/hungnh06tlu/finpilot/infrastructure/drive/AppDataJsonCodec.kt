package com.hungnh06tlu.finpilot.infrastructure.drive

import com.hungnh06tlu.finpilot.application.contract.AppError
import com.hungnh06tlu.finpilot.application.contract.AppResult
import com.hungnh06tlu.finpilot.application.contract.ConflictReason
import com.hungnh06tlu.finpilot.application.contract.SpaceKind
import com.hungnh06tlu.finpilot.application.contract.SpaceRef
import com.hungnh06tlu.finpilot.application.port.ManifestSpaceEntry
import com.hungnh06tlu.finpilot.application.port.SpaceDocumentSnapshot
import com.hungnh06tlu.finpilot.application.port.SpaceDocumentWrite
import com.hungnh06tlu.finpilot.application.port.SpaceManifestSnapshot
import com.hungnh06tlu.finpilot.application.port.SpaceManifestWrite
import com.hungnh06tlu.finpilot.application.port.SpaceRemoteMetadata
import com.hungnh06tlu.finpilot.domain.model.CurrencyCode
import com.hungnh06tlu.finpilot.domain.model.SpaceId
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import org.json.JSONTokener

/**
 * Deterministic JSON serialization, schema version, checksum, and Space-isolation validation
 * for `manifest.json` (`finpilot.manifest.v1`) and `space_<spaceId>.json` (`finpilot.space.v1`)
 * (`DATA_STORAGE_CONTRACT.md` §4).
 */
object AppDataJsonCodec {

  const val CURRENT_SCHEMA_VERSION: Int = 1
  const val SUPPORTED_MAX_SCHEMA_VERSION: Int = 1
  const val MANIFEST_FILE_NAME: String = "manifest.json"
  const val MANIFEST_FORMAT: String = "finpilot.manifest.v1"
  const val SPACE_FORMAT: String = "finpilot.space.v1"

  private val sha256HexRegex = Regex("^[0-9a-fA-F]{64}$")

  fun spaceFileName(spaceId: SpaceId): String = "space_${spaceId.value}.json"

  fun computeSha256Hex(raw: String): String =
    computeSha256Hex(raw.toByteArray(StandardCharsets.UTF_8))

  fun computeSha256Hex(bytes: ByteArray): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
    val sb = StringBuilder(digest.size * 2)
    for (b in digest) {
      val v = b.toInt() and 0xFF
      sb.append(HEX_CHARS[v ushr 4])
      sb.append(HEX_CHARS[v and 0x0F])
    }
    return sb.toString()
  }

  fun formatUtcIso(epochMillis: Long): String {
    require(epochMillis >= 0L) { "epochMillis must not be negative." }
    val sdf =
      SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
      }
    return sdf.format(Date(epochMillis))
  }

  // --- Manifest (`manifest.json` / `finpilot.manifest.v1`) ---

  internal data class DecodedManifestDocument(
    val snapshot: SpaceManifestSnapshot,
    val rawTopLevelExtras: Map<String, Any?>,
    val rawPerSpaceExtras: Map<SpaceId, Map<String, Any?>>,
    val rawPerSpaceDriveFileIds: Map<SpaceId, String?>,
  )

  internal fun decodeManifest(
    rawJson: String,
    expectedOwnerAccountId: String?,
  ): AppResult<DecodedManifestDocument> {
    if (rawJson.isBlank()) {
      return validationError("manifest", "Manifest JSON is empty.")
    }
    if (rawJson.toByteArray(StandardCharsets.UTF_8).size > DriveAppDataConstants.MAX_MANIFEST_JSON_BYTES) {
      return validationError("manifest", "Manifest JSON exceeds maximum allowed size.")
    }

    val root =
      parseStrictJsonObject(rawJson)
        ?: return validationError("manifest", "Manifest JSON is malformed or truncated.")

    val schemaVersion =
      parsePositiveInt(root, "schemaVersion")
        ?: return validationError("schemaVersion", "Manifest missing valid positive integer 'schemaVersion'.")
    if (schemaVersion > SUPPORTED_MAX_SCHEMA_VERSION) {
      return AppResult.Failure(
        AppError.ConflictError(
          spaceRef = null,
          reason = ConflictReason.SCHEMA_VERSION_TOO_NEW,
          message = "App update required to open newer manifest schemaVersion=$schemaVersion.",
        ),
      )
    }

    val format = root.optStringOrNull("format")
    if (format != MANIFEST_FORMAT) {
      return validationError("format", "Unsupported manifest format '$format'; expected '$MANIFEST_FORMAT'.")
    }

    val ownerAccountId =
      root.optStringOrNull("ownerAccountId")
        ?: return validationError("ownerAccountId", "Manifest missing required 'ownerAccountId'.")
    if (!expectedOwnerAccountId.isNullOrBlank() && ownerAccountId != expectedOwnerAccountId) {
      return AppResult.Failure(
        AppError.AuthorizationError(
          reason = com.hungnh06tlu.finpilot.application.contract.AuthFailureReason.ACCOUNT_MISMATCH,
          message = "Manifest ownerAccountId does not match the signed-in Google account.",
        ),
      )
    }

    val manifestRevision =
      parseNonNegativeLong(root, "manifestRevision")
        ?: return validationError("manifestRevision", "Manifest missing valid non-negative 'manifestRevision'.")

    val updatedAtUtc =
      root.optStringOrNull("updatedAtUtc")
        ?: return validationError("updatedAtUtc", "Manifest missing required 'updatedAtUtc'.")
    val updatedAtEpochMillis =
      OkHttpDriveAppDataClient.parseIso8601UtcMillisOrNull(updatedAtUtc)
        ?: return validationError("updatedAtUtc", "Manifest 'updatedAtUtc' is not valid ISO-8601 UTC.")

    val rawActiveSpaceId =
      if (root.has("activeSpaceId") && !root.isNull("activeSpaceId")) {
        val raw = root.opt("activeSpaceId") as? String
          ?: return validationError("activeSpaceId", "Manifest 'activeSpaceId' must be a string or null.")
        try {
          SpaceId(raw)
        } catch (ex: IllegalArgumentException) {
          return validationError("activeSpaceId", "Manifest 'activeSpaceId' is invalid: ${ex.message}")
        }
      } else {
        null
      }

    if (!root.has("spaces") || root.isNull("spaces")) {
      return validationError("spaces", "Manifest missing required 'spaces' array.")
    }
    val spacesArray =
      root.optJSONArray("spaces")
        ?: return validationError("spaces", "Manifest 'spaces' must be a JSON array.")

    val entries = ArrayList<ManifestSpaceEntry>(spacesArray.length())
    val seenIds = HashSet<SpaceId>()
    val perSpaceExtras = LinkedHashMap<SpaceId, Map<String, Any?>>()
    val perSpaceDriveFileIds = LinkedHashMap<SpaceId, String?>()

    for (i in 0 until spacesArray.length()) {
      val item =
        spacesArray.optJSONObject(i)
          ?: return validationError("spaces[$i]", "Manifest space entry must be a JSON object.")

      val rawSpaceId =
        item.optStringOrNull("spaceId")
          ?: return validationError("spaces[$i].spaceId", "Manifest space entry missing 'spaceId'.")
      val spaceId =
        try {
          SpaceId(rawSpaceId)
        } catch (ex: IllegalArgumentException) {
          return validationError("spaces[$i].spaceId", "Invalid spaceId in manifest: ${ex.message}")
        }
      if (!seenIds.add(spaceId)) {
        return validationError("spaces[$i].spaceId", "Manifest contains duplicate spaceId '${spaceId.value}'.")
      }

      val name =
        item.optStringOrNull("name")
          ?: return validationError("spaces[$i].name", "Manifest space entry missing non-blank 'name'.")
      val rawType =
        item.optStringOrNull("type")
          ?: return validationError("spaces[$i].type", "Manifest space entry missing 'type'.")
      val kind =
        try {
          SpaceKind.valueOf(rawType)
        } catch (_: IllegalArgumentException) {
          return validationError("spaces[$i].type", "Invalid space type '$rawType'.")
        }

      val rawCurrency =
        item.optStringOrNull("currency")
          ?: return validationError("spaces[$i].currency", "Manifest space entry missing 'currency'.")
      val currency =
        try {
          CurrencyCode.of(rawCurrency)
        } catch (ex: IllegalArgumentException) {
          return validationError("spaces[$i].currency", "Invalid currency '$rawCurrency': ${ex.message}")
        }

      val expectedPrimaryFile = spaceFileName(spaceId)
      val primaryFileName =
        item.optStringOrNull("primaryFileName")
          ?: return validationError("spaces[$i].primaryFileName", "Manifest space entry missing 'primaryFileName'.")
      if (primaryFileName != expectedPrimaryFile) {
        return validationError(
          "spaces[$i].primaryFileName",
          "Manifest primaryFileName '$primaryFileName' does not match '$expectedPrimaryFile'.",
        )
      }

      val driveFileId =
        if (item.has("driveFileId") && !item.isNull("driveFileId")) {
          (item.opt("driveFileId") as? String)?.trim()?.ifBlank { null }
            ?: return validationError("spaces[$i].driveFileId", "driveFileId must be a string or null.")
        } else {
          null
        }

      val lastKnownRevision =
        parseNonNegativeLong(item, "lastKnownRevision")
          ?: return validationError("spaces[$i].lastKnownRevision", "Manifest space entry missing valid 'lastKnownRevision'.")

      if (!item.has("archived") || item.isNull("archived") || item.opt("archived") !is Boolean) {
        return validationError("spaces[$i].archived", "Manifest space entry missing boolean 'archived'.")
      }
      val archived = item.getBoolean("archived")

      val createdIso =
        item.optStringOrNull("createdAtUtc")
          ?: return validationError("spaces[$i].createdAtUtc", "Manifest space entry missing 'createdAtUtc'.")
      val createdMillis =
        OkHttpDriveAppDataClient.parseIso8601UtcMillisOrNull(createdIso)
          ?: return validationError("spaces[$i].createdAtUtc", "Invalid createdAtUtc timestamp.")

      val entryUpdatedIso =
        item.optStringOrNull("updatedAtUtc")
          ?: return validationError("spaces[$i].updatedAtUtc", "Manifest space entry missing 'updatedAtUtc'.")
      val entryUpdatedMillis =
        OkHttpDriveAppDataClient.parseIso8601UtcMillisOrNull(entryUpdatedIso)
          ?: return validationError("spaces[$i].updatedAtUtc", "Invalid updatedAtUtc timestamp.")

      entries.add(
        ManifestSpaceEntry(
          spaceId = spaceId,
          name = name,
          kind = kind,
          currency = currency,
          lastKnownRevision = lastKnownRevision,
          archived = archived,
          createdAtEpochMillis = createdMillis,
          updatedAtEpochMillis = entryUpdatedMillis,
        ),
      )

      val itemExtras = LinkedHashMap<String, Any?>()
      val itemKeys = item.keys()
      while (itemKeys.hasNext()) {
        val k = itemKeys.next()
        if (k !in KNOWN_MANIFEST_ENTRY_KEYS) {
          itemExtras[k] = unwrapJsonValue(item.get(k))
        }
      }
      if (itemExtras.isNotEmpty()) {
        perSpaceExtras[spaceId] = itemExtras
      }
      perSpaceDriveFileIds[spaceId] = driveFileId
    }

    if (rawActiveSpaceId != null && entries.none { it.spaceId == rawActiveSpaceId }) {
      return validationError(
        "activeSpaceId",
        "Manifest activeSpaceId '${rawActiveSpaceId.value}' does not reference any entry in 'spaces'.",
      )
    }

    // Optional manifest integrity block: validate strictly if present (`P01-005` §5).
    if (root.has("integrity") && !root.isNull("integrity")) {
      val integrityObj =
        root.optJSONObject("integrity")
          ?: return validationError("integrity", "Manifest 'integrity' must be a JSON object.")
      val expectedSha =
        integrityObj.optStringOrNull("sha256Checksum")
          ?: return validationError("integrity.sha256Checksum", "Manifest integrity missing 'sha256Checksum'.")
      if (!sha256HexRegex.matches(expectedSha)) {
        return validationError("integrity.sha256Checksum", "Manifest checksum is not valid SHA-256 hex.")
      }
      val withoutIntegrity = copyObjectWithoutKey(root, "integrity")
      val actualSha = computeSha256Hex(canonicalizeJsonObject(withoutIntegrity))
      if (!actualSha.equals(expectedSha, ignoreCase = true)) {
        return validationError("integrity.sha256Checksum", "Manifest integrity checksum mismatch.")
      }
      if (integrityObj.has("spaceCount") && !integrityObj.isNull("spaceCount")) {
        val declaredCount = parseNonNegativeInt(integrityObj, "spaceCount")
        if (declaredCount != entries.size) {
          return validationError("integrity.spaceCount", "Manifest spaceCount mismatch.")
        }
      }
    }

    val topExtras = LinkedHashMap<String, Any?>()
    val rootKeys = root.keys()
    while (rootKeys.hasNext()) {
      val k = rootKeys.next()
      if (k !in KNOWN_MANIFEST_ROOT_KEYS && k != "integrity") {
        topExtras[k] = unwrapJsonValue(root.get(k))
      }
    }

    val snapshot =
      SpaceManifestSnapshot(
        schemaVersion = schemaVersion,
        manifestRevision = manifestRevision,
        ownerAccountId = ownerAccountId,
        activeSpaceId = rawActiveSpaceId,
        spaces = entries,
        updatedAtEpochMillis = updatedAtEpochMillis,
      )
    return AppResult.Success(
      DecodedManifestDocument(
        snapshot = snapshot,
        rawTopLevelExtras = topExtras,
        rawPerSpaceExtras = perSpaceExtras,
        rawPerSpaceDriveFileIds = perSpaceDriveFileIds,
      ),
    )
  }

  internal fun encodeManifest(
    write: SpaceManifestWrite,
    existingTopExtras: Map<String, Any?> = emptyMap(),
    existingSpaceExtras: Map<SpaceId, Map<String, Any?>> = emptyMap(),
    existingDriveFileIds: Map<SpaceId, String?> = emptyMap(),
  ): AppResult<String> {
    if (write.schemaVersion > SUPPORTED_MAX_SCHEMA_VERSION) {
      return AppResult.Failure(
        AppError.ConflictError(
          spaceRef = null,
          reason = ConflictReason.SCHEMA_VERSION_TOO_NEW,
          message = "Unsupported manifest schemaVersion=${write.schemaVersion}.",
        ),
      )
    }
    val activeSpaceId = write.activeSpaceId
    if (activeSpaceId != null && write.spaces.none { it.spaceId == activeSpaceId }) {
      return validationError(
        "activeSpaceId",
        "activeSpaceId '${activeSpaceId.value}' does not reference any entry in 'spaces'.",
      )
    }

    val root = JSONObject()
    for ((k, v) in existingTopExtras) {
      if (k !in KNOWN_MANIFEST_ROOT_KEYS && k != "integrity") {
        root.put(k, wrapJsonValue(v))
      }
    }
    root.put("schemaVersion", write.schemaVersion)
    root.put("format", MANIFEST_FORMAT)
    root.put("ownerAccountId", write.ownerAccountId)
    root.put("manifestRevision", write.nextManifestRevision)
    root.put("updatedAtUtc", formatUtcIso(write.updatedAtEpochMillis))
    if (activeSpaceId != null) {
      root.put("activeSpaceId", activeSpaceId.value)
    } else {
      root.put("activeSpaceId", JSONObject.NULL)
    }

    val spacesArray = JSONArray()
    for (entry in write.spaces) {
      val item = JSONObject()
      val extras = existingSpaceExtras[entry.spaceId].orEmpty()
      for ((k, v) in extras) {
        if (k !in KNOWN_MANIFEST_ENTRY_KEYS) {
          item.put(k, wrapJsonValue(v))
        }
      }
      item.put("spaceId", entry.spaceId.value)
      item.put("name", entry.name)
      item.put("type", entry.kind.name)
      item.put("currency", entry.currency.value)
      item.put("primaryFileName", spaceFileName(entry.spaceId))
      val driveFileId = existingDriveFileIds[entry.spaceId]
      if (!driveFileId.isNullOrBlank()) {
        item.put("driveFileId", driveFileId)
      }
      item.put("lastKnownRevision", entry.lastKnownRevision)
      item.put("archived", entry.archived)
      item.put("createdAtUtc", formatUtcIso(entry.createdAtEpochMillis))
      item.put("updatedAtUtc", formatUtcIso(entry.updatedAtEpochMillis))
      spacesArray.put(item)
    }
    root.put("spaces", spacesArray)

    val canonical = canonicalizeJsonObject(root)
    if (canonical.toByteArray(StandardCharsets.UTF_8).size > DriveAppDataConstants.MAX_MANIFEST_JSON_BYTES) {
      return validationError("manifest", "Serialized manifest exceeds maximum allowed size.")
    }
    return AppResult.Success(canonical)
  }

  // --- Space Document (`space_<spaceId>.json` / `finpilot.space.v1`) ---

  internal data class EncodedSpaceFile(
    val fullFileJson: String,
    val canonicalContentJson: String,
    val contentSha256: String,
  )

  internal fun encodeSpaceDocument(
    expectedSpaceId: SpaceId,
    write: SpaceDocumentWrite,
  ): AppResult<EncodedSpaceFile> {
    if (write.spaceId != expectedSpaceId) {
      return AppResult.Failure(
        AppError.CrossSpaceViolation(
          expectedSpace = SpaceRef(expectedSpaceId.value),
          actualSpace = SpaceRef(write.spaceId.value),
          message = "SpaceDocumentWrite.spaceId (${write.spaceId.value}) does not match expected '${expectedSpaceId.value}'.",
        ),
      )
    }
    if (write.schemaVersion > SUPPORTED_MAX_SCHEMA_VERSION) {
      return AppResult.Failure(
        AppError.ConflictError(
          spaceRef = SpaceRef(expectedSpaceId.value),
          reason = ConflictReason.SCHEMA_VERSION_TOO_NEW,
          message = "Unsupported Space schemaVersion=${write.schemaVersion}.",
        ),
      )
    }
    if (write.serializedPayload.isBlank()) {
      return validationError("serializedPayload", "Space serializedPayload must not be blank.")
    }
    if (write.serializedPayload.toByteArray(StandardCharsets.UTF_8).size > DriveAppDataConstants.MAX_SPACE_JSON_BYTES) {
      return validationError("serializedPayload", "Space serializedPayload exceeds maximum allowed size.")
    }
    if (!sha256HexRegex.matches(write.payloadSha256)) {
      return validationError("payloadSha256", "Space payloadSha256 is not a valid 64-char SHA-256 hex digest.")
    }
    val actualWriteSha = computeSha256Hex(write.serializedPayload)
    if (!actualWriteSha.equals(write.payloadSha256, ignoreCase = true)) {
      return validationError("payloadSha256", "Space payloadSha256 does not match SHA-256 digest of serializedPayload.")
    }

    val payloadObj =
      parseStrictJsonObject(write.serializedPayload)
        ?: return validationError("serializedPayload", "Space serializedPayload must be a valid JSON object.")

    val isolatedPayloadCheck = validateSpacePayloadOwnershipAndCollections(expectedSpaceId, payloadObj)
    if (isolatedPayloadCheck is AppResult.Failure) {
      return isolatedPayloadCheck
    }

    if (payloadObj.has("schemaVersion") && !payloadObj.isNull("schemaVersion")) {
      val embeddedSchema = parsePositiveInt(payloadObj, "schemaVersion")
      if (embeddedSchema != write.schemaVersion) {
        return validationError("schemaVersion", "Embedded payload schemaVersion does not match write.schemaVersion.")
      }
    }
    if (payloadObj.has("format") && !payloadObj.isNull("format")) {
      val embeddedFormat = payloadObj.optStringOrNull("format")
      if (embeddedFormat != SPACE_FORMAT) {
        return validationError("format", "Unsupported embedded Space format '$embeddedFormat'.")
      }
    }

    val contentObj = copyObjectWithoutKey(payloadObj, "integrity")
    contentObj.put("schemaVersion", write.schemaVersion)
    contentObj.put("format", SPACE_FORMAT)
    contentObj.put("spaceId", expectedSpaceId.value)
    contentObj.put("revision", write.nextRevision)
    contentObj.put("lastClientOperationId", write.clientOperationId)
    contentObj.put("updatedAtUtc", formatUtcIso(write.updatedAtEpochMillis))
    if (!contentObj.has("accounts")) contentObj.put("accounts", JSONArray())
    if (!contentObj.has("categories")) contentObj.put("categories", JSONArray())
    if (!contentObj.has("transactions")) contentObj.put("transactions", JSONArray())

    val accountsCount = contentObj.optJSONArray("accounts")?.length() ?: return validationError("accounts", "'accounts' must be an array.")
    val categoriesCount = contentObj.optJSONArray("categories")?.length() ?: return validationError("categories", "'categories' must be an array.")
    val transactionsCount = contentObj.optJSONArray("transactions")?.length() ?: return validationError("transactions", "'transactions' must be an array.")

    val canonicalContent = canonicalizeJsonObject(contentObj)
    val contentSha = computeSha256Hex(canonicalContent)

    val fullObj = JSONObject(canonicalContent)
    fullObj.put(
      "integrity",
      JSONObject().apply {
        put("sha256Checksum", contentSha)
        put("accountCount", accountsCount)
        put("categoryCount", categoriesCount)
        put("transactionCount", transactionsCount)
      },
    )

    val fullJson = canonicalizeJsonObject(fullObj)
    if (fullJson.toByteArray(StandardCharsets.UTF_8).size > DriveAppDataConstants.MAX_SPACE_JSON_BYTES) {
      return validationError("serializedPayload", "Encoded Space JSON document exceeds maximum size limit.")
    }
    return AppResult.Success(
      EncodedSpaceFile(
        fullFileJson = fullJson,
        canonicalContentJson = canonicalContent,
        contentSha256 = contentSha,
      ),
    )
  }

  internal fun decodeSpaceDocument(
    expectedSpaceId: SpaceId,
    rawJson: String,
    driveMeta: DriveAppDataFileMetadata?,
  ): AppResult<SpaceDocumentSnapshot> {
    if (rawJson.isBlank()) {
      return validationError("spaceDocument", "Space document JSON is empty.")
    }
    if (rawJson.toByteArray(StandardCharsets.UTF_8).size > DriveAppDataConstants.MAX_SPACE_JSON_BYTES) {
      return validationError("spaceDocument", "Space document JSON exceeds maximum allowed size.")
    }

    val root =
      parseStrictJsonObject(rawJson)
        ?: return validationError("spaceDocument", "Space document JSON is malformed or truncated.")

    val schemaVersion =
      parsePositiveInt(root, "schemaVersion")
        ?: return validationError("schemaVersion", "Space document missing valid positive 'schemaVersion'.")
    if (schemaVersion > SUPPORTED_MAX_SCHEMA_VERSION) {
      return AppResult.Failure(
        AppError.ConflictError(
          spaceRef = SpaceRef(expectedSpaceId.value),
          reason = ConflictReason.SCHEMA_VERSION_TOO_NEW,
          message = "App update required to open newer Space schemaVersion=$schemaVersion.",
        ),
      )
    }

    val format = root.optStringOrNull("format")
    if (format != SPACE_FORMAT) {
      return validationError("format", "Unsupported Space format '$format'; expected '$SPACE_FORMAT'.")
    }

    val rawDocSpaceId =
      root.optStringOrNull("spaceId")
        ?: return validationError("spaceId", "Space document missing required 'spaceId'.")
    val parsedDocSpaceId =
      try {
        SpaceId(rawDocSpaceId)
      } catch (ex: IllegalArgumentException) {
        return validationError("spaceId", "Space document has invalid 'spaceId': ${ex.message}")
      }
    if (parsedDocSpaceId != expectedSpaceId) {
      return AppResult.Failure(
        AppError.CrossSpaceViolation(
          expectedSpace = SpaceRef(expectedSpaceId.value),
          actualSpace = SpaceRef(parsedDocSpaceId.value),
          message = "Space document belongs to '${parsedDocSpaceId.value}', expected '${expectedSpaceId.value}'.",
        ),
      )
    }

    val revision =
      parsePositiveLong(root, "revision")
        ?: return validationError("revision", "Space document missing valid positive 'revision'.")

    val updatedAtUtc =
      root.optStringOrNull("updatedAtUtc")
        ?: return validationError("updatedAtUtc", "Space document missing required 'updatedAtUtc'.")
    val updatedAtEpochMillis =
      OkHttpDriveAppDataClient.parseIso8601UtcMillisOrNull(updatedAtUtc)
        ?: return validationError("updatedAtUtc", "Space document 'updatedAtUtc' is not valid ISO-8601 UTC.")

    val lastClientOp =
      if (root.has("lastClientOperationId") && !root.isNull("lastClientOperationId")) {
        (root.opt("lastClientOperationId") as? String)?.trim()?.ifBlank { null }
          ?: return validationError("lastClientOperationId", "lastClientOperationId must be non-blank string or null.")
      } else {
        null
      }

    val collectionIsolation = validateSpacePayloadOwnershipAndCollections(expectedSpaceId, root)
    if (collectionIsolation is AppResult.Failure) {
      return collectionIsolation
    }

    if (!root.has("accounts") || root.optJSONArray("accounts") == null) {
      return validationError("accounts", "Space document missing required 'accounts' array.")
    }
    if (!root.has("categories") || root.optJSONArray("categories") == null) {
      return validationError("categories", "Space document missing required 'categories' array.")
    }
    if (!root.has("transactions") || root.optJSONArray("transactions") == null) {
      return validationError("transactions", "Space document missing required 'transactions' array.")
    }
    val accountsCount = root.getJSONArray("accounts").length()
    val categoriesCount = root.getJSONArray("categories").length()
    val transactionsCount = root.getJSONArray("transactions").length()

    val integrityObj =
      root.optJSONObject("integrity")
        ?: return validationError("integrity", "Space document missing required 'integrity' checksum metadata.")
    val expectedSha =
      integrityObj.optStringOrNull("sha256Checksum")
        ?: return validationError("integrity.sha256Checksum", "Space integrity missing 'sha256Checksum'.")
    if (!sha256HexRegex.matches(expectedSha)) {
      return validationError("integrity.sha256Checksum", "Space integrity sha256Checksum is not valid SHA-256 hex.")
    }
    if (integrityObj.has("accountCount") && !integrityObj.isNull("accountCount")) {
      if (parseNonNegativeInt(integrityObj, "accountCount") != accountsCount) {
        return validationError("integrity.accountCount", "Space accountCount does not match accounts array size.")
      }
    }
    if (integrityObj.has("categoryCount") && !integrityObj.isNull("categoryCount")) {
      if (parseNonNegativeInt(integrityObj, "categoryCount") != categoriesCount) {
        return validationError("integrity.categoryCount", "Space categoryCount does not match categories array size.")
      }
    }
    if (integrityObj.has("transactionCount") && !integrityObj.isNull("transactionCount")) {
      if (parseNonNegativeInt(integrityObj, "transactionCount") != transactionsCount) {
        return validationError("integrity.transactionCount", "Space transactionCount does not match transactions array size.")
      }
    }

    val contentObj = copyObjectWithoutKey(root, "integrity")
    val canonicalContent = canonicalizeJsonObject(contentObj)
    val computedSha = computeSha256Hex(canonicalContent)
    if (!computedSha.equals(expectedSha, ignoreCase = true)) {
      return validationError("integrity.sha256Checksum", "Space document SHA-256 checksum verification failed.")
    }

    val remoteMeta =
      driveMeta?.let { meta ->
        SpaceRemoteMetadata(
          spaceId = expectedSpaceId,
          remoteRevision = revision,
          remoteVersion = meta.version?.toString() ?: meta.headRevisionId,
          modifiedAtEpochMillis = meta.modifiedTimeEpochMillis,
          md5Checksum = meta.md5Checksum,
        )
      }

    return AppResult.Success(
      SpaceDocumentSnapshot(
        spaceId = expectedSpaceId,
        schemaVersion = schemaVersion,
        revision = revision,
        lastClientOperationId = lastClientOp,
        payloadSha256 = computedSha,
        serializedPayload = canonicalContent,
        updatedAtEpochMillis = updatedAtEpochMillis,
        remoteMetadata = remoteMeta,
      ),
    )
  }

  private fun validateSpacePayloadOwnershipAndCollections(
    expectedSpaceId: SpaceId,
    obj: JSONObject,
  ): AppResult<Unit> {
    if (obj.has("spaceId") && !obj.isNull("spaceId")) {
      val raw = obj.opt("spaceId") as? String
        ?: return validationError("spaceId", "'spaceId' must be a string.")
      val parsed =
        try {
          SpaceId(raw)
        } catch (ex: IllegalArgumentException) {
          return validationError("spaceId", "Invalid 'spaceId': ${ex.message}")
        }
      if (parsed != expectedSpaceId) {
        return AppResult.Failure(
          AppError.CrossSpaceViolation(
            expectedSpace = SpaceRef(expectedSpaceId.value),
            actualSpace = SpaceRef(parsed.value),
            message = "Payload 'spaceId' (${parsed.value}) does not match expected '${expectedSpaceId.value}'.",
          ),
        )
      }
    }

    if (obj.has("space") && !obj.isNull("space")) {
      val spaceHeader =
        obj.optJSONObject("space")
          ?: return validationError("space", "'space' header must be a JSON object.")
      val headerSpaceId = spaceHeader.optStringOrNull("spaceId")
      if (headerSpaceId != null && headerSpaceId != expectedSpaceId.value) {
        return AppResult.Failure(
          AppError.CrossSpaceViolation(
            expectedSpace = SpaceRef(expectedSpaceId.value),
            actualSpace = spaceRefOrNull(headerSpaceId),
            message = "Nested space.spaceId ('$headerSpaceId') does not match expected '${expectedSpaceId.value}'.",
          ),
        )
      }
    }

    for (collectionKey in listOf("accounts", "categories", "transactions")) {
      if (!obj.has(collectionKey) || obj.isNull(collectionKey)) continue
      val array =
        obj.optJSONArray(collectionKey)
          ?: return validationError(collectionKey, "'$collectionKey' must be a JSON array.")
      for (i in 0 until array.length()) {
        val item =
          array.optJSONObject(i)
            ?: return validationError("$collectionKey[$i]", "Element in '$collectionKey' must be a JSON object.")
        if (item.has("spaceId") && !item.isNull("spaceId")) {
          val itemSpace = item.opt("spaceId") as? String
            ?: return validationError("$collectionKey[$i].spaceId", "'spaceId' must be a string.")
          if (itemSpace != expectedSpaceId.value) {
            return AppResult.Failure(
              AppError.CrossSpaceViolation(
                expectedSpace = SpaceRef(expectedSpaceId.value),
                actualSpace = spaceRefOrNull(itemSpace),
                message = "Cross-Space record inside '$collectionKey[$i]': found '$itemSpace', expected '${expectedSpaceId.value}'.",
              ),
            )
          }
        }
      }
    }
    return AppResult.Success(Unit)
  }

  private fun parseStrictJsonObject(raw: String): JSONObject? =
    try {
      val trimmed = raw.trim()
      if (!trimmed.startsWith("{") || !trimmed.endsWith("}")) return null
      val tokener = JSONTokener(trimmed)
      val first = tokener.nextValue() as? JSONObject ?: return null
      while (tokener.more()) {
        val ch = tokener.nextClean()
        if (ch.code != 0) return null
      }
      first
    } catch (_: JSONException) {
      null
    }

  private fun canonicalizeJsonObject(obj: JSONObject): String {
    val sb = StringBuilder()
    appendCanonicalObject(sb, obj)
    return sb.toString()
  }

  private fun appendCanonicalValue(sb: StringBuilder, value: Any?) {
    when (value) {
      null, JSONObject.NULL -> sb.append("null")
      is JSONObject -> appendCanonicalObject(sb, value)
      is JSONArray -> appendCanonicalArray(sb, value)
      is Boolean, is Int, is Long, is Double, is Float, is Number -> sb.append(value.toString())
      is String -> sb.append(JSONObject.quote(value))
      else -> sb.append(JSONObject.quote(value.toString()))
    }
  }

  private fun appendCanonicalObject(sb: StringBuilder, obj: JSONObject) {
    val sortedKeys = ArrayList<String>()
    val it = obj.keys()
    while (it.hasNext()) {
      sortedKeys.add(it.next())
    }
    sortedKeys.sort()
    sb.append('{')
    for (idx in sortedKeys.indices) {
      if (idx > 0) sb.append(',')
      val key = sortedKeys[idx]
      sb.append(JSONObject.quote(key))
      sb.append(':')
      appendCanonicalValue(sb, obj.opt(key))
    }
    sb.append('}')
  }

  private fun appendCanonicalArray(sb: StringBuilder, array: JSONArray) {
    sb.append('[')
    for (i in 0 until array.length()) {
      if (i > 0) sb.append(',')
      appendCanonicalValue(sb, array.opt(i))
    }
    sb.append(']')
  }

  private fun copyObjectWithoutKey(source: JSONObject, excludedKey: String): JSONObject {
    val copy = JSONObject()
    val keys = source.keys()
    while (keys.hasNext()) {
      val k = keys.next()
      if (k != excludedKey) {
        copy.put(k, source.opt(k))
      }
    }
    return copy
  }

  private fun unwrapJsonValue(value: Any?): Any? =
    when (value) {
      null, JSONObject.NULL -> null
      is JSONObject -> {
        val map = LinkedHashMap<String, Any?>()
        val keys = value.keys()
        while (keys.hasNext()) {
          val k = keys.next()
          map[k] = unwrapJsonValue(value.opt(k))
        }
        map
      }
      is JSONArray -> {
        val list = ArrayList<Any?>(value.length())
        for (i in 0 until value.length()) {
          list.add(unwrapJsonValue(value.opt(i)))
        }
        list
      }
      else -> value
    }

  private fun wrapJsonValue(value: Any?): Any =
    when (value) {
      null -> JSONObject.NULL
      is Map<*, *> -> {
        val obj = JSONObject()
        for ((k, v) in value) {
          if (k is String) obj.put(k, wrapJsonValue(v))
        }
        obj
      }
      is List<*> -> {
        val arr = JSONArray()
        for (item in value) {
          arr.put(wrapJsonValue(item))
        }
        arr
      }
      else -> value
    }

  private fun JSONObject.optStringOrNull(key: String): String? {
    if (!has(key) || isNull(key)) return null
    val raw = opt(key) as? String ?: return null
    return raw.trim().ifBlank { null }
  }

  private fun parsePositiveInt(obj: JSONObject, key: String): Int? {
    val num = parseStrictLong(obj, key) ?: return null
    if (num <= 0L || num > Int.MAX_VALUE) return null
    return num.toInt()
  }

  private fun parseNonNegativeInt(obj: JSONObject, key: String): Int? {
    val num = parseStrictLong(obj, key) ?: return null
    if (num < 0L || num > Int.MAX_VALUE) return null
    return num.toInt()
  }

  private fun parsePositiveLong(obj: JSONObject, key: String): Long? {
    val num = parseStrictLong(obj, key) ?: return null
    return if (num > 0L) num else null
  }

  private fun parseNonNegativeLong(obj: JSONObject, key: String): Long? {
    val num = parseStrictLong(obj, key) ?: return null
    return if (num >= 0L) num else null
  }

  private fun parseStrictLong(obj: JSONObject, key: String): Long? {
    if (!obj.has(key) || obj.isNull(key)) return null
    val raw = obj.opt(key) ?: return null
    return when (raw) {
      is Int -> raw.toLong()
      is Long -> raw
      is Number -> {
        val d = raw.toDouble()
        if (d.isFinite() && d % 1.0 == 0.0) raw.toLong() else null
      }
      else -> null
    }
  }

  private fun validationError(field: String, message: String): AppResult.Failure =
    AppResult.Failure(AppError.ValidationError(field = field, message = message))

  private fun spaceRefOrNull(raw: String): SpaceRef? =
    try {
      SpaceRef(raw)
    } catch (_: IllegalArgumentException) {
      null
    }

  private val KNOWN_MANIFEST_ROOT_KEYS =
    setOf(
      "schemaVersion",
      "format",
      "ownerAccountId",
      "manifestRevision",
      "updatedAtUtc",
      "activeSpaceId",
      "spaces",
    )

  private val KNOWN_MANIFEST_ENTRY_KEYS =
    setOf(
      "spaceId",
      "name",
      "type",
      "currency",
      "primaryFileName",
      "driveFileId",
      "lastKnownRevision",
      "archived",
      "createdAtUtc",
      "updatedAtUtc",
    )

  private val HEX_CHARS = "0123456789abcdef".toCharArray()
}
