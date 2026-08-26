package com.echo.app.data

import android.content.Context
import android.net.Uri
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import com.echo.app.utils.LocationUtils
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.query.filter.PostgrestFilterBuilder
import kotlinx.serialization.json.jsonPrimitive

class EchoRepository private constructor(private val context: Context) {
    private val _echos = MutableStateFlow<List<Echo>>(emptyList())
    val echos: StateFlow<List<Echo>> = _echos.asStateFlow()

    private val _followingEchos = MutableStateFlow<List<Echo>>(emptyList())
    val followingEchos: StateFlow<List<Echo>> = _followingEchos.asStateFlow()

    private val _trendingEchos = MutableStateFlow<List<Echo>>(emptyList())
    val trendingEchos: StateFlow<List<Echo>> = _trendingEchos.asStateFlow()

    private val _recentEchos = MutableStateFlow<List<Echo>>(emptyList())
    val recentEchos: StateFlow<List<Echo>> = _recentEchos.asStateFlow()

    private val _forYouEchos = MutableStateFlow<List<Echo>>(emptyList())
    val forYouEchos: StateFlow<List<Echo>> = _forYouEchos.asStateFlow()

    private val client = SupabaseClientProvider.getClient()
    private val auth = client.auth
    private val cloudRepository = CloudEchoRepository()
    private val storageRepository = MediaStorageRepository(context)
    private val engagementRepository = EngagementRepository()
    private val userProfileRepository = UserProfileRepository.getInstance()
    private val followRepository = FollowRepository()
    private val scope = CoroutineScope(Dispatchers.IO)
    private val file = File(context.filesDir, "echos.json")

    // Pagination State
    private val _isLoadingForYou = MutableStateFlow(false)
    val isLoadingForYou: StateFlow<Boolean> = _isLoadingForYou.asStateFlow()
    
    private val _isRefreshingForYou = MutableStateFlow(false)
    val isRefreshingForYou: StateFlow<Boolean> = _isRefreshingForYou.asStateFlow()

    private val _isEndOfForYou = MutableStateFlow(false)
    val isEndOfForYou: StateFlow<Boolean> = _isEndOfForYou.asStateFlow()

    private var lastForYouTs: String? = null
    private var lastForYouId: String? = null

    private val _isLoadingFollowing = MutableStateFlow(false)
    val isLoadingFollowing: StateFlow<Boolean> = _isLoadingFollowing.asStateFlow()

    private val _isRefreshingFollowing = MutableStateFlow(false)
    val isRefreshingFollowing: StateFlow<Boolean> = _isRefreshingFollowing.asStateFlow()

    private val _isEndOfFollowing = MutableStateFlow(false)
    val isEndOfFollowing: StateFlow<Boolean> = _isEndOfFollowing.asStateFlow()

    private var lastFollowingTs: String? = null
    private var lastFollowingId: String? = null

