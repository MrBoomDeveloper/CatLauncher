package com.mrboomdev.catlauncher

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.retain.retain
import androidx.compose.ui.platform.LocalContext
import androidx.room3.Room
import androidx.room3.RoomDatabase
import androidx.room3.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL
import com.mrboomdev.catlauncher.R
import com.mrboomdev.catlauncher.data.LauncherPreferences
import com.mrboomdev.catlauncher.data.IconPackRepository
import com.mrboomdev.catlauncher.data.db.CatLauncherDatabase
import com.mrboomdev.catlauncher.data.entity.App
import com.mrboomdev.catlauncher.data.entity.DBAppCat
import com.mrboomdev.catlauncher.data.entity.DBAppCustomization
import com.mrboomdev.catlauncher.data.entity.DBCat
import com.mrboomdev.catlauncher.data.entity.toApp
import com.mrboomdev.catlauncher.ui.components.AppIconPainter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import com.mrboomdev.catlauncher.data.AppLocale
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@OptIn(DelicateCoroutinesApi::class)
class CatLauncher(private val context: Context) {
    companion object {
        private const val TAG = "CatLauncher"
    }

    /**
     * Categories that exist in every installation and cannot be removed.
     * Their names are localized for the language picked for the launcher.
     */
    private fun defaultCats(): List<Pair<Int, String>> {
        val localized = AppLocale.wrap(context)

        return listOf(
            DBCat.SYSTEM_ACCESSIBILITY to localized.getString(R.string.category_accessibility),
            DBCat.SYSTEM_AUDIO to localized.getString(R.string.category_audio),
            DBCat.SYSTEM_GAMES to localized.getString(R.string.category_games),
            DBCat.SYSTEM_IMAGES to localized.getString(R.string.category_images),
            DBCat.SYSTEM_MAPS to localized.getString(R.string.category_maps),
            DBCat.SYSTEM_NEWS to localized.getString(R.string.category_news),
            DBCat.SYSTEM_PRODUCTIVITY to localized.getString(R.string.category_productivity),
            DBCat.SYSTEM_SOCIAL to localized.getString(R.string.category_social),
            DBCat.SYSTEM_VIDEOS to localized.getString(R.string.category_videos),
            DBCat.DOCK to localized.getString(R.string.category_dock)
        )
    }

