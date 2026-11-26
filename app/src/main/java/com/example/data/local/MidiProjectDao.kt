package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface MidiProjectDao {
    @Query(
        """
        SELECT p.*,
               (SELECT COUNT(*) FROM tracks t WHERE t.projectId = p.id) AS trackCount,
               (SELECT COUNT(*) FROM notes n INNER JOIN tracks t ON n.trackId = t.id WHERE t.projectId = p.id) AS noteCount
        FROM projects p
        ORDER BY p.updatedAtMillis DESC
        """,
    )
    fun observeProjectSummaries(): Flow<List<ProjectSummaryRow>>

    @Query("SELECT COUNT(*) FROM projects")
    suspend fun getProjectCount(): Int

    @Query("SELECT * FROM projects WHERE id = :projectId")
    fun observeProject(projectId: String): Flow<ProjectEntity?>

    @Query("SELECT * FROM projects WHERE id = :projectId")
    suspend fun getProject(projectId: String): ProjectEntity?

    @Query("SELECT * FROM tracks WHERE projectId = :projectId ORDER BY sortOrder ASC")
    fun observeTracks(projectId: String): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks WHERE projectId = :projectId ORDER BY sortOrder ASC")
    suspend fun getTracks(projectId: String): List<TrackEntity>

    @Query(
        """
        SELECT n.* FROM notes n
        INNER JOIN tracks t ON n.trackId = t.id
        WHERE t.projectId = :projectId
        ORDER BY n.startTick ASC, n.pitch ASC
        """,
    )
    fun observeNotesForProject(projectId: String): Flow<List<NoteEntity>>

    @Query(
        """
        SELECT n.* FROM notes n
        INNER JOIN tracks t ON n.trackId = t.id
        WHERE t.projectId = :projectId
        ORDER BY n.startTick ASC, n.pitch ASC
        """,
    )
    suspend fun getNotesForProject(projectId: String): List<NoteEntity>

    @Query(
        """
        SELECT pb.* FROM pitch_bend_events pb
        INNER JOIN tracks t ON pb.trackId = t.id
        WHERE t.projectId = :projectId
        ORDER BY pb.tick ASC
        """,
    )
    suspend fun getPitchBendEventsForProject(projectId: String): List<PitchBendEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProject(project: ProjectEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTrack(track: TrackEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTracks(tracks: List<TrackEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertNotes(notes: List<NoteEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPitchBendEvents(events: List<PitchBendEntity>)

    @Query("DELETE FROM notes WHERE trackId = :trackId")
    suspend fun deleteNotesByTrack(trackId: String)

    @Query("DELETE FROM notes WHERE trackId IN (SELECT id FROM tracks WHERE projectId = :projectId)")
    suspend fun deleteNotesByProject(projectId: String)

    @Query("DELETE FROM tracks WHERE projectId = :projectId")
    suspend fun deleteTracksByProject(projectId: String)

    @Query("DELETE FROM tracks WHERE id = :trackId")
    suspend fun deleteTrackById(trackId: String)

    @Query("DELETE FROM projects WHERE id = :projectId")
    suspend fun deleteProjectById(projectId: String)

    @Transaction
    suspend fun saveFullProjectSnapshot(
        project: ProjectEntity,
        tracks: List<TrackEntity>,
        notes: List<NoteEntity>,
        pitchBendEvents: List<PitchBendEntity> = emptyList(),
    ) {
        upsertProject(project)
        deleteTracksByProject(project.id)
        if (tracks.isNotEmpty()) {
            upsertTracks(tracks)
        }
        if (notes.isNotEmpty()) {
            upsertNotes(notes)
        }
        if (pitchBendEvents.isNotEmpty()) {
            upsertPitchBendEvents(pitchBendEvents)
        }
    }

    @Query("SELECT * FROM soundfont_library ORDER BY addedAtMillis DESC")
    fun observeSoundFonts(): Flow<List<SoundFontEntity>>

    @Query("SELECT * FROM soundfont_library ORDER BY addedAtMillis DESC")
    suspend fun getSoundFonts(): List<SoundFontEntity>

    @Query("SELECT * FROM soundfont_library WHERE id = :id")
    suspend fun getSoundFontById(id: String): SoundFontEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSoundFont(entry: SoundFontEntity)

    @Query("UPDATE soundfont_library SET displayName = :displayName WHERE id = :id")
    suspend fun renameSoundFont(id: String, displayName: String)

    @Query("DELETE FROM soundfont_library WHERE id = :id")
    suspend fun deleteSoundFontById(id: String)
}
