package com.hungnh06tlu.finpilot.infrastructure.drive

import com.hungnh06tlu.finpilot.application.contract.AppError
import com.hungnh06tlu.finpilot.application.contract.AuthFailureReason
import com.hungnh06tlu.finpilot.application.contract.ConflictReason
import com.hungnh06tlu.finpilot.application.contract.ResourceKind
import com.hungnh06tlu.finpilot.application.contract.SpaceKind
import com.hungnh06tlu.finpilot.application.port.ManifestSpaceEntry
import com.hungnh06tlu.finpilot.application.port.SpaceManifestWrite
import com.hungnh06tlu.finpilot.domain.model.CurrencyCode
import com.hungnh06tlu.finpilot.domain.model.SpaceId
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DriveManifestRepositoryTest {

  private val ownerAccountId = "sub-owner-001"
  private val spacePersonal = SpaceId("space_personal")
  private val spaceFamily = SpaceId("space_family")

  @Test
  fun createLoadUpdateGetUpsertRemoveAndSetActiveSpaceLifecycle() = runTest {
    val auth = FakeAuthSessionAndTokenProvider()
    val fakeDrive = InMemoryFakeDriveAppDataClient()
    val repo = DriveManifestRepository(auth, auth, fakeDrive)

    // Missing manifest handling
    val missing = repo.loadGlobalManifest()
    assertTrue(missing.isSuccess)
    assertNull(missing.getOrNull())
    assertNull(repo.getSpaceEntry(spacePersonal).getOrNull())
    assertTrue(repo.removeSpaceEntry(spacePersonal, null).errorOrNull() is AppError.NotFoundError)
    assertTrue(repo.setActiveSpace(spacePersonal, null).errorOrNull() is AppError.NotFoundError)

    // Create global manifest
    val entry1 =
      ManifestSpaceEntry(
        spaceId = spacePersonal,
        name = "Personal",
        kind = SpaceKind.PERSONAL,
        currency = CurrencyCode.VND,
        lastKnownRevision = 1L,
        archived = false,
        createdAtEpochMillis = 1_765_840_000_000L,
        updatedAtEpochMillis = 1_765_840_000_000L,
      )
    val initialWrite =
      SpaceManifestWrite(
        schemaVersion = 1,
        nextManifestRevision = 1L,
        expectedManifestRevision = null,
        ownerAccountId = ownerAccountId,
        activeSpaceId = spacePersonal,
        spaces = listOf(entry1),
        updatedAtEpochMillis = 1_765_840_000_000L,
      )
    val created = repo.saveGlobalManifest(initialWrite)
    assertTrue(created.isSuccess)
    assertEquals(1L, created.getOrNull()?.manifestRevision)
    assertEquals(listOf(DriveAppDataConstants.APP_DATA_FOLDER), fakeDrive.lastCreatedParents)

    // Load global manifest and getSpaceEntry
    val loaded = repo.loadGlobalManifest()
    assertEquals(created.getOrNull(), loaded.getOrNull())
    assertEquals(entry1, repo.getSpaceEntry(spacePersonal).getOrNull())
    assertNull(repo.getSpaceEntry(spaceFamily).getOrNull())

    // Upsert second space entry
    val entry2 =
      ManifestSpaceEntry(
        spaceId = spaceFamily,
        name = "Family Budget",
        kind = SpaceKind.FAMILY,
        currency = CurrencyCode("USD"),
        lastKnownRevision = 3L,
        archived = false,
        createdAtEpochMillis = 1_765_841_000_000L,
        updatedAtEpochMillis = 1_765_841_000_000L,
      )
    val upserted = repo.upsertSpaceEntry(spaceFamily, entry2, expectedManifestRevision = 1L)
    assertTrue(upserted.isSuccess)
    assertEquals(2L, upserted.getOrNull()?.manifestRevision)
    assertEquals(2, upserted.getOrNull()?.spaces?.size)
    assertEquals(spacePersonal, upserted.getOrNull()?.activeSpaceId)

    // Set active space
    val switched = repo.setActiveSpace(spaceFamily, expectedManifestRevision = 2L)
    assertTrue(switched.isSuccess)
    assertEquals(3L, switched.getOrNull()?.manifestRevision)
    assertEquals(spaceFamily, switched.getOrNull()?.activeSpaceId)

    // Update manifest via saveGlobalManifest
    val updatedEntry1 = entry1.copy(name = "Personal Updated", updatedAtEpochMillis = 1_765_842_000_000L)
    val savedUpdate =
      repo.saveGlobalManifest(
        SpaceManifestWrite(
          schemaVersion = 1,
          nextManifestRevision = 4L,
          expectedManifestRevision = 3L,
          ownerAccountId = ownerAccountId,
          activeSpaceId = spaceFamily,
          spaces = listOf(updatedEntry1, entry2),
          updatedAtEpochMillis = 1_765_842_000_000L,
        ),
      )
    assertTrue(savedUpdate.isSuccess)
    assertEquals(4L, savedUpdate.getOrNull()?.manifestRevision)
    assertEquals("Personal Updated", repo.getSpaceEntry(spacePersonal).getOrNull()?.name)

    // Remove active space entry -> clears activeSpaceId to null without touching remaining entry
    val removed = repo.removeSpaceEntry(spaceFamily, expectedManifestRevision = 4L)
    assertTrue(removed.isSuccess)
    assertEquals(5L, removed.getOrNull()?.manifestRevision)
    assertNull(removed.getOrNull()?.activeSpaceId)
    assertEquals(listOf(updatedEntry1), removed.getOrNull()?.spaces)
  }

  @Test
  fun rejectsInvalidExpectedRevisionCrossSpaceUpsertMissingActiveTargetAndDuplicateManifest() = runTest {
    val auth = FakeAuthSessionAndTokenProvider()
    val fakeDrive = InMemoryFakeDriveAppDataClient()
    val repo = DriveManifestRepository(auth, auth, fakeDrive)

    val entry1 =
      ManifestSpaceEntry(
        spaceId = spacePersonal,
        name = "Personal",
        kind = SpaceKind.PERSONAL,
        currency = CurrencyCode.VND,
        lastKnownRevision = 1L,
        archived = false,
        createdAtEpochMillis = 1_765_840_000_000L,
        updatedAtEpochMillis = 1_765_840_000_000L,
      )

    // Cross-space upsert rejected before any Drive call
    val crossErr = repo.upsertSpaceEntry(spaceFamily, entry1, null).errorOrNull()
    assertTrue(crossErr is AppError.CrossSpaceViolation)
    assertEquals(0, fakeDrive.totalCalls)

    // Create initial manifest at rev 1 via upsert
    assertTrue(repo.upsertSpaceEntry(spacePersonal, entry1, expectedManifestRevision = null).isSuccess)

    // Stale expectedManifestRevision fails with REMOTE_REVISION_MISMATCH
    val staleSave =
      repo.saveGlobalManifest(
        SpaceManifestWrite(
          schemaVersion = 1,
          nextManifestRevision = 2L,
          expectedManifestRevision = 99L,
          ownerAccountId = ownerAccountId,
          activeSpaceId = spacePersonal,
          spaces = listOf(entry1),
          updatedAtEpochMillis = 1_765_840_500_000L,
        ),
      )
    assertEquals(ConflictReason.REMOTE_REVISION_MISMATCH, (staleSave.errorOrNull() as AppError.ConflictError).reason)
    assertEquals(ConflictReason.REMOTE_REVISION_MISMATCH, (repo.upsertSpaceEntry(spacePersonal, entry1, 99L).errorOrNull() as AppError.ConflictError).reason)
    assertEquals(ConflictReason.REMOTE_REVISION_MISMATCH, (repo.removeSpaceEntry(spacePersonal, 99L).errorOrNull() as AppError.ConflictError).reason)
    assertEquals(ConflictReason.REMOTE_REVISION_MISMATCH, (repo.setActiveSpace(spacePersonal, 99L).errorOrNull() as AppError.ConflictError).reason)

    // Non-increasing nextManifestRevision fails safely
    val badNextRev =
      repo.saveGlobalManifest(
        SpaceManifestWrite(
          schemaVersion = 1,
          nextManifestRevision = 1L,
          expectedManifestRevision = 1L,
          ownerAccountId = ownerAccountId,
          activeSpaceId = spacePersonal,
          spaces = listOf(entry1),
          updatedAtEpochMillis = 1_765_840_500_000L,
        ),
      )
    assertEquals(ConflictReason.INVALID_STATE_TRANSITION, (badNextRev.errorOrNull() as AppError.ConflictError).reason)

    // Non-existent activeSpaceId reference fails cleanly
    val missingTarget = repo.setActiveSpace(spaceFamily, expectedManifestRevision = 1L)
    assertEquals(ResourceKind.SPACE, (missingTarget.errorOrNull() as AppError.NotFoundError).resourceType)

    // Duplicate manifest files in AppDataFolder MUST fail safely without picking or overwriting
    fakeDrive.putRawFile(
      id = "dup-manifest-2",
      name = AppDataJsonCodec.MANIFEST_FILE_NAME,
      content = fakeDrive.filesById.values.first().content,
    )
    assertTrue(repo.loadGlobalManifest().errorOrNull() is AppError.ConflictError)
    assertTrue(repo.upsertSpaceEntry(spacePersonal, entry1, null).errorOrNull() is AppError.ConflictError)
    assertEquals(0, fakeDrive.deleteCalls)
    assertEquals(0, fakeDrive.updateCalls)
  }

  @Test
  fun rejectsCorruptedManifestFutureSchemaAndWrongOwnerWhilePreservingUnknownFields() = runTest {
    val auth = FakeAuthSessionAndTokenProvider()
    val fakeDrive = InMemoryFakeDriveAppDataClient()
    val repo = DriveManifestRepository(auth, auth, fakeDrive)

    // 1. Corrupted/truncated JSON -> ValidationError (never treated as empty/null)
    val stored = fakeDrive.putRawFile(id = "m-1", name = AppDataJsonCodec.MANIFEST_FILE_NAME, content = """{"schemaVersion":1""")
    assertTrue(repo.loadGlobalManifest().errorOrNull() is AppError.ValidationError)

    // 2. Unsupported future schemaVersion -> SCHEMA_VERSION_TOO_NEW and never overwritten
    stored.content =
      """
      {
        "schemaVersion": 99,
        "format": "finpilot.manifest.v1",
        "ownerAccountId": "$ownerAccountId",
        "manifestRevision": 1,
        "updatedAtUtc": "2026-12-16T00:00:00.000Z",
        "activeSpaceId": null,
        "spaces": []
      }
      """.trimIndent()
    val futureErr = repo.loadGlobalManifest().errorOrNull() as AppError.ConflictError
    assertEquals(ConflictReason.SCHEMA_VERSION_TOO_NEW, futureErr.reason)
    val saveOverFuture =
      repo.saveGlobalManifest(
        SpaceManifestWrite(1, 2L, 1L, ownerAccountId, null, emptyList(), 1_765_840_000_000L),
      )
    assertEquals(ConflictReason.SCHEMA_VERSION_TOO_NEW, (saveOverFuture.errorOrNull() as AppError.ConflictError).reason)
    assertEquals(0, fakeDrive.updateCalls)

    // 3. Mismatched ownerAccountId rejected
    stored.content =
      """
      {
        "schemaVersion": 1,
        "format": "finpilot.manifest.v1",
        "ownerAccountId": "different-google-sub",
        "manifestRevision": 1,
        "updatedAtUtc": "2026-12-16T00:00:00.000Z",
        "activeSpaceId": null,
        "spaces": []
      }
      """.trimIndent()
    val ownerErr = repo.loadGlobalManifest().errorOrNull() as AppError.AuthorizationError
    assertEquals(AuthFailureReason.ACCOUNT_MISMATCH, ownerErr.reason)

    // 4. Preserve unknown/legacy fields during read-modify-write (upsert/setActiveSpace)
    stored.content =
      """
      {
        "schemaVersion": 1,
        "format": "finpilot.manifest.v1",
        "ownerAccountId": "$ownerAccountId",
        "manifestRevision": 1,
        "updatedAtUtc": "2026-12-16T00:00:00.000Z",
        "activeSpaceId": "space_personal",
        "legacyRootFlag": "preserve-me",
        "spaces": [
          {
            "spaceId": "space_personal",
            "name": "Personal",
            "type": "PERSONAL",
            "currency": "VND",
            "primaryFileName": "space_space_personal.json",
            "driveFileId": "cached-drive-id-99",
            "lastKnownRevision": 1,
            "archived": false,
            "createdAtUtc": "2026-12-16T00:00:00.000Z",
            "updatedAtUtc": "2026-12-16T00:00:00.000Z",
            "legacySpaceColor": "#0088FF"
          }
        ]
      }
      """.trimIndent()

    val loadedWithExtras = repo.loadGlobalManifest()
    assertTrue(loadedWithExtras.isSuccess)

    val entry2 =
      ManifestSpaceEntry(
        spaceId = spaceFamily,
        name = "Family",
        kind = SpaceKind.FAMILY,
        currency = CurrencyCode.VND,
        lastKnownRevision = 1L,
        archived = false,
        createdAtEpochMillis = 1_765_841_000_000L,
        updatedAtEpochMillis = 1_765_841_000_000L,
      )
    val upserted = repo.upsertSpaceEntry(spaceFamily, entry2, expectedManifestRevision = 1L)
    assertTrue(upserted.isSuccess)

    val rewrittenJson = JSONObject(stored.content)
    assertEquals("preserve-me", rewrittenJson.getString("legacyRootFlag"))
    val firstSpaceObj = rewrittenJson.getJSONArray("spaces").getJSONObject(0)
    assertEquals("#0088FF", firstSpaceObj.getString("legacySpaceColor"))
    assertEquals("cached-drive-id-99", firstSpaceObj.getString("driveFileId"))

    // 5. Corrupted optional manifest integrity checksum rejected
    val withBadChecksum =
      JSONObject(stored.content).apply {
        put("integrity", JSONObject().apply {
          put("sha256Checksum", "0".repeat(64))
          put("spaceCount", 2)
        })
      }
    stored.content = withBadChecksum.toString()
    assertNotNull(repo.loadGlobalManifest().errorOrNull() as? AppError.ValidationError)
  }
}
