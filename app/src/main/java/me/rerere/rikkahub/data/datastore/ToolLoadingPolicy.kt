package me.rerere.rikkahub.data.datastore

import kotlinx.serialization.Serializable

/**
 * MCP 工具的 schema 下发策略。
 *
 * - [AUTO]：默认。MCP 工具数量不超过阈值时全量下发，超过后改为「只发索引 + 按需加载」
 * - [FULL]：永远全量下发（旧行为，token 消耗最高）
 * - [ON_DEMAND]：只要有 MCP 工具就按需加载
 *
 * 说明：只影响 MCP 工具（名字以 `mcp__` 开头），内置工具始终全量下发。
 */
@Serializable
enum class ToolLoadingPolicy {
    AUTO,
    FULL,
    ON_DEMAND,
}
