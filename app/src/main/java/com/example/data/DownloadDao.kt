package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface DownloadDao {
    @Query("SELECT * FROM downloads ORDER BY createdAt DESC")
    fun observeAllDownloads(): Flow<List<DownloadEntity>>

    @Query("SELECT * FROM downloads WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): DownloadEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: DownloadEntity): Long

    @Query(
        """
        UPDATE downloads 
        SET downloadedBytes = :downloadedBytes, 
            totalBytes = :totalBytes, 
            speedBytesPerSec = :speedBytesPerSec, 
            status = :status 
        WHERE id = :id
        """
    )
    suspend fun updateProgress(
        id: Long,
        downloadedBytes: Long,
        totalBytes: Long,
        speedBytesPerSec: Long,
        status: String
    )

    @Query(
        """
        UPDATE downloads 
        SET status = :status, 
            localFilePath = :localFilePath, 
            contentUri = :contentUri, 
            downloadedBytes = :downloadedBytes, 
            totalBytes = :totalBytes, 
            speedBytesPerSec = 0,
            errorMessage = NULL,
            completedAt = :completedAt 
        WHERE id = :id
        """
    )
    suspend fun markCompleted(
        id: Long,
        status: String,
        localFilePath: String?,
        contentUri: String?,
        downloadedBytes: Long,
        totalBytes: Long,
        completedAt: Long
    )

    @Query(
        """
        UPDATE downloads 
        SET status = :status, 
            speedBytesPerSec = 0, 
            errorMessage = :errorMessage 
        WHERE id = :id
        """
    )
    suspend fun markEndedWithError(
        id: Long,
        status: String,
        errorMessage: String?
    )

    @Query("DELETE FROM downloads WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM downloads WHERE status IN ('COMPLETED', 'FAILED', 'CANCELLED')")
    suspend fun clearFinished()
}
