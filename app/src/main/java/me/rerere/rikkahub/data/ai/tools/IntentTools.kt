package me.rerere.rikkahub.data.ai.tools

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import me.rerere.ai.core.InputSchema
import me.rerere.ai.core.Tool
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.data.db.entity.IntentEntity
import me.rerere.rikkahub.data.db.entity.IntentWakeupEntity
import me.rerere.rikkahub.data.intent.PersistentIntentEngine
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId

private fun stringProp(description: String): JsonObject = buildJsonObject {
    put("type", "string")
    put("description", description)
}

private fun numberProp(description: String): JsonObject = buildJsonObject {
    put("type", "number")
    put("description", description)
}

private fun integerProp(description: String): JsonObject = buildJsonObject {
    put("type", "integer")
    put("description", description)
}

private fun booleanProp(description: String): JsonObject = buildJsonObject {
    put("type", "boolean")
    put("description", description)
}

private fun JsonObject.string(name: String): String? =
    this[name]?.takeIf { it !is JsonPrimitive || it.isString || it.contentOrNull != null }
        ?.jsonPrimitive?.contentOrNull

private fun JsonObject.number(name: String): Double? =
    this[name]?.jsonPrimitive?.doubleOrNull

private fun JsonObject.integer(name: String): Int? =
    this[name]?.jsonPrimitive?.intOrNull

private fun JsonObject.bool(name: String): Boolean? =
    this[name]?.jsonPrimitive?.booleanOrNull

private fun JsonObject.stringList(name: String): List<String>? =
    this[name]?.takeIf { it is JsonArray }?.jsonArray
        ?.mapNotNull { it.jsonPrimitive.contentOrNull?.trim() }
        ?.filter { it.isNotBlank() }

private fun JsonObject.long(name: String): Long? =
    this[name]?.jsonPrimitive?.longOrNull

private fun parseTriggerAt(raw: String, now: Long): Long {
    raw.trim().toLongOrNull()?.let { return it }
    val parsed = runCatching { OffsetDateTime.parse(raw.trim()).toInstant().toEpochMilli() }
        .recoverCatching {
            LocalDateTime.parse(raw.trim()).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        }
        .getOrElse {
            throw IllegalArgumentException(
                "trigger_at must be Unix epoch milliseconds or ISO-8601 date-time, got: $raw"
            )
        }
    return parsed
}

/**
 * 挂念读写工具。模型在正常回复的同一轮里调用，写完立即落库。
 *
 * sessionId 由宿主注入为当前 assistantId，模型不能借参数越权访问其他助手的私人挂念。
 */
