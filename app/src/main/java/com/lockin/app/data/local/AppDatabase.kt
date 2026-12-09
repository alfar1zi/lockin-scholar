package com.lockin.app.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ScholarshipEntity::class,
        ScholarshipDocumentEntity::class,
        AchievementEntity::class,
        MasteryNodeEntity::class,
        PortfolioProjectEntity::class,
        StudyScheduleBlockEntity::class,
        FocusSessionEntity::class,
        OralDrillRecordingEntity::class,
        PracticeAttemptEntity::class,
        BlockedAppRuleEntity::class,
        BlockedAttemptLogEntity::class
    ],
    version = 4,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun scholarshipDao(): ScholarshipDao
    abstract fun documentDao(): DocumentDao
    abstract fun achievementDao(): AchievementDao
    abstract fun masteryDao(): MasteryDao
    abstract fun portfolioDao(): PortfolioDao
    abstract fun scheduleDao(): ScheduleDao
    abstract fun focusSessionDao(): FocusSessionDao
    abstract fun oralRecordingDao(): OralRecordingDao
    abstract fun practiceAttemptDao(): PracticeAttemptDao
    abstract fun blockerDao(): BlockerDao

    companion object {
        const val SCHEMA_VERSION = 4

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE oral_recordings ADD COLUMN overallScore INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE oral_recordings ADD COLUMN estimatedBand TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE oral_recordings ADD COLUMN fillerStretchCount INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE oral_recordings ADD COLUMN stumbleCount INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE oral_recordings ADD COLUMN transcript TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE oral_recordings ADD COLUMN primaryWeaknessTag TEXT NOT NULL DEFAULT ''")
            }
        }

        // Explicit non-destructive Room migrations preserving all BKT/recording/schedule data across updates
        val MIGRATIONS: Array<Migration> = arrayOf(MIGRATION_3_4)
    }
}
