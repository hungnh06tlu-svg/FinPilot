package com.hungnh06tlu.finpilot.domain.isolation

import com.hungnh06tlu.finpilot.domain.model.SpaceId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SpaceIsolationGuardTest {

  private data class SampleRecord(
    override val spaceId: SpaceId,
    val label: String,
  ) : SpaceOwned

  @Test
  fun matchingSpaceIdentifiersAreAccepted() {
    val spaceA = SpaceId("space_personal")
    val record = SampleRecord(spaceId = spaceA, label = "Cash")
    val records = listOf(record, SampleRecord(spaceId = SpaceId("space_personal"), label = "Bank"))

    assertEquals(spaceA, SpaceIsolationGuard.requirePresentSpaceId(spaceA, "loadSpace"))
    assertEquals(spaceA, SpaceIsolationGuard.requireValidSpaceId("space_personal", "loadSpace"))
    assertEquals(spaceA, SpaceIsolationGuard.requireSameSpace(spaceA, SpaceId("space_personal"), "account"))
    assertEquals(spaceA, SpaceIsolationGuard.requireOwnedBySpace(spaceA, record, "account"))
    assertEquals(spaceA, SpaceIsolationGuard.requireAllOwnedBySpace(spaceA, records, "accounts"))
    assertEquals(spaceA, SpaceIsolationGuard.requireSameSpaceForAll(spaceA, listOf(spaceA, SpaceId("space_personal"))))
    assertTrue(SpaceIsolationGuard.isSameSpace(spaceA, SpaceId("space_personal")))
  }

  @Test
  fun mismatchedSpaceIdentifiersAreRejectedDeterministically() {
    val expected = SpaceId("space_personal")
    val actual = SpaceId("space_business")
    val mismatchedRecord = SampleRecord(spaceId = actual, label = "Business Wallet")

    val sameSpaceEx =
      assertThrows(SpaceIsolationException::class.java) {
        SpaceIsolationGuard.requireSameSpace(expected, actual, "account")
      }
    assertEquals(SpaceIsolationViolationReason.CROSS_SPACE_MISMATCH, sameSpaceEx.reason)
    assertEquals(expected, sameSpaceEx.expectedSpaceId)
    assertEquals(actual, sameSpaceEx.actualSpaceId)

    val ownedEx =
      assertThrows(SpaceIsolationException::class.java) {
        SpaceIsolationGuard.requireOwnedBySpace(expected, mismatchedRecord, "account")
      }
    assertEquals(SpaceIsolationViolationReason.CROSS_SPACE_MISMATCH, ownedEx.reason)
    assertEquals(expected, ownedEx.expectedSpaceId)
    assertEquals(actual, ownedEx.actualSpaceId)

    val mixedRecords =
      listOf(
        SampleRecord(spaceId = expected, label = "Personal Cash"),
        mismatchedRecord,
      )
    val collectionEx =
      assertThrows(SpaceIsolationException::class.java) {
        SpaceIsolationGuard.requireAllOwnedBySpace(expected, mixedRecords, "accounts")
      }
    assertEquals(SpaceIsolationViolationReason.CROSS_SPACE_MISMATCH, collectionEx.reason)
    assertEquals(expected, collectionEx.expectedSpaceId)
    assertEquals(actual, collectionEx.actualSpaceId)

    assertFalse(SpaceIsolationGuard.isSameSpace(expected, actual))
  }

  @Test
  fun missingOrInvalidSpaceIdentityCannotSilentlyBypassGuard() {
    val expected = SpaceId("space_family")

    val nullPresentEx =
      assertThrows(SpaceIsolationException::class.java) {
        SpaceIsolationGuard.requirePresentSpaceId(null, "loadSpace")
      }
    assertEquals(SpaceIsolationViolationReason.MISSING_SPACE_ID, nullPresentEx.reason)
    assertNull(nullPresentEx.actualSpaceId)

    val nullRecordEx =
      assertThrows(SpaceIsolationException::class.java) {
        SpaceIsolationGuard.requireOwnedBySpace(expected, null, "transaction")
      }
    assertEquals(SpaceIsolationViolationReason.MISSING_SPACE_ID, nullRecordEx.reason)
    assertEquals(expected, nullRecordEx.expectedSpaceId)

    val nullRawEx =
      assertThrows(SpaceIsolationException::class.java) {
        SpaceIsolationGuard.requireValidSpaceId(null, "manifestEntry")
      }
    assertEquals(SpaceIsolationViolationReason.MISSING_SPACE_ID, nullRawEx.reason)

    val invalidRawInputs = listOf("", "   ", " space", "space ", "bad space", "bad/id", "../up", "a".repeat(129))
    for (invalid in invalidRawInputs) {
      val ex =
        assertThrows(SpaceIsolationException::class.java) {
          SpaceIsolationGuard.requireValidSpaceId(invalid, "manifestEntry")
        }
      assertEquals(SpaceIsolationViolationReason.INVALID_SPACE_ID, ex.reason)
    }

    val listWithNull = listOf(expected, null)
    val listNullEx =
      assertThrows(SpaceIsolationException::class.java) {
        SpaceIsolationGuard.requireSameSpaceForAll(expected, listWithNull, "transferAccounts")
      }
    assertEquals(SpaceIsolationViolationReason.MISSING_SPACE_ID, listNullEx.reason)
    assertFalse(SpaceIsolationGuard.isSameSpace(expected, null))
  }
}
