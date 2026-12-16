package com.hungnh06tlu.finpilot.application.port

import com.hungnh06tlu.finpilot.application.contract.AppResult
import com.hungnh06tlu.finpilot.domain.model.SpaceId

/**
 * Space-scoped persistence port for primary Space ledger documents (`space_<spaceId>.json`, `ADR-007`).
 *
 * Space Isolation rule:
 * - Every read, existence check, metadata check, write, and deletion operation MUST carry
 *   an explicit [SpaceId] and MUST never fall back to an unscoped cross-Space query.
 * - Any mismatch between the requested [spaceId] and payload [SpaceOwned.spaceId] MUST be rejected
 *   before mutation.
 */
interface SpaceRepository {

  suspend fun loadSpace(spaceId: SpaceId): AppResult<SpaceDocumentSnapshot?>

  suspend fun exists(spaceId: SpaceId): AppResult<Boolean>

  suspend fun fetchRemoteMetadata(spaceId: SpaceId): AppResult<SpaceRemoteMetadata?>

  suspend fun saveSpace(
    spaceId: SpaceId,
    document: SpaceDocumentWrite,
  ): AppResult<SpaceDocumentSnapshot>

  suspend fun deleteSpaceData(
    spaceId: SpaceId,
    precondition: SpaceDeletePrecondition,
  ): AppResult<Unit>
}
