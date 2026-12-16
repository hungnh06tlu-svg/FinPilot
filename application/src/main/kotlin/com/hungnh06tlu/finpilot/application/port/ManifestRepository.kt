package com.hungnh06tlu.finpilot.application.port

import com.hungnh06tlu.finpilot.application.contract.AppResult
import com.hungnh06tlu.finpilot.domain.model.SpaceId

/**
 * Port for the central Space registry (`manifest.json`, `DATA_STORAGE_CONTRACT.md` §4.1).
 *
 * Semantic exception (`ADR-007`):
 * - [loadGlobalManifest] and [saveGlobalManifest] are explicitly global registry operations
 *   because `manifest.json` indexes all Spaces owned by the authenticated user.
 * - All per-Space manifest operations ([getSpaceEntry], [upsertSpaceEntry], [removeSpaceEntry],
 *   and [setActiveSpace]) MUST carry an explicit [SpaceId] and enforce Space ownership checks.
 */
interface ManifestRepository {

  // --- Global Registry Operations (Explicit Exception) ---

  suspend fun loadGlobalManifest(): AppResult<SpaceManifestSnapshot?>

  suspend fun saveGlobalManifest(manifest: SpaceManifestWrite): AppResult<SpaceManifestSnapshot>

  // --- Per-Space Manifest Operations (Explicit SpaceId Required) ---

  suspend fun getSpaceEntry(spaceId: SpaceId): AppResult<ManifestSpaceEntry?>

  suspend fun upsertSpaceEntry(
    spaceId: SpaceId,
    entry: ManifestSpaceEntry,
    expectedManifestRevision: Long?,
  ): AppResult<SpaceManifestSnapshot>

  suspend fun removeSpaceEntry(
    spaceId: SpaceId,
    expectedManifestRevision: Long?,
  ): AppResult<SpaceManifestSnapshot>

  suspend fun setActiveSpace(
    spaceId: SpaceId,
    expectedManifestRevision: Long?,
  ): AppResult<SpaceManifestSnapshot>
}
