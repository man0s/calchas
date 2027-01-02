package ceid.katefidis.calchas.data

import android.content.Context
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import ceid.katefidis.calchas.BuildConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith

/** What each build may ask for. Google Play rejects the app if these permissions come back. */
@RunWith(AndroidJUnit4::class)
class PermissionsTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val requested = context.packageManager
        .getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS).requestedPermissions.orEmpty().toSet()

    @Test
    fun `only the research build reads physical activity and SMS`() {
        val research = BuildConfig.FLAVOR == "research"
        assertEquals(research, "android.permission.ACTIVITY_RECOGNITION" in requested)
        assertEquals(research, "android.permission.READ_SMS" in requested)
    }

    @Test
    fun `no build has internet access`() = assertFalse("android.permission.INTERNET" in requested)
}