    val database = Room.databaseBuilder(
        context = context,
        klass = CatLauncherDatabase::class.java,
        name = "settings"
    ).apply {
        addMigrations(Migration(1, 2) { connection ->
            connection.execSQL("""
                CREATE TABLE IF NOT EXISTS `app_cat` (
                    `package_name` TEXT NOT NULL,
                    `activity_name` TEXT NOT NULL,
                    `cat_id` INTEGER NOT NULL,
                    PRIMARY KEY(`package_name`, `activity_name`, `cat_id`)
                )
            """)
        }, Migration(2, 3) { connection ->
            // Category icons can now be a Material Symbols codepoint
            connection.execSQL("ALTER TABLE `cat` ADD COLUMN `symbol` INTEGER")
        }, Migration(3, 4) { connection ->
            // Per-app opt-in for themed icons
            connection.execSQL("ALTER TABLE `app_customization` ADD COLUMN `themed_icon` INTEGER")
        }, Migration(4, 5) { connection ->
            // Icon picked from an icon pack for a single app
            connection.execSQL("ALTER TABLE `app_customization` ADD COLUMN `custom_icon` TEXT")
        })

        addCallback(object : RoomDatabase.Callback() {
            override suspend fun onOpen(connection: SQLiteConnection) {
                // Also covers databases created before a system category existed.
                defaultCats().forEach { (id, name) ->
                    connection.execSQL(
                        "INSERT OR IGNORE INTO cat(id, name) VALUES($id, '${name.replace("'", "''")}')"
                    )
                }
            }
        })
    }.build()

    private val preferences = (context.applicationContext as? CatApplication)?.preferences
        ?: LauncherPreferences(context.applicationContext)

    val iconPacks = IconPackRepository(context)

    private val refreshScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val refreshMutex = Mutex()
    private var refreshJob: Job? = null

    private val _isLoading = MutableStateFlow(true)
    val isLoading = _isLoading.asStateFlow()

    private val _installedApps = MutableStateFlow(emptyList<App>())
    val installedApps = _installedApps.asStateFlow()

    val cats = database.cat.observeAll()
        .stateIn(GlobalScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val assignments = database.appCat.observeAll()
        .stateIn(GlobalScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val customApps = combine(
        _installedApps,
        database.appCustomization.observeAll(),
        database.appCat.observeAll(),
        preferences.iconPack
    ) { installed, customizations, assignments, iconPack ->
        val customMap = customizations.associateBy { it.packageName to it.activityName }
        val assignedMap = assignments.groupBy(
            keySelector = { it.packageName to it.activityName },
            valueTransform = { it.catId }
        )

        installed.asSequence().mapNotNull { app ->
            if(app.packageName == context.packageName) {
                // Hide own launcher shortcut
                return@mapNotNull null
            }

            val key = app.packageName to app.activityName
            val custom = customMap[key]

            if(custom?.isHidden == true) {
                return@mapNotNull null
            }

            // An icon picked for this app wins over the global icon pack
            val packedIcon = iconPacks.iconFor(app, custom?.customIcon, iconPack)
                ?.let { drawable -> AppIconPainter(drawable) }

            app.copy(
                title = custom?.customTitle ?: app.title,
                ogTitle = app.title,
                themedIcon = custom?.themedIcon,
                icon = packedIcon ?: app.icon,
                // Fall back to the category declared by the app itself
                cats = assignedMap[key] ?: app.cats
            )
        }.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title }).toList()
    }.stateIn(
        scope = GlobalScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList()
    )

    /**
     * Apps that were put into the dock category, ordered the way the user
     * arranged them by dragging. Apps that have no stored position yet keep
     * the alphabetical order of the drawer.
     */
    val dockApps = combine(customApps, preferences.dockOrder) { apps, order ->
        val positions = order.withIndex().associate { (index, key) -> key to index }

        apps.filter { DBCat.DOCK in it.cats }
            .sortedWith { first, second ->
                val firstPosition = positions[first.key]
                val secondPosition = positions[second.key]

                when {
                    firstPosition != null && secondPosition != null -> firstPosition.compareTo(secondPosition)
                    firstPosition != null -> -1
                    secondPosition != null -> 1
                    else -> 0
                }
            }
    }.stateIn(
        scope = GlobalScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList()
    )

    val hiddenApps = combine(
        _installedApps,
        database.appCustomization.observeAll()
    ) { installed, customizations ->
        val customMap = customizations.associateBy { it.packageName to it.activityName }

        installed.asSequence().mapNotNull { app ->
            val custom = customMap[app.packageName to app.activityName]

            if(custom?.isHidden != true) {
                return@mapNotNull null
            }

            app.copy(
                title = custom.customTitle ?: app.title,
                ogTitle = app.title
            )
        }.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title }).toList()
    }.stateIn(
        scope = GlobalScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList()
    )

    /**
     * Categories ordered the way the user arranged them in the settings.
     * Categories that have no stored position yet keep the database order.
     */
    val orderedCats = combine(cats, preferences.catsOrder) { currentCats, order ->
        if(order.isEmpty()) {
            return@combine currentCats
        }

        val positions = order.withIndex().associate { (index, id) -> id to index }

        currentCats.sortedWith { first, second ->
            val firstPosition = positions[first.id]
            val secondPosition = positions[second.id]

            when {
                firstPosition != null && secondPosition != null -> firstPosition.compareTo(secondPosition)
                firstPosition != null -> -1
                secondPosition != null -> 1
                else -> 0
            }
        }
    }.stateIn(
        scope = GlobalScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList()
    )

    /**
     * Categories in the order they should appear in the app drawer together
     * with their apps. System categories disappear when empty, custom ones
     * stay visible so that they can be filled in.
     */
    val catsWithApps = combine(
        orderedCats,
        customApps
    ) { currentCats, currentApps ->
        val knownIds = currentCats.mapTo(HashSet()) { it.id }
        val appsByCat = HashMap<Int, MutableList<App>>(currentCats.size)
        val uncategorized = mutableListOf<App>()

        for(app in currentApps) {
            val matchingCats = app.cats.distinct().filter { it in knownIds }

            if(matchingCats.isEmpty()) {
                uncategorized.add(app)
                continue
            }

            for(catId in matchingCats) {
                appsByCat.getOrPut(catId) { mutableListOf() }.add(app)
            }
        }

        val result = currentCats.mapNotNull { cat ->
            if(cat.id == DBCat.DOCK) {
                // The dock lives on the home screen, not in the drawer
                return@mapNotNull null
            }

            val apps = appsByCat[cat.id]

            if(apps.isNullOrEmpty() && cat.id <= 0) {
                // Don't show empty system categories
                return@mapNotNull null
            }

            cat to (apps ?: emptyList())
        }.toMutableList()

        if(uncategorized.isNotEmpty()) {
            result.add(
                DBCat(
                    DBCat.UNCATEGORIZED,
                    AppLocale.wrap(context).getString(R.string.uncategorized)
                ) to uncategorized
            )
        }

        result
    }.stateIn(
        scope = GlobalScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList()
    )

    suspend fun init() {
        localizeSystemCats()

        refreshMutex.withLock {
            loadApps()
        }
    }

    /**
     * Keeps the names of the built-in categories in the launcher language.
     * Runs at startup and after a language change; system categories cannot be
     * renamed by the user, so their stored name is always safe to refresh.
     */
    suspend fun localizeSystemCats() {
        val stored = database.cat.getAll().associateBy { it.id }

        for((id, name) in defaultCats()) {
            val cat = stored[id] ?: continue

            if(cat.name != name) {
                database.cat.insert(cat.copy(name = name))
            }
        }
    }

    /**
     * Reloads installed apps after a package change. Package broadcasts
     * usually arrive in bursts, so they are debounced.
     */
    fun requestRefresh() {
        refreshJob?.cancel()

        refreshJob = refreshScope.launch {
            delay(300)

            refreshMutex.withLock {
                loadApps()
            }
        }
    }

    /**
     * Drops stored customizations of a package that is no longer installed,
     * so a reinstall starts with a clean state.
     */
    fun onPackageRemoved(packageName: String) {
        refreshScope.launch {
            try {
                database.appCustomization.deleteForPackage(packageName)
                database.appCat.deleteForPackage(packageName)
            } catch(t: Throwable) {
                Log.e(TAG, "Failed to clean up data of $packageName", t)
            }
        }
    }

    private suspend fun loadApps() {
        try {
            val apps = context.packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
            }, PackageManager.MATCH_ALL).map { resolveInfo ->
                resolveInfo.toApp(context = context)
            }

            _installedApps.emit(apps)
        } catch(t: Throwable) {
            Log.e(TAG, "Failed to load installed apps", t)
            _installedApps.emit(emptyList())
        } finally {
            _isLoading.emit(false)
        }
    }

    /**
     * Persists the customizable state of an app.
     *
     * @param categoryIds null to keep the current category assignment.
     * @param hidden null to keep the current visibility.
     */
    suspend fun saveAppCustomization(
        app: App,
        customTitle: String?,
        categoryIds: List<Int>? = null,
        hidden: Boolean? = null
    ) {
        val existing = database.appCustomization.get(app.packageName, app.activityName)

        database.appCustomization.insert(DBAppCustomization(
            packageName = app.packageName,
            activityName = app.activityName,
            isHidden = hidden ?: existing?.isHidden ?: false,
            customTitle = customTitle,
            themedIcon = existing?.themedIcon,
            customIcon = existing?.customIcon
        ))

        if(categoryIds != null) {
            database.appCat.deleteForApp(app.packageName, app.activityName)

            val ids = categoryIds.distinct().ifEmpty {
                // Explicitly uncategorized instead of falling back to the manifest category
                listOf(DBCat.UNCATEGORIZED)
            }

            database.appCat.insertAll(ids.map { catId ->
                DBAppCat(
                    packageName = app.packageName,
                    activityName = app.activityName,
                    catId = catId
                )
            })
        }
    }

    suspend fun setAppHidden(app: App, hidden: Boolean) {
        val existing = database.appCustomization.get(app.packageName, app.activityName)

        database.appCustomization.insert(DBAppCustomization(
            packageName = app.packageName,
            activityName = app.activityName,
            isHidden = hidden,
            customTitle = existing?.customTitle,
            themedIcon = existing?.themedIcon,
            customIcon = existing?.customIcon
        ))
    }

    /**
     * Pins an app to the dock. The dock is the only place the app is listed
     * afterwards, so it leaves every drawer category it was in.
     */
    suspend fun moveAppToDock(app: App) {
        if(DBCat.DOCK in app.cats && app.cats.size == 1) {
            return
        }

        val ids = listOf(DBCat.DOCK)

        database.appCat.deleteForApp(app.packageName, app.activityName)
        database.appCat.insertAll(ids.map { catId ->
            DBAppCat(
                packageName = app.packageName,
                activityName = app.activityName,
                catId = catId
            )
        })
    }

    /**
     * Unpins an app from the dock, the reverse of [moveAppToDock]. The app ends
     * up in the unorganized part of the drawer.
     */
    suspend fun moveAppToUnorganized(app: App) {
        if(DBCat.DOCK !in app.cats) {
            return
        }

        database.appCat.deleteForApp(app.packageName, app.activityName)
        database.appCat.insertAll(listOf(DBAppCat(
            packageName = app.packageName,
            activityName = app.activityName,
            catId = DBCat.UNCATEGORIZED
        )))
    }

    /**
     * Removes every app from a category, moving them to [DBCat.UNCATEGORIZED].
     * Used by the "Ungroup" action of system categories, which cannot be
     * renamed or deleted but can be emptied.
     */
    suspend fun ungroupCat(cat: DBCat) {
        val affected = customApps.value.filter { app -> cat.id in app.cats }

        for(app in affected) {
            val remaining = app.cats.filter { it != cat.id }

            database.appCat.deleteForApp(app.packageName, app.activityName)
            database.appCat.insertAll(
                (remaining.ifEmpty { listOf(DBCat.UNCATEGORIZED) }).distinct().map { catId ->
                    DBAppCat(
                        packageName = app.packageName,
                        activityName = app.activityName,
                        catId = catId
                    )
                }
            )
        }
    }

    /** Sets the icon picked from an icon pack, null to use the app icon again. */
    suspend fun setAppCustomIcon(app: App, spec: String?) {
        val existing = database.appCustomization.get(app.packageName, app.activityName)

        if(existing == null && spec == null) {
            return
        }

        database.appCustomization.insert(DBAppCustomization(
            packageName = app.packageName,
            activityName = app.activityName,
            isHidden = existing?.isHidden ?: false,
            customTitle = existing?.customTitle,
            themedIcon = existing?.themedIcon,
            customIcon = spec
        ))
    }

    /**
     * Sets the per-app themed icon preference.
     *
     * @param themedIcon null to follow the app itself (themed when it
     * declares a monochrome layer), true or false to force the choice.
     */
    suspend fun setAppThemedIcon(app: App, themedIcon: Boolean?) {
        val existing = database.appCustomization.get(app.packageName, app.activityName)

        if(existing == null && themedIcon == null) {
            return
        }

        database.appCustomization.insert(DBAppCustomization(
            packageName = app.packageName,
            activityName = app.activityName,
            isHidden = existing?.isHidden ?: false,
            customTitle = existing?.customTitle,
            themedIcon = themedIcon,
            customIcon = existing?.customIcon
        ))
    }

    /** Recreates the fixed system categories, e.g. after a backup restore. */
    suspend fun restoreDefaultCats() {
        for((id, name) in defaultCats()) {
            database.cat.insert(DBCat(id = id, name = name))
        }
    }

    suspend fun createCat(name: String): Int {
        return database.cat.insert(DBCat(
            id = 0,
            name = name.trim()
        )).toInt()
    }

    suspend fun renameCat(cat: DBCat, name: String) {
        if(cat.id <= 0) {
            // System categories cannot be modified
            return
        }

        database.cat.insert(cat.copy(name = name.trim()))
    }

    /**
     * Sets the icon of a custom category.
     *
     * @param symbol Codepoint of a bundled Material Symbols icon, null to
     * fall back to the default icon.
     */
    suspend fun setCatIcon(cat: DBCat, symbol: Int?) {
        if(cat.id <= 0) {
            // System categories cannot be modified
            return
        }

        database.cat.insert(cat.copy(icon = null, symbol = symbol))
    }

    suspend fun deleteCat(cat: DBCat) {
        if(cat.id <= 0) {
            // System categories cannot be deleted
            return
        }

        val affected = database.appCat.getAll()
            .filter { it.catId == cat.id }
            .map { it.packageName to it.activityName }
            .distinct()

        database.appCat.deleteForCat(cat.id)
        database.cat.delete(cat)

        val stillAssigned = database.appCat.getAll()
            .mapTo(HashSet()) { it.packageName to it.activityName }

        // Apps that were only in the deleted category must not silently jump
        // into the category declared by their manifest.
        affected.asSequence()
            .filter { it !in stillAssigned }
            .forEach { (packageName, activityName) ->
                database.appCat.insertAll(listOf(DBAppCat(
                    packageName = packageName,
                    activityName = activityName,
                    catId = DBCat.UNCATEGORIZED
                )))
            }
    }
}

@Composable
fun currentCatLauncher(): CatLauncher {
    val app = LocalContext.current.applicationContext
    val coroutineScope = rememberCoroutineScope()

    return if(app is CatApplication) {
        app.catLauncher
    } else retain {
        CatLauncher(app).apply {
            coroutineScope.launch(Dispatchers.IO) {
                init()
            }
        }
    }
}
