package com.hdt.habittracker.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import java.time.Instant
import kotlinx.coroutines.flow.Flow

@Dao
interface HabitDao {

    @Query("SELECT * FROM habits WHERE deletedAt IS NULL ORDER BY sortOrder, id")
    fun observeAll(): Flow<List<HabitEntity>>

    @Insert
    suspend fun insert(habit: HabitEntity): Long

    @Update
    suspend fun update(habit: HabitEntity)

    @Query("UPDATE habits SET archivedAt = :archivedAt WHERE id = :id")
    suspend fun setArchivedAt(id: Long, archivedAt: Instant?)

    @Query("UPDATE habits SET deletedAt = :deletedAt WHERE id = :id")
    suspend fun softDelete(id: Long, deletedAt: Instant)
}
