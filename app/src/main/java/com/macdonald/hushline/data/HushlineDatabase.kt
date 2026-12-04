package com.macdonald.hushline.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "rules", indices = [Index("prefix", unique = true)])
data class RuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val prefix: String,
    /** The owner's own optional note. The country name is worked out from the prefix. */
    val label: String,
    val enabled: Boolean,
)

@Entity(tableName = "blocked_calls")
data class BlockedCallEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Exactly what the carrier sent, so its formatting can be checked against real calls. */
    val rawHandle: String,
    val number: String,
    val rulePrefix: String?,
    val ruleLabel: String?,
    val atMillis: Long,
)

@Dao
interface HushlineDao {
    @Query("SELECT * FROM rules WHERE enabled = 1")
    suspend fun enabledRules(): List<RuleEntity>

    @Query("SELECT * FROM rules ORDER BY prefix")
    fun observeRules(): Flow<List<RuleEntity>>

    // The editor refuses duplicates first; IGNORE only stops a race from crashing the app.
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addRule(rule: RuleEntity)

    @Update(onConflict = OnConflictStrategy.IGNORE)
    suspend fun updateRule(rule: RuleEntity)

    @Delete
    suspend fun deleteRule(rule: RuleEntity)

    @Insert
    suspend fun logBlocked(call: BlockedCallEntity)

    @Query("SELECT * FROM blocked_calls ORDER BY atMillis DESC, id DESC LIMIT 100")
    fun observeBlocked(): Flow<List<BlockedCallEntity>>

    @Query("DELETE FROM blocked_calls")
    suspend fun clearBlocked()
}

@Database(entities = [RuleEntity::class, BlockedCallEntity::class], version = 1)
abstract class HushlineDatabase : RoomDatabase() {
    abstract fun dao(): HushlineDao

    companion object {
        fun open(context: Context): HushlineDatabase =
            Room.databaseBuilder(context, HushlineDatabase::class.java, "hushline.db")
                .addCallback(object : Callback() {
                    // Runs once, when the database is first created, so deleting the rule later sticks.
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("INSERT INTO rules (prefix, label, enabled) VALUES ('+213', '', 1)")
                    }
                })
                .build()
    }
}
