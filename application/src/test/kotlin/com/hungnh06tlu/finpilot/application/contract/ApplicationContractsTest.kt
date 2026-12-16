package com.hungnh06tlu.finpilot.application.contract

import com.hungnh06tlu.finpilot.application.mapping.DomainContractMapper
import com.hungnh06tlu.finpilot.domain.model.AccountId
import com.hungnh06tlu.finpilot.domain.model.CategoryId
import com.hungnh06tlu.finpilot.domain.model.CurrencyCode
import com.hungnh06tlu.finpilot.domain.model.SpaceId
import com.hungnh06tlu.finpilot.domain.model.TransactionId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ApplicationContractsTest {

  @Test
  fun contractIdentifiersRejectBlankAndInvalidInputsAndDoNotMix() {
    val spaceRef: Any = SpaceRef("space-01")
    val accountRef: Any = AccountRef("space-01")
    val categoryRef: Any = CategoryRef("space-01")
    val txRef: Any = TransactionRef("space-01")

    assertNotEquals(spaceRef, accountRef)
    assertNotEquals(spaceRef, categoryRef)
    assertNotEquals(spaceRef, txRef)
    assertNotEquals(accountRef, categoryRef)

    for (invalid in listOf("", "   ", "bad space", "bad/id", "../up")) {
      assertThrows(IllegalArgumentException::class.java) { SpaceRef(invalid) }
      assertThrows(IllegalArgumentException::class.java) { AccountRef(invalid) }
      assertThrows(IllegalArgumentException::class.java) { CategoryRef(invalid) }
      assertThrows(IllegalArgumentException::class.java) { TransactionRef(invalid) }
    }
  }

  @Test
  fun contractCurrencyDefaultsToVndAndNormalizesUppercase() {
    assertEquals("VND", ContractCurrency.DEFAULT.value)
    assertEquals(ContractCurrency.VND, ContractCurrency("vnd"))
    assertEquals("USD", ContractCurrency.of(" usd ").value)
    assertThrows(IllegalArgumentException::class.java) { ContractCurrency("12") }
  }

  @Test
  fun spaceContextAndInputsPreserveSpaceScopeAndDefaultVnd() {
    val spaceRef = SpaceRef("space_personal")
    val context = SpaceContext(spaceRef)
    assertEquals(spaceRef, context.spaceRef)
    assertEquals(ContractCurrency.VND, context.currency)

    val accountInput = CreateAccountInput(spaceContext = context, name = "Cash", kind = AccountKind.CASH, openingBalance = 500_000L)
    val txInput = CreateIncomeExpenseDraftInput(
      spaceContext = context,
      kind = EntryKind.EXPENSE,
      accountRef = AccountRef("acc_1"),
      categoryRef = CategoryRef("cat_1"),
      amount = 75_000L,
      occurredAtEpochMillis = 1_765_840_000_000L,
      note = "Lunch",
    )
    val transferInput = CreateTransferDraftInput(
      spaceContext = context,
      fromAccountRef = AccountRef("acc_1"),
      toAccountRef = AccountRef("acc_2"),
      amount = 100_000L,
      occurredAtEpochMillis = 1_765_840_000_000L,
    )

    assertEquals(spaceRef, accountInput.spaceContext.spaceRef)
    assertEquals(spaceRef, txInput.spaceContext.spaceRef)
    assertEquals(spaceRef, transferInput.spaceContext.spaceRef)
  }

  @Test
  fun listOutputDtosPerformDefensiveImmutableCopy() {
    val spaceRef = SpaceRef("space_1")
    val txItem = TransactionItemDto(
      transactionRef = TransactionRef("tx_1"),
      spaceRef = spaceRef,
      kind = ContractTransactionKind.EXPENSE,
      status = ContractTransactionStatus.CONFIRMED,
      amount = 25_000L,
      currency = ContractCurrency.VND,
      accountRef = AccountRef("acc_1"),
      fromAccountRef = null,
      toAccountRef = null,
      categoryRef = CategoryRef("cat_food"),
      occurredAtEpochMillis = 1_765_840_000_000L,
      note = "Coffee",
      reversedTransactionRef = null,
    )

    val sourceTransactions = mutableListOf(txItem)
    val historyDto = TransactionHistoryDto(spaceRef = spaceRef, currency = ContractCurrency.VND, items = sourceTransactions)
    sourceTransactions.clear()

    assertEquals(1, historyDto.items.size)
    assertEquals(txItem, historyDto.items.single())
    assertThrows(UnsupportedOperationException::class.java) {
      @Suppress("UNCHECKED_CAST")
      (historyDto.items as MutableList<TransactionItemDto>).add(txItem)
    }

    val sourceAccounts = mutableListOf(
      AccountBalanceBreakdownDto(AccountRef("acc_1"), "Cash", AccountKind.CASH, 100_000L),
    )
    val sourceCategories = mutableListOf(
      CategoryTotalBreakdownDto(CategoryRef("cat_food"), "Food", ContractCategoryKind.EXPENSE, 25_000L),
    )
    val dashboardDto = SpaceDashboardDto(
      spaceRef = spaceRef,
      currency = ContractCurrency.VND,
      totalBalance = 100_000L,
      confirmedIncome = 125_000L,
      confirmedExpense = 25_000L,
      netCashFlow = 100_000L,
      accountBreakdowns = sourceAccounts,
      categoryBreakdowns = sourceCategories,
    )
    sourceAccounts.clear()
    sourceCategories.clear()

    assertEquals(1, dashboardDto.accountBreakdowns.size)
    assertEquals(1, dashboardDto.categoryBreakdowns.size)
  }

  @Test
  fun appResultAndAppErrorCaptureSuccessAndStructuredFailures() {
    val space = SpaceRef("space_a")
    val otherSpace = SpaceRef("space_b")
    val success: AppResult<SpaceContext> = AppResult.Success(SpaceContext(space))
    assertTrue(success.isSuccess)
    assertFalse(success.isFailure)
    assertEquals(space, success.getOrNull()?.spaceRef)
    assertNull(success.errorOrNull())

    val mapped = success.map { it.currency.value }
    assertEquals("VND", mapped.getOrNull())

    val errors: List<AppError> = listOf(
      AppError.ValidationError(field = "amount", message = "Amount must be positive"),
      AppError.CrossSpaceViolation(expectedSpace = space, actualSpace = otherSpace, message = "Cross-space mismatch"),
      AppError.NotFoundError(resourceType = ResourceKind.ACCOUNT, resourceId = "acc_99", message = "Account missing"),
      AppError.AuthorizationError(reason = AuthFailureReason.ACCOUNT_MISMATCH, message = "Drive account mismatch"),
      AppError.ConflictError(spaceRef = space, reason = ConflictReason.REMOTE_REVISION_MISMATCH, message = "Remote revision changed"),
      AppError.UnavailableError(reason = AvailabilityReason.NETWORK_UNAVAILABLE, message = "Offline"),
      AppError.UnexpectedError(message = "Unexpected boundary failure"),
    )

    for (error in errors) {
      val failure: AppResult<SpaceContext> = AppResult.Failure(error)
      assertFalse(failure.isSuccess)
      assertTrue(failure.isFailure)
      assertNull(failure.getOrNull())
      assertEquals(error, failure.errorOrNull())
      assertTrue(error.code.isNotBlank())
      assertTrue(error.message.isNotBlank())
    }
  }

  @Test
  fun domainContractMapperRoundTripsBetweenContractAndDomainTypes() {
    val spaceId = SpaceId("space_home")
    val accountId = AccountId("acc_main")
    val categoryId = CategoryId("cat_salary")
    val transactionId = TransactionId("tx_100")
    val currency = CurrencyCode("vnd")

    val spaceRef = DomainContractMapper.toContract(spaceId)
    val accountRef = DomainContractMapper.toContract(accountId)
    val categoryRef = DomainContractMapper.toContract(categoryId)
    val txRef = DomainContractMapper.toContract(transactionId)
    val contractCurrency = DomainContractMapper.toContract(currency)

    assertEquals(spaceId, DomainContractMapper.toDomain(spaceRef))
    assertEquals(accountId, DomainContractMapper.toDomain(accountRef))
    assertEquals(categoryId, DomainContractMapper.toDomain(categoryRef))
    assertEquals(transactionId, DomainContractMapper.toDomain(txRef))
    assertEquals(currency, DomainContractMapper.toDomain(contractCurrency))
  }

  @Test
  fun publicApplicationContractSurfaceDoesNotExposeDomainOrInfraTypes() {
    val contractClass = FinPilotApplicationApi::class.java
    for (method in contractClass.methods) {
      val returnTypeName = method.returnType.name
      assertFalse(
        "Contract return type must not expose domain type: $returnTypeName",
        returnTypeName.startsWith("com.hungnh06tlu.finpilot.domain."),
      )
      assertFalse(
        "Contract return type must not expose infrastructure type: $returnTypeName",
        returnTypeName.startsWith("com.hungnh06tlu.finpilot.infrastructure."),
      )
      for (param in method.parameterTypes) {
        val paramTypeName = param.name
        assertFalse(
          "Contract param type must not expose domain type: $paramTypeName",
          paramTypeName.startsWith("com.hungnh06tlu.finpilot.domain."),
        )
        assertFalse(
          "Contract param type must not expose infrastructure type: $paramTypeName",
          paramTypeName.startsWith("com.hungnh06tlu.finpilot.infrastructure."),
        )
      }
    }
  }
}
