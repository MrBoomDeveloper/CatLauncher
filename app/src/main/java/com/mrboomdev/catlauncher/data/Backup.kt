package com.mrboomdev.catlauncher.data

import android.content.Context
import android.net.Uri
import com.mrboomdev.catlauncher.CatLauncher
import com.mrboomdev.catlauncher.data.entity.DBAppCat
import com.mrboomdev.catlauncher.data.entity.DBAppCustomization
import com.mrboomdev.catlauncher.data.entity.DBCat
import com.mrboomdev.catlauncher.data.weather.WeatherProvider
import org.json.JSONArray
import org.json.JSONObject

/**
 * Exports and restores everything the user configured: categories, app
 * assignments, per-app customizations and the launcher preferences.
 *
 * The file is plain JSON, so a backup can be inspected, edited or moved
 * between installs.
 */
object Backup {
    private const val VERSION = 1

    suspend fun write(
        context: Context,
        preferences: LauncherPreferences,
        launcher: CatLauncher,
        uri: Uri
    ) {
        val root = JSONObject().apply {
            put("version", VERSION)
            put("categories", categoriesToJson(launcher))
            put("assignments", assignmentsToJson(launcher))
            put("customizations", customizationsToJson(launcher))
            put("preferences", preferencesToJson(context, preferences))
        }

        val output = context.contentResolver.openOutputStream(uri)
            ?: throw IllegalStateException("Can't write to the selected file")

        output.bufferedWriter().use { writer ->
            writer.write(root.toString(2))
        }
    }

    suspend fun restore(
        context: Context,
        preferences: LauncherPreferences,
        launcher: CatLauncher,
        uri: Uri
    ) {
        val input = context.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("Can't read the selected file")

        val text = input.bufferedReader().use { it.readText() }
        val root = JSONObject(text)
        val database = launcher.database

        // A restore replaces the configuration instead of merging it, so old
        // rows can't leak into the imported one.
        database.appCat.deleteAll()
        database.appCustomization.deleteAll()
        database.cat.deleteAll()
        launcher.restoreDefaultCats()

        val categories = root.optJSONArray("categories") ?: JSONArray()

        for(index in 0 until categories.length()) {
            val item = categories.getJSONObject(index)

            database.cat.insert(DBCat(
                id = item.optInt("id"),
                name = item.optString("name"),
                icon = item.optInt("icon", 0).takeIf { it != 0 },
                symbol = item.optInt("symbol", 0).takeIf { it != 0 }
            ))
        }

        val assignments = root.optJSONArray("assignments") ?: JSONArray()

        if(assignments.length() > 0) {
            database.appCat.insertAll(buildList {
                for(index in 0 until assignments.length()) {
                    val item = assignments.getJSONObject(index)

                    add(DBAppCat(
                        packageName = item.optString("package"),
                        activityName = item.optString("activity"),
                        catId = item.optInt("catId")
                    ))
                }
            })
        }

        val customizations = root.optJSONArray("customizations") ?: JSONArray()

        for(index in 0 until customizations.length()) {
            val item = customizations.getJSONObject(index)

            database.appCustomization.insert(DBAppCustomization(
                packageName = item.optString("package"),
                activityName = item.optString("activity"),
                isHidden = item.optBoolean("hidden", false),
                customTitle = item.optString("title").ifEmpty { null },
                themedIcon = if(item.has("themed")) item.optBoolean("themed") else null,
                customIcon = item.optString("icon").ifEmpty { null }
            ))
        }

        root.optJSONObject("preferences")?.let { json ->
            restorePreferences(context, preferences, json)
        }
    }

    private suspend fun categoriesToJson(launcher: CatLauncher): JSONArray {
        // System categories are recreated by the launcher itself
        val categories = launcher.database.cat
            .getAll()
            .filter { it.id > 0 }

        return JSONArray().apply {
            categories.forEach { cat ->
                put(JSONObject().apply {
                    put("id", cat.id)
                    put("name", cat.name)
                    cat.icon?.let { put("icon", it) }
                    cat.symbol?.let { put("symbol", it) }
                })
            }
        }
    }

    private suspend fun assignmentsToJson(launcher: CatLauncher): JSONArray {
        val assignments = launcher.database.appCat.getAll()

        return JSONArray().apply {
            assignments.forEach { item ->
                put(JSONObject().apply {
                    put("package", item.packageName)
                    put("activity", item.activityName)
                    put("catId", item.catId)
                })
            }
        }
    }

