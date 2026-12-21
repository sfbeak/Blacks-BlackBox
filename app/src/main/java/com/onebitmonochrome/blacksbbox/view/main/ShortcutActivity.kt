package com.onebitmonochrome.blacksbbox.view.main

import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.onebitmonochrome.blacksbbox.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.niunaijun.blackbox.BlackBoxCore
import top.niunaijun.blackbox.BuildConfig

internal fun shortcutTarget(pkg: String?, space: Int, installed: (String, Int) -> Boolean): String? {
    if (space != 0 || pkg == null || !pkg.matches(Regex("[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)*"))) return null
    return pkg.takeIf { installed(it, space) }
}

class ShortcutActivity:AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val pkg = intent.getStringExtra("pkg")
        val userID = intent.getIntExtra("userId", if (BuildConfig.LITESPACE) -1 else 0)

        lifecycleScope.launch {
            if (BuildConfig.LITESPACE) {
                val started = try {
                    withContext(Dispatchers.IO) {
                        val core = BlackBoxCore.get()
                        val target = shortcutTarget(pkg, userID, core::isInstalled)
                        target != null && core.launchApk(target, userID)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    false
                }
                if (!started) Toast.makeText(this@ShortcutActivity,
                    R.string.shortcut_unavailable, Toast.LENGTH_LONG).show()
            } else {
                BlackBoxCore.get().launchApk(pkg,userID)
            }
            finish()
        }
    }
}
