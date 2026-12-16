package com.hungnh06tlu.finpilot.application.contract

import java.util.Collections

enum class SpaceKind {
  PERSONAL,
  FAMILY,
  BUSINESS,
  OTHER,
}

enum class AccountKind {
  CASH,
  BANK,
  E_WALLET,
  CREDIT,
  OTHER,
}

enum class ContractCategoryKind {
  INCOME,
  EXPENSE,
}

enum class EntryKind {
  INCOME,
  EXPENSE,
}

enum class ContractTransactionKind {
  INCOME,
  EXPENSE,
  TRANSFER,
}

enum class ContractTransactionStatus {
  DRAFT,
  CONFIRMED,
  VOIDED,
}

enum class SyncHealthStatus {
  IDLE,
  SYNCING,
  OFFLINE,
  ACCOUNT_MISMATCH,
  DRIVE_PERMISSION_REQUIRED,
  CONFLICT_DETECTED,
  SCHEMA_TOO_NEW,
  ERROR,
}

enum class BackupKind {
  MANUAL,
  PRE_RESTORE,
  PRE_MIGRATION,
  CONFLICT_SAFETY,
}

// --- Session & Sync ---

data class ConnectionStatusDto(
  val isSignedIn: Boolean,
  val isDriveScopeGranted: Boolean,
  val isAccountMatchVerified: Boolean,
  val accountDisplayLabel: String?,
  val syncStatus: SyncHealthStatus,
  val pendingOperationsCount: Int,
  val activeSpaceRef: SpaceRef?,
  val lastSyncedEpochMillis: Long?,
)

// --- Spaces ---

data class ListSpacesInput(
  val includeArchived: Boolean = false,
)

data class CreateSpaceInput(
  val name: String,
  val kind: SpaceKind,
  val currency: ContractCurrency = ContractCurrency.VND,
)

data class RenameSpaceInput(
  val spaceRef: SpaceRef,
  val newName: String,
)

data class SetSpaceArchivedInput(
  val spaceRef: SpaceRef,
  val archived: Boolean,
)

data class SwitchActiveSpaceInput(
  val spaceRef: SpaceRef,
)

data class SpaceSummaryDto(
  val spaceRef: SpaceRef,
  val name: String,
  val kind: SpaceKind,
  val currency: ContractCurrency,
  val archived: Boolean,
  val isActive: Boolean,
  val totalBalance: Long,
)

class SpaceListDto(
  val activeSpaceRef: SpaceRef?,
  spaces: List<SpaceSummaryDto>,
) {
  val spaces: List<SpaceSummaryDto> = Collections.unmodifiableList(spaces.toList())

  override fun equals(other: Any?): Boolean =
    this === other || (other is SpaceListDto && activeSpaceRef == other.activeSpaceRef && spaces == other.spaces)

  override fun hashCode(): Int = 31 * (activeSpaceRef?.hashCode() ?: 0) + spaces.hashCode()

  override fun toString(): String = "SpaceListDto(activeSpaceRef=$activeSpaceRef, spaces=$spaces)"
}

// --- Accounts ---

data class ListAccountsInput(
  val spaceContext: SpaceContext,
  val includeArchived: Boolean = false,
)

data class CreateAccountInput(
  val spaceContext: SpaceContext,
  val name: String,
  val kind: AccountKind,
  val openingBalance: Long = 0L,
)

data class UpdateAccountInput(
  val spaceContext: SpaceContext,
  val accountRef: AccountRef,
  val name: String,
  val kind: AccountKind,
)

data class SetAccountArchivedInput(
  val spaceContext: SpaceContext,
  val accountRef: AccountRef,
  val archived: Boolean,
)

data class AccountSummaryDto(
  val accountRef: AccountRef,
  val spaceRef: SpaceRef,
  val name: String,
  val kind: AccountKind,
  val currency: ContractCurrency,
  val openingBalance: Long,
  val currentBalance: Long,
  val archived: Boolean,
)