fun buildIntentTools(
    engine: PersistentIntentEngine,
    sessionId: String,
    json: Json,
    now: () -> Long = { System.currentTimeMillis() },
): List<Tool> = listOf(
    Tool(
        name = "intent_tool",
        description = """
            挂念系统：把一件值得长期惦记、未来可能主动行动的事，跨对话保留下来。
            这是你自己的心事，不是给用户看的备忘录。只记录确实影响后续相处/行动的事；普通事实用 memory_tool，不要重复。
            当前时间（带时区）：${OffsetDateTime.now()}
            当前 assistant 作用域：$sessionId；不传 visibility 默认 private，只在本助手会话里可见；shared 才跨助手可见。
            操作：
            - create: 至少给 title；可给 objective_fact/current_intent/current_judgment/origin_reason/action_strategy/end_condition/importance(0..1)/urgency(0..1)/pinned_core/keywords/visibility。高重合未结挂念会自动合并。
            - update: 给 id 和要改的字段（如 current_judgment/current_intent/urgency/pinned_core）；没行动时更新判断用这个。
            - record_action: 给 id、action_taken，可给 user_reaction/effect/cooldown_minutes(默认60)/next_condition。记录后进入冷却。
            - schedule_wakeup / reschedule_wakeup: 给 id、trigger_at（ISO-8601 或 epoch ms）、可选 plan_note。每个挂念只保留一条 pending，到点由后台主动流程判断是否真的联系。
            - cancel_wakeup: 给 id，取消尚未触发的唤醒。
            - pause: 给 id、可选 reason。只是暂缓行动，resolution_status 仍是 open；resume 恢复。
            - resolve: 给 id、reason，只有真的达成结束条件才用。
            - archive: 给 id、可选 reason，归档后不再注入；之后用户消息命中 keywords 可自动重激活。
            - list: 查看当前作用域可见的挂念及 id。
            - delete: 给 id，彻底删除。
            挂念只是背景，不要每轮都提，更不要为了制造行动而打扰用户。
        """.trimIndent(),
        parameters = {
            InputSchema.Obj(
                properties = buildJsonObject {
                    put("action", buildJsonObject {
                        put("type", "string")
                        put(
                            "enum",
                            buildJsonArray {
                                add("create")
                                add("update")
                                add("record_action")
                                add("schedule_wakeup")
                                add("reschedule_wakeup")
                                add("cancel_wakeup")
                                add("pause")
                                add("resume")
                                add("resolve")
                                add("archive")
                                add("list")
                                add("delete")
                            }
                        )
                        put("description", "要执行的挂念操作")
                    })
                    put("id", stringProp("挂念 id；除 create/list 外都需要"))
                    put("title", stringProp("简短标题；create 必填"))
                    put("objective_fact", stringProp("客观事实：已经发生了什么"))
                    put("current_judgment", stringProp("当前判断：你现在怎么理解对方/这件事"))
                    put("current_intent", stringProp("当前意图：此刻想把这件事怎么放在心上或采取什么行动"))
                    put("origin_reason", stringProp("产生原因：为什么这件事值得挂念"))
                    put("action_strategy", stringProp("行动策略：什么时机、以什么方式自然行动"))
                    put("end_condition", stringProp("结束条件：出现什么就算达成/放下"))
                    put("importance", numberProp("重要度 0..1"))
                    put("urgency", numberProp("紧迫度 0..1"))
                    put("pinned_core", booleanProp("是否钉选为核心挂念"))
                    put("keywords", buildJsonObject {
                        put("type", "array")
                        put("description", "可让归档挂念重新被想起的关键词；不给则从 title/事实派生")
                        put("items", buildJsonObject { put("type", "string") })
                    })
                    put("visibility", buildJsonObject {
                        put("type", "string")
                        put("enum", buildJsonArray { add("private"); add("shared") })
                        put("description", "private 仅当前助手可见（默认）；shared 跨助手可见")
                    })
                    put("action_taken", stringProp("record_action 必填：你实际做了什么"))
                    put("user_reaction", stringProp("record_action 可选：对方真实的反应，不要编造"))
                    put("effect", stringProp("record_action 可选：行动效果"))
                    put("cooldown_minutes", integerProp("record_action 可选：冷却分钟数，默认 60；0 表示不冷却"))
                    put("next_condition", stringProp("record_action 可选：下次适合行动的条件"))
                    put("trigger_at", stringProp("schedule/reschedule 必填：未来时间，ISO-8601 带时区或 epoch 毫秒"))
                    put("plan_note", stringProp("schedule/reschedule 可选：到点时打算做什么"))
                    put("reason", stringProp("pause/resume/resolve/archive/cancel_wakeup 可选：原因"))
                },
                required = listOf("action")
            )
        },
        execute = { args ->
            val params = args.jsonObject
            val action = params.string("action") ?: error("action is required")
            val at = now()
            val payload: JsonElement = try {
                fun requireId(): String = params.string("id")?.takeIf { it.isNotBlank() }
                    ?: throw IllegalArgumentException("id is required for $action")

                fun intentPayload(
                    intent: IntentEntity?,
                    extra: (kotlinx.serialization.json.JsonObjectBuilder.() -> Unit)? = null,
                ): JsonElement = buildJsonObject {
                    put("success", true)
                    if (intent == null) {
                        put("found", false)
                    } else {
                        put("intent", json.encodeToJsonElement(IntentEntity.serializer(), intent))
                    }
                    extra?.invoke(this)
                }

                when (action) {
                    "create" -> {
                        val title = params.string("title")?.trim().orEmpty()
                        require(title.isNotBlank()) { "title is required for create" }
                        val result = engine.createOrMerge(
                            sessionId = sessionId,
                            title = title,
                            objectiveFact = params.string("objective_fact").orEmpty(),
                            currentJudgment = params.string("current_judgment").orEmpty(),
                            currentIntent = params.string("current_intent").orEmpty(),
                            originReason = params.string("origin_reason").orEmpty(),
                            actionStrategy = params.string("action_strategy").orEmpty(),
                            endCondition = params.string("end_condition").orEmpty(),
                            importance = params.number("importance") ?: 0.5,
                            urgency = params.number("urgency") ?: 0.5,
                            pinnedCore = params.bool("pinned_core") ?: false,
                            keywords = params.stringList("keywords").orEmpty(),
                            visibility = params.string("visibility") ?: PersistentIntentEngine.PRIVATE,
                            at = at,
                        )
                        intentPayload(result.intent) { put("merged", result.merged) }
                    }

                    "update" -> {
                        val updated = engine.update(
                            id = requireId(),
                            sessionId = sessionId,
                            title = params.string("title"),
                            objectiveFact = params.string("objective_fact"),
                            currentJudgment = params.string("current_judgment"),
                            currentIntent = params.string("current_intent"),
                            actionStrategy = params.string("action_strategy"),
                            endCondition = params.string("end_condition"),
                            importance = params.number("importance"),
                            urgency = params.number("urgency"),
                            pinnedCore = params.bool("pinned_core"),
                            keywords = params.stringList("keywords"),
                            at = at,
                        ) ?: throw IllegalArgumentException("intent not found or not accessible: ${params.string("id")}")
                        intentPayload(updated)
                    }

                    "record_action" -> {
                        val taken = params.string("action_taken")?.trim().orEmpty()
                        require(taken.isNotBlank()) { "action_taken is required for record_action" }
                        val updated = engine.recordAction(
                            id = requireId(),
                            sessionId = sessionId,
                            action = taken,
                            userReaction = params.string("user_reaction").orEmpty(),
                            effect = params.string("effect").orEmpty(),
                            cooldownMinutes = params.integer("cooldown_minutes")
                                ?: PersistentIntentEngine.DEFAULT_COOLDOWN_MINUTES,
                            nextCondition = params.string("next_condition").orEmpty(),
                            at = at,
                        ) ?: throw IllegalArgumentException("intent not found or not accessible: ${params.string("id")}")
                        intentPayload(updated)
                    }

                    "schedule_wakeup", "reschedule_wakeup" -> {
                        val triggerRaw = params.string("trigger_at")?.trim().orEmpty()
                        require(triggerRaw.isNotBlank()) { "trigger_at is required for $action" }
                        val wakeup = engine.scheduleWakeup(
                            id = requireId(),
                            sessionId = sessionId,
                            triggerAt = parseTriggerAt(triggerRaw, at),
                            planNote = params.string("plan_note").orEmpty(),
                            at = at,
                        ) ?: throw IllegalArgumentException("intent not found or not accessible: ${params.string("id")}")
                        buildJsonObject {
                            put("success", true)
                            put("wakeup", json.encodeToJsonElement(IntentWakeupEntity.serializer(), wakeup))
                        }
                    }

                    "cancel_wakeup" -> {
                        val updated = engine.cancelWakeup(
                            id = requireId(),
                            sessionId = sessionId,
                            reason = params.string("reason").orEmpty(),
                            at = at,
                        ) ?: throw IllegalArgumentException("intent not found or not accessible: ${params.string("id")}")
                        intentPayload(updated)
                    }

                    "pause" -> intentPayload(
                        engine.pause(
                            id = requireId(),
                            sessionId = sessionId,
                            reason = params.string("reason").orEmpty(),
                            at = at,
                        ) ?: throw IllegalArgumentException("intent not found or not accessible: ${params.string("id")}")
                    )

                    "resume" -> intentPayload(
                        engine.resume(requireId(), sessionId, at = at)
                            ?: throw IllegalArgumentException("intent not found or not accessible: ${params.string("id")}")
                    )

                    "resolve" -> intentPayload(
                        engine.resolve(
                            id = requireId(),
                            sessionId = sessionId,
                            reason = params.string("reason").orEmpty(),
                            at = at,
                        ) ?: throw IllegalArgumentException("intent not found or not accessible: ${params.string("id")}")
                    )

                    "archive" -> intentPayload(
                        engine.archive(
                            id = requireId(),
                            sessionId = sessionId,
                            reason = params.string("reason").orEmpty(),
                            at = at,
                        ) ?: throw IllegalArgumentException("intent not found or not accessible: ${params.string("id")}")
                    )

                    "list" -> {
                        val intents = engine.listIntents(sessionId, at)
                        buildJsonObject {
                            put("success", true)
                            put("intents", buildJsonArray {
                                intents.forEach {
                                    add(json.encodeToJsonElement(IntentEntity.serializer(), it))
                                }
                            })
                        }
                    }

                    "delete" -> {
                        val id = requireId()
                        if (!engine.delete(id, sessionId)) {
                            throw IllegalArgumentException("intent not found or not accessible: $id")
                        }
                        buildJsonObject {
                            put("success", true)
                            put("deleted", id)
                        }
                    }

                    else -> throw IllegalArgumentException("unknown action: $action")
                }
            } catch (e: Exception) {
                buildJsonObject {
                    put("success", false)
                    put("error", e.message ?: e.javaClass.simpleName)
                }
            }
            listOf(UIMessagePart.Text(payload.toString()))
        }
    )
)
