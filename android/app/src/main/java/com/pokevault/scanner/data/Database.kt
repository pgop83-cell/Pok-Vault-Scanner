package com.pokevault.scanner.data

import android.content.Context
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

/** Una carta del álbum. */
@Entity(tableName = "cards")
data class CardEntity(
    @PrimaryKey val id: String,
    /** Id de TCGdex ("swsh3-136"); null si se añadió a mano. */
    val tcgId: String?,
    val lang: String,
    val name: String,
    /** "POKEMON", "TRAINER" o "ENERGY". */
    val kind: String,
    val hp: Int,
    /** Tipos separados por comas, tal como vienen de TCGdex. */
    val types: String,
    val rarity: String,
    val setName: String,
    /** Número impreso, p. ej. "25/198". */
    val number: String,
    /** Nombre de [com.pokevault.core.Variant]. */
    val variant: String,
    val qty: Int,
    val priceEur: Double,
    val priceSource: String,
    val priceApprox: Boolean,
    val priceUpdatedAt: Long,
    /** URL base de la imagen oficial (sin "/high.webp"). */
    val imageUrl: String?,
    val favorite: Boolean,
    val createdAt: Long,
    /** Número de Pokédex, para mostrar el Pokémon animado. */
    val dexId: Int? = null,
    /** Leída con la cámara (no escrita a mano ni marcada en Colecciones). Solo estas combaten. */
    @ColumnInfo(defaultValue = "0") val scanned: Boolean = false,
)

/** Carta que el niño quiere conseguir. */
@Entity(tableName = "wishlist")
data class WishEntity(
    @PrimaryKey val tcgId: String,
    val lang: String,
    val name: String,
    val imageUrl: String?,
    val setName: String,
    val number: String,
    val addedAt: Long,
)

/** Valor del baúl en un día, para la gráfica. */
@Entity(tableName = "value_history")
data class ValueSnapshot(
    /** Día en formato yyyy-MM-dd (uno por día). */
    @PrimaryKey val day: String,
    val valueEur: Double,
    val cards: Int,
)

@Dao
interface ExtraDao {
    @Query("SELECT * FROM wishlist ORDER BY addedAt DESC")
    fun observeWishlist(): Flow<List<WishEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addWish(w: WishEntity)

    @Query("DELETE FROM wishlist WHERE tcgId = :tcgId")
    suspend fun removeWish(tcgId: String)

    @Query("SELECT * FROM value_history ORDER BY day ASC")
    fun observeHistory(): Flow<List<ValueSnapshot>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putSnapshot(s: ValueSnapshot)
}

@Dao
interface CardDao {
    @Query("SELECT * FROM cards ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<CardEntity>>

    @Query("SELECT * FROM cards")
    suspend fun getAll(): List<CardEntity>

    @Query("SELECT * FROM cards WHERE tcgId = :tcgId AND variant = :variant LIMIT 1")
    suspend fun findSame(tcgId: String, variant: String): CardEntity?

    @Query("SELECT * FROM cards WHERE id = :id")
    suspend fun byId(id: String): CardEntity?

    @Insert
    suspend fun insert(card: CardEntity)

    @Update
    suspend fun update(card: CardEntity)

    @Delete
    suspend fun delete(card: CardEntity)

    @Query("DELETE FROM cards")
    suspend fun deleteAll()
}

@Database(entities = [CardEntity::class, WishEntity::class, ValueSnapshot::class], version = 4, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun cards(): CardDao
    abstract fun extra(): ExtraDao

    companion object {
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE cards ADD COLUMN dexId INTEGER")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `wishlist` (`tcgId` TEXT NOT NULL, `lang` TEXT NOT NULL, `name` TEXT NOT NULL, " +
                        "`imageUrl` TEXT, `setName` TEXT NOT NULL, `number` TEXT NOT NULL, `addedAt` INTEGER NOT NULL, PRIMARY KEY(`tcgId`))"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `value_history` (`day` TEXT NOT NULL, `valueEur` REAL NOT NULL, `cards` INTEGER NOT NULL, PRIMARY KEY(`day`))"
                )
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE cards ADD COLUMN scanned INTEGER NOT NULL DEFAULT 0")
                // Antes no se apuntaba de dónde venía cada carta. Las que tienen ficha de TCGdex se dan
                // por escaneadas; las escritas a mano no la tienen.
                db.execSQL("UPDATE cards SET scanned = 1 WHERE tcgId IS NOT NULL")
            }
        }

        @Volatile private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "pokevault.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                .build().also { instance = it }
        }
    }
}
