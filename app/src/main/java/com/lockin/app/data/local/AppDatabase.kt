package com.lockin.app.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration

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
    version = 3,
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
        // Explicit non-destructive Room migrations (add Migration(3, 4) etc. whenever schema evolves)
        val MIGRATIONS: Array<Migration> = emptyArray()
    }
}
