package com.hungnh06tlu.finpilot.application.contract

import com.hungnh06tlu.finpilot.application.ApplicationContract

/**
 * Presentation-facing contract for Google Sign-In, Drive authorization readiness, and sync health.
 */
interface SessionSyncContract : ApplicationContract {
  suspend fun getConnectionStatus(): AppResult<ConnectionStatusDto>

  suspend fun verifyAccountSession(): AppResult<ConnectionStatusDto>

  suspend fun requestGoogleSignIn(): AppResult<ConnectionStatusDto>

  suspend fun requestDriveAppDataAuthorization(): AppResult<ConnectionStatusDto>

  suspend fun signOutSession(): AppResult<ConnectionStatusDto>
}

/**
 * Presentation-facing contract for isolated multi-Space management (`ADR-001`, `ADR-014`).
 */
interface SpaceContract : ApplicationContract {
  suspend fun listSpaces(query: ListSpacesInput = ListSpacesInput()): AppResult<SpaceListDto>

  suspend fun createSpace(input: CreateSpaceInput): AppResult<SpaceSummaryDto>

  suspend fun renameSpace(input: RenameSpaceInput): AppResult<SpaceSummaryDto>

  suspend fun setSpaceArchived(input: SetSpaceArchivedInput): AppResult<SpaceSummaryDto>

  suspend fun switchActiveSpace(input: SwitchActiveSpaceInput): AppResult<SpaceContext>
}

/**
 * Presentation-facing contract for Space-scoped account operations (`FINANCIAL_RULES.md` §4.1).
 */
interface AccountContract : ApplicationContract {
  suspend fun listAccounts(input: ListAccountsInput): AppResult<AccountListDto>

  suspend fun createAccount(input: CreateAccountInput): AppResult<AccountSummaryDto>

  suspend fun updateAccount(input: UpdateAccountInput): AppResult<AccountSummaryDto>

  suspend fun setAccountArchived(input: SetAccountArchivedInput): AppResult<AccountSummaryDto>
}

/**
 * Presentation-facing contract for Space-scoped category management.
 */
interface CategoryContract : ApplicationContract {
  suspend fun listCategories(input: ListCategoriesInput): AppResult<CategoryListDto>

  suspend fun createCategory(input: CreateCategoryInput): AppResult<CategorySummaryDto>

  suspend fun renameCategory(input: RenameCategoryInput): AppResult<CategorySummaryDto>

  suspend fun setCategoryArchived(input: SetCategoryArchivedInput): AppResult<CategorySummaryDto>
}

/**
 * Presentation-facing contract for Transaction lifecycle (`DRAFT`, `CONFIRMED`, `VOIDED`)
 * and same-Space transfers without destructive physical deletion (`ADR-003`, `ADR-011`).
 */
interface TransactionContract : ApplicationContract {
  suspend fun createIncomeExpenseDraft(input: CreateIncomeExpenseDraftInput): AppResult<TransactionItemDto>

  suspend fun createTransferDraft(input: CreateTransferDraftInput): AppResult<TransactionItemDto>

  suspend fun confirmTransaction(input: ConfirmTransactionInput): AppResult<TransactionItemDto>

  suspend fun voidTransaction(input: VoidTransactionInput): AppResult<TransactionItemDto>

  suspend fun listTransactions(input: TransactionFilterInput): AppResult<TransactionHistoryDto>
}

/**
 * Presentation-facing contract for Space-scoped Dashboard and Report summaries (`ADR-013`).
 */
interface ReportContract : ApplicationContract {
  suspend fun getSpaceDashboard(query: SpaceDashboardQuery): AppResult<SpaceDashboardDto>
}

/**
 * Presentation-facing contract for Drive AppDataFolder backups and independent external export/import (`ADR-010`).
 */
interface BackupContract : ApplicationContract {
  suspend fun listBackups(input: ListBackupsInput): AppResult<BackupListDto>

  suspend fun createBackup(input: CreateBackupInput): AppResult<BackupSummaryDto>

  suspend fun restoreBackup(input: RestoreBackupInput): AppResult<SpaceSummaryDto>

  suspend fun exportSpace(input: ExportSpaceInput): AppResult<ExportPackageDto>

  suspend fun importSpace(input: ImportSpaceInput): AppResult<SpaceSummaryDto>
}

/**
 * Unified Application API / UI Contract consumed exclusively by Presentation (`ADR-014`).
 */
interface FinPilotApplicationApi :
  SessionSyncContract,
  SpaceContract,
  AccountContract,
  CategoryContract,
  TransactionContract,
  ReportContract,
  BackupContract
