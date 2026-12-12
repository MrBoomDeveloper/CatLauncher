package com.mrboomdev.catlauncher.data.entity

import androidx.room3.ColumnInfo
import androidx.room3.Entity

/**
 * Assigns an app to a category.
 *
 * When an app has no rows here, it falls back to the category declared by its
 * own manifest. An app assigned to the [DBCat.UNCATEGORIZED] pseudo category is
 * explicitly kept uncategorized.
 */
@Entity(
    tableName = "app_cat",
    primaryKeys = [
        "package_name",
        "activity_name",
        "cat_id"
    ]
)
data class DBAppCat(
    @ColumnInfo(name = "package_name") val packageName: String,
    @ColumnInfo(name = "activity_name") val activityName: String,
    @ColumnInfo(name = "cat_id") val catId: Int
)
