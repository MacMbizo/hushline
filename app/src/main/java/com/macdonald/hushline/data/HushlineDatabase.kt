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
import com.macdonald.hushline.core.PhoneNumbers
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

    /** Returns the id of the new entry. */
    @Insert
    suspend fun logBlocked(call: BlockedCallEntity): Long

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

    @Query("SELECT * FROM settings")
    suspend fun settings(): List<SettingEntity>

    @Query("SELECT * FROM settings")
    fun observeSettings(): Flow<List<SettingEntity>>

    @Upsert
    suspend fun putSetting(setting: SettingEntity)
}

private const val PAUSED_UNTIL = "paused_until"
private const val BLOCK_FOREIGN = "block_foreign"
private const val HOME_CODE = "home_code"
private const val NOTIFY_BLOCKED = "notify_blocked"

/** Every setting that has never been saved has its default here. */
data class AppSettings(
    /** When a pause ends. In the past means not paused. */
    val pausedUntilMillis: Long = 0,
    val blockForeign: Boolean = false,
    val homeCode: String = PhoneNumbers.DEFAULT_HOME_CODE,
    val notifyBlocked: Boolean = false,
)

fun List<SettingEntity>.toAppSettings(): AppSettings {
    val saved = associate { it.name to it.value }
    val default = AppSettings()
    return AppSettings(
        pausedUntilMillis = saved[PAUSED_UNTIL]?.toLongOrNull() ?: default.pausedUntilMillis,
        blockForeign = saved[BLOCK_FOREIGN]?.toBooleanStrictOrNull() ?: default.blockForeign,
        homeCode = saved[HOME_CODE] ?: default.homeCode,
        notifyBlocked = saved[NOTIFY_BLOCKED]?.toBooleanStrictOrNull() ?: default.notifyBlocked,
    )
}

suspend fun HushlineDao.pauseUntil(millis: Long) = putSetting(SettingEntity(PAUSED_UNTIL, millis.toString()))
suspend fun HushlineDao.setBlockForeign(on: Boolean) = putSetting(SettingEntity(BLOCK_FOREIGN, on.toString()))
suspend fun HushlineDao.setHomeCode(code: String) = putSetting(SettingEntity(HOME_CODE, code))
suspend fun HushlineDao.setNotifyBlocked(on: Boolean) = putSetting(SettingEntity(NOTIFY_BLOCKED, on.toString()))

suspend fun HushlineDao.screeningConfig(): ScreeningConfig {
    val settings = settings().toAppSettings()
    return ScreeningConfig(
        rules = enabledRules().map { PrefixRule(it.prefix, it.label, it.enabled) },
        alwaysAllow = allowedNumbers().toSet(),
        pausedUntilMillis = settings.pausedUntilMillis,
        blockForeign = settings.blockForeign,
        homeCode = settings.homeCode,
    )
}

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
