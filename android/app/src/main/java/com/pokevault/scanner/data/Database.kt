package com.pokevault.scanner.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Insert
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
)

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

@Database(entities = [CardEntity::class], version = 2, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun cards(): CardDao

    companion object {
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE cards ADD COLUMN dexId INTEGER")
            }
        }

        @Volatile private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "pokevault.db")
                .addMigrations(MIGRATION_1_2)
                .build().also { instance = it }
        }
    }
}
