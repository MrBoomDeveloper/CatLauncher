package com.mrboomdev.catlauncher.data.entity

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.ResolveInfo
import android.os.Build
import android.widget.Toast
import androidx.compose.ui.graphics.painter.Painter
import com.mrboomdev.catlauncher.R
import com.mrboomdev.catlauncher.ui.components.AppIconPainter

data class App(
    val packageName: String,
    val activityName: String,
    val version: String = "Unknown",
    val title: String,
    val ogTitle: String = title,
    val icon: Painter,
    val cats: List<Int>,
    /** False for preinstalled apps that the user cannot uninstall. */
    val isUninstallable: Boolean = true,
    /**
     * Whether this app uses a themed icon. Null means it is decided by the
     * app itself: themed when it declares a monochrome layer.
     */
    val themedIcon: Boolean? = null
) {
    /** Stable identifier of the launcher activity. */
    val key: String
        get() = "$packageName/$activityName"
}

fun ResolveInfo.toApp(
    context: Context
): App {
    val packageInfo = context.packageManager.getPackageInfo(
        activityInfo.applicationInfo.packageName, 
        0
    )

    val appFlags = packageInfo.applicationInfo?.flags ?: 0
    val isSystemApp = appFlags and ApplicationInfo.FLAG_SYSTEM != 0
    val isUpdatedSystemApp = appFlags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP != 0
    
    return App(
        packageName = activityInfo.applicationInfo.packageName,
        activityName = activityInfo.name,
        title = loadLabel(context.packageManager).toString(),
        icon = AppIconPainter(loadIcon(context.packageManager)),

        version = buildString {
            append(packageInfo.versionName)
            append(" (")

            if(Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                append(packageInfo.longVersionCode)
            } else {
                @Suppress("DEPRECATION")
                append(packageInfo.versionCode)
            }

            append(")")
        },

        isUninstallable = !isSystemApp || isUpdatedSystemApp,

        cats = if(Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            packageInfo.applicationInfo!!.category.let { category ->
                when(category) {
                    ApplicationInfo.CATEGORY_GAME -> DBCat.SYSTEM_GAMES
                    ApplicationInfo.CATEGORY_MAPS -> DBCat.SYSTEM_MAPS
                    ApplicationInfo.CATEGORY_NEWS -> DBCat.SYSTEM_NEWS
                    ApplicationInfo.CATEGORY_AUDIO -> DBCat.SYSTEM_AUDIO
                    ApplicationInfo.CATEGORY_ACCESSIBILITY -> DBCat.SYSTEM_ACCESSIBILITY
                    ApplicationInfo.CATEGORY_IMAGE -> DBCat.SYSTEM_IMAGES
                    ApplicationInfo.CATEGORY_PRODUCTIVITY -> DBCat.SYSTEM_PRODUCTIVITY
                    ApplicationInfo.CATEGORY_SOCIAL -> DBCat.SYSTEM_SOCIAL
                    ApplicationInfo.CATEGORY_VIDEO -> DBCat.SYSTEM_VIDEOS
                    else -> null
                }?.also {
                    return@let listOf(it)
                }

                emptyList()
            }
        } else emptyList()
    )
}

val App.intent: Intent
    get() = Intent(Intent.ACTION_MAIN).apply {
        component = ComponentName(packageName, activityName)
        flags = (Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        addCategory(Intent.CATEGORY_LAUNCHER)
    }

/**
 * Opens the app, showing a message instead of crashing when it was removed
 * or disabled after the app list was loaded.
 */
fun App.start(context: Context) {
    try {
        context.startActivity(intent)
    } catch(e: Exception) {
        Toast.makeText(
            context,
            context.getString(R.string.couldnt_open, title),
            Toast.LENGTH_SHORT
        ).show()
    }
}