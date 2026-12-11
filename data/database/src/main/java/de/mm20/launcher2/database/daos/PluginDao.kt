package de.mm20.launcher2.database.daos

import androidx.room3.Dao
import androidx.room3.Delete
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import androidx.room3.Transaction
import de.mm20.launcher2.database.entities.PluginEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface PluginDao {

    @Query("""
        SELECT * FROM Plugins WHERE
            (type = :type OR :type IS NULL) AND
            (enabled = :enabled OR :enabled IS NULL) AND
            (packageName = :packageName OR :packageName IS NULL)
    """)
    fun findMany(
        type: String? = null,
        enabled: Boolean? = null,
        packageName: String? = null,
    ): Flow<List<PluginEntity>>

    @Query("SELECT * FROM Plugins WHERE authority = :authority")
    fun get(authority: String): Flow<PluginEntity?>

    @Query("SELECT * FROM Plugins")
    suspend fun getInventory(): List<PluginEntity>

    @Query("UPDATE Plugins SET enabled = :enabled WHERE packageName = :packageName")
    suspend fun setPackageEnabled(packageName: String, enabled: Boolean)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMany(plugins: List<PluginEntity>)

    @Delete
    suspend fun delete(plugins: List<PluginEntity>)

    @Transaction
    suspend fun reconcile(discovered: List<PluginEntity>, unavailableOwners: Map<String, String>) {
        val previous = getInventory().associateBy { it.authority }
        val enabledPackages = previous.values.filter { it.enabled }.mapTo(mutableSetOf()) { it.packageName }
        val authorities = discovered.mapTo(mutableSetOf()) { it.authority }

        // A provider that is still installed may temporarily fail to answer getType.
        delete(previous.values.filter {
            it.authority !in authorities && unavailableOwners[it.authority] != it.packageName
        })
        val updated = discovered.map { it.copy(enabled = it.packageName in enabledPackages) }
        insertMany(updated.filter { it != previous[it.authority] })
    }
}
