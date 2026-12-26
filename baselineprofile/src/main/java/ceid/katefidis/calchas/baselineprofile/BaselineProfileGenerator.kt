package ceid.katefidis.calchas.baselineprofile

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Records the code used at startup and while browsing, so it is compiled ahead of time on install. */
@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {
    @get:Rule
    val rule = BaselineProfileRule()

    /** Startup, onboarding and browsing every tab. */
    @Test
    fun generate() = rule.collect(packageName = targetAppId, includeInStartupProfile = true) {
        grantPermissions()
        pressHome()
        startActivityAndWait()
        passOnboarding()
        browseTabs()
    }
}
