package me.rerere.rikkahub.data.db.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

/**
 * 一次性的挂念唤醒。每个挂念同时只应存在一条 pending。
 */
@Entity(
    tableName = "intent_wakeups",
    foreignKeys = [
        ForeignKey(
            entity = IntentEntity::class,
            parentColumns = ["id"],
            childColumns = ["intentId"],
            onDelete = ForeignKey.CASCADE,
        )
    ],
    indices = [Index("intentId"), Index("status", "triggerAt")]
)
@Serializable
data class IntentWakeupEntity(
    @PrimaryKey
    val id: String,
    val intentId: String,
    val sessionId: String? = null,
    val triggerAt: Long,
    val planNote: String = "",
    /** pending / triggered / cancelled / skipped */
    val status: String = "pending",
    val resultNote: String = "",
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
)
