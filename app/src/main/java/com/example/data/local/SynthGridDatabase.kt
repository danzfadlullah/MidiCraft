package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ProjectEntity::class,
        TrackEntity::class,
        NoteEntity::class,
        PitchBendEntity::class,
        SoundFontEntity::class,
    ],
    version = 3,
    exportSchema = false,
)
abstract class SynthGridDatabase : RoomDatabase() {
    abstract fun midiProjectDao(): MidiProjectDao

    companion object {
        @Volatile
        private var instance: SynthGridDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE tracks ADD COLUMN pitchBendRangeSemitones INTEGER NOT NULL DEFAULT 2",
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS pitch_bend_events (
                        id TEXT NOT NULL PRIMARY KEY,
                        trackId TEXT NOT NULL,
                        tick INTEGER NOT NULL,
                        value INTEGER NOT NULL,
                        FOREIGN KEY(trackId) REFERENCES tracks(id) ON DELETE CASCADE
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_pitch_bend_events_trackId ON pitch_bend_events(trackId)",
                )
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tracks ADD COLUMN sf2LibraryId TEXT")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS soundfont_library (
                        id TEXT NOT NULL PRIMARY KEY,
                        displayName TEXT NOT NULL,
                        originalFileName TEXT NOT NULL,
                        bankName TEXT NOT NULL,
                        localFileName TEXT NOT NULL,
                        fileSizeBytes INTEGER NOT NULL,
                        presetCount INTEGER NOT NULL,
                        banksSummary TEXT NOT NULL,
                        addedAtMillis INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
            }
        }

        fun getInstance(context: Context): SynthGridDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    SynthGridDatabase::class.java,
                    "synthgrid_studio.db",
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
