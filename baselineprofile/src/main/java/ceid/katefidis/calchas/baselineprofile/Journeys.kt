package ceid.katefidis.calchas.baselineprofile

import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.Until

/** The application id under test, passed by the Gradle build (it differs per flavor). */
val targetAppId: String
    get() = InstrumentationRegistry.getArguments().getString("targetAppId")?.takeIf { it.isNotEmpty() }
        ?: error("targetAppId instrumentation argument missing")

/** Grants what onboarding would ask for, so the journeys reach the main screen without dialogs. */
fun MacrobenchmarkScope.grantPermissions() {
    listOf("READ_CONTACTS", "READ_CALL_LOG", "CALL_PHONE", "POST_NOTIFICATIONS").forEach {
        device.executeShellCommand("pm grant $packageName android.permission.$it")
    }
}

/** Walks through onboarding (declining the Phone role) if it is shown. */
fun MacrobenchmarkScope.passOnboarding() {
    repeat(4) {
        if (device.wait(Until.hasObject(By.res("for_you_list")), 2_000)) return
        val button = device.findObject(By.res("onboarding_secondary")) ?: device.findObject(By.res("onboarding_primary"))
        button?.click()
        device.waitForIdle()
    }
}

/** The common path: suggestions, scrolling, each tab. */
fun MacrobenchmarkScope.browseTabs() {
    device.wait(Until.hasObject(By.res("for_you_list")), 5_000)
    device.findObject(By.res("for_you_list"))?.let { list ->
        list.setGestureMargin(device.displayWidth / 5)
        list.fling(Direction.DOWN)
        list.fling(Direction.UP)
    }
    listOf("tab_recents", "tab_contacts", "tab_keypad", "tab_for_you").forEach { tag ->
        device.findObject(By.res(tag))?.click()
        device.waitForIdle()
    }
}
