package com.hdt.habittracker.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

@Dao
interface CheckInDao {

    @Query("SELECT * FROM check_ins")
    fun observeAll(): Flow<List<CheckInEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(checkIn: CheckInEntity)

    @Query("DELETE FROM check_ins WHERE habitId = :habitId AND localDate = :localDate")
    suspend fun delete(habitId: Long, localDate: LocalDate)

    // Freeze grants are events like check-ins and feed the same streak, so they share the DAO.
    @Query("SELECT date FROM freeze_grants")
    fun observeFreezeDates(): Flow<List<LocalDate>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(grant: FreezeGrantEntity)
}
