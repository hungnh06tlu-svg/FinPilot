package com.hungnh06tlu.finpilot.application.port

import com.hungnh06tlu.finpilot.application.contract.BackupKind
import com.hungnh06tlu.finpilot.application.contract.ContractIdValidator
import com.hungnh06tlu.finpilot.application.contract.SpaceKind
import com.hungnh06tlu.finpilot.domain.isolation.SpaceOwned
import com.hungnh06tlu.finpilot.domain.model.CurrencyCode
import com.hungnh06tlu.finpilot.domain.model.SpaceId
import java.util.Collections

/**
 * Strongly typed handle identifying a Space backup snapshot stored in AppDataFolder.
 */
@JvmInline
value class BackupHandle(val value: String) {
  init {
    ContractIdValidator.validate(value, "BackupHandle")
  }

  override fun toString(): String = value
}

// --- Space Repository Port Models (`space_<spaceId>.json`) ---

data class SpaceRemoteMetadata(
  override val spaceId: SpaceId,
  val remoteRevision: Long?,
  val remoteVersion: String?,
  val modifiedAtEpochMillis: Long?,
  val md5Checksum: String?,
) : SpaceOwned

data class SpaceDocumentSnapshot(
  override val spaceId: SpaceId,
  val schemaVersion: Int,
  val revision: Long,
  val lastClientOperationId: String?,
  val payloadSha256: String,
  val serializedPayload: String,
  val updatedAtEpochMillis: Long,
  val remoteMetadata: SpaceRemoteMetadata? = null,
) : SpaceOwned {
  init {
    require(schemaVersion > 0) { "schemaVersion must be positive, was $schemaVersion." }
    require(revision > 0) { "revision must be positive, was $revision." }
    require(payloadSha256.isNotBlank()) { "payloadSha256 must not be blank." }
    if (remoteMetadata != null) {
      require(remoteMetadata.spaceId == spaceId) {
        "remoteMetadata.spaceId (${remoteMetadata.spaceId}) must match spaceId ($spaceId)."
      }
    }
  }
}

data class SpaceDocumentWrite(
  override val spaceId: SpaceId,
  val schemaVersion: Int,
  val nextRevision: Long,
  val expectedRevision: Long?,
  val expectedRemoteVersion: String?,
  val clientOperationId: String,
  val payloadSha256: String,
  val serializedPayload: String,
  val updatedAtEpochMillis: Long,
) : SpaceOwned {
  init {
    require(schemaVersion > 0) { "schemaVersion must be positive, was $schemaVersion." }
    require(nextRevision > 0) { "nextRevision must be positive, was $nextRevision." }
    require(clientOperationId.isNotBlank()) { "clientOperationId must not be blank." }
    require(payloadSha256.isNotBlank()) { "payloadSha256 must not be blank." }
  }
}

data class SpaceDeletePrecondition(
  override val spaceId: SpaceId,
  val expectedRevision: Long?,
  val expectedRemoteVersion: String?,
) : SpaceOwned

// --- Manifest Repository Port Models (`manifest.json`) ---

data class ManifestSpaceEntry(
  override val spaceId: SpaceId,
  val name: String,
  val kind: SpaceKind,
  val currency: CurrencyCode = CurrencyCode.DEFAULT,
  val lastKnownRevision: Long,
  val archived: Boolean,
  val createdAtEpochMillis: Long,
  val updatedAtEpochMillis: Long,
) : SpaceOwned {
  init {
    require(name.isNotBlank()) { "ManifestSpaceEntry name must not be blank." }
    require(lastKnownRevision >= 0) { "lastKnownRevision must not be negative, was $lastKnownRevision." }
  }
}

