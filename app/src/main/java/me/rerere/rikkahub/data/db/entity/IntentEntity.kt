package me.rerere.rikkahub.data.db.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

/**
 * 挂念（Persistent Intent）：跨对话保留的一件「还放在心上」的事。
 *
 * resolutionStatus 与 actionStatus 刻意分开：暂停行动不等于这件事已经解决。
 */
@Entity(
    tableName = "persistent_intents",
    indices = [Index("sessionId"), Index("resolutionStatus", "actionStatus")]
)
@Serializable
data class IntentEntity(
    @PrimaryKey
    val id: String,
    val title: String = "",
    /** 客观事实 */
    val objectiveFact: String = "",
    /** 当前判断 */
    val currentJudgment: String = "",
    /** 当前意图 */
    val currentIntent: String = "",
    /** 产生原因 */
    val originReason: String = "",
    /** 行动策略 */
    val actionStrategy: String = "",
    /** 结束条件 */
    val endCondition: String = "",
    /** 最近行动时间、内容、用户反应、效果、冷却截止时间、下次适合行动条件、历史 */
    val actionMemoryJson: String = "",
    /** open / resolved / archived */
    val resolutionStatus: String = "open",
    /** ready / paused / cooling / scheduled / stopped */
    val actionStatus: String = "ready",
    /** created / persisting / observing / acting / feedback / reevaluating / resolved / archived */
    val stage: String = "created",
    val importance: Double = 0.5,
    val urgency: Double = 0.5,
    val pinnedCore: Boolean = false,
    val priorityScore: Double = 0.0,
    val keywordsJson: String = "[]",
    val endReason: String = "",
    val pauseReason: String = "",
    /** private / shared */
    val visibility: String = "private",
    /** 私人挂念仅匹配这个作用域（Tulpa 中用 assistantId） */
    val sessionId: String? = null,
    val nextWakeupAt: Long? = null,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val lastProgressAt: Long = 0L,
    val resolvedAt: Long? = null,
    val archivedAt: Long? = null,
)
