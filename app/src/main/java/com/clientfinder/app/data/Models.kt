package com.clientfinder.app.data

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class LeadStatus(val label: String) {
    NEW("New"),
    CONTACTED("Contacted"),
    INTERESTED("Interested"),
    WON("Won"),
    REJECTED("Rejected")
}

data class Business(
    val osmType: String,
    val osmId: Long,
    val name: String,
    val address: String,
    val phone: String?,
    val category: String
)

@Entity(tableName = "leads")
data class Lead(
    @PrimaryKey val id: String,
    val osmType: String,
    val osmId: Long,
    val name: String,
    val address: String,
    val phone: String?,
    val category: String,
    val status: String = LeadStatus.NEW.name,
    val notes: String = "",
    val followUpDate: String = "",
    val savedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "app_settings")
data class AppSettings(
    @PrimaryKey val id: Int = 1,
    val userName: String = "",
    val price: String = "",
    val language: String = MessageLanguage.ENGLISH.name
)

enum class MessageLanguage(val label: String) {
    ENGLISH("English"),
    ROMAN_URDU("Roman Urdu")
}

@Entity(tableName = "website_drafts")
data class WebsiteDraft(
    @PrimaryKey val id: Int = 1,
    val requirements: String = "",
    val html: String = ""
)

@Entity(tableName = "message_drafts")
data class MessageDraft(
    @PrimaryKey val id: String,
    val message: String
)
