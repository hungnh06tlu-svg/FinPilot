package com.hungnh06tlu.finpilot.application.mapping

import com.hungnh06tlu.finpilot.application.contract.AccountRef
import com.hungnh06tlu.finpilot.application.contract.CategoryRef
import com.hungnh06tlu.finpilot.application.contract.ContractCurrency
import com.hungnh06tlu.finpilot.application.contract.SpaceRef
import com.hungnh06tlu.finpilot.application.contract.TransactionRef
import com.hungnh06tlu.finpilot.domain.model.AccountId
import com.hungnh06tlu.finpilot.domain.model.CategoryId
import com.hungnh06tlu.finpilot.domain.model.CurrencyCode
import com.hungnh06tlu.finpilot.domain.model.SpaceId
import com.hungnh06tlu.finpilot.domain.model.TransactionId

/**
 * Explicit boundary mapper translating Presentation-facing contract types to and from Domain Core types.
 * Kept `internal` so Presentation (`:app`) cannot bypass Application contracts to touch Domain types (`ADR-013`).
 */
internal object DomainContractMapper {

  fun toDomain(ref: SpaceRef): SpaceId = SpaceId(ref.value)

  fun toContract(id: SpaceId): SpaceRef = SpaceRef(id.value)

  fun toDomain(ref: AccountRef): AccountId = AccountId(ref.value)

  fun toContract(id: AccountId): AccountRef = AccountRef(id.value)

  fun toDomain(ref: CategoryRef): CategoryId = CategoryId(ref.value)

  fun toContract(id: CategoryId): CategoryRef = CategoryRef(id.value)

  fun toDomain(ref: TransactionRef): TransactionId = TransactionId(ref.value)

  fun toContract(id: TransactionId): TransactionRef = TransactionRef(id.value)

  fun toDomain(currency: ContractCurrency): CurrencyCode = CurrencyCode(currency.value)

  fun toContract(currency: CurrencyCode): ContractCurrency = ContractCurrency(currency.value)
}
