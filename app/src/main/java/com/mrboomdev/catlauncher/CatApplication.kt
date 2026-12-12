package com.mrboomdev.catlauncher

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import com.mrboomdev.catlauncher.data.LauncherPreferences
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch

@OptIn(DelicateCoroutinesApi::class)
class CatApplication: Application() {
    val catLauncher by lazy {
        CatLauncher(this)
    }

    val preferences by lazy {
        LauncherPreferences(this)
    }

    private val packageReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val packageName = intent.data?.schemeSpecificPart ?: return

            if(packageName == context.packageName) {
                return
            }

            if(intent.action == Intent.ACTION_PACKAGE_REMOVED &&
                !intent.getBooleanExtra(Intent.EXTRA_REPLACING, false)
            ) {
                // A real uninstall, not an update: drop stale customizations
                catLauncher.onPackageRemoved(packageName)
            }

            catLauncher.requestRefresh()
        }
    }

    override fun onCreate() {
        super.onCreate()

        registerPackageReceiver()

        GlobalScope.launch(Dispatchers.IO) {
            catLauncher.init()
        }
    }

    private fun registerPackageReceiver() {
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addDataScheme("package")
        }

        // Runtime registration is required: package broadcasts are implicit
        // and won't reach a manifest receiver on modern Android.
        ContextCompat.registerReceiver(
            this,
            packageReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
    }
}
