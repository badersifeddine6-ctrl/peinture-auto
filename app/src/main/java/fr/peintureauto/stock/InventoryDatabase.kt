package fr.peintureauto.stock

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "products")
data class Product(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val reference: String,
    val category: String,
    val quantity: Int,
    val minimumQuantity: Int,
    val unitPriceCents: Long,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "stock_movements",
    foreignKeys = [
        ForeignKey(
            entity = Product::class,
            parentColumns = ["id"],
            childColumns = ["productId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("productId")]
)
data class StockMovement(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val productId: Long,
    val productName: String,
    val type: String,
    val quantity: Int,
    val unitPriceCents: Long,
    val createdAt: Long = System.currentTimeMillis()
)

@Dao
interface InventoryDao {
    @Query("SELECT * FROM products ORDER BY name COLLATE NOCASE")
    fun observeProducts(): Flow<List<Product>>

    @Query("SELECT * FROM stock_movements ORDER BY createdAt DESC LIMIT 100")
    fun observeMovements(): Flow<List<StockMovement>>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertProduct(product: Product): Long

    @Update
    suspend fun updateProduct(product: Product)

    @Insert
    suspend fun insertMovement(movement: StockMovement)

    @Query("UPDATE products SET quantity = :quantity, updatedAt = :updatedAt WHERE id = :productId")
    suspend fun updateQuantity(productId: Long, quantity: Int, updatedAt: Long)

    @Query("DELETE FROM products WHERE id = :productId")
    suspend fun deleteProduct(productId: Long)

    @Transaction
    suspend fun recordMovement(product: Product, type: String, quantity: Int) {
        val nextQuantity = if (type == "ENTRÉE") product.quantity + quantity else product.quantity - quantity
        require(quantity > 0) { "La quantité doit être supérieure à zéro." }
        require(nextQuantity >= 0) { "La sortie dépasse le stock disponible." }
        updateQuantity(product.id, nextQuantity, System.currentTimeMillis())
        insertMovement(
            StockMovement(
                productId = product.id,
                productName = product.name,
                type = type,
                quantity = quantity,
                unitPriceCents = product.unitPriceCents
            )
        )
    }
}

@Database(entities = [Product::class, StockMovement::class], version = 1, exportSchema = false)
abstract class InventoryDatabase : RoomDatabase() {
    abstract fun inventoryDao(): InventoryDao

    companion object {
        @Volatile private var instance: InventoryDatabase? = null

        fun get(context: Context): InventoryDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext,
                InventoryDatabase::class.java,
                "peinture-auto.db"
            ).build().also { instance = it }
        }
    }
}
