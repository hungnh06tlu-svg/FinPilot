package com.hungnh06tlu.finpilot.application.port

import com.hungnh06tlu.finpilot.application.contract.AppError
import com.hungnh06tlu.finpilot.application.contract.AppResult
import com.hungnh06tlu.finpilot.application.contract.BackupKind
import com.hungnh06tlu.finpilot.application.contract.FinPilotApplicationApi
import com.hungnh06tlu.finpilot.application.contract.SpaceKind
import com.hungnh06tlu.finpilot.application.contract.SpaceRef
import com.hungnh06tlu.finpilot.domain.model.CurrencyCode
import com.hungnh06tlu.finpilot.domain.model.SpaceId
import java.io.File
import kotlin.coroutines.Continuation
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.startCoroutine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RepositoryPortsAndIsolationTest {

  private fun <T> runSuspend(block: suspend () -> T): T {
    var outcome: Result<T>? = null
    block.startCoroutine(
      object : Continuation<T> {
        override val context = EmptyCoroutineContext

        override fun resumeWith(result: Result<T>) {
          outcome = result
        }
      },
    )
    return outcome!!.getOrThrow()
  }

  @Test
  fun spaceScopedRepositoryMethodsRequireExplicitSpaceIdAndManifestSeparatesGlobalOps() {
    val spaceMethods = SpaceRepository::class.java.declaredMethods
    assertTrue(spaceMethods.isNotEmpty())
    for (method in spaceMethods) {
      assertTrue(
        "SpaceRepository.${method.name} must require SpaceId",
        method.parameterTypes.any { it == String::class.java || it == SpaceId::class.java } &&
          method.parameterTypes.firstOrNull()?.let { it == String::class.java || it == SpaceId::class.java } == true,
      )
    }

    val backupMethods = BackupRepository::class.java.declaredMethods
    assertTrue(backupMethods.isNotEmpty())
    for (method in backupMethods) {
      assertTrue(
        "BackupRepository.${method.name} must require SpaceId",
        method.parameterTypes.firstOrNull()?.let { it == String::class.java || it == SpaceId::class.java } == true,
      )
    }

    val manifestMethods = ManifestRepository::class.java.declaredMethods
    val manifestLogicalNames = manifestMethods.map { it.name.substringBefore('-') }.toSet()
    assertEquals(
      setOf("loadGlobalManifest", "saveGlobalManifest", "getSpaceEntry", "upsertSpaceEntry", "removeSpaceEntry", "setActiveSpace"),
      manifestLogicalNames,
    )
    val loadGlobal = manifestMethods.single { it.name == "loadGlobalManifest" }
    assertEquals(1, loadGlobal.parameterTypes.size) // Continuation only, no SpaceId
    for (scopedName in listOf("getSpaceEntry", "upsertSpaceEntry", "removeSpaceEntry", "setActiveSpace")) {
      val method = manifestMethods.single { it.name.substringBefore('-') == scopedName }
      val firstParam = method.parameterTypes.firstOrNull()
      assertTrue(
        "ManifestRepository.$scopedName must take SpaceId first",
        firstParam == String::class.java || firstParam == SpaceId::class.java,
      )
    }

    val cacheMethods = LocalCachePort::class.java.declaredMethods
    for (scopedName in listOf("readSpaceCache", "writeSpaceCache", "invalidateSpaceCache")) {
      val method = cacheMethods.single { it.name.substringBefore('-') == scopedName }
      val firstParam = method.parameterTypes.firstOrNull()
      assertTrue(
        "LocalCachePort.$scopedName must take SpaceId first",
        firstParam == String::class.java || firstParam == SpaceId::class.java,
      )
    }
    val purgeMethod = cacheMethods.single { it.name == "purgeAllCaches" }
    assertEquals(
      listOf(CacheInvalidationReason::class.java, Continuation::class.java),
      purgeMethod.parameterTypes.toList(),
    )
  }

  @Test
  fun authGatewayRemainsAccountAndSessionScopedWithoutSpaceCoupling() {
    for (method in AuthGateway::class.java.declaredMethods) {
      for (param in method.parameterTypes) {
        assertFalse(
          "AuthGateway.${method.name} must not accept SpaceId/SpaceRef",
          param == SpaceId::class.java || param == SpaceRef::class.java,
        )
      }
    }

    val matched =
      AuthSessionSnapshot(
        signedInAccount = AuthenticatedAccount("sub-123", "owner@example.com", "Owner"),
        driveScopeStatus = DriveScopeStatus.GRANTED,
        driveAccountId = "sub-123",
        accountMatchStatus = AccountMatchStatus.MATCHED,
      )
    assertTrue(matched.isReadyForDriveIo)

    val mismatched =
      AuthSessionSnapshot(
        signedInAccount = AuthenticatedAccount("sub-123", "owner@example.com", "Owner"),
        driveScopeStatus = DriveScopeStatus.GRANTED,
        driveAccountId = "sub-999",
        accountMatchStatus = AccountMatchStatus.MISMATCH,
      )
    assertFalse(mismatched.isReadyForDriveIo)

    val missingScope =
      AuthSessionSnapshot(
        signedInAccount = AuthenticatedAccount("sub-123", "owner@example.com", "Owner"),
        driveScopeStatus = DriveScopeStatus.MISSING,
        driveAccountId = null,
        accountMatchStatus = AccountMatchStatus.DRIVE_SCOPE_MISSING,
      )
    assertFalse(missingScope.isReadyForDriveIo)

    val matchedByVerifiedEmail =
      AuthSessionSnapshot(
        signedInAccount = AuthenticatedAccount("sub-123", "owner@example.com", "Owner"),
        driveScopeStatus = DriveScopeStatus.GRANTED,
        driveAccountId = "perm-xyz",
        accountMatchStatus = AccountMatchStatus.MATCHED,
        driveAccountEmail = "OWNER@example.com",
      )
    assertTrue(matchedByVerifiedEmail.isReadyForDriveIo)

    val mismatchedEmailEvenIfFlagged =
      AuthSessionSnapshot(
        signedInAccount = AuthenticatedAccount("sub-123", "owner@example.com", "Owner"),
        driveScopeStatus = DriveScopeStatus.GRANTED,
        driveAccountId = "perm-xyz",
        accountMatchStatus = AccountMatchStatus.MATCHED,
        driveAccountEmail = "other@example.com",
      )
    assertFalse(mismatchedEmailEvenIfFlagged.isReadyForDriveIo)
  }

  @Test
  fun portSpaceGuardAcceptsMatchingSpaceAndRejectsCrossSpaceOrMissingOwnership() {
    val spaceA = SpaceId("space_a")
    val spaceB = SpaceId("space_b")
    val entryA =
      ManifestSpaceEntry(
        spaceId = spaceA,
        name = "Personal",
        kind = SpaceKind.PERSONAL,
        currency = CurrencyCode.VND,
        lastKnownRevision = 1L,
        archived = false,
        createdAtEpochMillis = 1_000L,
        updatedAtEpochMillis = 1_000L,
      )

    val ok = PortSpaceGuard.verifySpaceOwnership(spaceA, entryA, "ManifestSpaceEntry")
    assertTrue(ok.isSuccess)
    assertEquals(spaceA, ok.getOrNull())

    val mismatch = PortSpaceGuard.verifySpaceOwnership(spaceB, entryA, "ManifestSpaceEntry")
    assertTrue(mismatch.isFailure)
    val crossErr = mismatch.errorOrNull() as AppError.CrossSpaceViolation
    assertEquals(SpaceRef("space_b"), crossErr.expectedSpace)
    assertEquals(SpaceRef("space_a"), crossErr.actualSpace)

    val missing = PortSpaceGuard.verifySpaceOwnership(spaceA, null, "ManifestSpaceEntry")
    assertTrue(missing.isFailure)
    assertTrue(missing.errorOrNull() is AppError.ValidationError)
  }

  @Test
  fun fakeSpaceBackupAndCachePortsEnforceIsolationAndNonAuthoritativeCacheSemantics() {
    val spaceA = SpaceId("space_a")
    val spaceB = SpaceId("space_b")

    val spaceRepo = InMemorySpaceRepoDouble()
    val manifestRepo = InMemoryManifestRepoDouble()
    val backupRepo = InMemoryBackupRepoDouble()
    val cachePort = InMemoryNonAuthoritativeCacheDouble()

    val docA =
      SpaceDocumentWrite(
        spaceId = spaceA,
        schemaVersion = 1,
        nextRevision = 1L,
        expectedRevision = null,
        expectedRemoteVersion = null,
        clientOperationId = "op-1",
        payloadSha256 = "sha256-a",
        serializedPayload = "{\"spaceId\":\"space_a\"}",
        updatedAtEpochMillis = 100L,
      )
    val crossWriteResult = runSuspend { spaceRepo.saveSpace(spaceB, docA) }
    assertTrue(crossWriteResult.isFailure)
    assertTrue(crossWriteResult.errorOrNull() is AppError.CrossSpaceViolation)
    assertFalse(runSuspend { spaceRepo.exists(spaceB) }.getOrNull() == true)

    val validSave = runSuspend { spaceRepo.saveSpace(spaceA, docA) }
    assertTrue(validSave.isSuccess)
    assertEquals(spaceA, validSave.getOrNull()?.spaceId)

    val entryA =
      ManifestSpaceEntry(
        spaceId = spaceA,
        name = "Personal",
        kind = SpaceKind.PERSONAL,
        currency = CurrencyCode.VND,
        lastKnownRevision = 1L,
        archived = false,
        createdAtEpochMillis = 100L,
        updatedAtEpochMillis = 100L,
      )
    assertTrue(runSuspend { manifestRepo.upsertSpaceEntry(spaceB, entryA, null) }.errorOrNull() is AppError.CrossSpaceViolation)
    assertTrue(runSuspend { manifestRepo.upsertSpaceEntry(spaceA, entryA, null) }.isSuccess)
    assertEquals(entryA, runSuspend { manifestRepo.getSpaceEntry(spaceA) }.getOrNull())

    val backupReqA =
      CreateSpaceBackupRequest(
        spaceId = spaceA,
        kind = BackupKind.PRE_RESTORE,
        sourceRevision = 1L,
        schemaVersion = 1,
        payloadSha256 = "sha256-a",
        serializedPayload = "{\"spaceId\":\"space_a\"}",
        createdAtEpochMillis = 200L,
      )
    assertTrue(runSuspend { backupRepo.createSpaceBackup(spaceB, backupReqA) }.errorOrNull() is AppError.CrossSpaceViolation)
    val createdBackup = runSuspend { backupRepo.createSpaceBackup(spaceA, backupReqA) }.getOrNull()!!
    assertEquals(1, runSuspend { backupRepo.listSpaceBackups(spaceA) }.getOrNull()?.size)
    assertEquals(0, runSuspend { backupRepo.listSpaceBackups(spaceB) }.getOrNull()?.size)
    assertTrue(runSuspend { backupRepo.loadSpaceBackup(spaceB, createdBackup.backupHandle) }.errorOrNull() is AppError.NotFoundError)

    val cacheEntryA =
      CachedSpaceEntry(
        spaceId = spaceA,
        cachedRevision = 1L,
        schemaVersion = 1,
        driveModifiedTimeEpochMillis = 200L,
        driveMd5Checksum = "md5-a",
        payloadSha256 = "sha256-a",
        serializedPayload = "{\"spaceId\":\"space_a\"}",
        cachedAtEpochMillis = 210L,
      )
    assertTrue(runSuspend { cachePort.writeSpaceCache(spaceB, cacheEntryA) }.errorOrNull() is AppError.CrossSpaceViolation)
    assertTrue(runSuspend { cachePort.writeSpaceCache(spaceA, cacheEntryA) }.isSuccess)
    assertEquals(cacheEntryA, runSuspend { cachePort.readSpaceCache(spaceA) }.getOrNull())
    assertTrue(runSuspend { cachePort.invalidateSpaceCache(spaceA, CacheInvalidationReason.INTEGRITY_MISMATCH) }.isSuccess)
    assertNull(runSuspend { cachePort.readSpaceCache(spaceA) }.getOrNull())

    assertTrue(runSuspend { cachePort.writeSpaceCache(spaceA, cacheEntryA) }.isSuccess)
    assertTrue(runSuspend { cachePort.purgeAllCaches(CacheInvalidationReason.ACCOUNT_SWITCH) }.isSuccess)
    assertNull(runSuspend { cachePort.readSpaceCache(spaceA) }.getOrNull())
  }

  @Test
  fun presentationContractAndAppSourcesDoNotExposeOrImportPortsOrDomain() {
    for (method in FinPilotApplicationApi::class.java.methods) {
      val returnName = method.returnType.name
      assertFalse(
        "Presentation API must not expose port type: $returnName",
        returnName.startsWith("com.hungnh06tlu.finpilot.application.port."),
      )
      for (param in method.parameterTypes) {
        val paramName = param.name
        assertFalse(
          "Presentation API must not accept port type: $paramName",
          paramName.startsWith("com.hungnh06tlu.finpilot.application.port."),
        )
      }
    }

    var current: File? = File(".").canonicalFile
    while (current != null && !File(current, "settings.gradle.kts").exists()) {
      current = current.parentFile
    }
    val root = requireNotNull(current) { "Could not locate project root" }
    val appSources = File(root, "app/src/main").walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
    assertTrue(appSources.isNotEmpty())
    for (file in appSources) {
      val lines = file.readLines()
      val isCompositionRoot =
        file.invariantSeparatorsPath.contains("/app/src/main/java/com/hungnh06tlu/finpilot/composition/")
      val forbidden =
        if (isCompositionRoot) {
          // Per ADR-019, composition root wires Infrastructure implementations to Application ports,
          // while remaining barred from Domain UI bypasses, Drive REST APIs, and Firebase.
          listOf(
            "import com.hungnh06tlu.finpilot.domain.",
            "import com.google.firebase.",
            "import com.google.api.services.drive.",
          )
        } else {
          listOf(
            "import com.hungnh06tlu.finpilot.application.port.",
            "import com.hungnh06tlu.finpilot.domain.",
            "import com.hungnh06tlu.finpilot.infrastructure.",
          )
        }
      for (prefix in forbidden) {
        assertTrue(
          "Forbidden import $prefix in ${file.path}",
          lines.none { it.trim().startsWith(prefix) },
        )
      }
    }
  }

  private class InMemorySpaceRepoDouble : SpaceRepository {
    private val store = LinkedHashMap<SpaceId, SpaceDocumentSnapshot>()

    override suspend fun loadSpace(spaceId: SpaceId): AppResult<SpaceDocumentSnapshot?> =
      AppResult.Success(store[spaceId])

    override suspend fun exists(spaceId: SpaceId): AppResult<Boolean> =
      AppResult.Success(store.containsKey(spaceId))

    override suspend fun fetchRemoteMetadata(spaceId: SpaceId): AppResult<SpaceRemoteMetadata?> =
      AppResult.Success(store[spaceId]?.remoteMetadata)

    override suspend fun saveSpace(spaceId: SpaceId, document: SpaceDocumentWrite): AppResult<SpaceDocumentSnapshot> {
      val guard = PortSpaceGuard.verifySpaceOwnership(spaceId, document, "SpaceDocumentWrite")
      if (guard is AppResult.Failure) return guard
      val snapshot =
        SpaceDocumentSnapshot(
          spaceId = spaceId,
          schemaVersion = document.schemaVersion,
          revision = document.nextRevision,
          lastClientOperationId = document.clientOperationId,
          payloadSha256 = document.payloadSha256,
          serializedPayload = document.serializedPayload,
          updatedAtEpochMillis = document.updatedAtEpochMillis,
        )
      store[spaceId] = snapshot
      return AppResult.Success(snapshot)
    }

    override suspend fun deleteSpaceData(spaceId: SpaceId, precondition: SpaceDeletePrecondition): AppResult<Unit> {
      val guard = PortSpaceGuard.verifySpaceOwnership(spaceId, precondition, "SpaceDeletePrecondition")
      if (guard is AppResult.Failure) return guard
      store.remove(spaceId)
      return AppResult.Success(Unit)
    }
  }

  private class InMemoryManifestRepoDouble : ManifestRepository {
    private var snapshot: SpaceManifestSnapshot? = null

    override suspend fun loadGlobalManifest(): AppResult<SpaceManifestSnapshot?> = AppResult.Success(snapshot)

    override suspend fun saveGlobalManifest(manifest: SpaceManifestWrite): AppResult<SpaceManifestSnapshot> {
      val next =
        SpaceManifestSnapshot(
          schemaVersion = manifest.schemaVersion,
          manifestRevision = manifest.nextManifestRevision,
          ownerAccountId = manifest.ownerAccountId,
          activeSpaceId = manifest.activeSpaceId,
          spaces = manifest.spaces,
          updatedAtEpochMillis = manifest.updatedAtEpochMillis,
        )
      snapshot = next
      return AppResult.Success(next)
    }

    override suspend fun getSpaceEntry(spaceId: SpaceId): AppResult<ManifestSpaceEntry?> =
      AppResult.Success(snapshot?.spaces?.firstOrNull { it.spaceId == spaceId })

    override suspend fun upsertSpaceEntry(
      spaceId: SpaceId,
      entry: ManifestSpaceEntry,
      expectedManifestRevision: Long?,
    ): AppResult<SpaceManifestSnapshot> {
      val guard = PortSpaceGuard.verifySpaceOwnership(spaceId, entry, "ManifestSpaceEntry")
      if (guard is AppResult.Failure) return guard
      val current = snapshot
      val updatedEntries = (current?.spaces ?: emptyList()).filterNot { it.spaceId == spaceId } + entry
      val next =
        SpaceManifestSnapshot(
          schemaVersion = 1,
          manifestRevision = (current?.manifestRevision ?: 0L) + 1L,
          ownerAccountId = current?.ownerAccountId ?: "sub-123",
          activeSpaceId = current?.activeSpaceId ?: spaceId,
          spaces = updatedEntries,
          updatedAtEpochMillis = entry.updatedAtEpochMillis,
        )
      snapshot = next
      return AppResult.Success(next)
    }

    override suspend fun removeSpaceEntry(spaceId: SpaceId, expectedManifestRevision: Long?): AppResult<SpaceManifestSnapshot> {
      val current = snapshot ?: return AppResult.Failure(
        AppError.NotFoundError(
          com.hungnh06tlu.finpilot.application.contract.ResourceKind.SPACE,
          spaceId.value,
          "Manifest not initialized",
        ),
      )
      val next =
        SpaceManifestSnapshot(
          schemaVersion = current.schemaVersion,
          manifestRevision = current.manifestRevision + 1L,
          ownerAccountId = current.ownerAccountId,
          activeSpaceId = if (current.activeSpaceId == spaceId) null else current.activeSpaceId,
          spaces = current.spaces.filterNot { it.spaceId == spaceId },
          updatedAtEpochMillis = current.updatedAtEpochMillis + 1L,
        )
      snapshot = next
      return AppResult.Success(next)
    }

    override suspend fun setActiveSpace(spaceId: SpaceId, expectedManifestRevision: Long?): AppResult<SpaceManifestSnapshot> {
      val current = snapshot ?: return AppResult.Failure(
        AppError.NotFoundError(
          com.hungnh06tlu.finpilot.application.contract.ResourceKind.SPACE,
          spaceId.value,
          "Manifest not initialized",
        ),
      )
      val next =
        SpaceManifestSnapshot(
          schemaVersion = current.schemaVersion,
          manifestRevision = current.manifestRevision + 1L,
          ownerAccountId = current.ownerAccountId,
          activeSpaceId = spaceId,
          spaces = current.spaces,
          updatedAtEpochMillis = current.updatedAtEpochMillis + 1L,
        )
      snapshot = next
      return AppResult.Success(next)
    }
  }

  private class InMemoryBackupRepoDouble : BackupRepository {
    private val perSpace = LinkedHashMap<SpaceId, MutableList<SpaceBackupSnapshot>>()
    private var seq = 0

    override suspend fun listSpaceBackups(spaceId: SpaceId): AppResult<List<SpaceBackupDescriptor>> =
      AppResult.Success((perSpace[spaceId] ?: emptyList()).map { it.descriptor })

    override suspend fun createSpaceBackup(
      spaceId: SpaceId,
      request: CreateSpaceBackupRequest,
    ): AppResult<SpaceBackupDescriptor> {
      val guard = PortSpaceGuard.verifySpaceOwnership(spaceId, request, "CreateSpaceBackupRequest")
      if (guard is AppResult.Failure) return guard
      seq += 1
      val descriptor =
        SpaceBackupDescriptor(
          backupHandle = BackupHandle("bkp_$seq"),
          spaceId = spaceId,
          kind = request.kind,
          sourceRevision = request.sourceRevision,
          schemaVersion = request.schemaVersion,
          payloadSha256 = request.payloadSha256,
          createdAtEpochMillis = request.createdAtEpochMillis,
        )
      perSpace.getOrPut(spaceId) { mutableListOf() }.add(SpaceBackupSnapshot(descriptor, request.serializedPayload))
      return AppResult.Success(descriptor)
    }

    override suspend fun loadSpaceBackup(spaceId: SpaceId, backupHandle: BackupHandle): AppResult<SpaceBackupSnapshot> {
      val hit = perSpace[spaceId]?.firstOrNull { it.descriptor.backupHandle == backupHandle }
        ?: return AppResult.Failure(
          AppError.NotFoundError(
            com.hungnh06tlu.finpilot.application.contract.ResourceKind.BACKUP,
            backupHandle.value,
            "Backup not found in Space '${spaceId.value}'.",
          ),
        )
      return AppResult.Success(hit)
    }

    override suspend fun deleteSpaceBackup(spaceId: SpaceId, backupHandle: BackupHandle): AppResult<Unit> {
      perSpace[spaceId]?.removeAll { it.descriptor.backupHandle == backupHandle }
      return AppResult.Success(Unit)
    }
  }

  private class InMemoryNonAuthoritativeCacheDouble : LocalCachePort {
    private val entries = LinkedHashMap<SpaceId, CachedSpaceEntry>()

    override suspend fun readSpaceCache(spaceId: SpaceId): AppResult<CachedSpaceEntry?> =
      AppResult.Success(entries[spaceId])

    override suspend fun writeSpaceCache(spaceId: SpaceId, entry: CachedSpaceEntry): AppResult<Unit> {
      val guard = PortSpaceGuard.verifySpaceOwnership(spaceId, entry, "CachedSpaceEntry")
      if (guard is AppResult.Failure) return guard
      entries[spaceId] = entry
      return AppResult.Success(Unit)
    }

    override suspend fun invalidateSpaceCache(spaceId: SpaceId, reason: CacheInvalidationReason): AppResult<Unit> {
      entries.remove(spaceId)
      return AppResult.Success(Unit)
    }

    override suspend fun purgeAllCaches(reason: CacheInvalidationReason): AppResult<Unit> {
      entries.clear()
      return AppResult.Success(Unit)
    }
  }
}
