package com.example.gramofonapp.data.repository

import android.util.Log
import android.util.LruCache
import com.example.gramofonapp.data.model.AudioFile

class CachingAudioRepository(
    private val delegate: AudioRepository,
    private val cacheDurationMs: Long = 5 * 60_000,
    private val maxSize: Int = 3,
): AudioRepository {

    private data class CacheEntry(
        val value: AudioFile?,
        val timestamp: Long
    )

    private fun isCacheValid(timestamp: Long): Boolean {
        // TTL check
        return System.currentTimeMillis() - timestamp < cacheDurationMs
    }
    private val cache = LruCache<Long, CacheEntry>(maxSize)

    override suspend fun getAudioFiles(): List<AudioFile> {
        return delegate.getAudioFiles()
    }

    override suspend fun getAudioFileById(id: Long): AudioFile? {
        val cached = cache.get(id)
        if (cached != null && isCacheValid(cached.timestamp)) {
            Log.d("CachingAudioRepository", "from cache")
            return cached.value
        }

        val result = delegate.getAudioFileById(id)
        cache.put(id, CacheEntry(result, System.currentTimeMillis()))
        Log.d("CachingAudioRepository", "from delegate")
        return result
    }

    override suspend fun updateAudioFile(audioFile: AudioFile): Boolean {
        return delegate.updateAudioFile(audioFile)
    }

    override suspend fun addAudioFile(audioFile: AudioFile): Long? {
        return delegate.addAudioFile(audioFile)
    }

    override suspend fun deleteAudioFile(id: Long): Boolean {
        return delegate.deleteAudioFile(id)
    }

    override suspend fun containsAudioFile(id: Long): Boolean {
        return delegate.containsAudioFile(id)
    }
}