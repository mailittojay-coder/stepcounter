package com.example.stepcounter.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** One row per calendar day. [date] is ISO-8601 (yyyy-MM-dd). */
@Entity(tableName = "daily_steps")
data class DailySteps(
    @PrimaryKey val date: String,
    val steps: Int,
    val goal: Int
)

/** Steps recorded in a given hour of a given day. [hourKey] is yyyy-MM-dd'T'HH. */
@Entity(tableName = "hourly_steps")
data class HourlySteps(
    @PrimaryKey val hourKey: String,
    val date: String,
    val hour: Int,
    val steps: Int
)

@Dao
interface StepDao {
    @Upsert
    suspend fun upsertDay(day: DailySteps)

    @Upsert
    suspend fun upsertHour(hour: HourlySteps)

    @Query("SELECT * FROM daily_steps WHERE date = :date")
    fun observeDay(date: String): Flow<DailySteps?>

    @Query("SELECT * FROM daily_steps WHERE date = :date")
    suspend fun getDay(date: String): DailySteps?

    @Query("SELECT * FROM hourly_steps WHERE hourKey = :key")
    suspend fun getHour(key: String): HourlySteps?

    @Query("SELECT * FROM hourly_steps WHERE date = :date ORDER BY hour")
    fun observeHours(date: String): Flow<List<HourlySteps>>

    @Query("SELECT * FROM daily_steps WHERE date >= :from AND date <= :to ORDER BY date")
    fun observeRange(from: String, to: String): Flow<List<DailySteps>>

    @Query("SELECT * FROM daily_steps ORDER BY date")
    fun observeAll(): Flow<List<DailySteps>>
}

@Database(entities = [DailySteps::class, HourlySteps::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun stepDao(): StepDao

    companion object {
        @Volatile private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "steps.db"
                ).build().also { instance = it }
            }
    }
}
