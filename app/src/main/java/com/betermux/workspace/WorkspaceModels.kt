package com.betermux.workspace

const val DEFAULT_WORKSPACE_ID = "default"
const val DEFAULT_WORKSPACE_NAME = "Home"

enum class ProjectProgress(val label: String, val sortRank: Int) {
    IN_PROGRESS("Work in Progress", 0),
    PAUSED("Stopped Temporarily", 1),
    COMPLETED("Completed", 2),
    NONE("No Status", 3)
}

/**
 * Runtime-only hibernation lifecycle state for a workspace.
 * Never persisted to storage; cold starts always begin in [AWAKE].
 */
enum class WorkspaceSleepState {
    AWAKE,
    SUSPENDING,
    SLEEPING,
    RESUMING,
    ERROR
}

/**
 * Persistent identity and session association record for a project workspace.
 */
data class ProjectWorkspace(
    val id: String,
    val name: String,
    val rootPath: String,
    val sortOrder: Int,
    val sessionHandles: List<String> = emptyList(),
    val lastUsedAt: Long = 0L,
    val progress: ProjectProgress = ProjectProgress.NONE,
    val isFavorite: Boolean = false
)

/**
 * Immutable snapshot exposed via [WorkspaceManager.state].
 */
data class WorkspaceStateSnapshot(
    val workspaces: List<ProjectWorkspace>,
    val activeWorkspaceId: String,
    val sleepStates: Map<String, WorkspaceSleepState>
)
