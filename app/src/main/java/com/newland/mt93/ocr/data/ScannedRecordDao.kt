package com.newland.mt93.ocr.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ScannedRecordDao {
    @Query("SELECT * FROM scanned_records ORDER BY scannedAtMillis DESC")
    fun observeAll(): Flow<List<ScannedRecord>>

    @Query("SELECT * FROM scanned_records WHERE id = :id")
    suspend fun getById(id: Long): ScannedRecord?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(record: ScannedRecord): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(records: List<ScannedRecord>): List<Long>

    @Query("DELETE FROM scanned_records WHERE id = :id")
    suspend fun deleteById(id: Long)
}
