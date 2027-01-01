package me.rerere.rikkahub.data.db.migrations

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Version 25 was shipped without its exported schema, so this migration is written manually.
 * It only adds the two persistent-intent tables; existing conversations and memories are untouched.
 */
val Migration_25_26 = object : Migration(25, 26) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `persistent_intents` (
                `id` TEXT NOT NULL,
                `title` TEXT NOT NULL,
                `objectiveFact` TEXT NOT NULL,
                `currentJudgment` TEXT NOT NULL,
                `currentIntent` TEXT NOT NULL,
                `originReason` TEXT NOT NULL,
                `actionStrategy` TEXT NOT NULL,
                `endCondition` TEXT NOT NULL,
                `actionMemoryJson` TEXT NOT NULL,
                `resolutionStatus` TEXT NOT NULL,
                `actionStatus` TEXT NOT NULL,
                `stage` TEXT NOT NULL,
                `importance` REAL NOT NULL,
                `urgency` REAL NOT NULL,
                `pinnedCore` INTEGER NOT NULL,
                `priorityScore` REAL NOT NULL,
                `keywordsJson` TEXT NOT NULL,
                `endReason` TEXT NOT NULL,
                `pauseReason` TEXT NOT NULL,
                `visibility` TEXT NOT NULL,
                `sessionId` TEXT,
                `nextWakeupAt` INTEGER,
                `createdAt` INTEGER NOT NULL,
                `updatedAt` INTEGER NOT NULL,
                `lastProgressAt` INTEGER NOT NULL,
                `resolvedAt` INTEGER,
                `archivedAt` INTEGER,
                PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_persistent_intents_sessionId` ON `persistent_intents` (`sessionId`)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_persistent_intents_resolutionStatus_actionStatus` " +
                "ON `persistent_intents` (`resolutionStatus`, `actionStatus`)"
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `intent_wakeups` (
                `id` TEXT NOT NULL,
                `intentId` TEXT NOT NULL,
                `sessionId` TEXT,
                `triggerAt` INTEGER NOT NULL,
                `planNote` TEXT NOT NULL,
                `status` TEXT NOT NULL,
                `resultNote` TEXT NOT NULL,
                `createdAt` INTEGER NOT NULL,
                `updatedAt` INTEGER NOT NULL,
                PRIMARY KEY(`id`),
                FOREIGN KEY(`intentId`) REFERENCES `persistent_intents`(`id`)
                    ON UPDATE NO ACTION ON DELETE CASCADE
            )
            """.trimIndent()
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_intent_wakeups_intentId` ON `intent_wakeups` (`intentId`)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_intent_wakeups_status_triggerAt` " +
                "ON `intent_wakeups` (`status`, `triggerAt`)"
        )
    }
}
