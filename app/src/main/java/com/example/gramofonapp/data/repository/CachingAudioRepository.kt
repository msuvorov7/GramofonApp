//package com.example.gramofonapp.data.repository
//
//import android.util.Log
//import android.util.LruCache
//import com.example.gramofonapp.player.model.Track
//
//class CachingAudioRepository(
//    private val delegate: AudioRepository,
//    private val cacheDurationMs: Long = 5 * 60_000,
//    private val maxSize: Int = 3,
//): AudioRepository {
//
//    private data class CacheEntry(
//        val value: Track?,
//        val timestamp: Long
//    )
//
//    private fun isCacheValid(timestamp: Long): Boolean {
//        // TTL check
//        return System.currentTimeMillis() - timestamp < cacheDurationMs
//    }
//    private val cache = LruCache<Long, CacheEntry>(maxSize)
//
//    override suspend fun loadShuffleBatch(token: String?, limit: Int): PagedResult<Track> {
//        return delegate.loadShuffleBatch(token, limit)
//    }
//
//    override suspend fun resetShuffleState(): Boolean {
//        return delegate.resetShuffleState()
//    }
//
//    override suspend fun getAudioFiles(): List<Track> {
//        return delegate.getAudioFiles()
//    }
//
//    override suspend fun getAudioFileById(id: Long): Track? {
//        val cached = cache.get(id)
//        if (cached != null && isCacheValid(cached.timestamp)) {
//            Log.d("CachingAudioRepository", "from cache")
//            return cached.value
//        }
//
//        val result = delegate.getAudioFileById(id)
//        cache.put(id, CacheEntry(result, System.currentTimeMillis()))
//        Log.d("CachingAudioRepository", "from delegate")
//        return result
//    }
//
//    override suspend fun updateAudioFile(audioFile: Track): Boolean {
//        return delegate.updateAudioFile(audioFile)
//    }
//
//    override suspend fun addAudioFile(audioFile: Track): Long? {
//        return delegate.addAudioFile(audioFile)
//    }
//
//    override suspend fun deleteAudioFile(id: Long): Boolean {
//        return delegate.deleteAudioFile(id)
//    }
//
//    override suspend fun containsAudioFile(id: Long): Boolean {
//        return delegate.containsAudioFile(id)
//    }
//}