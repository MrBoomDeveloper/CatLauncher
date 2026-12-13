package com.mrboomdev.catlauncher.data

import android.content.Context
import android.content.Intent
import android.content.res.Resources
import android.graphics.drawable.Drawable
import com.mrboomdev.catlauncher.data.entity.App

/**
 * An installed icon pack, as described by its `appfilter.xml`.
 *
 * Icon packs are shipped as ordinary apps whose resources hold thousands of
 * drawables plus an `appfilter.xml` that maps launcher activities to them.
 */
data class IconPack(
    val packageName: String,
    val label: String,
    /** Launcher activity (`package/activity`) to drawable name. */
    val components: Map<String, String>,
    /** Every drawable name the pack offers, for the icon catalog. */
    val icons: List<String>
) {
    /** Drawable of an app that has no exact activity match in the pack. */
    private val byPackage: Map<String, String> = components.entries
        .groupBy { (key, _) -> key.substringBefore('/') }
        .mapValues { (_, entries) -> entries.first().value }

    private val iconSet: Set<String> = icons.toSet()

    fun drawableFor(packageName: String, activityName: String): String? {
        return components["$packageName/$activityName"]
            ?: byPackage[packageName]
            ?: packageName.takeIf { it in iconSet }
    }
}

/** One selectable icon of one pack. */
data class IconCatalogEntry(
    /** Stable reference stored for a customized app: `package/drawable`. */
    val spec: String,
    val name: String,
    val packPackage: String,
    val packLabel: String
)

/**
 * Discovers installed icon packs, maps apps to their icons and resolves
 * individual drawables.
 *
 * Parsing and drawable loading are cached, since the app drawer asks for the
 * same pack on every recomposition of the app list.
 */
class IconPackRepository(private val context: Context) {
    private val packCache = LinkedHashMap<String, IconPack?>()
    private val resourcesCache = HashMap<String, Resources>()
    private val drawableCache = HashMap<String, Drawable?>()
    private var catalogCache: List<IconCatalogEntry>? = null
    private var discovered: List<IconPack>? = null

    /** Actions that icon packs use to announce themselves. */
    private val themeActions = listOf(
        "org.adw.launcher.THEMES",
        "com.gau.go.launcherex.theme",
        "com.novalauncher.THEME",
        "com.anddoes.launcher.THEME",
        "ch.deletescape.lawnchair.ICONPACK"
    )

    /** Packages of all installed icon packs. */
    @Synchronized
    fun packPackages(): List<String> {
        val packages = LinkedHashSet<String>()

        for(action in themeActions) {
            val intent = Intent(action)

            runCatching {
                context.packageManager.queryIntentActivities(intent, 0)
            }.getOrNull()?.forEach { info ->
                val packageName = info.activityInfo?.packageName ?: return@forEach

                if(packageName != context.packageName) {
                    packages.add(packageName)
                }
            }
        }

        return packages.toList()
    }

    @Synchronized
    fun packs(): List<IconPack> {
        discovered?.let { return it }

        val result = packPackages().mapNotNull { getPack(it) }
            .sortedBy { it.label.lowercase() }

        discovered = result
        return result
    }

    @Synchronized
    fun getPack(packageName: String): IconPack? {
        if(packCache.containsKey(packageName)) {
            return packCache[packageName]
        }

        val pack = readPack(packageName)
        packCache[packageName] = pack

        return pack
    }

    /** Every icon of every installed pack, sorted by pack then name. */
    @Synchronized
    fun catalog(): List<IconCatalogEntry> {
        catalogCache?.let { return it }

        val result = packs().flatMap { pack ->
            pack.icons.map { name ->
                IconCatalogEntry(
                    spec = "${pack.packageName}/$name",
                    name = name,
                    packPackage = pack.packageName,
                    packLabel = pack.label
                )
            }
        }

        catalogCache = result
        return result
    }

    fun search(query: String): List<IconCatalogEntry> {
        return search(catalog(), query)
    }

    fun search(entries: List<IconCatalogEntry>, query: String): List<IconCatalogEntry> {
        val tokens = query.lowercase()
            .trim()
            .split(' ')
            .filter { it.isNotEmpty() }

        if(tokens.isEmpty()) {
            return entries
        }

        return entries.filter { entry ->
            tokens.all { token -> entry.name.contains(token, ignoreCase = true) }
        }
    }

