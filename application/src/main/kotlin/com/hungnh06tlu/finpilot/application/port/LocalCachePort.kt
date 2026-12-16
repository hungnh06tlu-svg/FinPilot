package com.hungnh06tlu.finpilot.application.port

import com.hungnh06tlu.finpilot.application.contract.AppResult
import com.hungnh06tlu.finpilot.domain.model.SpaceId

/**
 * Optional, strictly **non-authoritative** local cache port (`ADR-009`, `ADR-018`,
 * `DATA_STORAGE_CONTRACT.md` §5).
 *
 * Architectural & isolation constraints:
 * - Google Drive `AppDataFolder` remains the sole authoritative cloud source of truth.
 * - Implementations may be no-op / absent; no specific cache technology (`Room`, `DataStore`,
 *   or SQLite) is selected or mandated by this port.
 * - Every Space-specific cache read, write, or invalidation MUST carry an explicit [SpaceId]
 *   and reject mismatched entry ownership before writing.
 * - Cache entries MUST be invalidated/purged on:
 *   - [CacheInvalidationReason.ACCOUNT_SWITCH] (purge all entries via [purgeAllCaches])
 *   - [CacheInvalidationReason.SIGN_OUT] (purge all entries via [purgeAllCaches])
 *   - [CacheInvalidationReason.INTEGRITY_MISMATCH] (invalidate affected Space or purge all)
 *   - [CacheInvalidationReason.SPACE_SWITCH] / [CacheInvalidationReason.RESTORE_COMPLETED]
 *     (invalidate target Space via [invalidateSpaceCache])
 */
interface LocalCachePort {

  suspend fun readSpaceCache(spaceId: SpaceId): AppResult<CachedSpaceEntry?>

  suspend fun writeSpaceCache(
    spaceId: SpaceId,
    entry: CachedSpaceEntry,
  ): AppResult<Unit>

  suspend fun invalidateSpaceCache(
    spaceId: SpaceId,
    reason: CacheInvalidationReason,
  ): AppResult<Unit>

  suspend fun purgeAllCaches(reason: CacheInvalidationReason): AppResult<Unit>
}
