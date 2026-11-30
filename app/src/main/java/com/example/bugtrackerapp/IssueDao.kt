package com.example.bugtrackerapp

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface IssueDao {

    @Query("SELECT * FROM issues WHERE pendingDelete = 0 ORDER BY createdAt DESC")
    fun observeActiveIssues(): Flow<List<IssueEntity>>

    @Query("SELECT * FROM issues WHERE id = :id LIMIT 1")
    suspend fun getIssueById(id: Int): IssueEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertIssue(issue: IssueEntity): Long

    @Update
    suspend fun updateIssue(issue: IssueEntity)

    @Query("DELETE FROM issues WHERE id = :id")
    suspend fun deleteIssueHard(id: Int)

    @Query("SELECT * FROM issues WHERE isSynced = 0 AND pendingDelete = 0")
    suspend fun getUnsyncedIssues(): List<IssueEntity>

    @Query("SELECT * FROM issues WHERE pendingDelete = 1")
    suspend fun getPendingDeletes(): List<IssueEntity>
}