package com.doghiplayer.ui.browse

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import com.doghiplayer.ui.icons.DoghiIcons
import com.doghiplayer.ui.theme.DoghiMaterialTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** The phone Series page's "Download season" button wears its words, and a long one wraps inside the screen. */
class SecondaryRoundCaptionTest {
    @get:Rule
    val compose = createComposeRule()

    private fun show(caption: String, dark: Boolean = true) {
        compose.setContent {
            DoghiMaterialTheme(dark = dark) {
                Row(Modifier.width(360.dp)) {
                    SecondaryRoundIconButton(
                        label = caption,
                        icon = DoghiIcons.Download,
                        onClick = {},
                        caption = caption,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                }
            }
        }
    }

    @Test
    fun `the caption shows as text`() {
        show("Download season")
        compose.onNodeWithText("Download season").assertIsDisplayed()
    }

    @Test
    fun `the caption shows in the light theme too`() {
        show("Download season", dark = false)
        compose.onNodeWithText("Download season").assertIsDisplayed()
    }

    @Test
    fun `a long translation stays inside the row`() {
        val long = "Gesamte Staffel herunterladen und danach weitersehen"
        show(long)
        val box = compose.onNodeWithText(long).getUnclippedBoundsInRoot()
        assertTrue(box.right <= 360.dp)
    }
}