    private suspend fun customizationsToJson(launcher: CatLauncher): JSONArray {
        val customizations = launcher.database.appCustomization.getAll()

        return JSONArray().apply {
            customizations.forEach { item ->
                put(JSONObject().apply {
                    put("package", item.packageName)
                    put("activity", item.activityName)
                    put("hidden", item.isHidden)
                    item.customTitle?.let { put("title", it) }
                    item.themedIcon?.let { put("themed", it) }
                    item.customIcon?.let { put("icon", it) }
                })
            }
        }
    }

    private fun preferencesToJson(
        context: Context,
        preferences: LauncherPreferences
    ): JSONObject {
        val appearance = preferences.appearance.value
        val weather = preferences.weather.value

        return JSONObject().apply {
            put("fontScale", appearance.fontScale.toDouble())
            put("iconSize", appearance.iconSizeDp.toDouble())
            put("iconShape", appearance.iconShapePercent)
            put("dockLabels", appearance.dockLabels)
            put("fullDate", appearance.fullDate)
            put("snow", appearance.snowEnabled)
            put("themedIcons", appearance.themedIcons)
            put("developerMode", appearance.developerMode)
            put("dockOrder", JSONArray(preferences.dockOrder.value))
            put("catsOrder", JSONArray(preferences.catsOrder.value))

            preferences.iconPack.value?.let { put("iconPack", it) }
            put("language", AppLocale.readTag(context))

            put("weather", JSONObject().apply {
                put("provider", weather.provider.id)
                weather.latitude?.let { put("latitude", it) }
                weather.longitude?.let { put("longitude", it) }
                weather.locationName?.let { put("location", it) }
                put("automatic", weather.automatic)
                put("apiKey", weather.apiKey)
            })
        }
    }

    private fun restorePreferences(
        context: Context,
        preferences: LauncherPreferences,
        json: JSONObject
    ) {
        json.optDouble("fontScale", -1.0).takeIf { it > 0 }?.let {
            preferences.setFontScale(it.toFloat())
        }

        json.optDouble("iconSize", -1.0).takeIf { it > 0 }?.let {
            preferences.setIconSize(it.toFloat())
        }

        if(json.has("iconShape")) {
            preferences.setIconShapePercent(json.optInt("iconShape"))
        }

        if(json.has("dockLabels")) {
            preferences.setDockLabels(json.optBoolean("dockLabels"))
        }

        if(json.has("fullDate")) {
            preferences.setFullDate(json.optBoolean("fullDate"))
        }

        if(json.has("snow")) {
            preferences.setSnowEnabled(json.optBoolean("snow"))
        }

        if(json.has("themedIcons")) {
            preferences.setThemedIcons(json.optBoolean("themedIcons"))
        }

        if(json.has("developerMode")) {
            preferences.setDeveloperMode(json.optBoolean("developerMode"))
        }

        readStringList(json.optJSONArray("dockOrder"))?.let { preferences.setDockOrder(it) }
        readIntList(json.optJSONArray("catsOrder"))?.let { preferences.setCatsOrder(it) }

        preferences.setIconPack(json.optString("iconPack").ifEmpty { null })
        AppLocale.apply(context, json.optString("language", AppLocale.SYSTEM))

        json.optJSONObject("weather")?.let { weather ->
            preferences.setWeatherProvider(
                WeatherProvider.fromId(weather.optString("provider"))
            )

            val latitude = weather.optDouble("latitude", Double.NaN)
            val longitude = weather.optDouble("longitude", Double.NaN)

            if(!latitude.isNaN() && !longitude.isNaN()) {
                preferences.setWeatherLocation(
                    latitude = latitude,
                    longitude = longitude,
                    name = weather.optString("location")
                )
            } else if(weather.has("automatic")) {
                preferences.setWeatherAutomatic(weather.optBoolean("automatic"))
            }

            preferences.setWeatherApiKey(weather.optString("apiKey"))
        }
    }

    private fun readStringList(array: JSONArray?): List<String>? {
        if(array == null) {
            return null
        }

        return buildList {
            for(index in 0 until array.length()) {
                add(array.optString(index))
            }
        }
    }

    private fun readIntList(array: JSONArray?): List<Int>? {
        if(array == null) {
            return null
        }

        return buildList {
            for(index in 0 until array.length()) {
                add(array.optInt(index))
            }
        }
    }
}
