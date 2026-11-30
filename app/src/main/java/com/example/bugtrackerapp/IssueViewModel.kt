package com.example.bugtrackerapp

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.asLiveData
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.IOException

enum class SyncState {
    IDLE,
    SYNCING,
    SYNCED_OFFLINE_QUEUED,
    SYNCED_ONLINE,
    FAILED
}

class IssueViewModel(
    private val repository: IssueRepository
) : ViewModel() {

    // Reactive list of active issues from Room
    val issues: LiveData<List<IssueEntity>> = repository.issues.asLiveData()

    // In-progress draft fields (survive screen rotation / configuration changes)
    private val _draftTitle = MutableLiveData("")
    val draftTitle: LiveData<String> = _draftTitle

    private val _draftDescription = MutableLiveData("")
    val draftDescription: LiveData<String> = _draftDescription

    private val _draftPriority = MutableLiveData("MEDIUM")
    val draftPriority: LiveData<String> = _draftPriority

    private val _draftStatus = MutableLiveData("OPEN")
    val draftStatus: LiveData<String> = _draftStatus

    private val _syncState = MutableLiveData(SyncState.IDLE)
    val syncState: LiveData<SyncState> = _syncState

    private val _statusMessage = MutableLiveData<String?>(null)
    val statusMessage: LiveData<String?> = _statusMessage

    fun updateDraft(
        title: String = _draftTitle.value.orEmpty(),
        description: String = _draftDescription.value.orEmpty(),
        priority: String = _draftPriority.value ?: "MEDIUM",
        status: String = _draftStatus.value ?: "OPEN"
    ) {
        _draftTitle.value = title
        _draftDescription.value = description
        _draftPriority.value = priority
        _draftStatus.value = status
    }

    fun clearDraft() {
        _draftTitle.value = ""
        _draftDescription.value = ""
        _draftPriority.value = "MEDIUM"
        _draftStatus.value = "OPEN"
    }

    fun submitIssue() {
        val title = _draftTitle.value.orEmpty().trim()
        val description = _draftDescription.value.orEmpty().trim()
        val priority = _draftPriority.value ?: "MEDIUM"
        val status = _draftStatus.value ?: "OPEN"

        if (title.isEmpty() || description.isEmpty()) {
            _statusMessage.value = "Please enter both a title and a description."
            return
        }

        viewModelScope.launch {
            _syncState.value = SyncState.SYNCING
            repository.createIssue(title, description, priority, status)
            clearDraft()
            // Attempt sync with automatic retries on transient failures
            syncWithRetry()
        }
    }

    fun updateExistingIssue(issue: IssueEntity) {
        viewModelScope.launch {
            _syncState.value = SyncState.SYNCING
            repository.updateIssue(issue)
            syncWithRetry()
        }
    }

    fun deleteIssue(issue: IssueEntity) {
        viewModelScope.launch {
            _syncState.value = SyncState.SYNCING
            repository.deleteIssue(issue)
            syncWithRetry()
        }
    }

    fun retrySyncNow() {
        viewModelScope.launch {
            syncWithRetry()
        }
    }

    /**
     * Retries failed sync attempts using exponential backoff (1s, 2s, 4s).
     * Because the issue is already saved in Room, offline work is never lost.
     */
    suspend fun syncWithRetry(maxAttempts: Int = 3) {
        _syncState.value = SyncState.SYNCING
        var delayMs = 1000L

        for (attempt in 1..maxAttempts) {
            val result = repository.syncPendingIssues()
            if (result.isSuccess) {
                _syncState.value = SyncState.SYNCED_ONLINE
                _statusMessage.value = "All issues synced with server."
                return
            }

            if (attempt < maxAttempts) {
                _statusMessage.value = "Sync attempt $attempt failed. Retrying in ${delayMs / 1000}s..."
                delay(delayMs)
                delayMs *= 2
            }
        }

        _syncState.value = SyncState.SYNCED_OFFLINE_QUEUED
        _statusMessage.value = "Saved locally. Sync will retry when connection is available."
    }
}

class IssueViewModelFactory(
    private val repository: IssueRepository
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(IssueViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return IssueViewModel(repository) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
// made a branch...