class SpaceManifestSnapshot(
  val schemaVersion: Int,
  val manifestRevision: Long,
  val ownerAccountId: String,
  val activeSpaceId: SpaceId?,
  spaces: List<ManifestSpaceEntry>,
  val updatedAtEpochMillis: Long,
) {
  val spaces: List<ManifestSpaceEntry> = Collections.unmodifiableList(spaces.toList())

  init {
    require(schemaVersion > 0) { "schemaVersion must be positive, was $schemaVersion." }
    require(manifestRevision >= 0) { "manifestRevision must not be negative, was $manifestRevision." }
    require(ownerAccountId.isNotBlank()) { "ownerAccountId must not be blank." }
    val distinctIds = this.spaces.mapTo(HashSet()) { it.spaceId }
    require(distinctIds.size == this.spaces.size) {
      "SpaceManifestSnapshot must not contain duplicate spaceId entries."
    }
  }

  override fun equals(other: Any?): Boolean =
    this === other ||
      (other is SpaceManifestSnapshot &&
        schemaVersion == other.schemaVersion &&
        manifestRevision == other.manifestRevision &&
        ownerAccountId == other.ownerAccountId &&
        activeSpaceId == other.activeSpaceId &&
        spaces == other.spaces &&
        updatedAtEpochMillis == other.updatedAtEpochMillis)

  override fun hashCode(): Int {
    var result = schemaVersion
    result = 31 * result + manifestRevision.hashCode()
    result = 31 * result + ownerAccountId.hashCode()
    result = 31 * result + (activeSpaceId?.hashCode() ?: 0)
    result = 31 * result + spaces.hashCode()
    result = 31 * result + updatedAtEpochMillis.hashCode()
    return result
  }

  override fun toString(): String =
    "SpaceManifestSnapshot(schemaVersion=$schemaVersion, manifestRevision=$manifestRevision, " +
      "ownerAccountId=$ownerAccountId, activeSpaceId=$activeSpaceId, spaces=$spaces, " +
      "updatedAtEpochMillis=$updatedAtEpochMillis)"
}

class SpaceManifestWrite(
  val schemaVersion: Int,
  val nextManifestRevision: Long,
  val expectedManifestRevision: Long?,
  val ownerAccountId: String,
  val activeSpaceId: SpaceId?,
  spaces: List<ManifestSpaceEntry>,
  val updatedAtEpochMillis: Long,
) {
  val spaces: List<ManifestSpaceEntry> = Collections.unmodifiableList(spaces.toList())

  init {
    require(schemaVersion > 0) { "schemaVersion must be positive, was $schemaVersion." }
    require(nextManifestRevision > 0) { "nextManifestRevision must be positive, was $nextManifestRevision." }
    require(ownerAccountId.isNotBlank()) { "ownerAccountId must not be blank." }
    val distinctIds = this.spaces.mapTo(HashSet()) { it.spaceId }
    require(distinctIds.size == this.spaces.size) {
      "SpaceManifestWrite must not contain duplicate spaceId entries."
    }
  }

  override fun equals(other: Any?): Boolean =
    this === other ||
      (other is SpaceManifestWrite &&
        schemaVersion == other.schemaVersion &&
        nextManifestRevision == other.nextManifestRevision &&
        expectedManifestRevision == other.expectedManifestRevision &&
        ownerAccountId == other.ownerAccountId &&
        activeSpaceId == other.activeSpaceId &&
        spaces == other.spaces &&
        updatedAtEpochMillis == other.updatedAtEpochMillis)

  override fun hashCode(): Int {
    var result = schemaVersion
    result = 31 * result + nextManifestRevision.hashCode()
    result = 31 * result + (expectedManifestRevision?.hashCode() ?: 0)
    result = 31 * result + ownerAccountId.hashCode()
    result = 31 * result + (activeSpaceId?.hashCode() ?: 0)
    result = 31 * result + spaces.hashCode()
    result = 31 * result + updatedAtEpochMillis.hashCode()
    return result
  }

  override fun toString(): String =
    "SpaceManifestWrite(schemaVersion=$schemaVersion, nextManifestRevision=$nextManifestRevision, " +
      "expectedManifestRevision=$expectedManifestRevision, ownerAccountId=$ownerAccountId, " +
      "activeSpaceId=$activeSpaceId, spaces=$spaces, updatedAtEpochMillis=$updatedAtEpochMillis)"
}

// --- Backup Repository Port Models (`backup_<spaceId>_*.json`) ---

