package com.mytube.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface SubscribedChannelDao {

    @Query("SELECT * FROM subscribed_channels ORDER BY subscribed_at_ms DESC")
    fun observeAll(): Flow<List<SubscribedChannelEntity>>

    @Query("SELECT * FROM subscribed_channels ORDER BY subscribed_at_ms DESC")
    suspend fun getAll(): List<SubscribedChannelEntity>

    @Query("SELECT EXISTS(SELECT 1 FROM subscribed_channels WHERE channel_url = :channelUrl)")
    suspend fun isSubscribed(channelUrl: String): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(channel: SubscribedChannelEntity)

    @Query("DELETE FROM subscribed_channels WHERE channel_url = :channelUrl")
    suspend fun deleteByUrl(channelUrl: String)
}
