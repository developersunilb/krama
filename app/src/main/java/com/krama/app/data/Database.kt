package com.krama.app.data

import android.content.Context
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "sequences")
data class SequenceEntity(
    @PrimaryKey val id: String,
    val name: String,
    val icon: String,
    val description: String,
    /** Step tree as JSON (see core Codec). Keeps the schema stable as step options evolve. */
    val stepsJson: String,
    val createdAt: Long,
    val updatedAt: Long,
    val lastUsedAt: Long?,
    /** Wake-up schedule (see core Schedule). Added in schema version 2. */
    @ColumnInfo(defaultValue = "0") val scheduleEnabled: Boolean = false,
    @ColumnInfo(defaultValue = "6") val scheduleHour: Int = 6,
    @ColumnInfo(defaultValue = "30") val scheduleMinute: Int = 30,
    @ColumnInfo(defaultValue = "31") val scheduleDays: Int = 31,
)

/**
 * The single active execution, if any. One row (id = 0) at most: this table is the
 * authoritative record of "is something running". Terminal executions are deleted.
 */
@Entity(tableName = "active_execution")
data class ActiveExecutionEntity(
    @PrimaryKey val id: Int = 0,
    val stateJson: String,
    /** Snapshot of the sequence as launched, so edits made while running do not affect it. */
    val sequenceJson: String,
    /** Wall-clock time of device boot when saved; used to detect a reboot. */
    val bootWallMs: Long,
)

@Dao
interface SequenceDao {
    @Query("SELECT * FROM sequences ORDER BY COALESCE(lastUsedAt, 0) DESC, updatedAt DESC")
    fun observeAll(): Flow<List<SequenceEntity>>

    @Query("SELECT * FROM sequences")
    suspend fun getAll(): List<SequenceEntity>

    @Query("SELECT * FROM sequences WHERE id = :id")
    suspend fun get(id: String): SequenceEntity?

    @Upsert
    suspend fun upsert(entity: SequenceEntity)

    @Query("DELETE FROM sequences WHERE id = :id")
    suspend fun delete(id: String)

    @Query("UPDATE sequences SET lastUsedAt = :at WHERE id = :id")
    suspend fun markUsed(id: String, at: Long)

    @Query("SELECT COUNT(*) FROM sequences")
    suspend fun count(): Int
}

@Dao
interface ExecutionDao {
    @Query("SELECT * FROM active_execution WHERE id = 0")
    suspend fun get(): ActiveExecutionEntity?

    @Upsert
    suspend fun save(entity: ActiveExecutionEntity)

    @Query("DELETE FROM active_execution")
    suspend fun clear()
}

@Database(
    entities = [SequenceEntity::class, ActiveExecutionEntity::class],
    version = 2,
    exportSchema = false,
)
abstract class KramaDatabase : RoomDatabase() {
    abstract fun sequences(): SequenceDao
    abstract fun executions(): ExecutionDao

    companion object {
        /** 1 -> 2: adds the optional wake-up schedule. Existing rows keep all their data. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE sequences ADD COLUMN scheduleEnabled INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE sequences ADD COLUMN scheduleHour INTEGER NOT NULL DEFAULT 6")
                db.execSQL("ALTER TABLE sequences ADD COLUMN scheduleMinute INTEGER NOT NULL DEFAULT 30")
                db.execSQL("ALTER TABLE sequences ADD COLUMN scheduleDays INTEGER NOT NULL DEFAULT 31")
            }
        }

        fun create(context: Context): KramaDatabase =
            Room.databaseBuilder(context, KramaDatabase::class.java, "krama.db")
                // No destructive fallback: an update must never silently delete user sequences.
                // Future schema changes must ship explicit migrations.
                .addMigrations(MIGRATION_1_2)
                .build()
    }
}
