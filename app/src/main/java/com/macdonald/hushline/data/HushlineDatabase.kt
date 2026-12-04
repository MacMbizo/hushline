package com.macdonald.hushline.data

import android.content.Context
import androidx.room.AutoMigration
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
import androidx.room.Upsert
import androidx.sqlite.db.SupportSQLiteDatabase
import com.macdonald.hushline.core.PrefixRule
import com.macdonald.hushline.core.ScreeningConfig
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

/** A number that gets through even when a rule matches it. */
@Entity(tableName = "allowed_numbers", indices = [Index("number", unique = true)])
data class AllowedNumberEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val number: String,
    val label: String,
)

@Entity(tableName = "settings")
data class SettingEntity(@PrimaryKey val name: String, val value: String)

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

    @Query("SELECT * FROM blocked_calls ORDER BY atMillis DESC, id DESC LIMIT 1000")
    fun observeBlocked(): Flow<List<BlockedCallEntity>>

    @Query("DELETE FROM blocked_calls")
    suspend fun clearBlocked()

    @Query("SELECT number FROM allowed_numbers")
    suspend fun allowedNumbers(): List<String>

    @Query("SELECT * FROM allowed_numbers ORDER BY number")
    fun observeAllowed(): Flow<List<AllowedNumberEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addAllowed(entry: AllowedNumberEntity)

    @Update(onConflict = OnConflictStrategy.IGNORE)
    suspend fun updateAllowed(entry: AllowedNumberEntity)

    @Query("DELETE FROM allowed_numbers WHERE number = :number")
    suspend fun deleteAllowed(number: String)

    @Query("SELECT value FROM settings WHERE name = :name")
    suspend fun setting(name: String): String?

    @Query("SELECT value FROM settings WHERE name = :name")
    fun observeSetting(name: String): Flow<String?>

    @Upsert
    suspend fun putSetting(setting: SettingEntity)
}

/** The setting holds the time a pause ends, in milliseconds. Missing or in the past means not paused. */
const val PAUSED_UNTIL = "paused_until"

suspend fun HushlineDao.pauseUntil(millis: Long) = putSetting(SettingEntity(PAUSED_UNTIL, millis.toString()))

suspend fun HushlineDao.screeningConfig() = ScreeningConfig(
    rules = enabledRules().map { PrefixRule(it.prefix, it.label, it.enabled) },
    alwaysAllow = allowedNumbers().toSet(),
    pausedUntilMillis = setting(PAUSED_UNTIL)?.toLongOrNull() ?: 0,
)

@Database(
    entities = [RuleEntity::class, BlockedCallEntity::class, AllowedNumberEntity::class, SettingEntity::class],
    version = 2,
    autoMigrations = [AutoMigration(from = 1, to = 2)],
)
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
