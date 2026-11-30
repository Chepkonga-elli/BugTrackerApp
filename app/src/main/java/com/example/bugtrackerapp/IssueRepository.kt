package com.example.bugtrackerapp

import kotlinx.coroutines.flow.Flow

class IssueRepository(
    private val issueDao: IssueDao,
    private val api: BugTrackerApi = RetrofitInstance.api
) {
    val issues: Flow<List<IssueEntity>> = issueDao.observeActiveIssues()

    suspend fun createIssue(title: String, description: String, priority: String, status: String): Long {
        val localIssue = IssueEntity(
            title = title,
            description = description,
            priority = priority,
            status = status,
            createdAt = System.currentTimeMillis(),
            isSynced = false,
            pendingDelete = false
        )
        val insertedId = issueDao.insertIssue(localIssue).toInt()
        val savedIssue = issueDao.getIssueById(insertedId)

        if (savedIssue != null) {
            trySyncSingleCreate(savedIssue)
        }
        return insertedId.toLong()
    }

    suspend fun updateIssue(issue: IssueEntity) {
        val updatedLocal = issue.copy(isSynced = false)
        issueDao.updateIssue(updatedLocal)

        val targetId = updatedLocal.remoteId
        if (targetId != null) {
            try {
                val response = api.updateIssue(targetId, updatedLocal)
                if (response.isSuccessful) {
                    val serverIssue = response.body() ?: updatedLocal
                    issueDao.updateIssue(serverIssue.copy(id = updatedLocal.id, isSynced = true))
                }
            } catch (_: Exception) {
                // Remains isSynced = false in Room for later sync
            }
        }
    }

    suspend fun deleteIssue(issue: IssueEntity) {
        val targetId = issue.remoteId
        if (targetId == null) {
            // Never existed on server; safe to delete locally right away
            issueDao.deleteIssueHard(issue.id)
            return
        }

        // Mark pendingDelete so it disappears from active UI and is deleted on server when online
        issueDao.updateIssue(issue.copy(pendingDelete = true, isSynced = false))
        try {
            val response = api.deleteIssue(targetId)
            if (response.isSuccessful) {
                issueDao.deleteIssueHard(issue.id)
            }
        } catch (_: Exception) {
            // Stays marked pendingDelete = true until sync runs again
        }
    }

    suspend fun syncPendingIssues(): Result<Unit> {
        return try {
            // 1. Push unsynced creates/updates
            val unsynced = issueDao.getUnsyncedIssues()
            for (item in unsynced) {
                if (item.remoteId == null) {
                    trySyncSingleCreate(item)
                } else {
                    val response = api.updateIssue(item.remoteId, item)
                    if (response.isSuccessful) {
                        val body = response.body() ?: item
                        issueDao.updateIssue(body.copy(id = item.id, isSynced = true))
                    } else {
                        return Result.failure(Exception("Update sync failed: HTTP ${response.code()}"))
                    }
                }
            }

            // 2. Push pending deletes
            val pendingDeletes = issueDao.getPendingDeletes()
            for (item in pendingDeletes) {
                val remoteId = item.remoteId
                if (remoteId == null) {
                    issueDao.deleteIssueHard(item.id)
                } else {
                    val response = api.deleteIssue(remoteId)
                    if (response.isSuccessful) {
                        issueDao.deleteIssueHard(item.id)
                    } else {
                        return Result.failure(Exception("Delete sync failed: HTTP ${response.code()}"))
                    }
                }
            }

            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun trySyncSingleCreate(issue: IssueEntity) {
        try {
            val response = api.createIssue(issue)
            if (response.isSuccessful) {
                val created = response.body()
                issueDao.updateIssue(
                    issue.copy(
                        remoteId = created?.remoteId ?: created?.id?.toString() ?: issue.remoteId,
                        isSynced = true
                    )
                )
            }
        } catch (_: Exception) {
            // Offline or unreachable; stays isSynced = false
        }
    }
}