data class SpaceBackupDescriptor(
  val backupHandle: BackupHandle,
  override val spaceId: SpaceId,
  val kind: BackupKind,
  val sourceRevision: Long,
  val schemaVersion: Int,
  val payloadSha256: String,
  val createdAtEpochMillis: Long,
) : SpaceOwned {
  init {
    require(sourceRevision >= 0) { "sourceRevision must not be negative, was $sourceRevision." }
    require(schemaVersion > 0) { "schemaVersion must be positive, was $schemaVersion." }
    require(payloadSha256.isNotBlank()) { "payloadSha256 must not be blank." }
  }
}

data class CreateSpaceBackupRequest(
  override val spaceId: SpaceId,
  val kind: BackupKind,
  val sourceRevision: Long,
  val schemaVersion: Int,
  val payloadSha256: String,
  val serializedPayload: String,
  val createdAtEpochMillis: Long,
) : SpaceOwned {
  init {
    require(sourceRevision >= 0) { "sourceRevision must not be negative, was $sourceRevision." }
    require(schemaVersion > 0) { "schemaVersion must be positive, was $schemaVersion." }
    require(payloadSha256.isNotBlank()) { "payloadSha256 must not be blank." }
  }
}

data class SpaceBackupSnapshot(
  val descriptor: SpaceBackupDescriptor,
  val serializedPayload: String,
) : SpaceOwned {
  override val spaceId: SpaceId
    get() = descriptor.spaceId
}

// --- Optional Non-Authoritative Local Cache Port Models (`DATA_STORAGE_CONTRACT.md` §5) ---

enum class CacheInvalidationReason {
  ACCOUNT_SWITCH,
  SIGN_OUT,
  SPACE_SWITCH,
  INTEGRITY_MISMATCH,
  RESTORE_COMPLETED,
  MANUAL_CLEAR,
}

data class CachedSpaceEntry(
  override val spaceId: SpaceId,
  val cachedRevision: Long,
  val schemaVersion: Int,
  val driveModifiedTimeEpochMillis: Long?,
  val driveMd5Checksum: String?,
  val payloadSha256: String,
  val serializedPayload: String,
  val cachedAtEpochMillis: Long,
) : SpaceOwned {
  init {
    require(cachedRevision >= 0) { "cachedRevision must not be negative, was $cachedRevision." }
    require(schemaVersion > 0) { "schemaVersion must be positive, was $schemaVersion." }
    require(payloadSha256.isNotBlank()) { "payloadSha256 must not be blank." }
  }
}

// --- Auth Gateway Port Models (`ADR-004`, `DRIVE_SYNC_RULES.md` §1) ---

enum class DriveScopeStatus {
  GRANTED,
  MISSING,
  REVOKED_OR_EXPIRED,
}

enum class AccountMatchStatus {
  MATCHED,
  MISMATCH,
  NOT_SIGNED_IN,
  DRIVE_SCOPE_MISSING,
  UNVERIFIED,
}

data class AuthenticatedAccount(
  val accountId: String,
  val email: String?,
  val displayName: String?,
) {
  init {
    require(accountId.isNotBlank()) { "accountId must not be blank." }
  }
}

data class AuthSessionSnapshot(
  val signedInAccount: AuthenticatedAccount?,
  val driveScopeStatus: DriveScopeStatus,
  val driveAccountId: String?,
  val accountMatchStatus: AccountMatchStatus,
  val driveAccountEmail: String? = null,
) {
  val isReadyForDriveIo: Boolean
    get() {
      if (signedInAccount == null ||
        driveScopeStatus != DriveScopeStatus.GRANTED ||
        accountMatchStatus != AccountMatchStatus.MATCHED
      ) {
        return false
      }
      val idMatched = !driveAccountId.isNullOrBlank() && driveAccountId == signedInAccount.accountId
      val emailMatched =
        !driveAccountEmail.isNullOrBlank() &&
          !signedInAccount.email.isNullOrBlank() &&
          driveAccountEmail.trim().equals(signedInAccount.email.trim(), ignoreCase = true)
      return idMatched || emailMatched
    }
}
