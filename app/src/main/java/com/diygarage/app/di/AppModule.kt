package com.diygarage.app.di

import android.content.Context
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.diygarage.app.data.local.AppDatabase
import com.diygarage.app.data.local.dao.DiagnosticSnapshotDao
import com.diygarage.app.data.local.dao.MaintenanceTaskDao
import com.diygarage.app.data.local.dao.PartsInventoryDao
import com.diygarage.app.data.local.dao.ServiceLogDao
import com.diygarage.app.data.local.dao.VehicleDao
import com.diygarage.app.data.local.dao.VehicleSpecDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideJson(): Json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    @Provides
    @Singleton
    fun provideOkHttpClient(): OkHttpClient {
        val logging = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BASIC
        }
        return OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .addInterceptor(logging)
            .build()
    }

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): AppDatabase {
        return Room.databaseBuilder(
            context,
            AppDatabase::class.java,
            "diy_garage.db"
        )
            .addMigrations(MIGRATION_1_2)
            .fallbackToDestructiveMigration(false)
            .build()
    }

    private val MIGRATION_1_2 = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE vehicles ADD COLUMN licensePlate TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE vehicles ADD COLUMN paintCode TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE vehicles ADD COLUMN trimCode TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE vehicles ADD COLUMN buildDate TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE vehicles ADD COLUMN gvwr TEXT NOT NULL DEFAULT ''")
        }
    }

    @Provides fun provideVehicleDao(db: AppDatabase): VehicleDao = db.vehicleDao()
    @Provides fun provideVehicleSpecDao(db: AppDatabase): VehicleSpecDao = db.vehicleSpecDao()
    @Provides fun provideMaintenanceTaskDao(db: AppDatabase): MaintenanceTaskDao = db.maintenanceTaskDao()
    @Provides fun provideServiceLogDao(db: AppDatabase): ServiceLogDao = db.serviceLogDao()
    @Provides fun provideDiagnosticSnapshotDao(db: AppDatabase): DiagnosticSnapshotDao = db.diagnosticSnapshotDao()
    @Provides fun providePartsInventoryDao(db: AppDatabase): PartsInventoryDao = db.partsInventoryDao()
}
