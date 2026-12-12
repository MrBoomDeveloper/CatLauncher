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
import com.mrboomdev.catlauncher.data.LauncherPreferences
import com.mrboomdev.catlauncher.data.db.CatLauncherDatabase
import com.mrboomdev.catlauncher.data.entity.App
import com.mrboomdev.catlauncher.data.entity.DBAppCat
import com.mrboomdev.catlauncher.data.entity.DBAppCustomization
import com.mrboomdev.catlauncher.data.entity.DBCat
import com.mrboomdev.catlauncher.data.entity.toApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@OptIn(DelicateCoroutinesApi::class)
class CatLauncher(private val context: Context) {
    companion object {
        private const val TAG = "CatLauncher"

        /** Categories that exist in every installation and cannot be removed. */
        private val DEFAULT_CATS = listOf(
            DBCat.SYSTEM_ACCESSIBILITY to "Accessibility",
            DBCat.SYSTEM_AUDIO to "Audio",
            DBCat.SYSTEM_GAMES to "Games",
            DBCat.SYSTEM_IMAGES to "Images",
            DBCat.SYSTEM_MAPS to "Maps",
            DBCat.SYSTEM_NEWS to "News",
            DBCat.SYSTEM_PRODUCTIVITY to "Productivity",
            DBCat.SYSTEM_SOCIAL to "Social",
            DBCat.SYSTEM_VIDEOS to "Videos",
            DBCat.DOCK to "Dock"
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
        })

        addCallback(object : RoomDatabase.Callback() {
            override suspend fun onOpen(connection: SQLiteConnection) {
                // Also covers databases created before a system category existed.
                DEFAULT_CATS.forEach { (id, name) ->
                    connection.execSQL(
                        "INSERT OR IGNORE INTO cat(id, name) VALUES($id, '$name')"
                    )
                }
            }
        })
    }.build()

    private val preferences = (context.applicationContext as? CatApplication)?.preferences
        ?: LauncherPreferences(context.applicationContext)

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
        database.appCat.observeAll()
    ) { installed, customizations, assignments ->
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

            app.copy(
                title = custom?.customTitle ?: app.title,
                ogTitle = app.title,
                themedIcon = custom?.themedIcon,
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
            result.add(DBCat(DBCat.UNCATEGORIZED, "Uncategorized") to uncategorized)
        }

        result
    }.stateIn(
        scope = GlobalScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList()
    )

    suspend fun init() {
        refreshMutex.withLock {
            loadApps()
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
            themedIcon = existing?.themedIcon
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
            themedIcon = existing?.themedIcon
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
            themedIcon = themedIcon
        ))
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
