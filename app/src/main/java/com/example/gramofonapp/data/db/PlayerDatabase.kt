package com.example.gramofonapp.data.db

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase


@Entity(tableName = "telemetry_events")
data class TelemetryEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Long,
    @ColumnInfo(name = "event_type") val eventType: String,
    val payload: String // JSON строка
)

@Entity(tableName = "track_states")
data class TrackStateEntity(
    @PrimaryKey val trackId: Long,
    @ColumnInfo(name = "is_liked") val isLiked: Boolean = false,
    @ColumnInfo(name = "play_count") val playCount: Int = 0,
    @ColumnInfo(name = "last_played_at") val lastPlayedAt: Long = 0L
)

@Entity(tableName = "track_embeddings")
data class TrackEmbeddingEntity(
    @PrimaryKey val trackId: Long,
    val embedding: ByteArray, // Вектор в виде байтов
    @ColumnInfo(name = "model_version") val modelVersion: String
)

@Dao
interface PlayerDao {
    // Телеметрия
    @Insert
    fun insertEvent(event: TelemetryEventEntity): Long

    @Query("DELETE FROM telemetry_events WHERE timestamp < :oldestTimestamp")
    fun deleteOldEvents(oldestTimestamp: Long): Int

    @Query("SELECT * FROM telemetry_events ORDER BY timestamp ASC")
    fun getAllEvents(): List<TelemetryEventEntity>

    // Состояния
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun upsertTrackState(state: TrackStateEntity): Long

    @Query("SELECT * FROM track_states WHERE trackId = :trackId")
    fun getTrackState(trackId: Long): TrackStateEntity?

    @Query("UPDATE track_states SET is_liked = :isLiked WHERE trackId = :trackId")
    fun updateLikeStatus(trackId: Long, isLiked: Boolean): Int
}


@Database(
    entities = [TelemetryEventEntity::class, TrackStateEntity::class, TrackEmbeddingEntity::class],
    version = 1,
    exportSchema = false
)
abstract class PlayerDatabase : RoomDatabase() {
    abstract fun playerDao(): PlayerDao

    companion object {
        @Volatile
        private var INSTANCE: PlayerDatabase? = null

        fun getDatabase(context: android.content.Context): PlayerDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    PlayerDatabase::class.java,
                    "player_ml_database"
                ).build()
                INSTANCE = instance
                instance
            }
        }
    }
}

