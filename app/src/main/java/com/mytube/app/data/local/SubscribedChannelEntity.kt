package com.mytube.app.data.local

import androidx.compose.runtime.Immutable
import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Stores locally subscribed YouTube channels inside Room without requiring Google login.
 */
@Immutable
@Entity(tableName = "subscribed_channels")
data class SubscribedChannelEntity(
    @PrimaryKey
    @ColumnInfo(name = "channel_url")
    val channelUrl: String,

    @ColumnInfo(name = "name")
    val name: String,

    @ColumnInfo(name = "avatar_url")
    val avatarUrl: String? = null,

    @ColumnInfo(name = "subscriber_count_text")
    val subscriberCountText: String? = null,

    @ColumnInfo(name = "subscribed_at_ms")
    val subscribedAtMs: Long = System.currentTimeMillis()
)
