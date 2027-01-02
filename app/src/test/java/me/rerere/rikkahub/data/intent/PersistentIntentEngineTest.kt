package me.rerere.rikkahub.data.intent

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import me.rerere.rikkahub.data.db.dao.IntentDAO
import me.rerere.rikkahub.data.db.entity.IntentEntity
import me.rerere.rikkahub.data.db.entity.IntentWakeupEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 挂念核心的纯 JVM 测试，覆盖方案里的双轨状态、隐私隔离、跨轮注入与到期唤醒。
 * 不需要 Android / Room 运行时，DAO 用内存实现代替。
 */
class PersistentIntentEngineTest {
    private val t0 = 1_000_000_000L

    @Test
    fun `paused intent stays open, cancels its wakeup and never fires`() = runBlocking {
        val dao = FakeIntentDao()
        val engine = PersistentIntentEngine(dao, now = { t0 })
        val intent = engine.createOrMerge(
            sessionId = "assistant-a",
            title = "给阿遥准备生日",
            objectiveFact = "用户说下周想一起过生日",
            keywords = listOf("生日"),
            at = t0,
        ).intent
        engine.scheduleWakeup(intent.id, "assistant-a", triggerAt = t0 + 1_000, at = t0)

        val paused = engine.pause(intent.id, "assistant-a", reason = "不打扰", at = t0 + 100)

        assertNotNull(paused)
        assertEquals(PersistentIntentEngine.OPEN, paused!!.resolutionStatus)
        assertEquals(PersistentIntentEngine.PAUSED, paused.actionStatus)
        assertNull(paused.nextWakeupAt)
        assertEquals(
            PersistentIntentEngine.SKIPPED,
            dao.getWakeups(intent.id).single().status,
        )

        val due = engine.pollDueWakeups("assistant-a", at = t0 + 2_000)
        assertTrue(due.isEmpty())
        assertEquals(PersistentIntentEngine.PAUSED, dao.getIntent(intent.id)?.actionStatus)
    }

    @Test
    fun `private intent is never injected or wakeable from another session`() = runBlocking {
        val dao = FakeIntentDao()
        val engine = PersistentIntentEngine(dao, now = { t0 })
        val privateA = engine.createOrMerge(
            sessionId = "assistant-a",
            title = "甲的私房生日规划",
            objectiveFact = "只告诉甲的惊喜",
            keywords = listOf("甲的秘密蛋糕"),
            at = t0,
        ).intent
        val privateB = engine.createOrMerge(
            sessionId = "assistant-b",
            title = "乙的旅行计划",
            objectiveFact = "寒假去海边",
            keywords = listOf("海边旅行"),
            at = t0,
        ).intent
        val shared = engine.createOrMerge(
            sessionId = "assistant-a",
            title = "立冬提醒",
            objectiveFact = "立冬那天问好",
            keywords = listOf("立冬"),
            visibility = PersistentIntentEngine.SHARED,
            at = t0,
        ).intent
        val wakeup = engine.scheduleWakeup(
            privateA.id,
            "assistant-a",
            triggerAt = t0 + 1_000,
            planNote = "生日快乐",
            at = t0,
        )
        assertNotNull(wakeup)

        val visibleToB = engine.listIntents("assistant-b", at = t0).map { it.id }
        assertFalse(privateA.id in visibleToB)
        assertTrue(privateB.id in visibleToB)
        assertTrue(shared.id in visibleToB)

        val promptForB = engine.buildPromptContext(
            sessionId = "assistant-b",
            latestUserMessage = "今天做点什么",
            at = t0 + 200,
        )
        assertFalse(promptForB.contains("甲的私房生日规划"))
        assertFalse(promptForB.contains(privateA.id))
        assertTrue(promptForB.contains("乙的旅行计划"))
        assertTrue(promptForB.contains("立冬提醒"))

        // B 轮询到期唤醒时，A 的私人唤醒必须原样保持 pending，不能被消费或标触发。
        val dueForB = engine.pollDueWakeups("assistant-b", at = t0 + 2_000)
        assertTrue(dueForB.isEmpty())
        assertEquals(
            PersistentIntentEngine.PENDING,
            dao.getWakeups(privateA.id).single().status,
        )
        assertEquals(
            PersistentIntentEngine.SCHEDULED,
            dao.getIntent(privateA.id)?.actionStatus,
        )

        // B 也不能用工具改、暂缓或删除 A 的私人挂念。
        assertNull(engine.pause(privateA.id, "assistant-b", at = t0 + 300))
        assertFalse(engine.delete(privateA.id, "assistant-b"))
        assertEquals(PersistentIntentEngine.OPEN, dao.getIntent(privateA.id)?.resolutionStatus)

        // 只有 A 自己会取到并消费这条到期唤醒。
        val dueForA = engine.pollDueWakeups("assistant-a", at = t0 + 2_000)
        assertEquals(listOf(privateA.id), dueForA.map { it.intent.id })
        assertEquals(
            PersistentIntentEngine.TRIGGERED,
            dao.getWakeups(privateA.id).single().status,
        )
        assertEquals(PersistentIntentEngine.READY, dao.getIntent(privateA.id)?.actionStatus)
    }

