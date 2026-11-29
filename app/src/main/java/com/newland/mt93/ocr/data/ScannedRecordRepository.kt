package com.newland.mt93.ocr.data

import kotlinx.coroutines.flow.Flow

class ScannedRecordRepository(private val dao: ScannedRecordDao) {
    fun observeRecords(): Flow<List<ScannedRecord>> = dao.observeAll()

    suspend fun getRecord(id: Long): ScannedRecord? = dao.getById(id)

    suspend fun saveRecord(record: ScannedRecord): Long = dao.insert(record)

    suspend fun saveAll(records: List<ScannedRecord>): List<Long> = dao.insertAll(records)

    suspend fun deleteRecord(id: Long) = dao.deleteById(id)
}
