package com.still.theme.core.storage

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import com.still.theme.core.model.HapticSpec
import com.still.theme.core.model.SoundSpec
import com.still.theme.core.model.ThemePack
import com.still.theme.core.model.WallpaperSpec
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val storageJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

@Entity(tableName = "theme_packs")
data class ThemePackEntity(
    @PrimaryKey val id: String,
    val name: String,
    val createdAt: Long,
    val seed: Int,
    val wallpaperJson: String,
    val ringtoneJson: String,
    val notificationJson: String,
    val alarmJson: String,
    val hapticJson: String,
) {
    fun toModel(): ThemePack = ThemePack(
        id = id,
        name = name,
        createdAt = createdAt,
        wallpaper = storageJson.decodeFromString<WallpaperSpec>(wallpaperJson),
        ringtone = storageJson.decodeFromString<SoundSpec>(ringtoneJson),
        notification = storageJson.decodeFromString<SoundSpec>(notificationJson),
        alarm = storageJson.decodeFromString<SoundSpec>(alarmJson),
        haptic = storageJson.decodeFromString<HapticSpec>(hapticJson),
        seed = seed,
    )

    companion object {
        fun fromModel(pack: ThemePack): ThemePackEntity = ThemePackEntity(
            id = pack.id,
            name = pack.name,
            createdAt = pack.createdAt,
            seed = pack.seed,
            wallpaperJson = storageJson.encodeToString(pack.wallpaper),
            ringtoneJson = storageJson.encodeToString(pack.ringtone),
            notificationJson = storageJson.encodeToString(pack.notification),
            alarmJson = storageJson.encodeToString(pack.alarm),
            hapticJson = storageJson.encodeToString(pack.haptic),
        )
    }
}

@Entity(tableName = "app_haptic_rules")
data class AppHapticRuleEntity(
    @PrimaryKey val packageName: String,
    val appLabel: String,
    val hapticJson: String,
    val enabled: Boolean = true,
) {
    fun toHapticSpec(): HapticSpec = storageJson.decodeFromString(hapticJson)

    companion object {
        fun create(packageName: String, appLabel: String, spec: HapticSpec, enabled: Boolean = true) =
            AppHapticRuleEntity(
                packageName = packageName,
                appLabel = appLabel,
                hapticJson = storageJson.encodeToString(spec),
                enabled = enabled,
            )
    }
}

@Dao
interface ThemePackDao {
    @Query("SELECT * FROM theme_packs ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<ThemePackEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ThemePackEntity)

    @Query("DELETE FROM theme_packs WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("SELECT COUNT(*) FROM theme_packs")
    suspend fun count(): Int
}

@Dao
interface AppHapticRuleDao {
    @Query("SELECT * FROM app_haptic_rules ORDER BY appLabel ASC")
    fun observeAll(): Flow<List<AppHapticRuleEntity>>

    @Query("SELECT * FROM app_haptic_rules WHERE packageName = :pkg LIMIT 1")
    suspend fun getForPackage(pkg: String): AppHapticRuleEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(rule: AppHapticRuleEntity)

    @Query("DELETE FROM app_haptic_rules WHERE packageName = :pkg")
    suspend fun delete(pkg: String)
}

@Database(
    entities = [ThemePackEntity::class, AppHapticRuleEntity::class],
    version = 5,
    exportSchema = false,
)
abstract class StillDatabase : RoomDatabase() {
    abstract fun themePackDao(): ThemePackDao
    abstract fun appHapticRuleDao(): AppHapticRuleDao

    companion object {
        @Volatile
        private var instance: StillDatabase? = null

        fun get(context: Context): StillDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    StillDatabase::class.java,
                    "still.db",
                ).fallbackToDestructiveMigration().build().also { instance = it }
            }
    }
}