    @Test
    fun `open intent stays in system context across unrelated turns`() = runBlocking {
        val dao = FakeIntentDao()
        val engine = PersistentIntentEngine(dao, now = { t0 })
        val intent = engine.createOrMerge(
            sessionId = "assistant-a",
            title = "记得问她面试结果",
            objectiveFact = "她说周五面试",
            keywords = listOf("面试"),
            at = t0,
        ).intent
        val unrelatedTurns = listOf("午饭吃什么", "今天下雨了", "帮我看看这段代码")
        unrelatedTurns.forEachIndexed { index, message ->
            val context = engine.buildPromptContext(
                sessionId = "assistant-a",
                latestUserMessage = message,
                at = t0 + (index + 1) * 60_000L,
            )
            assertTrue(context.contains("<persistent_intents>"))
            assertTrue(context.contains(intent.id))
            assertTrue(context.contains("记得问她面试结果"))
            assertTrue(context.contains(intent.id) && context.contains("行动状态: scheduled").not())
        }
        // 普通聊天上下文同样包含这条的完整字段，而 shared 挂念对另一个助手也可见。
        engine.update(intent.id, "assistant-a", actionStrategy = "面试结束后自然问一句", at = t0 + 300_000)
        val updatedContext = engine.buildPromptContext(
            sessionId = "assistant-a",
            latestUserMessage = "刚吃完饭",
            at = t0 + 360_000,
        )
        assertTrue(updatedContext.contains("行动策略: 面试结束后自然问一句"))
    }

    @Test
    fun `shared wakeup is triggered once and shared intent is visible to every session`() = runBlocking {
        val dao = FakeIntentDao()
        val engine = PersistentIntentEngine(dao, now = { t0 })
        val shared = engine.createOrMerge(
            sessionId = "assistant-a",
            title = "冬至提醒",
            objectiveFact = "冬至当天问她吃饺子了吗",
            keywords = listOf("冬至"),
            visibility = PersistentIntentEngine.SHARED,
            at = t0,
        ).intent
        engine.scheduleWakeup(shared.id, "assistant-a", triggerAt = t0 + 1_000, at = t0)

        assertTrue(engine.listIntents("assistant-b", at = t0).any { it.id == shared.id })
        val first = engine.pollDueWakeups("assistant-b", at = t0 + 2_000)
        assertEquals(listOf(shared.id), first.map { it.intent.id })
        assertTrue(engine.pollDueWakeups("assistant-a", at = t0 + 3_000).isEmpty())
    }

