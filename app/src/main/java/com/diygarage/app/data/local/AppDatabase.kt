package com.diygarage.app.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import com.diygarage.app.data.local.dao.DiagnosticSnapshotDao
import com.diygarage.app.data.local.dao.MaintenanceTaskDao
import com.diygarage.app.data.local.dao.PartsInventoryDao
import com.diygarage.app.data.local.dao.ServiceLogDao
import com.diygarage.app.data.local.dao.VehicleDao
import com.diygarage.app.data.local.dao.VehicleSpecDao
import com.diygarage.app.data.local.entity.DiagnosticSnapshotEntity
import com.diygarage.app.data.local.entity.MaintenanceTaskEntity
import com.diygarage.app.data.local.entity.PartsInventoryEntity
import com.diygarage.app.data.local.entity.ServiceLogEntity
import com.diygarage.app.data.local.entity.VehicleEntity
import com.diygarage.app.data.local.entity.VehicleSpecEntity

@Database(
    entities = [
        VehicleEntity::class,
        VehicleSpecEntity::class,
        MaintenanceTaskEntity::class,
        ServiceLogEntity::class,
        DiagnosticSnapshotEntity::class,
        PartsInventoryEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun vehicleDao(): VehicleDao
    abstract fun vehicleSpecDao(): VehicleSpecDao
    abstract fun maintenanceTaskDao(): MaintenanceTaskDao
    abstract fun serviceLogDao(): ServiceLogDao
    abstract fun diagnosticSnapshotDao(): DiagnosticSnapshotDao
    abstract fun partsInventoryDao(): PartsInventoryDao
}
