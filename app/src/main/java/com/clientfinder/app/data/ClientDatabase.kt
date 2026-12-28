package com.clientfinder.app.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Dao
interface ClientDao {
    @Query("SELECT * FROM leads ORDER BY savedAt DESC")
    fun observeLeads(): Flow<List<Lead>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertLead(lead: Lead): Long

    @Query("UPDATE leads SET status = :status, notes = :notes, followUpDate = :followUpDate WHERE id = :id")
    suspend fun updateLead(id: String, status: String, notes: String, followUpDate: String)

    @Query("SELECT * FROM app_settings WHERE id = 1")
    fun observeSettings(): Flow<AppSettings?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveSettings(settings: AppSettings)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertSettingsIfMissing(settings: AppSettings)

    @Query("SELECT * FROM website_drafts WHERE id = 1")
    fun observeDraft(): Flow<WebsiteDraft?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveDraft(draft: WebsiteDraft)

    @Query("SELECT * FROM message_drafts WHERE id = :id")
    suspend fun getMessageDraft(id: String): MessageDraft?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveMessageDraft(draft: MessageDraft)
}

@Database(
    entities = [Lead::class, AppSettings::class, WebsiteDraft::class, MessageDraft::class],
    version = 1,
    exportSchema = false
)
abstract class ClientDatabase : RoomDatabase() {
    abstract fun clientDao(): ClientDao

    companion object {
        @Volatile
        private var instance: ClientDatabase? = null

        fun get(context: Context): ClientDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    ClientDatabase::class.java,
                    "client-finder.db"
                ).build().also { instance = it }
            }
    }
}