    private val jsonConfig = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        encodeDefaults = true
    }
    
    private val isoFormatter = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }

    init {
        loadEchos()
        refreshForYou()
    }

    fun refreshForYou() {
        if (_isLoadingForYou.value) return
        scope.launch {
            _isLoadingForYou.value = true
            _isRefreshingForYou.value = true
            _isEndOfForYou.value = false
            lastForYouTs = null
            lastForYouId = null

            val result = cloudRepository.getEchoesPage(pageSize = 20)
            if (result.isSuccess) {
                val cloudEchos = result.getOrNull() ?: emptyList()
                val mapped = mapCloudEchos(cloudEchos)

                // Combine with local mock data (where userId is null)
                val combined = (mapped + _echos.value.filter { it.userId == null })
                    .distinctBy { it.id }
                    .sortedByDescending { it.createdAt }

                _echos.value = combined
                saveEchos()

                if (cloudEchos.isNotEmpty()) {
                    lastForYouTs = cloudEchos.last().createdAt
                    lastForYouId = cloudEchos.last().id
                }
                _isEndOfForYou.value = cloudEchos.size < 20
                Log.d("EchoRepository", "For You refreshed. Count: ${combined.size}")
            } else {
                Log.e("EchoRepository", "Failed to refresh For You: ${result.exceptionOrNull()?.message}")
            }
            _isLoadingForYou.value = false
            _isRefreshingForYou.value = false
        }
    }

    suspend fun loadNextPageForYou(): Result<Unit> {
        if (_isLoadingForYou.value || _isEndOfForYou.value) return Result.success(Unit)
        _isLoadingForYou.value = true

        return try {
            val result = cloudRepository.getEchoesPage(
                pageSize = 20,
                lastTimestamp = lastForYouTs,
                lastId = lastForYouId
            )

            if (result.isSuccess) {
                val cloudEchos = result.getOrNull() ?: emptyList()
                val mapped = mapCloudEchos(cloudEchos)

                if (mapped.isNotEmpty()) {
                    val currentList = _echos.value.toMutableList()
                    // Deduplicate and append
                    val newItems = mapped.filter { newItem -> currentList.none { it.id == newItem.id } }
                    currentList.addAll(newItems)
                    _echos.value = currentList.distinctBy { it.id }.sortedByDescending { it.createdAt }

                    lastForYouTs = cloudEchos.last().createdAt
                    lastForYouId = cloudEchos.last().id
                }

                _isEndOfForYou.value = cloudEchos.size < 20
                Log.d("EchoRepository", "Loaded next For You page. New size: ${_echos.value.size}")
                Result.success(Unit)
            } else {
                val error = result.exceptionOrNull() ?: Exception("Unknown error")
                Log.e("EchoRepository", "Failed to load next page: ${error.message}")
                Result.failure(error)
            }
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            _isLoadingForYou.value = false
        }
    }

    private fun mapCloudEchos(cloudEchos: List<CloudEcho>): List<Echo> {
        return cloudEchos.map { ce ->
            val timestamp = try {
                ce.createdAt?.let { dateStr ->
                    val clean = dateStr.substringBefore(".")
                        .substringBefore("+")
                        .substringBefore("Z")
                    isoFormatter.parse(clean)?.time 
                } ?: System.currentTimeMillis()
            } catch (e: Exception) {
                System.currentTimeMillis()
            }

            Echo(
                id = ce.id ?: "",
                userId = ce.userId,
                username = ce.authorProfile?.displayName ?: ce.authorProfile?.username ?: "User", 
                userHandle = "@${ce.authorProfile?.username ?: "user"}",
                avatarUri = ce.authorProfile?.avatarUrl, // Correctly mapped from CloudEcho's profile join
                mediaUri = ce.mediaUrl,
                mediaType = if (ce.mediaType == "VIDEO") EchoMediaType.VIDEO else EchoMediaType.IMAGE,
                caption = ce.caption,
                musicTrackId = ce.musicTrackId,
                musicProvider = ce.musicProvider,
                musicTitle = ce.musicTitle,
                musicArtist = ce.musicArtist,
                musicArtworkUrl = ce.musicArtworkUrl,
                musicUrl = ce.musicUrl,
                musicSourceType = ce.musicSourceType,
                musicClipStartMs = ce.musicClipStartMs,
                musicClipEndMs = ce.musicClipEndMs,
                locationName = ce.locationName,
                latitude = ce.latitude,
                longitude = ce.longitude,
                createdAt = timestamp,
                likeCount = ce.likes?.firstOrNull()?.count ?: 0,
                commentCount = ce.comments?.firstOrNull()?.count ?: 0,
                mediaWidth = ce.mediaWidth,
                mediaHeight = ce.mediaHeight,
                mediaDurationMs = ce.mediaDurationMs,
                mediaSizeBytes = ce.mediaSizeBytes,
                mediaMimeType = ce.mediaMimeType,
                mediaItems = ce.mediaItems ?: emptyList()
            )
        }
    }

    fun refreshFollowing() {
        val currentUser = auth.currentUserOrNull() ?: return
        if (_isLoadingFollowing.value) return
        
        scope.launch {
            _isLoadingFollowing.value = true
            _isRefreshingFollowing.value = true
            _isEndOfFollowing.value = false
            lastFollowingTs = null
            lastFollowingId = null

            // 1. Get IDs of users I follow
            val followingResult = followRepository.getFollowing(currentUser.id)
            val followingIds = followingResult.getOrNull() ?: emptyList()

            if (followingIds.isEmpty()) {
                _followingEchos.value = emptyList()
                _isEndOfFollowing.value = true
                _isLoadingFollowing.value = false
                _isRefreshingFollowing.value = false
                return@launch
            }

            val result = cloudRepository.getFollowingFeedPage(
                followingIds = followingIds,
                pageSize = 20
            )

            if (result.isSuccess) {
                val cloudEchos = result.getOrNull() ?: emptyList()
                val mapped = mapCloudEchos(cloudEchos)

                _followingEchos.value = mapped
                if (cloudEchos.isNotEmpty()) {
                    lastFollowingTs = cloudEchos.last().createdAt
                    lastFollowingId = cloudEchos.last().id
                }
                _isEndOfFollowing.value = cloudEchos.size < 20
            }
            _isLoadingFollowing.value = false
            _isRefreshingFollowing.value = false
        }
    }

    suspend fun loadNextPageFollowing(): Result<Unit> {
        val currentUser = auth.currentUserOrNull() ?: return Result.failure(Exception("Not logged in"))
        if (_isLoadingFollowing.value || _isEndOfFollowing.value) return Result.success(Unit)
        
        _isLoadingFollowing.value = true
        return try {
            val followingResult = followRepository.getFollowing(currentUser.id)
            val followingIds = followingResult.getOrNull() ?: emptyList()

            val result = cloudRepository.getFollowingFeedPage(
                followingIds = followingIds,
                pageSize = 20,
                lastTimestamp = lastFollowingTs,
                lastId = lastFollowingId
            )

            if (result.isSuccess) {
                val cloudEchos = result.getOrNull() ?: emptyList()
                val mapped = mapCloudEchos(cloudEchos)

                if (mapped.isNotEmpty()) {
                    val currentList = _followingEchos.value.toMutableList()
                    val newItems = mapped.filter { newItem -> currentList.none { it.id == newItem.id } }
                    currentList.addAll(newItems)
                    _followingEchos.value = currentList.distinctBy { it.id }.sortedByDescending { it.createdAt }

                    lastFollowingTs = cloudEchos.last().createdAt
                    lastFollowingId = cloudEchos.last().id
                }

                _isEndOfFollowing.value = cloudEchos.size < 20
                Result.success(Unit)
            } else {
                Result.failure(result.exceptionOrNull() ?: Exception("Unknown error"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            _isLoadingFollowing.value = false
        }
    }

    private fun syncWithCloud() {
        refreshForYou()
    }

    private fun loadEchos() {
        if (file.exists()) {
            try {
                val json = file.readText()
                val loadedEchos = jsonConfig.decodeFromString<List<Echo>>(json)
                _echos.value = loadedEchos
            } catch (e: Exception) {
                _echos.value = MockEchoData.dummyEchos
            }
        } else {
            _echos.value = MockEchoData.dummyEchos
            saveEchos()
        }
    }

    private fun saveEchos() {
        try {
            val json = jsonConfig.encodeToString(_echos.value)
            file.writeText(json)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    suspend fun addEcho(
        echo: Echo,
        onProgress: (Float) -> Unit = {}
    ): Result<Unit> {
        return addMultiMediaEcho(echo, listOf(Uri.parse(echo.mediaUri)), audioUri = null, onProgress = onProgress)
    }

    suspend fun addMultiMediaEcho(
        echo: Echo,
        uris: List<Uri>,
        audioUri: Uri? = null,
        onProgress: (Float) -> Unit = {}
    ): Result<Unit> = withContext(Dispatchers.IO) {
        if (echo.userId == null) {
            return@withContext Result.failure(Exception("User not authenticated."))
        }

        try {
            val uploadedItems = mutableListOf<EchoMediaItem>()
            var audioUrl: String? = null
            
            // Calculate total steps (media items + optional audio)
            val totalMediaCount = uris.size
            val hasAudio = audioUri != null
            val totalSteps = (totalMediaCount + (if (hasAudio) 1 else 0)).toFloat()
            var currentStep = 0

            // 1. Upload Media Items (Images/Videos)
            uris.forEachIndexed { index, uri ->
                val uploadResult = storageRepository.uploadMedia(uri) { stepProgress ->
                    val progress = (currentStep + stepProgress) / totalSteps
                    onProgress(progress)
                }

                if (uploadResult.isSuccess) {
                    val mediaResult = uploadResult.getOrNull()!!
                    uploadedItems.add(
                        EchoMediaItem(
                            url = mediaResult.url,
                            type = if (context.contentResolver.getType(uri)?.contains("video") == true) EchoMediaType.VIDEO else EchoMediaType.IMAGE,
                            width = mediaResult.metadata.width,
                            height = mediaResult.metadata.height,
                            durationMs = mediaResult.metadata.durationMs,
                            sizeBytes = mediaResult.metadata.sizeBytes,
                            mimeType = mediaResult.metadata.mimeType
                        )
                    )
                    currentStep++
                } else {
                    return@withContext Result.failure(uploadResult.exceptionOrNull() ?: Exception("Upload failed at index $index"))
                }
            }

            // 2. Upload Audio if present
            if (audioUri != null) {
                val audioResult = storageRepository.uploadMedia(audioUri) { stepProgress ->
                    val progress = (currentStep + stepProgress) / totalSteps
                    onProgress(progress)
                }
                
                if (audioResult.isSuccess) {
                    audioUrl = audioResult.getOrNull()!!.url
                    currentStep++
                } else {
                    return@withContext Result.failure(audioResult.exceptionOrNull() ?: Exception("Audio upload failed"))
                }
            }

            if (uploadedItems.isEmpty()) return@withContext Result.failure(Exception("No media uploaded"))

            // Use first item for legacy compatibility fields
            val first = uploadedItems.first()

            // Ensure profile exists
            val currentUser = auth.currentUserOrNull()
            if (currentUser != null) {
                val username = currentUser.userMetadata?.get("username")?.jsonPrimitive?.content 
                    ?: currentUser.email?.substringBefore("@") 
                    ?: "user_${currentUser.id.take(5)}"
                
                userProfileRepository.ensureProfileExists(
                    UserProfile(
                        id = currentUser.id, 
                        username = username, 
                        displayName = username,
                        avatarUrl = echo.avatarUri // Include the avatar URL!
                    )
                )
            }

            val cloudEcho = CloudEcho(
                id = echo.id,
                userId = echo.userId,
                mediaUrl = first.url,
                mediaType = first.type.name,
                caption = echo.caption,
                musicTrackId = echo.musicTrackId,
                musicProvider = echo.musicProvider,
                musicTitle = echo.musicTitle,
                musicArtist = echo.musicArtist,
                musicArtworkUrl = echo.musicArtworkUrl,
                musicUrl = audioUrl ?: echo.musicUrl,
                musicSourceType = echo.musicSourceType,
                musicClipStartMs = echo.musicClipStartMs,
                musicClipEndMs = echo.musicClipEndMs,
                locationName = echo.locationName,
                latitude = echo.latitude,
                longitude = echo.longitude,
                mediaWidth = first.width,
                mediaHeight = first.height,
                mediaDurationMs = first.durationMs,
                mediaSizeBytes = first.sizeBytes,
                mediaMimeType = first.mimeType,
                mediaItems = uploadedItems
            )

            val dbResult = cloudRepository.createEcho(cloudEcho)
            if (dbResult.isSuccess) {
                val updatedLocalEcho = echo.copy(
                    mediaUri = first.url,
                    mediaType = first.type,
                    musicUrl = audioUrl ?: echo.musicUrl,
                    musicSourceType = echo.musicSourceType,
                    musicProvider = echo.musicProvider,
                    musicTrackId = echo.musicTrackId,
                    musicArtworkUrl = echo.musicArtworkUrl,
                    musicClipStartMs = echo.musicClipStartMs,
                    musicClipEndMs = echo.musicClipEndMs,
                    mediaWidth = first.width,
                    mediaHeight = first.height,
                    mediaDurationMs = first.durationMs,
                    mediaSizeBytes = first.sizeBytes,
                    mediaMimeType = first.mimeType,
                    mediaItems = uploadedItems
                )
                val currentList = _echos.value.toMutableList()
                currentList.add(0, updatedLocalEcho)
                _echos.value = currentList
                saveEchos()
                Result.success(Unit)
            } else {
                Result.failure(dbResult.exceptionOrNull() ?: Exception("DB error"))
            }
        } catch (e: Exception) {
            Log.e("EchoRepository", "Multi-media upload failed: ${e.message}")
            Result.failure(mapSupabaseError(e))
        }
    }

    private fun mapSupabaseError(e: Exception): Exception {
        val msg = e.message ?: ""
        return when {
            msg.contains("Unable to resolve host") || msg.contains("timeout") -> 
                Exception("Network error. Please check your connection.")
            msg.contains("401") || msg.contains("JWT") -> 
                Exception("Session expired.")
            else -> Exception("Something went wrong.")
        }
    }

    fun getAllEchos(): List<Echo> = _echos.value

    fun getUserEchos(username: String): List<Echo> {
        return _echos.value.filter { it.username == username }
    }

    suspend fun fetchUserEchos(userId: String): Result<List<Echo>> = withContext(Dispatchers.IO) {
        try {
            val result = cloudRepository.getUserEchoes(userId)
            if (result.isSuccess) {
                val mapped = mapCloudEchos(result.getOrNull() ?: emptyList())
                Result.success(mapped)
            } else {
                Result.failure(result.exceptionOrNull() ?: Exception("Unknown error"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun getEchoById(id: String): Echo? {
        return _echos.value.find { it.id == id }
    }

    suspend fun fetchEchoById(id: String): Result<Echo?> = withContext(Dispatchers.IO) {
        try {
            val result = cloudRepository.getEchoById(id)
            if (result.isSuccess) {
                val cloudEcho = result.getOrNull()
                val mapped = if (cloudEcho != null) mapCloudEchos(listOf(cloudEcho)).firstOrNull() else null
                Result.success(mapped)
            } else {
                Result.failure(result.exceptionOrNull() ?: Exception("Unknown error"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun removeEcho(id: String) {
        val currentList = _echos.value.toMutableList()
        val removed = currentList.removeAll { it.id == id }
        if (removed) {
            _echos.value = currentList
            saveEchos()
        }
        
        val followingList = _followingEchos.value.toMutableList()
        val removedFollowing = followingList.removeAll { it.id == id }
        if (removedFollowing) {
            _followingEchos.value = followingList
        }
    }

    suspend fun deleteEcho(id: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            // 1. Identify all media paths associated with this Echo
            val echoToDelete = _echos.value.find { it.id == id } 
                ?: return@withContext Result.failure(Exception("Echo not found in local state"))

            val mediaUrls = if (echoToDelete.mediaItems.isNotEmpty()) {
                echoToDelete.mediaItems.map { it.url }
            } else {
                listOf(echoToDelete.mediaUri)
            }

            // 2. Delete the database record first (Enforced by RLS)
            val dbResult = cloudRepository.deleteEcho(id)
            
            if (dbResult.isSuccess) {
                // 3. Cleanup local state immediately
                removeEcho(id)

                // 4. Cleanup Storage objects (Best effort)
                // Note: This relies on the authenticated user's Storage RLS.
                val storageResult = storageRepository.deleteAllMedia(mediaUrls)
                if (storageResult.isFailure) {
                    Log.e("EchoRepository", "Database record deleted but Storage cleanup failed for Echo $id")
                }
                
                Result.success(Unit)
            } else {
                dbResult
            }
        } catch (e: Exception) {
            Log.e("EchoRepository", "Failed to delete Echo $id: ${e.message}")
            Result.failure(mapSupabaseError(e))
        }
    }

    fun updateEcho(echo: Echo) {
        val currentList = _echos.value.toMutableList()
        val index = currentList.indexOfFirst { it.id == echo.id }
        if (index != -1) {
            currentList[index] = echo
            _echos.value = currentList
            saveEchos()
        }
    }

    /**
     * Updates the avatar and display name for all echos belonging to a specific user in the local cache.
     * Useful after a profile update.
     */
    fun updateUserInfoInCache(userId: String, newUsername: String, newAvatarUrl: String?) {
        val updateInList = { list: List<Echo> ->
            list.map { 
                if (it.userId == userId) {
                    it.copy(username = newUsername, avatarUri = newAvatarUrl)
                } else it
            }
        }
        
        _echos.value = updateInList(_echos.value)
        _followingEchos.value = updateInList(_followingEchos.value)
        saveEchos()
        Log.d("EchoRepository", "Updated user info in cache for $userId")
    }

    /**
     * Immediately remove a blocked user's echoes from all local lists.
     */
    fun handleUserBlocked(blockedUserId: String) {
        if (blockedUserId.isEmpty()) return

        val removeFromList = { list: List<Echo> ->
            list.filter { it.userId != blockedUserId }
        }
        
        _echos.value = removeFromList(_echos.value)
        _followingEchos.value = removeFromList(_followingEchos.value)
        _trendingEchos.value = removeFromList(_trendingEchos.value)
        _recentEchos.value = removeFromList(_recentEchos.value)
        _forYouEchos.value = removeFromList(_forYouEchos.value)
        
        saveEchos()
        Log.d("EchoRepository", "Removed all echoes for blocked user: $blockedUserId from all lists")
        
        // Force a re-sync with cloud to ensure RLS-filtered data is fresh for the remaining items
        syncWithCloud()
    }

    private val _likingEchoes = MutableStateFlow<Set<String>>(emptySet())

    suspend fun toggleLike(echoId: String): Result<Unit> {
        val currentUser = auth.currentUserOrNull() ?: return Result.failure(Exception("Not logged in"))
        
        if (_likingEchoes.value.contains(echoId)) return Result.success(Unit)
        
        // 1. Snapshot old state for rollback
        val oldEcho = _echos.value.find { it.id == echoId } ?: return Result.failure(Exception("Echo not found"))
        val wasLiked = oldEcho.isLikedByMe
        
        // 2. Optimistic Update
        updateEchoInAllLists(echoId) { echo ->
            val newLiked = !wasLiked
            val newCount = if (newLiked) echo.likeCount + 1 else echo.likeCount - 1
            echo.copy(isLikedByMe = newLiked, likeCount = newCount.coerceAtLeast(0))
        }

        _likingEchoes.value += echoId
        val result = engagementRepository.toggleLike(echoId, currentUser.id)
        
        if (result.isSuccess) {
            val isLikedFromServer = result.getOrNull() ?: false
            
            // Reconcile if server state differs from our optimistic guess
            if (isLikedFromServer == wasLiked) {
                // This means the toggle failed to change state as expected or was already in that state
                updateEchoInAllLists(echoId) { it.copy(isLikedByMe = isLikedFromServer) }
            }

            // Trigger Notification if currently liked
            if (isLikedFromServer) {
                NotificationManager.notify(
                    recipientId = oldEcho.userId ?: "",
                    actorId = currentUser.id,
                    type = NotificationType.LIKE,
                    echoId = echoId
                )
            }
            _likingEchoes.value -= echoId
            return Result.success(Unit)
        } else {
            // 3. Rollback on Failure
            updateEchoInAllLists(echoId) { it.copy(isLikedByMe = wasLiked, likeCount = oldEcho.likeCount) }
            _likingEchoes.value -= echoId
            return Result.failure(result.exceptionOrNull() ?: Exception("Toggle like failed"))
        }
    }

    suspend fun getComments(echoId: String): Result<List<Comment>> {
        return engagementRepository.getComments(echoId)
    }

    private val _isPostingComment = MutableStateFlow<String?>(null) // EchoId being commented on
    suspend fun addComment(echoId: String, content: String): Result<Comment> = withContext(Dispatchers.IO) {
        if (_isPostingComment.value == echoId) return@withContext Result.failure(Exception("Still posting previous comment"))
        
        val currentUser = auth.currentUserOrNull() ?: return@withContext Result.failure(Exception("Not logged in"))
        
        _isPostingComment.value = echoId
        val result = engagementRepository.postComment(echoId, currentUser.id, content)
        if (result.isSuccess) {
            val newComment = result.getOrNull()
            try {
                // Update local comment count in all relevant lists
                updateEchoCommentCount(echoId, 1)

                // Trigger Notification
                val echo = _echos.value.find { it.id == echoId }
                if (echo?.userId != null && newComment != null) {
                    NotificationManager.notify(
                        recipientId = echo.userId,
                        actorId = currentUser.id,
                        type = NotificationType.COMMENT,
                        echoId = echoId,
                        commentId = newComment.id
                    )
                }
            } catch (e: Exception) {
                Log.e("EchoRepository", "Local count update or notify failed: ${e.message}")
            }
        }
        _isPostingComment.value = null
        result
    }

    suspend fun deleteComment(echoId: String, commentId: String): Result<Unit> = withContext(Dispatchers.IO) {
        val result = engagementRepository.deleteComment(commentId)
        if (result.isSuccess) {
            try {
                // Update local comment count in all relevant lists
                updateEchoCommentCount(echoId, -1)
            } catch (e: Exception) {
                Log.e("EchoRepository", "Local count update failed: ${e.message}")
            }
        }
        result
    }

    private fun updateEchoCommentCount(echoId: String, delta: Int) {
        updateEchoInAllLists(echoId) { it.copy(commentCount = (it.commentCount + delta).coerceAtLeast(0)) }
    }

    private fun updateEchoInAllLists(echoId: String, transform: (Echo) -> Echo) {
        val updateList = { list: List<Echo> ->
            val index = list.indexOfFirst { it.id == echoId }
            if (index != -1) {
                val newList = list.toMutableList()
                newList[index] = transform(list[index])
                newList
            } else list
        }

        _echos.value = updateList(_echos.value)
        _followingEchos.value = updateList(_followingEchos.value)
        _trendingEchos.value = updateList(_trendingEchos.value)
        _recentEchos.value = updateList(_recentEchos.value)
        _forYouEchos.value = updateList(_forYouEchos.value)
        saveEchos()
    }

    suspend fun getFollowingFeed(): Result<List<Echo>> {
        refreshFollowing()
        return Result.success(_followingEchos.value)
    }

    private val _isRefreshingTrending = MutableStateFlow(false)
    fun refreshTrending() {
        if (_isRefreshingTrending.value) return
        scope.launch {
            _isRefreshingTrending.value = true
            val result = cloudRepository.getTrendingEchoes(limit = 10)
            if (result.isSuccess) {
                _trendingEchos.value = mapCloudEchos(result.getOrNull() ?: emptyList())
            }
            _isRefreshingTrending.value = false
        }
    }

    private val _isRefreshingRecent = MutableStateFlow(false)
    fun refreshRecent() {
        if (_isRefreshingRecent.value) return
        scope.launch {
            _isRefreshingRecent.value = true
            val result = cloudRepository.getRecentEchoes(limit = 10)
            if (result.isSuccess) {
                _recentEchos.value = mapCloudEchos(result.getOrNull() ?: emptyList())
            }
            _isRefreshingRecent.value = false
        }
    }

    fun refreshForYouRanked(location: EchoLocation? = null) {
        if (_isLoadingForYou.value) return
        scope.launch {
            _isLoadingForYou.value = true
            _isRefreshingForYou.value = true
            
            val result = cloudRepository.getEchoesPage(pageSize = 50)
            if (result.isSuccess) {
                val list = mapCloudEchos(result.getOrNull() ?: emptyList())
                val ranked = list.sortedByDescending { echo ->
                    // Score = (1000 / hours_old) + engagement_score + proximity_bonus
                    val hoursOld = (System.currentTimeMillis() - echo.createdAt) / 3600000.0
                    val recency = 1000.0 / (hoursOld + 1.0)
                    val engagement = (echo.likeCount * 5.0) + (echo.commentCount * 10.0)
                    val bonus = if (location != null && echo.latitude != null && echo.longitude != null) {
                        val d = LocationUtils.calculateDistance(location.latitude, location.longitude, echo.latitude, echo.longitude)
                        if (d < 1000) 50.0 else if (d < 5000) 20.0 else 0.0
                    } else 0.0
                    recency + engagement + bonus
                }.take(15)
                _forYouEchos.value = ranked
                
                // Also update the general feed with fresh data
                _echos.value = (list + _echos.value).distinctBy { it.id }.sortedByDescending { it.createdAt }
            }
            _isLoadingForYou.value = false
            _isRefreshingForYou.value = false
        }
    }

    fun refreshAllExplore(location: EchoLocation? = null) {
        refreshForYouRanked(location)
        refreshFollowing()
        refreshTrending()
        refreshRecent()
    }

    fun clearSession() {
        // Delete local cache file
        if (file.exists()) {
            file.delete()
        }
        // Reset in-memory list
        _echos.value = emptyList()
        _followingEchos.value = emptyList()
        _trendingEchos.value = emptyList()
        _recentEchos.value = emptyList()
        _forYouEchos.value = emptyList()
        
        // Reload default mock data if needed or stay empty until next sync
        loadEchos()
        syncWithCloud()
    }

    companion object {
        @Volatile
        private var INSTANCE: EchoRepository? = null

        fun getInstance(context: Context): EchoRepository {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: EchoRepository(context.applicationContext).also { INSTANCE = it }
            }
        }
    }
}
