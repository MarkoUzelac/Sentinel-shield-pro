package com.aistudio.sentinelshield.prosec.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface EvidenceLogDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLog(entry: EvidenceLogEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLogs(entries: List<EvidenceLogEntity>)

    @Query("SELECT * FROM evidence_logs ORDER BY timestampMs DESC LIMIT :limit")
    fun observeRecentLogs(limit: Int = 500): Flow<List<EvidenceLogEntity>>

    @Query(
        "SELECT * FROM evidence_logs " +
            "WHERE (:domain = 'ALL' OR domain = :domain) " +
            "AND (:query = '' OR measurement LIKE '%' || :query || '%' OR details LIKE '%' || :query || '%' OR source LIKE '%' || :query || '%') " +
            "ORDER BY timestampMs DESC LIMIT :limit"
    )
    fun searchLogs(domain: String, query: String, limit: Int = 500): Flow<List<EvidenceLogEntity>>

    @Query("SELECT * FROM evidence_logs ORDER BY timestampMs DESC LIMIT :limit")
    suspend fun getSnapshotLogs(limit: Int = 1000): List<EvidenceLogEntity>

    @Query("SELECT COUNT(*) FROM evidence_logs")
    fun observeCount(): Flow<Int>

    @Query("DELETE FROM evidence_logs WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM evidence_logs WHERE timestampMs < :cutoffMs")
    suspend fun deleteOlderThan(cutoffMs: Long): Int

    @Query("DELETE FROM evidence_logs")
    suspend fun clearAll()
}
