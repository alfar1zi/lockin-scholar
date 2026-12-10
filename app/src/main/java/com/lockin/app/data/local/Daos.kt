package com.lockin.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ScholarshipDao {
    @Query("SELECT * FROM scholarships ORDER BY priorityRank ASC")
    fun observeAll(): Flow<List<ScholarshipEntity>>

    @Query("SELECT * FROM scholarships ORDER BY priorityRank ASC")
    suspend fun getAllOnce(): List<ScholarshipEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnore(items: List<ScholarshipEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<ScholarshipEntity>)

    @Update
    suspend fun update(item: ScholarshipEntity)

    @Query("UPDATE scholarships SET localGuidelinePath = :path WHERE id = :id")
    suspend fun updateGuidelinePath(id: String, path: String)

    @Query("UPDATE scholarships SET stagesJson = :stagesJson WHERE id = :id")
    suspend fun updateStages(id: String, stagesJson: String)

    @Query("UPDATE scholarships SET deadlineEpoch = :deadlineEpoch WHERE id = :id AND deadlineEpoch != :deadlineEpoch")
    suspend fun updateDeadlineEpoch(id: String, deadlineEpoch: Long)
}

@Dao
interface DocumentDao {
    @Query("SELECT * FROM scholarship_documents ORDER BY dueDateEpoch ASC")
    fun observeAll(): Flow<List<ScholarshipDocumentEntity>>

    @Query("SELECT * FROM scholarship_documents")
    suspend fun getAllOnce(): List<ScholarshipDocumentEntity>

    @Query("SELECT * FROM scholarship_documents WHERE fileHashSha256 = :hash LIMIT 1")
    suspend fun findByHash(hash: String): ScholarshipDocumentEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnore(items: List<ScholarshipDocumentEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: ScholarshipDocumentEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<ScholarshipDocumentEntity>)

    @Query("UPDATE scholarship_documents SET status = :status WHERE id = :id")
    suspend fun updateStatus(id: String, status: String)
}

@Dao
interface AchievementDao {
    @Query("SELECT * FROM achievements ORDER BY createdAtEpoch DESC")
    fun observeAll(): Flow<List<AchievementEntity>>

    @Query("SELECT * FROM achievements ORDER BY createdAtEpoch DESC")
    suspend fun getAllOnce(): List<AchievementEntity>

