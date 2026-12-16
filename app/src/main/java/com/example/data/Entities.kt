package com.example.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "tracks",
    indices = [
        Index(value = ["title"]),
        Index(value = ["artist"]),
        Index(value = ["isrc"]),
        Index(value = ["stage"])
    ]
)
data class TrackEntity(
    @PrimaryKey val id: String,
    val title: String,
    val artist: String,
    val isrc: String,
    val releaseDate: String,
    val genre: String,
    val upc: String,
    val stage: String,
    val splitsJson: String = "[]",
    val registrationsJson: String = "{}",
    val notes: String = ""
)

@Entity(
    tableName = "tasks",
    indices = [
        Index(value = ["status"]),
        Index(value = ["date"]),
        Index(value = ["trackId"]),
        Index(value = ["organization"])
    ]
)
data class TaskEntity(
    @PrimaryKey val id: String,
    val title: String,
    val date: String,
    val status: String,
    val owner: String,
    val source: String,
    val notes: String,
    val trackId: String,
    val organization: String = "",
    val generated: Boolean = false
)

@Entity(tableName = "invites")
data class InviteEntity(
    @PrimaryKey val id: String,
    val name: String,
    val platform: String,
    val dateInvited: String,
    val source: String,
    val notes: String,
    val status: String
)

@Entity(tableName = "brand_deals")
data class BrandDealEntity(
    @PrimaryKey val id: String,
    val brand: String,
    val description: String,
    val status: String,
    val actionNote: String,
    val atRisk: Boolean
)

@Entity(tableName = "social_posts")
data class SocialPostEntity(
    @PrimaryKey val id: String,
    val publishDate: String,
    val platform: String,
    val format: String,
    val topic: String,
    val copyBlueprint: String,
    val variablesSource: String,
    val completed: Boolean = false
)

@Entity(tableName = "royalty_statements")
data class RoyaltyStatementEntity(
    @PrimaryKey val id: String,
    val carrier: String,
    val amountLabel: String,
    val period: String,
    val note: String,
    val progressPct: Int
)

@Entity(tableName = "workspace_profile")
data class WorkspaceProfileEntity(
    @PrimaryKey val id: String = "automation-settings",
    val title: String = "Label automation preferences",
    val autoCreate: Boolean = true,
    val plannedRatePerDay: Int = 0,
    val sprintStartDate: String = "2026-11-29",
    val sprintEndDate: String = "",
    val frequency: String = "Daily",
    val selectedOrgsCsv: String = "SAMRO Work,CAPASSO",
    val checklistCsv: String = "true,false,false,false,false"
)
