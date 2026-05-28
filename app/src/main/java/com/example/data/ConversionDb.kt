package com.example.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "conversion_history")
data class ConversionHistory(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val originalName: String,
    val originalType: String,
    val targetType: String,
    val originalSize: Long,
    val convertedSize: Long,
    val status: String, // "Completed", "Failed", "Processing"
    val timestamp: Long = System.currentTimeMillis(),
    val outputPath: String? = null,
    val errorMessage: String? = null
)

@Dao
interface ConversionDao {
    @Query("SELECT * FROM conversion_history ORDER BY timestamp DESC")
    fun getAllHistory(): Flow<List<ConversionHistory>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(history: ConversionHistory): Long

    @Query("DELETE FROM conversion_history")
    suspend fun clearAll()

    @Query("DELETE FROM conversion_history WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Database(entities = [ConversionHistory::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract val dao: ConversionDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "conversion_database"
                ).build()
                INSTANCE = instance
                instance
            }
        }
    }
}

class ConversionRepository(private val dao: ConversionDao) {
    val allHistory: Flow<List<ConversionHistory>> = dao.getAllHistory()

    suspend fun insert(history: ConversionHistory): Long {
        return dao.insert(history)
    }

    suspend fun deleteById(id: Long) {
        dao.deleteById(id)
    }

    suspend fun clearAll() {
        dao.clearAll()
    }
}