    @Query("SELECT * FROM achievements WHERE fileHashSha256 = :hash LIMIT 1")
    suspend fun findByHash(hash: String): AchievementEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: AchievementEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<AchievementEntity>)

    @Query("SELECT * FROM achievements WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): AchievementEntity?

    @Query("DELETE FROM achievements WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface MasteryDao {
    @Query("SELECT * FROM mastery_nodes ORDER BY orderIndex ASC")
    fun observeAll(): Flow<List<MasteryNodeEntity>>

    @Query("SELECT * FROM mastery_nodes ORDER BY orderIndex ASC")
    suspend fun getAllOnce(): List<MasteryNodeEntity>

    @Query("SELECT * FROM mastery_nodes WHERE id = :id")
    suspend fun getById(id: String): MasteryNodeEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnore(items: List<MasteryNodeEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<MasteryNodeEntity>)

    @Update
    suspend fun update(node: MasteryNodeEntity)

    @Query("UPDATE mastery_nodes SET loggedMinutes = loggedMinutes + :minutes WHERE id = :id")
    suspend fun addMinutes(id: String, minutes: Int)

    @Query("UPDATE mastery_nodes SET completedProblems = completedProblems + :delta WHERE id = :id")
    suspend fun addProblems(id: String, delta: Int)

    @Query("UPDATE mastery_nodes SET completedProblems = 0, loggedMinutes = 0, stage = 'UNSTARTED', proofNote = ''")
    suspend fun resetAllProgress()
}

@Dao
interface PortfolioDao {
    @Query("SELECT * FROM portfolio_projects")
    fun observeAll(): Flow<List<PortfolioProjectEntity>>

    @Query("SELECT * FROM portfolio_projects")
    suspend fun getAllOnce(): List<PortfolioProjectEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnore(items: List<PortfolioProjectEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(project: PortfolioProjectEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<PortfolioProjectEntity>)

    @Query("UPDATE portfolio_projects SET loggedMinutes = loggedMinutes + :minutes WHERE id = :id")
    suspend fun addMinutes(id: String, minutes: Int)
}

@Dao
interface ScheduleDao {
    @Query("SELECT * FROM study_schedules ORDER BY dayOfWeek ASC, startMinuteOfDay ASC")
    fun observeAll(): Flow<List<StudyScheduleBlockEntity>>

    @Query("SELECT * FROM study_schedules ORDER BY dayOfWeek ASC, startMinuteOfDay ASC")
    suspend fun getAllOnce(): List<StudyScheduleBlockEntity>

    @Query("SELECT * FROM study_schedules WHERE isEnabled = 1")
    suspend fun getEnabledOnce(): List<StudyScheduleBlockEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnore(items: List<StudyScheduleBlockEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(block: StudyScheduleBlockEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<StudyScheduleBlockEntity>)

    @Query("DELETE FROM study_schedules WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("UPDATE study_schedules SET linkedId = :newLinkedId WHERE linkedId = :oldLinkedId")
    suspend fun repairLinkedId(oldLinkedId: String, newLinkedId: String)
}

@Dao
interface FocusSessionDao {
    @Query("SELECT * FROM focus_sessions ORDER BY startedAtEpoch DESC")
    fun observeAll(): Flow<List<FocusSessionEntity>>

    @Query("SELECT * FROM focus_sessions WHERE startedAtEpoch >= :sinceEpoch")
    suspend fun getSinceOnce(sinceEpoch: Long): List<FocusSessionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(session: FocusSessionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<FocusSessionEntity>)
}

@Dao
interface OralRecordingDao {
    @Query("SELECT * FROM oral_recordings ORDER BY createdAtEpoch DESC")
    fun observeAll(): Flow<List<OralDrillRecordingEntity>>

    @Query("SELECT * FROM oral_recordings ORDER BY createdAtEpoch DESC")
    suspend fun getAllOnce(): List<OralDrillRecordingEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(recording: OralDrillRecordingEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<OralDrillRecordingEntity>)

    @Query("DELETE FROM oral_recordings WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM oral_recordings WHERE id LIKE 'diag_%'")
    suspend fun deleteDiagnosticSeeds()

    @Query("DELETE FROM oral_recordings")
    suspend fun deleteAll()
}

@Dao
interface PracticeAttemptDao {
    @Query("SELECT * FROM practice_attempts ORDER BY createdAtEpoch DESC")
    fun observeAll(): Flow<List<PracticeAttemptEntity>>

    @Query("SELECT * FROM practice_attempts ORDER BY createdAtEpoch DESC LIMIT 100")
    suspend fun getRecentOnce(): List<PracticeAttemptEntity>

    @Query("SELECT * FROM practice_attempts ORDER BY createdAtEpoch DESC")
    suspend fun getAllOnce(): List<PracticeAttemptEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(attempt: PracticeAttemptEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<PracticeAttemptEntity>)

    @Query("DELETE FROM practice_attempts WHERE difficulty = 'DIAGNOSTIC' OR id LIKE 'diag_%'")
    suspend fun deleteDiagnosticSeeds()

    @Query("DELETE FROM practice_attempts")
    suspend fun deleteAll()
}

@Dao
interface BlockerDao {
    @Query("SELECT * FROM blocked_app_rules ORDER BY isBlocked DESC, appLabel ASC")
    fun observeRules(): Flow<List<BlockedAppRuleEntity>>

    @Query("SELECT * FROM blocked_app_rules")
    suspend fun getRulesOnce(): List<BlockedAppRuleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRule(rule: BlockedAppRuleEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAllRules(rules: List<BlockedAppRuleEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertRulesIgnore(rules: List<BlockedAppRuleEntity>)

    @Query("SELECT * FROM blocked_attempts ORDER BY timestampEpoch DESC")
    fun observeAttempts(): Flow<List<BlockedAttemptLogEntity>>

    @Query("SELECT COUNT(*) FROM blocked_attempts WHERE timestampEpoch >= :sinceEpoch")
    suspend fun countAttemptsSince(sinceEpoch: Long): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun logAttempt(log: BlockedAttemptLogEntity)
}
