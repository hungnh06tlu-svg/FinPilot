package com.hungnh06tlu.finpilot.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class DomainBaseTypesTest {

  @Test
  fun validIdsPreserveValueAndEquality() {
    val space1 = SpaceId("space_personal_01")
    val space2 = SpaceId("space_personal_01")
    val space3 = SpaceId("550e8400-e29b-41d4-a716-446655440000")
    val account = AccountId("acc-cash-01")
    val category = CategoryId("cat.food.1")
    val transaction = TransactionId("tx_001")

    assertEquals(space1, space2)
    assertEquals(space1.hashCode(), space2.hashCode())
    assertNotEquals(space1, space3)
    assertEquals("space_personal_01", space1.value)
    assertEquals("acc-cash-01", account.value)
    assertEquals("cat.food.1", category.value)
    assertEquals("tx_001", transaction.value)
  }

  @Test
  fun stronglyTypedIdsAreNotInterchangeableAtRuntime() {
    val raw = "shared-id-001"
    val spaceId: Any = SpaceId(raw)
    val accountId: Any = AccountId(raw)
    val categoryId: Any = CategoryId(raw)
    val transactionId: Any = TransactionId(raw)

    assertFalse(spaceId == accountId)
    assertFalse(spaceId == categoryId)
    assertFalse(spaceId == transactionId)
    assertFalse(accountId == categoryId)
    assertFalse(accountId == transactionId)
    assertFalse(categoryId == transactionId)
  }

  @Test
  fun blankOrInvalidIdsAreRejected() {
    val invalidInputs = listOf("", " ", "\t\n", " lead", "trail ", "bad id", "../secret", "a/b", "a\\b", ".hidden", "a..b", "x".repeat(129))

    for (bad in invalidInputs) {
      assertThrows(IllegalArgumentException::class.java) { SpaceId(bad) }
      assertThrows(IllegalArgumentException::class.java) { AccountId(bad) }
      assertThrows(IllegalArgumentException::class.java) { CategoryId(bad) }
      assertThrows(IllegalArgumentException::class.java) { TransactionId(bad) }
    }
  }

  @Test
  fun currencyCodeDefaultsToVndAndNormalizesToCanonicalUppercase() {
    assertEquals("VND", CurrencyCode.DEFAULT.value)
    assertEquals(CurrencyCode.VND, CurrencyCode.DEFAULT)
    assertEquals(CurrencyCode.VND, CurrencyCode("vnd"))
    assertEquals(CurrencyCode.VND, CurrencyCode.of("  vnd  "))
    assertEquals("USD", CurrencyCode("usd").value)
  }

  @Test
  fun currencyCodeRejectsInvalidFormats() {
    val invalidCurrencies = listOf("", "   ", "VN", "VNDD", "123", "V1D", "V-D", "VN$")
    for (bad in invalidCurrencies) {
      assertThrows(IllegalArgumentException::class.java) { CurrencyCode(bad) }
      assertThrows(IllegalArgumentException::class.java) { CurrencyCode.of(bad) }
    }
  }
}
