package me.rerere.rikkahub.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import me.rerere.rikkahub.data.db.entity.IntentEntity
import me.rerere.rikkahub.data.db.entity.IntentWakeupEntity

@Dao
interface IntentDAO {
    @Query("SELECT * FROM persistent_intents ORDER BY priorityScore DESC, updatedAt DESC")
    fun observeAllIntents(): Flow<List<IntentEntity>>

    @Query(
        "SELECT * FROM persistent_intents " +
            "WHERE visibility = 'shared' OR sessionId = :sessionId " +
            "ORDER BY priorityScore DESC, updatedAt DESC"
    )
    fun observeVisibleIntents(sessionId: String): Flow<List<IntentEntity>>

    @Query("SELECT * FROM persistent_intents ORDER BY priorityScore DESC, updatedAt DESC")
    suspend fun getAllIntents(): List<IntentEntity>

    @Query("SELECT * FROM persistent_intents WHERE id = :id")
    suspend fun getIntent(id: String): IntentEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertIntent(intent: IntentEntity)

    @Update
    suspend fun updateIntent(intent: IntentEntity)

    @Query("DELETE FROM persistent_intents WHERE id = :id")
    suspend fun deleteIntent(id: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWakeup(wakeup: IntentWakeupEntity)

    @Update
    suspend fun updateWakeup(wakeup: IntentWakeupEntity)

    @Query("SELECT * FROM intent_wakeups WHERE intentId = :intentId ORDER BY triggerAt ASC")
    suspend fun getWakeups(intentId: String): List<IntentWakeupEntity>

    @Query("SELECT * FROM intent_wakeups WHERE status = 'pending' ORDER BY triggerAt ASC")
    suspend fun getPendingWakeups(): List<IntentWakeupEntity>

    @Query(
        "SELECT * FROM intent_wakeups WHERE status = 'pending' AND triggerAt <= :now " +
            "ORDER BY triggerAt ASC"
    )
    suspend fun getDueWakeups(now: Long): List<IntentWakeupEntity>

    @Query(
        "UPDATE intent_wakeups SET status = :status, resultNote = :resultNote, updatedAt = :now " +
            "WHERE intentId = :intentId AND status = 'pending'"
    )
    suspend fun resolvePendingWakeups(
        intentId: String,
        status: String,
        resultNote: String,
        now: Long,
    ): Int
}
