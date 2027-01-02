package com.orbitfoundry.app.screens

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.orbitfoundry.app.ui.OrbitAppRoot
import com.orbitfoundry.app.viewmodel.OrbitViewModel
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File

private const val SETTLE_MS = 1_500L
private const val SETTLE_STEPS = 5
private const val FOLDER = "build/outputs/roborazzi"

/** Pictures every screen on every device, and lists the layout problems it can measure beside them. */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class ScreenPicturesTest(
    private val device: Device
) {
    private val compose = createAndroidComposeRule<ComponentActivity>()

    private val window =
        object : ExternalResource() {
            override fun before() {
                RuntimeEnvironment.setQualifiers(device.qualifiers)
                RuntimeEnvironment.setFontScale(device.fontScale)
            }
        }

    @get:Rule
    val rules: TestRule = RuleChain.outerRule(window).around(compose)

    @Test
    fun pictureEveryScreen() {
        var shown by mutableStateOf<OrbitViewModel?>(null)
        compose.mainClock.autoAdvance = false
        compose.setContent { shown?.let { key(it) { OrbitAppRoot(viewModel = it) } } }
        val report = StringBuilder()
        for (screen in screens) {
            val viewModel = compose.runOnUiThread { viewModelOf(gameAfter(screen.code)) }
            compose.runOnUiThread { shown = viewModel }
            settle()
            compose.runOnUiThread { screen.open(viewModel) }
            settle()
            captureScreenRoboImage("$FOLDER/$device/${screen.name}.png")
            val roots = compose.onAllNodes(isRoot()).fetchSemanticsNodes()
            roots.flatMap(::layoutProblems).distinct().forEach { report.appendLine("${screen.name}: $it") }
        }
        File("$FOLDER/$device").also { it.mkdirs() }.resolve("layout-problems.txt").writeText(report.toString())
        assertTrue(screens.all { File("$FOLDER/$device/${it.name}.png").length() > 0 })
    }

    /** Lets loading, then opening animations, finish. The game never goes idle, so time is moved by hand. */
    private fun settle() {
        repeat(SETTLE_STEPS) {
            ShadowLooper.idleMainLooper()
            compose.mainClock.advanceTimeBy(SETTLE_MS / SETTLE_STEPS)
        }
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun windows(): List<Device> = devices
    }
}
