package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.ColumnInfo

@Entity(tableName = "kino_plugins")
data class KinoPluginEntity(
    @PrimaryKey val id: String,
    val address: String,
    val manifestUrl: String,
    val manifestJson: String,
    val entryCode: String,
    val approvedHostsJson: String,
    val enabled: Boolean,
    val installedAtMs: Long,
    @ColumnInfo(defaultValue = "'{}'") val settingsJson: String = "{}",
)
