package com.macdonald.hushline.data

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.ColumnInfo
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
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.Upsert
import androidx.sqlite.db.SupportSQLiteDatabase
import com.macdonald.hushline.FlavorExtras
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
    /** Keep the phone quiet instead of rejecting the call. */
    @ColumnInfo(defaultValue = "0") val silence: Boolean = false,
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
    @ColumnInfo(defaultValue = "0") val silenced: Boolean = false,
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

    @Query("DELETE FROM blocked_calls WHERE atMillis < :millis")
    suspend fun deleteBlockedBefore(millis: Long)

    @Query("SELECT * FROM rules ORDER BY prefix")
    suspend fun rules(): List<RuleEntity>

    @Query("SELECT * FROM allowed_numbers ORDER BY number")
    suspend fun allowed(): List<AllowedNumberEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun replaceRules(rules: List<RuleEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun replaceAllowed(entries: List<AllowedNumberEntity>)

    @Query("SELECT * FROM history_changes WHERE source = :source ORDER BY id DESC")
    fun observeChanges(source: ChangeSource): Flow<List<HistoryChangeEntity>>

    @Query("SELECT * FROM history_changes WHERE source = :source ORDER BY id DESC LIMIT 1")
    suspend fun lastChange(source: ChangeSource): HistoryChangeEntity?

    @Query("SELECT * FROM history_changed_rows WHERE changeId = :changeId ORDER BY id")
    suspend fun changedRows(changeId: Long): List<HistoryChangedRowEntity>

    @Insert
    suspend fun insertChange(change: HistoryChangeEntity): Long

    @Insert
    suspend fun insertChangedRows(rows: List<HistoryChangedRowEntity>)

    @Query("DELETE FROM history_changes WHERE id = :id")
    suspend fun deleteChange(id: Long)

    @Query("DELETE FROM history_changes WHERE source = :source")
    suspend fun deleteAllChanges(source: ChangeSource)

    @Query(
        "DELETE FROM history_changes WHERE source = :source AND id NOT IN " +
            "(SELECT id FROM history_changes WHERE source = :source ORDER BY id DESC LIMIT :keep)",
    )
    suspend fun deleteOldChanges(source: ChangeSource, keep: Int)

    @Query("DELETE FROM history_changed_rows WHERE changeId NOT IN (SELECT id FROM history_changes)")
    suspend fun deleteOrphanedRows()

    @Query("DELETE FROM history_changed_rows WHERE id = :id")
    suspend fun deleteChangedRow(id: Long)

    /** Only within the same source: a call and a text can have the same id. */
    @Query(
        "UPDATE history_changed_rows SET rowId = :newRowId WHERE rowId = :oldRowId AND changeId IN " +
            "(SELECT id FROM history_changes WHERE source = (SELECT source FROM history_changes WHERE id = :changeId))",
    )
    suspend fun renumberChangedRows(changeId: Long, oldRowId: Long, newRowId: Long)

    /** Returns the id of the change. Only the newest [MAX_CHANGES] are kept. */
    @Transaction
    suspend fun recordChange(change: HistoryChangeEntity, rows: List<Pair<Long, HistoryRow>>): Long {
        val id = insertChange(change)
        insertChangedRows(rows.map { (rowId, row) -> HistoryChangedRowEntity(changeId = id, rowId = rowId, json = row.toJson()) })
        deleteOldChanges(change.source, MAX_CHANGES)
        deleteOrphanedRows()
        return id
    }

    suspend fun addChangedRow(changeId: Long, rowId: Long, row: HistoryRow) =
        insertChangedRows(listOf(HistoryChangedRowEntity(changeId = changeId, rowId = rowId, json = row.toJson())))

    @Transaction
    suspend fun forgetChange(id: Long) {
        deleteChange(id)
        deleteOrphanedRows()
    }

    @Transaction
    suspend fun forgetAllChanges(source: ChangeSource) {
        deleteAllChanges(source)
        deleteOrphanedRows()
    }

    /** A call that is put back gets a new id, so older changes to the same call have to follow it. */
    @Transaction
    suspend fun rowRestored(saved: HistoryChangedRowEntity, newRowId: Long) {
        deleteChangedRow(saved.id)
        renumberChangedRows(saved.changeId, saved.rowId, newRowId)
    }

    /**
     * Notes that these rows of a change are gone from the phone's store, where their ids may now be given to others.
     * Every saved mention of them gets a negative id of its own instead, until the row is put back.
     */
    @Transaction
    suspend fun rowsGone(changeId: Long, rowIds: Set<Long>) {
        for (saved in changedRows(changeId)) {
            if (saved.rowId in rowIds) renumberChangedRows(changeId, saved.rowId, -saved.id)
        }
    }

    /** Adds to what is already here. Where both have the same prefix or number, the backup wins. All or nothing. */
    @Transaction
    suspend fun restore(backup: Backup) {
        replaceRules(backup.rules)
        replaceAllowed(backup.allowed)
        backup.settings.forEach { putSetting(it) }
    }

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
private const val TRUSTED_CODES = "trusted_codes"
private const val KEEP_DAYS = "keep_days"
private const val REMOVE_FROM_HISTORY_SINCE = "remove_from_history_since"

private const val MAX_CHANGES = 20

/** Every setting that has never been saved has its default here. */
data class AppSettings(
    /** When a pause ends. In the past means not paused. */
    val pausedUntilMillis: Long = 0,
    val blockForeign: Boolean = false,
    val homeCode: String = PhoneNumbers.DEFAULT_HOME_CODE,
    val notifyBlocked: Boolean = false,
    /** Calling codes that "All foreign numbers" lets through. */
    val trustedCodes: Set<String> = emptySet(),
    /** How long blocked calls stay listed. Null keeps them until they are cleared. */
    val keepDays: Int? = null,
    /** Calls rejected since this moment are taken out of the phone's own history. Null leaves them there. */
    val removeFromHistorySince: Long? = null,
) {
    /** Blocked calls older than this are deleted, or null to keep them all. */
    fun oldestKept(nowMillis: Long): Long? = keepDays?.let { nowMillis - it * 86_400_000L }

    /** Leaves out the pause, which belongs to the moment, and the history switch, which depends on a permission. */
    fun toBackupEntities(): List<SettingEntity> = listOf(
        SettingEntity(BLOCK_FOREIGN, blockForeign.toString()),
        SettingEntity(HOME_CODE, homeCode),
        SettingEntity(NOTIFY_BLOCKED, notifyBlocked.toString()),
        SettingEntity(TRUSTED_CODES, trustedCodes.joinToString(",")),
        SettingEntity(KEEP_DAYS, keepDays?.toString().orEmpty()),
    )
}

fun List<SettingEntity>.toAppSettings(): AppSettings {
    val saved = associate { it.name to it.value }
    val default = AppSettings()
    return AppSettings(
        pausedUntilMillis = saved[PAUSED_UNTIL]?.toLongOrNull() ?: default.pausedUntilMillis,
        blockForeign = saved[BLOCK_FOREIGN]?.toBooleanStrictOrNull() ?: default.blockForeign,
        homeCode = saved[HOME_CODE] ?: default.homeCode,
        notifyBlocked = saved[NOTIFY_BLOCKED]?.toBooleanStrictOrNull() ?: default.notifyBlocked,
        trustedCodes = saved[TRUSTED_CODES].orEmpty().split(',').filter { it.isNotEmpty() }.toSet(),
        keepDays = saved[KEEP_DAYS]?.toIntOrNull()?.takeIf { it > 0 },
        removeFromHistorySince = saved[REMOVE_FROM_HISTORY_SINCE]?.toLongOrNull()?.takeIf { it > 0 },
    )
}

suspend fun HushlineDao.pauseUntil(millis: Long) = putSetting(SettingEntity(PAUSED_UNTIL, millis.toString()))
suspend fun HushlineDao.setBlockForeign(on: Boolean) = putSetting(SettingEntity(BLOCK_FOREIGN, on.toString()))
suspend fun HushlineDao.setHomeCode(code: String) = putSetting(SettingEntity(HOME_CODE, code))
suspend fun HushlineDao.setNotifyBlocked(on: Boolean) = putSetting(SettingEntity(NOTIFY_BLOCKED, on.toString()))
suspend fun HushlineDao.setRemoveFromHistory(on: Boolean) =
    putSetting(SettingEntity(REMOVE_FROM_HISTORY_SINCE, (if (on) System.currentTimeMillis() else 0).toString()))

suspend fun HushlineDao.setTrustedCodes(codes: Set<String>) =
    putSetting(SettingEntity(TRUSTED_CODES, codes.sorted().joinToString(",")))

suspend fun HushlineDao.setKeepDays(days: Int?) {
    putSetting(SettingEntity(KEEP_DAYS, days?.toString().orEmpty()))
    pruneBlocked(settings().toAppSettings())
}

suspend fun HushlineDao.pruneBlocked(settings: AppSettings) {
    settings.oldestKept(System.currentTimeMillis())?.let { deleteBlockedBefore(it) }
}

suspend fun HushlineDao.screeningConfig(): ScreeningConfig {
    val settings = settings().toAppSettings()
    return ScreeningConfig(
        rules = enabledRules().map { PrefixRule(it.prefix, it.label, it.enabled, it.silence) },
        alwaysAllow = allowedNumbers().toSet(),
        pausedUntilMillis = settings.pausedUntilMillis,
        blockForeign = settings.blockForeign,
        homeCode = settings.homeCode,
        trustedCodes = settings.trustedCodes,
    )
}

@Database(
    entities = [
        RuleEntity::class, BlockedCallEntity::class, AllowedNumberEntity::class, SettingEntity::class,
        HistoryChangeEntity::class, HistoryChangedRowEntity::class,
    ],
    version = 5,
    autoMigrations = [
        AutoMigration(from = 1, to = 2),
        AutoMigration(from = 2, to = 3),
        AutoMigration(from = 3, to = 4),
        AutoMigration(from = 4, to = 5),
    ],
)
abstract class HushlineDatabase : RoomDatabase() {
    abstract fun dao(): HushlineDao

    companion object {
        fun open(context: Context): HushlineDatabase =
            Room.databaseBuilder(context, HushlineDatabase::class.java, "hushline.db")
                .addCallback(object : Callback() {
                    // Runs once, when the database is first created, so deleting the rule later sticks.
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        if (FlavorExtras.seedDefaultPrefix) {
                            db.execSQL("INSERT INTO rules (prefix, label, enabled) VALUES ('+213', '', 1)")
                        }
                    }
                })
                .build()
    }
}
