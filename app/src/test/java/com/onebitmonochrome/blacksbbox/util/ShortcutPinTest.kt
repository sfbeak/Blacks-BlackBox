package com.onebitmonochrome.blacksbbox.util

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.content.pm.ShortcutManager
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import com.onebitmonochrome.blacksbbox.bean.AppInfo
import com.onebitmonochrome.blacksbbox.view.main.ShortcutActivity
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import top.niunaijun.blackbox.BuildConfig

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], manifest = Config.NONE, application = Application::class)
class ShortcutPinTest {
    @Test
    fun pinsOneExplicitUserZeroShortcutWithoutExposingTheSourcePath() {
        assumeTrue(BuildConfig.LITESPACE)
        val context = RuntimeEnvironment.getApplication()
        val manager = context.getSystemService(ShortcutManager::class.java)!!
        shadowOf(manager).setIsRequestPinShortcutSupported(true)
        val app = AppInfo("Sample", ColorDrawable(Color.BLUE), "org.example.sample", "/private/base.apk", false)
        repeat(2) { ShortcutUtil.createShortcut(context, 0, app) }
        val shortcut = manager.pinnedShortcuts.single()
        assertEquals("Sample · LiteSpace", shortcut.shortLabel)
        val intent = shortcut.intent!!
        assertEquals(ComponentName(context, ShortcutActivity::class.java), intent.component)
        assertEquals(Intent.ACTION_MAIN, intent.action)
        assertEquals(app.packageName, intent.getStringExtra("pkg"))
        assertEquals(0, intent.getIntExtra("userId", -1))
        assertEquals(setOf("pkg", "userId"), intent.extras!!.keySet())
    }
}