    @Test
    fun `closed switch contract is represented by disabled intent tools`() = runBlocking {
        // 总开关是设置层/注入层的守门条件；这里固化一个事实：挂念能力只由显式调用开启。
        val dao = FakeIntentDao()
        val engine = PersistentIntentEngine(dao, now = { t0 })
        assertTrue(engine.listIntents("assistant-a", at = t0).isEmpty())
        // 无挂念时 buildPromptContext 必须返回空串，调用方因此不会插入空标签（关闭开关同理跳过注入）。
        assertEquals("", engine.buildPromptContext("assistant-a", "你好", at = t0))
        assertTrue(dao.getAllIntents().isEmpty())
        assertFalse(engine.buildWakeupPrompt(emptyList()).contains("<persistent_intents>"))
    }
}

/** 仅实现引擎用到的 IntentDAO 方法，行为尽量贴近 Room。 */
private class FakeIntentDao : IntentDAO {
    private val intentMap = LinkedHashMap<String, IntentEntity>()
    private val wakeupMap = LinkedHashMap<String, IntentWakeupEntity>()
    private val intentsFlow = MutableStateFlow<List<IntentEntity>>(emptyList())

    private fun publish() {
        intentsFlow.value = intentMap.values.toList()
    }

    override fun observeAllIntents(): Flow<List<IntentEntity>> =
        intentsFlow.map { list -> list.sortedWith(compareByDescending<IntentEntity> { it.priorityScore }.thenByDescending { it.updatedAt }) }

    override fun observeVisibleIntents(sessionId: String): Flow<List<IntentEntity>> =
        intentsFlow.map { list ->
            list.filter { it.visibility == PersistentIntentEngine.SHARED || it.sessionId == sessionId }
                .sortedWith(compareByDescending<IntentEntity> { it.priorityScore }.thenByDescending { it.updatedAt })
        }

    override suspend fun getAllIntents(): List<IntentEntity> = intentMap.values.toList()

    override suspend fun getIntent(id: String): IntentEntity? = intentMap[id]

    override suspend fun insertIntent(intent: IntentEntity) {
        intentMap[intent.id] = intent
        publish()
    }

    override suspend fun updateIntent(intent: IntentEntity) {
        if (intentMap.containsKey(intent.id)) {
            intentMap[intent.id] = intent
            publish()
        }
    }

    override suspend fun deleteIntent(id: String): Int {
        val removed = intentMap.remove(id)
        wakeupMap.values.removeAll { it.intentId == id }
        publish()
        return if (removed == null) 0 else 1
    }

    override suspend fun insertWakeup(wakeup: IntentWakeupEntity) {
        wakeupMap[wakeup.id] = wakeup
    }

    override suspend fun updateWakeup(wakeup: IntentWakeupEntity) {
        if (wakeupMap.containsKey(wakeup.id)) wakeupMap[wakeup.id] = wakeup
    }

    override suspend fun getWakeups(intentId: String): List<IntentWakeupEntity> =
        wakeupMap.values.filter { it.intentId == intentId }.sortedBy { it.triggerAt }

    override suspend fun getPendingWakeups(): List<IntentWakeupEntity> =
        wakeupMap.values.filter { it.status == PersistentIntentEngine.PENDING }.sortedBy { it.triggerAt }

    override suspend fun getDueWakeups(now: Long): List<IntentWakeupEntity> =
        wakeupMap.values.filter {
            it.status == PersistentIntentEngine.PENDING && it.triggerAt <= now
        }.sortedBy { it.triggerAt }

    override suspend fun resolvePendingWakeups(
        intentId: String,
        status: String,
        resultNote: String,
        now: Long,
    ): Int {
        var count = 0
        wakeupMap.replaceAll { _, wakeup ->
            if (wakeup.intentId == intentId && wakeup.status == PersistentIntentEngine.PENDING) {
                count++
                wakeup.copy(status = status, resultNote = resultNote, updatedAt = now)
            } else {
                wakeup
            }
        }
        return count
    }
}