class AccountListDto(
  val spaceRef: SpaceRef,
  val currency: ContractCurrency,
  accounts: List<AccountSummaryDto>,
) {
  val accounts: List<AccountSummaryDto> = Collections.unmodifiableList(accounts.toList())

  override fun equals(other: Any?): Boolean =
    this === other ||
      (other is AccountListDto &&
        spaceRef == other.spaceRef &&
        currency == other.currency &&
        accounts == other.accounts)

  override fun hashCode(): Int {
    var result = spaceRef.hashCode()
    result = 31 * result + currency.hashCode()
    result = 31 * result + accounts.hashCode()
    return result
  }

  override fun toString(): String =
    "AccountListDto(spaceRef=$spaceRef, currency=$currency, accounts=$accounts)"
}

// --- Categories ---

data class ListCategoriesInput(
  val spaceContext: SpaceContext,
  val kind: ContractCategoryKind? = null,
  val includeArchived: Boolean = false,
)

data class CreateCategoryInput(
  val spaceContext: SpaceContext,
  val name: String,
  val kind: ContractCategoryKind,
)

data class RenameCategoryInput(
  val spaceContext: SpaceContext,
  val categoryRef: CategoryRef,
  val newName: String,
)

data class SetCategoryArchivedInput(
  val spaceContext: SpaceContext,
  val categoryRef: CategoryRef,
  val archived: Boolean,
)

data class CategorySummaryDto(
  val categoryRef: CategoryRef,
  val spaceRef: SpaceRef,
  val name: String,
  val kind: ContractCategoryKind,
  val archived: Boolean,
)

class CategoryListDto(
  val spaceRef: SpaceRef,
  categories: List<CategorySummaryDto>,
) {
  val categories: List<CategorySummaryDto> = Collections.unmodifiableList(categories.toList())

  override fun equals(other: Any?): Boolean =
    this === other || (other is CategoryListDto && spaceRef == other.spaceRef && categories == other.categories)

  override fun hashCode(): Int = 31 * spaceRef.hashCode() + categories.hashCode()

  override fun toString(): String = "CategoryListDto(spaceRef=$spaceRef, categories=$categories)"
}

// --- Transactions & Transfers ---

data class CreateIncomeExpenseDraftInput(
  val spaceContext: SpaceContext,
  val kind: EntryKind,
  val accountRef: AccountRef,
  val categoryRef: CategoryRef,
  val amount: Long,
  val occurredAtEpochMillis: Long,
  val note: String = "",
)

data class CreateTransferDraftInput(
  val spaceContext: SpaceContext,
  val fromAccountRef: AccountRef,
  val toAccountRef: AccountRef,
  val amount: Long,
  val occurredAtEpochMillis: Long,
  val note: String = "",
)

data class ConfirmTransactionInput(
  val spaceContext: SpaceContext,
  val transactionRef: TransactionRef,
)

data class VoidTransactionInput(
  val spaceContext: SpaceContext,
  val transactionRef: TransactionRef,
  val reason: String? = null,
)

data class TransactionFilterInput(
  val spaceContext: SpaceContext,
  val accountRef: AccountRef? = null,
  val categoryRef: CategoryRef? = null,
  val kind: ContractTransactionKind? = null,
  val status: ContractTransactionStatus? = null,
  val fromEpochMillis: Long? = null,
  val toEpochMillis: Long? = null,
  val query: String? = null,
)

data class TransactionItemDto(
  val transactionRef: TransactionRef,
  val spaceRef: SpaceRef,
  val kind: ContractTransactionKind,
  val status: ContractTransactionStatus,
  val amount: Long,
  val currency: ContractCurrency,
  val accountRef: AccountRef?,
  val fromAccountRef: AccountRef?,
  val toAccountRef: AccountRef?,
  val categoryRef: CategoryRef?,
  val occurredAtEpochMillis: Long,
  val note: String,
  val reversedTransactionRef: TransactionRef?,
)

class TransactionHistoryDto(
  val spaceRef: SpaceRef,
  val currency: ContractCurrency,
  items: List<TransactionItemDto>,
) {
  val items: List<TransactionItemDto> = Collections.unmodifiableList(items.toList())

  override fun equals(other: Any?): Boolean =
    this === other ||
      (other is TransactionHistoryDto &&
        spaceRef == other.spaceRef &&
        currency == other.currency &&
        items == other.items)

  override fun hashCode(): Int {
    var result = spaceRef.hashCode()
    result = 31 * result + currency.hashCode()
    result = 31 * result + items.hashCode()
    return result
  }

  override fun toString(): String =
    "TransactionHistoryDto(spaceRef=$spaceRef, currency=$currency, items=$items)"
}