    /**
     * Drawable of a customized app: its own pick first, then the icon pack
     * selected globally. Null when neither applies.
     */
    fun iconFor(app: App, customIcon: String?, globalPack: String?): Drawable? {
        customIcon?.let { spec -> loadDrawable(spec)?.let { return it } }

        val pack = globalPack?.let { getPack(it) } ?: return null

        val drawableName = pack.drawableFor(app.packageName, app.activityName)

        return drawableName?.let { loadDrawable("${pack.packageName}/$it") }
    }

    /** Loads `package/drawable`, caching both hits and misses. */
    @Synchronized
    fun loadDrawable(spec: String): Drawable? {
        if(drawableCache.containsKey(spec)) {
            return drawableCache[spec]
        }

        val packageName = spec.substringBefore('/')
        val drawableName = spec.substringAfter('/', "")

        val resources = resourcesOf(packageName)

        val drawable = if(resources == null || drawableName.isEmpty()) {
            null
        } else runCatching {
            val id = resources.getIdentifier(drawableName, "drawable", packageName)

            if(id == 0) null else resources.getDrawable(id, null)
        }.getOrNull()

        drawableCache[spec] = drawable
        return drawable
    }

    @Synchronized
    private fun resourcesOf(packageName: String): Resources? {
        resourcesCache[packageName]?.let { return it }

        return runCatching {
            context.packageManager.getResourcesForApplication(packageName)
        }.getOrNull()?.also { resourcesCache[packageName] = it }
    }

    private fun readPack(packageName: String): IconPack? {
        val resources = resourcesOf(packageName) ?: return null

        val label = runCatching {
            val info = context.packageManager.getApplicationInfo(packageName, 0)
            context.packageManager.getApplicationLabel(info).toString()
        }.getOrDefault(packageName)

        val components = LinkedHashMap<String, String>()
        val icons = LinkedHashSet<String>()

        for(asset in listOf("appfilter.xml", "drawable.xml")) {
            val text = runCatching {
                resources.assets.open(asset).bufferedReader().use { it.readText() }
            }.getOrNull() ?: continue

            parseItems(text) { component, drawable ->
                icons.add(drawable)

                if(component != null) {
                    componentKey(component)?.let { key -> components[key] = drawable }
                }
            }
        }

        if(icons.isEmpty()) {
            return null
        }

        return IconPack(
            packageName = packageName,
            label = label,
            components = components,
            icons = icons.toList()
        )
    }

    /**
     * Reads `<item component="ComponentInfo{pkg/activity}" drawable="name"/>`
     * and `<item drawable="name"/>` entries. Attribute order differs between
     * packs, so both are extracted by name instead of position.
     */
    private fun parseItems(
        text: String,
        onItem: (component: String?, drawable: String) -> Unit
    ) {
        val withoutComments = text.replace(COMMENT_REGEX, "")
        val itemRegex = Regex("<item\\b[^>]*>", RegexOption.IGNORE_CASE)
        val attributeRegex = Regex("([\\w:]+)\\s*=\\s*\"([^\"]*)\"")

        for(item in itemRegex.findAll(withoutComments)) {
            var component: String? = null
            var drawable: String? = null

            for(attribute in attributeRegex.findAll(item.value)) {
                when(attribute.groupValues[1].lowercase()) {
                    "component" -> component = attribute.groupValues[2]
                    "drawable" -> drawable = attribute.groupValues[2]
                }
            }

            val name = drawable?.trim().orEmpty()

            if(name.isNotEmpty()) {
                onItem(component, name)
            }
        }
    }

    /** Turns `ComponentInfo{pkg/.Main}` into `pkg/pkg.Main`. */
    private fun componentKey(raw: String): String? {
        val inner = raw.substringAfter('{', "").substringBefore('}', "")
        val packageName = inner.substringBefore('/', "")
        var activity = inner.substringAfter('/', "")

        if(packageName.isEmpty() || activity.isEmpty()) {
            return null
        }

        if(activity.startsWith(".")) {
            activity = packageName + activity
        }

        return "$packageName/$activity"
    }

    private companion object {
        val COMMENT_REGEX = Regex("<!--.*?-->", setOf(RegexOption.DOT_MATCHES_ALL))
    }
}
