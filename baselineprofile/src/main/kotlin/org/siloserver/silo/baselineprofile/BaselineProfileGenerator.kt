package org.siloserver.silo.baselineprofile

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test

/**
 * Generates the Baseline Profile consumed by :androidApp. Run on a device or the
 * managed device declared in this module's build script:
 *
 *   ./gradlew :baselineprofile:generateBaselineProfile
 *
 * Records:
 * 1. Cold start to first frame (process init, Compose/Koin warm-up, layout).
 * 2. Logged-in Lantern Home feed: vertical row scroll + horizontal card rail flings.
 * 3. Top-level tab switches (Movies / Series / New) when bottom navigation is present.
 * 4. Title detail open + scroll + back (via optional `title_id` instrumentation arg
 *    or first clickable poster/card on Home).
 * 5. Search surface open & query input when a Search control is present.
 */
class BaselineProfileGenerator {
    @get:Rule
    val rule = BaselineProfileRule()

    @Test
    fun generate() = rule.collect(
        packageName = PACKAGE_NAME,
        maxIterations = 3,
    ) {
        pressHome()
        startActivityAndWait()
        device.waitForIdle()
        Thread.sleep(SETTLE_MS)

        // 1. Vertical scroll across Home rows + horizontal flings inside rails.
        val vertical = device.findObject(By.scrollable(true))
        if (vertical != null) {
            repeat(SCROLL_ITERATIONS) {
                vertical.fling(Direction.DOWN)
                device.waitForIdle()
                // Exercise horizontal row composition/recycling on visible LazyRows.
                device.findObjects(By.scrollable(true)).firstOrNull { rail ->
                    rail.visibleBounds.height() < device.displayHeight / 2
                }?.let { rail ->
                    rail.fling(Direction.RIGHT)
                    device.waitForIdle()
                    rail.fling(Direction.LEFT)
                    device.waitForIdle()
                }
            }
            vertical.fling(Direction.UP)
            device.waitForIdle()
        }

        // 2. Switch across Lantern top-level Phone tabs (DA/EN labels) when signed in.
        for (label in listOf("Film", "Movies", "Serier", "Series", "Nyt og kommende", "New")) {
            val tab = device.findObject(By.descContains(label))
                ?: device.findObject(By.text(label))
            if (tab != null) {
                tab.click()
                device.waitForIdle()
                Thread.sleep(TAB_SETTLE_MS)
                device.findObject(By.scrollable(true))?.fling(Direction.DOWN)
                device.waitForIdle()
                break
            }
        }
        // Return to Home tab.
        (device.findObject(By.text("Hjem")) ?: device.findObject(By.text("Home")))?.let {
            it.click()
            device.waitForIdle()
        }

        // 3. Open Search screen and type a short query to precompile search UI & state paths.
        val searchButton = device.findObject(By.descContains("Søg"))
            ?: device.findObject(By.descContains("Search"))
        if (searchButton != null) {
            searchButton.click()
            device.waitForIdle()
            device.wait(Until.findObject(By.clazz("android.widget.EditText")), WAIT_MS)?.let { field ->
                field.text = "sci-fi"
                device.waitForIdle()
                Thread.sleep(TAB_SETTLE_MS)
            }
            device.pressBack()
            device.waitForIdle()
        }

        // 4. Open a Title page (via deep link arg if provided, else first clickable card).
        val args = InstrumentationRegistry.getArguments()
        val titleId = args.getString("title_id")?.takeIf { it.isNotBlank() }
        if (titleId != null) {
            val intent = android.content.Intent(
                android.content.Intent.ACTION_VIEW,
                android.net.Uri.parse("silo://lantern/title/$titleId"),
            ).apply { setPackage(PACKAGE_NAME) }
            startActivityAndWait(intent)
        } else {
            device.findObjects(By.clickable(true)).firstOrNull { node ->
                val b = node.visibleBounds
                b.width() in 140..600 && b.height() in 180..900
            }?.click()
            device.waitForIdle()
        }
        Thread.sleep(TAB_SETTLE_MS)
        device.findObject(By.scrollable(true))?.let { detail ->
            detail.fling(Direction.DOWN)
            device.waitForIdle()
            detail.fling(Direction.UP)
            device.waitForIdle()
        }
        device.pressBack()
        device.waitForIdle()
    }

    private companion object {
        const val PACKAGE_NAME = "io.github.steffenbb.lanterntv"
        const val SCROLL_ITERATIONS = 3
        const val SETTLE_MS = 1_500L
        const val TAB_SETTLE_MS = 800L
        const val WAIT_MS = 2_000L
    }
}
