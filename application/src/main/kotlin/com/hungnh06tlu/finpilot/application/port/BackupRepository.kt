package com.hungnh06tlu.finpilot.application.port

import com.hungnh06tlu.finpilot.application.contract.AppResult
import com.hungnh06tlu.finpilot.domain.model.SpaceId

/**
 * Space-scoped port for AppDataFolder backup snapshots (`DRIVE_BACKUP_RESTORE.md` §2).
 *
 * Every listing, creation, loading, and retention-pruning operation MUST identify its
 * target [SpaceId] explicitly and verify ownership before reading or mutating backup payloads.
 */
interface BackupRepository {

  suspend fun listSpaceBackups(spaceId: SpaceId): AppResult<List<SpaceBackupDescriptor>>

  suspend fun createSpaceBackup(
    spaceId: SpaceId,
    request: CreateSpaceBackupRequest,
  ): AppResult<SpaceBackupDescriptor>

  suspend fun loadSpaceBackup(
    spaceId: SpaceId,
    backupHandle: BackupHandle,
  ): AppResult<SpaceBackupSnapshot>

  suspend fun deleteSpaceBackup(
    spaceId: SpaceId,
    backupHandle: BackupHandle,
  ): AppResult<Unit>
}