// --- Dashboard & Reports ---

data class SpaceDashboardQuery(
  val spaceContext: SpaceContext,
  val periodStartEpochMillis: Long? = null,
  val periodEndEpochMillis: Long? = null,
)

data class AccountBalanceBreakdownDto(
  val accountRef: AccountRef,
  val accountName: String,
  val kind: AccountKind,
  val balance: Long,
)

data class CategoryTotalBreakdownDto(
  val categoryRef: CategoryRef,
  val categoryName: String,
  val kind: ContractCategoryKind,
  val totalAmount: Long,
)

class SpaceDashboardDto(
  val spaceRef: SpaceRef,
  val currency: ContractCurrency,
  val totalBalance: Long,
  val confirmedIncome: Long,
  val confirmedExpense: Long,
  val netCashFlow: Long,
  accountBreakdowns: List<AccountBalanceBreakdownDto>,
  categoryBreakdowns: List<CategoryTotalBreakdownDto>,
) {
  val accountBreakdowns: List<AccountBalanceBreakdownDto> =
    Collections.unmodifiableList(accountBreakdowns.toList())
  val categoryBreakdowns: List<CategoryTotalBreakdownDto> =
    Collections.unmodifiableList(categoryBreakdowns.toList())

  override fun equals(other: Any?): Boolean =
    this === other ||
      (other is SpaceDashboardDto &&
        spaceRef == other.spaceRef &&
        currency == other.currency &&
        totalBalance == other.totalBalance &&
        confirmedIncome == other.confirmedIncome &&
        confirmedExpense == other.confirmedExpense &&
        netCashFlow == other.netCashFlow &&
        accountBreakdowns == other.accountBreakdowns &&
        categoryBreakdowns == other.categoryBreakdowns)

  override fun hashCode(): Int {
    var result = spaceRef.hashCode()
    result = 31 * result + currency.hashCode()
    result = 31 * result + totalBalance.hashCode()
    result = 31 * result + confirmedIncome.hashCode()
    result = 31 * result + confirmedExpense.hashCode()
    result = 31 * result + netCashFlow.hashCode()
    result = 31 * result + accountBreakdowns.hashCode()
    result = 31 * result + categoryBreakdowns.hashCode()
    return result
  }

  override fun toString(): String =
    "SpaceDashboardDto(spaceRef=$spaceRef, currency=$currency, totalBalance=$totalBalance, " +
      "confirmedIncome=$confirmedIncome, confirmedExpense=$confirmedExpense, netCashFlow=$netCashFlow, " +
      "accountBreakdowns=$accountBreakdowns, categoryBreakdowns=$categoryBreakdowns)"
}

// --- Backup, Restore, Export & Import ---

data class ListBackupsInput(
  val spaceContext: SpaceContext,
)

data class CreateBackupInput(
  val spaceContext: SpaceContext,
  val kind: BackupKind = BackupKind.MANUAL,
)

data class RestoreBackupInput(
  val spaceContext: SpaceContext,
  val backupHandle: String,
)

data class ExportSpaceInput(
  val spaceContext: SpaceContext,
)

data class ImportSpaceInput(
  val targetSpaceContext: SpaceContext? = null,
  val serializedPayload: String,
  val restoreExisting: Boolean,
)

data class BackupSummaryDto(
  val backupHandle: String,
  val spaceRef: SpaceRef,
  val kind: BackupKind,
  val createdAtEpochMillis: Long,
)

class BackupListDto(
  val spaceRef: SpaceRef,
  backups: List<BackupSummaryDto>,
) {
  val backups: List<BackupSummaryDto> = Collections.unmodifiableList(backups.toList())

  override fun equals(other: Any?): Boolean =
    this === other || (other is BackupListDto && spaceRef == other.spaceRef && backups == other.backups)

  override fun hashCode(): Int = 31 * spaceRef.hashCode() + backups.hashCode()

  override fun toString(): String = "BackupListDto(spaceRef=$spaceRef, backups=$backups)"
}

data class ExportPackageDto(
  val spaceRef: SpaceRef,
  val format: String,
  val schemaVersion: Int,
  val checksum: String,
  val serializedPayload: String,
)
