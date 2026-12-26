package com.onebitmonochrome.blacksbbox.view.main

import android.accounts.AuthenticatorDescription
import android.app.Application
import android.os.RemoteException
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], manifest = Config.NONE, application = Application::class)
class StoreInspectionTest {
    private fun provider(type: String, pkg: String) = AuthenticatorDescription(type, pkg, 0, 0, 0, 0)

    @Test
    fun reportsOnlyPlayServicesInTheSelectedSpace() {
        val google = provider("com.google", "com.google.android.gms")
        val lookup = { space: Int -> if (space == 0) arrayOf(google) else emptyArray() }
        assertEquals("本空间的 Play 服务已登记", googleAuthenticatorStatus(0, true, lookup))
        assertEquals("本空间未登记", googleAuthenticatorStatus(1, false, lookup))
        assertEquals("本空间未登记", googleAuthenticatorStatus(0, false) {
            arrayOf(provider("other", "com.google.android.gms"))
        })
        assertEquals("提供方不符，请停止测试", googleAuthenticatorStatus(0, false) {
            arrayOf(provider("com.google", "org.example.other"))
        })
    }

    @Test
    fun unavailableRegistryIsNotReportedAsAnAbsentProvider() {
        assertEquals("无法核实", googleAuthenticatorStatus(0, false) { null })
        assertEquals("无法核实", googleAuthenticatorStatus(0, false) { throw RemoteException() })
    }

    @Test
    fun registeredProviderDoesNotImplyLoginIsAvailable() {
        val status = googleAuthenticatorStatus(0, false) {
            arrayOf(provider("com.google", "com.google.android.gms"))
        }
        assertEquals(
            "本空间的 Play 服务已登记\n无法添加 Google 账号。LiteSpace 缺少系统签名权限 ACCOUNT_MANAGER，无法在设置中开启。",
            status
        )
    }
}
