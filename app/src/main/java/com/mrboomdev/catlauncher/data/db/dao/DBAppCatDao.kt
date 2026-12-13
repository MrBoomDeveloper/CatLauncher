package com.mrboomdev.catlauncher.data.db.dao

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import com.mrboomdev.catlauncher.data.entity.DBAppCat
import kotlinx.coroutines.flow.Flow

@Dao
interface DBAppCatDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(items: List<DBAppCat>)

    @Query("SELECT * FROM app_cat")
    fun observeAll(): Flow<List<DBAppCat>>

    @Query("SELECT * FROM app_cat")
    suspend fun getAll(): List<DBAppCat>

    @Query("DELETE FROM app_cat WHERE package_name = :packageName AND activity_name = :activityName")
    suspend fun deleteForApp(packageName: String, activityName: String)

    @Query("DELETE FROM app_cat WHERE cat_id = :catId")
    suspend fun deleteForCat(catId: Int)

    @Query("DELETE FROM app_cat WHERE package_name = :packageName")
    suspend fun deleteForPackage(packageName: String)

    @Query("DELETE FROM app_cat")
    suspend fun deleteAll()
}
