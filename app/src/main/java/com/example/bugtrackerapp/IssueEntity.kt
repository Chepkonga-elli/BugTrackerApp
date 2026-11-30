package com.example.bugtrackerapp

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "issues")
data class IssueEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,
    val remoteId: String? = null,
    val title: String,
    val description: String,
    val priority: String,
    val status: String,
    val createdAt: Long = System.currentTimeMillis(),
    val isSynced: Boolean = false,
    val pendingDelete: Boolean = false
)