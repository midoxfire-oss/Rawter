package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface RouterDao {
    @Query(
        "SELECT * FROM devices ORDER BY isGateway DESC, isCurrentDevice DESC, isOnline DESC, (rxBytesTotal + txBytesTotal) DESC, ipAddress ASC"
    )
    fun observeDevices(): Flow<List<DeviceEntity>>

    @Query("SELECT * FROM devices WHERE deviceKey = :key LIMIT 1")
    suspend fun getDeviceByKey(key: String): DeviceEntity?

    @Query("SELECT * FROM devices")
    suspend fun getAllDevices(): List<DeviceEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDevice(device: DeviceEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDevices(devices: List<DeviceEntity>)

    @Update
    suspend fun updateDevice(device: DeviceEntity)

    @Query("UPDATE devices SET isOnline = 0, rxRateKbps = 0, txRateKbps = 0 WHERE isCurrentDevice = 0")
    suspend fun markAllOthersOffline()

    @Query("DELETE FROM devices WHERE deviceKey = :key")
    suspend fun deleteDevice(key: String)

    @Query("DELETE FROM devices")
    suspend fun clearAllDevices()

    @Query("SELECT * FROM traffic_logs WHERE deviceKey = :key ORDER BY timestampMs DESC LIMIT 24")
    fun observeDeviceTraffic(key: String): Flow<List<TrafficSnapshotEntity>>

    @Insert
    suspend fun insertTrafficSnapshot(snapshot: TrafficSnapshotEntity)

    @Query("DELETE FROM traffic_logs WHERE timestampMs < :olderThanMs")
    suspend fun pruneTrafficOlderThan(olderThanMs: Long)

    @Query("DELETE FROM traffic_logs")
    suspend fun clearTrafficLogs()

    @Query("SELECT * FROM event_logs ORDER BY timestampMs DESC LIMIT 60")
    fun observeEvents(): Flow<List<RouterEventEntity>>

    @Insert
    suspend fun insertEvent(event: RouterEventEntity)

    @Query("DELETE FROM event_logs")
    suspend fun clearEvents()
}
