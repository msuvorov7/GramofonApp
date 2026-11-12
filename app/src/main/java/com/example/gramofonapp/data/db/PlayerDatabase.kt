package com.example.gramofonapp.data.db

import androidx.paging.PagingSource
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json


@Serializable
data class TelemetryPayload(
    val playedRatioPct: Int? = null,
    val durationSec: Long? = null,
    val listenTimeSec: Long? = null,
    val listenedFraction: Float? = null,
    val rationale: String? = null,
    val isExploration: Boolean? = null,
    val replacedCount: Int? = null
)

class PlayerTypeConverters {
    @TypeConverter
    fun fromPayload(payload: TelemetryPayload): String {
        return Json.encodeToString(payload)
    }

    @TypeConverter
    fun toPayload(jsonString: String): TelemetryPayload {
        return try {
            Json.decodeFromString(jsonString)
        } catch (e: Exception) {
            TelemetryPayload()
        }
    }

    @TypeConverter
    fun fromFloatArray(array: FloatArray?): String? {
        return array?.joinToString(",")
    }

    @TypeConverter
    fun toFloatArray(data: String?): FloatArray? {
        return data?.split(",")?.mapNotNull { it.toFloatOrNull() }?.toFloatArray()
    }
}

//@Entity(
//    tableName = "telemetry_events",
//    indices = [
//        Index(value = ["item_id"]),
//        Index(value = ["timestamp"])
//    ]
//)

@Entity(
    tableName = "telemetry_events",
    indices = [Index("session_id"), Index("event_type", "timestamp")]
)

data class TelemetryEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Long,
    @ColumnInfo(name = "event_type") val eventType: String,
    @ColumnInfo(name = "item_id") val itemId: Long,
    @ColumnInfo(name = "is_organic") val isOrganic: Boolean,

    @ColumnInfo(name = "session_id") val sessionId: String? = null,
    @ColumnInfo(name = "reward") val reward: Float? = null,

    val payload: TelemetryPayload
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
    val embedding: FloatArray,
    @ColumnInfo(name = "model_version") val modelVersion: String
)

@Entity(tableName = "user_profile")
data class UserProfileEntity(
    @PrimaryKey val id: Int = 1, // Всегда 1, так как юзер один
    @ColumnInfo(name = "global_profile") val globalProfile: FloatArray,
    @ColumnInfo(name = "model_version") val modelVersion: String,
    @ColumnInfo(name = "last_updated") val lastUpdated: Long
)

@Dao
interface PlayerDao {
    // Телеметрия
    @Insert
    fun insertEvent(event: TelemetryEventEntity): Long

    @Insert
    fun insertEvents(events: List<TelemetryEventEntity>)

    // Очистка по времени (защита от старых логов)
    @Query("DELETE FROM telemetry_events WHERE timestamp < :oldestTimestamp")
    fun deleteOldEvents(oldestTimestamp: Long): Int

    // Очистка по количеству (защита от спама)
    @Query("""
        DELETE FROM telemetry_events 
        WHERE id NOT IN (
            SELECT id FROM telemetry_events ORDER BY timestamp DESC LIMIT :keepCount
        )
    """)
    fun deleteExcessEvents(keepCount: Int = 10000): Int

    @Query("SELECT * FROM telemetry_events ORDER BY timestamp DESC")
    fun getPagedEvents(): PagingSource<Int, TelemetryEventEntity>

    // Состояния
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun upsertTrackState(state: TrackStateEntity): Long

    @Query("SELECT * FROM track_states WHERE trackId = :trackId")
    fun getTrackState(trackId: Long): TrackStateEntity?

    @Query("UPDATE track_states SET is_liked = :isLiked WHERE trackId = :trackId")
    fun updateLikeStatus(trackId: Long, isLiked: Boolean): Int

    // Профиль пользователя
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun saveUserProfile(profile: UserProfileEntity)

    @Query("SELECT * FROM user_profile WHERE id = 1")
    fun getUserProfile(): UserProfileEntity?

    @Query("SELECT is_liked FROM track_states WHERE trackId = :trackId")
    fun observeLiked(trackId: Long): Flow<Boolean?>

    // --- Телеметрия: агрегаты для debug-дашборда ---

    /** Row-DTO для GROUP BY (Room мапит по алиасам колонок). */
    data class SessionSummaryRow(
        val sessionId: String,
        val startedAt: Long,
        val endedAt: Long,
        val trackCount: Int,
        val avgReward: Float,
        val skipRate: Float,
    )

    data class RewardPointRow(
        val timestamp: Long,
        val reward: Float,
    )

    @Query(
        """
    SELECT session_id           AS sessionId,
           MIN(timestamp)       AS startedAt,
           MAX(timestamp)       AS endedAt,
           COUNT(*)             AS trackCount,
           AVG(reward)          AS avgReward,
           SUM(CASE WHEN reward < 0 THEN 1 ELSE 0 END) * 1.0 / COUNT(*) AS skipRate
    FROM telemetry_events
    WHERE event_type = 'reward' AND session_id IS NOT NULL
    GROUP BY session_id
    ORDER BY startedAt DESC
    LIMIT :limit
    """
    )
    fun observeSessionSummaries(limit: Int): Flow<List<SessionSummaryRow>>

    @Query(
        """
    SELECT timestamp, reward
    FROM telemetry_events
    WHERE session_id = :sessionId
      AND event_type = 'reward'
      AND reward IS NOT NULL
    ORDER BY timestamp ASC
    """
    )
    fun observeRewardTimeline(sessionId: String): Flow<List<RewardPointRow>>

}


@Database(
    entities = [
        TelemetryEventEntity::class,
        TrackStateEntity::class,
        TrackEmbeddingEntity::class,
        UserProfileEntity::class
    ],
    version = 6,
    exportSchema = false
)
@TypeConverters(PlayerTypeConverters::class)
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
                ).fallbackToDestructiveMigration().build()
                INSTANCE = instance
                instance
            }
        }
    }
}

