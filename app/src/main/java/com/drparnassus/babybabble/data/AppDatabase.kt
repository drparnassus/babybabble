package com.drparnassus.babybabble.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

class Converters {
    @TypeConverter
    fun sessionSourceToString(value: SessionSource): String = value.name

    @TypeConverter
    fun stringToSessionSource(value: String): SessionSource = SessionSource.valueOf(value)

    @TypeConverter
    fun sessionStatusToString(value: SessionStatus): String = value.name

    @TypeConverter
    fun stringToSessionStatus(value: String): SessionStatus = SessionStatus.valueOf(value)
}

@Database(
    entities = [Child::class, Session::class, Settings::class, Clip::class],
    version = 3,
    exportSchema = false,
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun childDao(): ChildDao
    abstract fun sessionDao(): SessionDao
    abstract fun settingsDao(): SettingsDao
    abstract fun clipDao(): ClipDao

    companion object {
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE sessions ADD COLUMN sourceSampleRateHz INTEGER")
                db.execSQL("ALTER TABLE sessions ADD COLUMN durationMs INTEGER")
                db.execSQL("ALTER TABLE sessions ADD COLUMN decodeDurationMs INTEGER")
                db.execSQL("ALTER TABLE sessions ADD COLUMN resampleDurationMs INTEGER")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_sessions_status ON sessions(status)")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE sessions ADD COLUMN segmentDurationMs INTEGER")
                db.execSQL("ALTER TABLE sessions ADD COLUMN clipCount INTEGER")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS clips (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        sessionId INTEGER NOT NULL,
                        childId INTEGER NOT NULL,
                        mediaUri TEXT NOT NULL,
                        startMs INTEGER NOT NULL,
                        endMs INTEGER NOT NULL,
                        label TEXT,
                        inLibrary INTEGER NOT NULL,
                        createdAtEpochMs INTEGER NOT NULL,
                        FOREIGN KEY(sessionId) REFERENCES sessions(id) ON DELETE CASCADE,
                        FOREIGN KEY(childId) REFERENCES children(id) ON DELETE CASCADE
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_clips_sessionId ON clips(sessionId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_clips_childId ON clips(childId)")
            }
        }

        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                AppDatabase::class.java,
                "babybabble.db",
            ).addMigrations(MIGRATION_1_2, MIGRATION_2_3).build()
    }
}
