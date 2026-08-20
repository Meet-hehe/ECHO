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

    private val client = SupabaseClientProvider.getClient()
    private val auth = client.auth
    private val cloudRepository = CloudEchoRepository()
    private val storageRepository = MediaStorageRepository(context)
    private val engagementRepository = EngagementRepository()
    private val userProfileRepository = UserProfileRepository()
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
                avatarUri = ce.authorProfile?.avatarUrl,
                mediaUri = ce.mediaUrl,
                mediaType = if (ce.mediaType == "VIDEO") EchoMediaType.VIDEO else EchoMediaType.IMAGE,
                caption = ce.caption,
                musicId = ce.musicId,
                musicTitle = ce.musicTitle,
                musicArtist = ce.musicArtist,
                musicAlbum = ce.musicAlbum,
                musicArtwork = ce.musicArtwork,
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
        return addMultiMediaEcho(echo, listOf(Uri.parse(echo.mediaUri)), onProgress)
    }

    suspend fun addMultiMediaEcho(
        echo: Echo,
        uris: List<Uri>,
        onProgress: (Float) -> Unit = {}
    ): Result<Unit> = withContext(Dispatchers.IO) {
        if (echo.userId == null) {
            return@withContext Result.failure(Exception("User not authenticated."))
        }

        try {
            val uploadedItems = mutableListOf<EchoMediaItem>()
            val totalSteps = uris.size.toFloat()

            uris.forEachIndexed { index, uri ->
                val stepBase = index / totalSteps
                val stepWeight = 1f / totalSteps

                val uploadResult = storageRepository.uploadMedia(uri) { stepProgress ->
                    onProgress(stepBase + (stepProgress * stepWeight))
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
                } else {
                    return@withContext Result.failure(uploadResult.exceptionOrNull() ?: Exception("Upload failed at index $index"))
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
                    UserProfile(id = currentUser.id, username = username, displayName = username)
                )
            }

            val cloudEcho = CloudEcho(
                id = echo.id,
                userId = echo.userId,
                mediaUrl = first.url,
                mediaType = first.type.name,
                caption = echo.caption,
                musicId = echo.musicId,
                musicTitle = echo.musicTitle,
                musicArtist = echo.musicArtist,
                musicAlbum = echo.musicAlbum,
                musicArtwork = echo.musicArtwork,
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
            Result.failure(e)
        }
    }

    fun getAllEchos(): List<Echo> = _echos.value

    fun getUserEchos(username: String): List<Echo> {
        return _echos.value.filter { it.username == username }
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
            Result.failure(e)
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
     * Immediately remove a blocked user's echoes from the local feed.
     */
    fun handleUserBlocked(blockedUserId: String) {
        val currentList = _echos.value.toMutableList()
        val removed = currentList.removeAll { it.userId == blockedUserId }
        if (removed) {
            _echos.value = currentList
            saveEchos()
            Log.d("EchoRepository", "Removed echoes for blocked user: $blockedUserId")
        }
        // Force a re-sync with cloud to ensure RLS-filtered data is fresh
        syncWithCloud()
    }

    suspend fun toggleLike(echoId: String): Result<Unit> {
        val currentUser = auth.currentUserOrNull() ?: return Result.failure(Exception("Not logged in"))
        val result = engagementRepository.toggleLike(echoId, currentUser.id)
        
        if (result.isSuccess) {
            val isLiked = result.getOrNull() ?: false
            // Update local state
            val currentList = _echos.value.toMutableList()
            val index = currentList.indexOfFirst { it.id == echoId }
            if (index != -1) {
                val oldEcho = currentList[index]
                val newLikeCount = if (isLiked) oldEcho.likeCount + 1 else oldEcho.likeCount - 1
                currentList[index] = oldEcho.copy(
                    isLikedByMe = isLiked,
                    likeCount = newLikeCount.coerceAtLeast(0)
                )
                _echos.value = currentList
                saveEchos()
            }
            return Result.success(Unit)
        }
        return Result.failure(result.exceptionOrNull() ?: Exception("Toggle like failed"))
    }

    suspend fun getComments(echoId: String): Result<List<Comment>> {
        return engagementRepository.getComments(echoId)
    }

    suspend fun addComment(echoId: String, content: String): Result<Comment> {
        val currentUser = auth.currentUserOrNull() ?: return Result.failure(Exception("Not logged in"))
        val result = engagementRepository.postComment(echoId, currentUser.id, content)
        if (result.isSuccess) {
            // Update local comment count
            val currentList = _echos.value.toMutableList()
            val index = currentList.indexOfFirst { it.id == echoId }
            if (index != -1) {
                val oldEcho = currentList[index]
                currentList[index] = oldEcho.copy(commentCount = oldEcho.commentCount + 1)
                _echos.value = currentList
                saveEchos()
            }
        }
        return result
    }

    suspend fun deleteComment(echoId: String, commentId: String): Result<Unit> = withContext(Dispatchers.IO) {
        val result = engagementRepository.deleteComment(commentId)
        if (result.isSuccess) {
            // Update local comment count
            val currentList = _echos.value.toMutableList()
            val index = currentList.indexOfFirst { it.id == echoId }
            if (index != -1) {
                val oldEcho = currentList[index]
                currentList[index] = oldEcho.copy(commentCount = (oldEcho.commentCount - 1).coerceAtLeast(0))
                _echos.value = currentList
                saveEchos()
            }
        }
        result
    }

    suspend fun getFollowingFeed(): Result<List<Echo>> {
        refreshFollowing()
        return Result.success(_followingEchos.value)
    }

    fun clearSession() {
        // Reset in-memory list and reload from local file (public data)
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
