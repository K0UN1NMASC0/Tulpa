package me.rerere.rikkahub.data.db.migrations

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * The repository did not ship a 25.json export for this pre-existing automatic migration.
 * Keep the upgrade path explicit so fresh builds do not depend on a missing schema snapshot.
 */
val Migration_24_25 = object : Migration(24, 25) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "ALTER TABLE `ConversationEntity` ADD COLUMN `memory_summary` TEXT NOT NULL DEFAULT ''"
        )
        db.execSQL(
            "ALTER TABLE `ConversationEntity` ADD COLUMN `summary_covered_at` INTEGER NOT NULL DEFAULT 0"
        )
    }
}
