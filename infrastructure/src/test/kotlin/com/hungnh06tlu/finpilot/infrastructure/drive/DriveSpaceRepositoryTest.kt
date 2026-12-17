package com.hungnh06tlu.finpilot.infrastructure.drive

import com.hungnh06tlu.finpilot.application.contract.AppError
import com.hungnh06tlu.finpilot.application.contract.ConflictReason
import com.hungnh06tlu.finpilot.application.contract.ResourceKind
import com.hungnh06tlu.finpilot.application.port.SpaceDeletePrecondition
import com.hungnh06tlu.finpilot.application.port.SpaceDocumentWrite
import com.hungnh06tlu.finpilot.domain.model.SpaceId
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DriveSpaceRepositoryTest {

  private val spaceA = SpaceId("space_a")
  private val spaceB = SpaceId("space_b")

  @Test
  fun createLoadExistsFetchMetadataUpdateAndDeleteSpaceDocumentLifecycle() = runTest {
    val auth = FakeAuthSessionAndTokenProvider()
    val fakeDrive = InMemoryFakeDriveAppDataClient()
    val repo = DriveSpaceRepository(auth, auth, fakeDrive)

    assertFalse(repo.exists(spaceA).getOrNull()!!)
    assertNull(repo.loadSpace(spaceA).getOrNull())
    assertNull(repo.fetchRemoteMetadata(spaceA).getOrNull())

    val payloadRev1 =
      """
      {
        "space": {"spaceId": "space_a", "name": "Personal", "type": "PERSONAL", "currency": "VND"},
        "accounts": [{"accountId": "acc_1", "spaceId": "space_a", "openingBalance": 500000}],
        "categories": [{"categoryId": "cat_1", "spaceId": "space_a", "kind": "EXPENSE"}],
        "transactions": [{"transactionId": "tx_1", "spaceId": "space_a", "amount": 50000}]
      }
      """.trimIndent()
    val writeRev1 =
      SpaceDocumentWrite(
        spaceId = spaceA,
        schemaVersion = 1,
        nextRevision = 1L,
        expectedRevision = null,
        expectedRemoteVersion = null,
        clientOperationId = "op-001",
        payloadSha256 = AppDataJsonCodec.computeSha256Hex(payloadRev1),
        serializedPayload = payloadRev1,
        updatedAtEpochMillis = 1_765_840_000_000L,
      )

    val saved1 = repo.saveSpace(spaceA, writeRev1)
    assertTrue(saved1.isSuccess)
    val snap1 = saved1.getOrNull()!!
    assertEquals(spaceA, snap1.spaceId)
    assertEquals(1L, snap1.revision)
    assertEquals("op-001", snap1.lastClientOperationId)
    assertEquals(AppDataJsonCodec.computeSha256Hex(snap1.serializedPayload), snap1.payloadSha256)
    assertEquals(listOf(DriveAppDataConstants.APP_DATA_FOLDER), fakeDrive.lastCreatedParents)
    val storedEntry = fakeDrive.filesById.values.single()
    assertEquals("space_space_a.json", storedEntry.metadata.name)
    assertEquals("space_a", storedEntry.metadata.appProperties["finpilotSpaceId"])

    assertTrue(repo.exists(spaceA).getOrNull()!!)
    assertFalse(repo.exists(spaceB).getOrNull()!!)

    val meta = repo.fetchRemoteMetadata(spaceA).getOrNull()!!
    assertEquals(1L, meta.remoteRevision)
    assertEquals(snap1.remoteMetadata?.remoteVersion, meta.remoteVersion)

    val loaded1 = repo.loadSpace(spaceA).getOrNull()!!
    assertEquals(snap1, loaded1)

    // Update revision 1 -> 2 using expectedRevision and expectedRemoteVersion
    val payloadRev2 =
      """
      {
        "space": {"spaceId": "space_a", "name": "Personal", "type": "PERSONAL", "currency": "VND"},
        "accounts": [{"accountId": "acc_1", "spaceId": "space_a", "openingBalance": 500000}],
        "categories": [{"categoryId": "cat_1", "spaceId": "space_a", "kind": "EXPENSE"}],
        "transactions": [
          {"transactionId": "tx_1", "spaceId": "space_a", "amount": 50000},
          {"transactionId": "tx_2", "spaceId": "space_a", "amount": 25000}
        ]
      }
      """.trimIndent()
    val saved2 =
      repo.saveSpace(
        spaceA,
        SpaceDocumentWrite(
          spaceId = spaceA,
          schemaVersion = 1,
          nextRevision = 2L,
          expectedRevision = 1L,
          expectedRemoteVersion = meta.remoteVersion,
          clientOperationId = "op-002",
          payloadSha256 = AppDataJsonCodec.computeSha256Hex(payloadRev2),
          serializedPayload = payloadRev2,
          updatedAtEpochMillis = 1_765_841_000_000L,
        ),
      )
    assertTrue(saved2.isSuccess)
    assertEquals(2L, saved2.getOrNull()?.revision)
    assertEquals(meta.remoteVersion, fakeDrive.lastUpdatedIfMatch)

    // Delete with valid precondition
    val delOk =
      repo.deleteSpaceData(
        spaceA,
        SpaceDeletePrecondition(
          spaceId = spaceA,
          expectedRevision = 2L,
          expectedRemoteVersion = saved2.getOrNull()?.remoteMetadata?.remoteVersion,
        ),
      )
    assertTrue(delOk.isSuccess)
    assertFalse(repo.exists(spaceA).getOrNull()!!)
  }

  @Test
  fun rejectsInvalidPreconditionsCrossSpaceViolationsCorruptedJsonBadChecksumFutureSchemaAndDuplicates() = runTest {
    val auth = FakeAuthSessionAndTokenProvider()
    val fakeDrive = InMemoryFakeDriveAppDataClient()
    val repo = DriveSpaceRepository(auth, auth, fakeDrive)

    val validPayload = """{"accounts":[],"categories":[],"transactions":[]}"""
    val writeA =
      SpaceDocumentWrite(
        spaceId = spaceA,
        schemaVersion = 1,
        nextRevision = 1L,
        expectedRevision = null,
        expectedRemoteVersion = null,
        clientOperationId = "op-1",
        payloadSha256 = AppDataJsonCodec.computeSha256Hex(validPayload),
        serializedPayload = validPayload,
        updatedAtEpochMillis = 1_765_840_000_000L,
      )

    // 1. Cross-Space mismatch on saveSpace & deleteSpaceData
    assertTrue(repo.saveSpace(spaceB, writeA).errorOrNull() is AppError.CrossSpaceViolation)
    assertTrue(
      repo.deleteSpaceData(spaceB, SpaceDeletePrecondition(spaceA, 1L, null)).errorOrNull() is AppError.CrossSpaceViolation,
    )

    // 2. Reject payload containing nested cross-space record BEFORE touching Drive
    val crossTxPayload = """{"accounts":[],"categories":[],"transactions":[{"transactionId":"tx_9","spaceId":"space_b","amount":100}]}"""
    val crossWrite =
      writeA.copy(
        serializedPayload = crossTxPayload,
        payloadSha256 = AppDataJsonCodec.computeSha256Hex(crossTxPayload),
      )
    assertTrue(repo.saveSpace(spaceA, crossWrite).errorOrNull() is AppError.CrossSpaceViolation)

    // 3. Reject mismatched write payloadSha256 BEFORE touching Drive
    assertTrue(
      repo.saveSpace(spaceA, writeA.copy(payloadSha256 = "f".repeat(64))).errorOrNull() is AppError.ValidationError,
    )
    assertEquals(0, fakeDrive.totalCalls)

    // Save valid Space A rev 1
    val saved = repo.saveSpace(spaceA, writeA).getOrNull()!!
    val storedFile = fakeDrive.filesById.values.single()

    // 4. Delete preconditions: empty/null rejected, wrong revision/version rejected without deleting, missing returns NotFound
    assertTrue(
      repo.deleteSpaceData(spaceA, SpaceDeletePrecondition(spaceA, null, null)).errorOrNull() is AppError.ValidationError,
    )
    assertEquals(
      ConflictReason.REMOTE_REVISION_MISMATCH,
      (repo.deleteSpaceData(spaceA, SpaceDeletePrecondition(spaceA, 99L, null)).errorOrNull() as AppError.ConflictError).reason,
    )
    assertEquals(
      ConflictReason.REMOTE_REVISION_MISMATCH,
      (repo.deleteSpaceData(spaceA, SpaceDeletePrecondition(spaceA, 1L, "wrong-ver")).errorOrNull() as AppError.ConflictError).reason,
    )
    assertTrue(repo.exists(spaceA).getOrNull()!!)
    assertEquals(
      ResourceKind.SPACE,
      (repo.deleteSpaceData(spaceB, SpaceDeletePrecondition(spaceB, 1L, null)).errorOrNull() as AppError.NotFoundError).resourceType,
    )

    // 5. Tampered content / invalid checksum on Drive load fails closed
    val originalContent = storedFile.content
    val tamperedObj =
      JSONObject(originalContent).apply {
        put("lastClientOperationId", "op-tampered")
      }
    storedFile.content = tamperedObj.toString()
    val checksumErr = repo.loadSpace(spaceA).errorOrNull() as AppError.ValidationError
    assertTrue(checksumErr.field!!.contains("checksum", ignoreCase = true) || checksumErr.message.contains("checksum", ignoreCase = true))

    // 6. Malformed JSON rejected
    storedFile.content = """{"schemaVersion":1,"format":"finpilot.space.v1","""
    assertTrue(repo.loadSpace(spaceA).errorOrNull() is AppError.ValidationError)

    // 7. Unsupported future schemaVersion -> SCHEMA_VERSION_TOO_NEW on load & save & delete (refuse overwrite)
    storedFile.content =
      JSONObject(originalContent).apply { put("schemaVersion", 42) }.toString()
    assertEquals(
      ConflictReason.SCHEMA_VERSION_TOO_NEW,
      (repo.loadSpace(spaceA).errorOrNull() as AppError.ConflictError).reason,
    )
    val overwriteAttempt =
      repo.saveSpace(
        spaceA,
        writeA.copy(nextRevision = 2L, expectedRevision = 1L),
      )
    assertEquals(
      ConflictReason.SCHEMA_VERSION_TOO_NEW,
      (overwriteAttempt.errorOrNull() as AppError.ConflictError).reason,
    )
    assertEquals(0, fakeDrive.updateCalls)

    // 8. Wrong embedded spaceId inside file loaded for spaceA -> CrossSpaceViolation
    storedFile.content =
      JSONObject(originalContent).apply { put("spaceId", "space_b") }.toString()
    assertTrue(repo.loadSpace(spaceA).errorOrNull() is AppError.CrossSpaceViolation)

    // 9. Duplicate Space files in AppDataFolder rejected across load/exists/metadata/save/delete
    storedFile.content = originalContent
    fakeDrive.putRawFile(id = "dup-space-a-2", name = "space_space_a.json", content = originalContent)
    assertTrue(repo.loadSpace(spaceA).errorOrNull() is AppError.ConflictError)
    assertTrue(repo.exists(spaceA).errorOrNull() is AppError.ConflictError)
    assertTrue(repo.fetchRemoteMetadata(spaceA).errorOrNull() is AppError.ConflictError)
    assertTrue(repo.saveSpace(spaceA, writeA.copy(nextRevision = 2L, expectedRevision = 1L)).errorOrNull() is AppError.ConflictError)
    assertTrue(repo.deleteSpaceData(spaceA, SpaceDeletePrecondition(spaceA, 1L, saved.remoteMetadata?.remoteVersion)).errorOrNull() is AppError.ConflictError)
    assertEquals(0, fakeDrive.deleteCalls)
  }
}
