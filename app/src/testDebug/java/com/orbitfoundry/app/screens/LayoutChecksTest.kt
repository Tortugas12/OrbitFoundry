package com.orbitfoundry.app.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The checks must be able to fail, so they are tried on a screen that is broken on purpose. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class LayoutChecksTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun aCutTextAndATinyButtonAreReported() {
        compose.setContent {
            val usual = LocalViewConfiguration.current
            val noExtraRoom =
                object : ViewConfiguration by usual {
                    override val minimumTouchTargetSize = DpSize.Zero
                }
            androidx.compose.runtime.CompositionLocalProvider(LocalViewConfiguration provides noExtraRoom) {
                Column {
                    Text(
                        "A very long name that cannot fit",
                        Modifier.width(40.dp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Box(Modifier.size(20.dp).clickable {})
                    Text("Unbreakable", Modifier.width(30.dp))
                }
            }
        }
        val problems = layoutProblems(compose.onRoot().fetchSemanticsNode())
        assertTrue(problems.toString(), problems.any { it.startsWith("text is cut off") })
        assertTrue(problems.toString(), problems.any { it.startsWith("small tap target") })
        assertTrue(problems.toString(), problems.any { it.startsWith("a word is split") })
    }
}
