package dev.endlesssea.app

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Compose interaction smoke test. The full Hilt navigation graph is not launched here. */
@RunWith(AndroidJUnit4::class)
class ExtensionFormSmokeTest {
    @get:Rule val rule = createComposeRule()

    @Test
    fun repositoryHintCanBeTapped() {
        var tapped = false
        rule.setContent {
            TextButton(
                onClick = { tapped = true },
                modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
            ) {
                Text("Ajouter un dépôt")
            }
        }
        rule.onNodeWithText("Ajouter un dépôt")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        assertTrue(tapped)
    }

    @Test
    fun settingsEssentialAdvancedSegmentedToggleWorks() {
        var essential by mutableStateOf(true)
        rule.setContent {
            val isEssential = remember { essential }
            Row {
                SingleChoiceSegmentedButtonRow {
                    SegmentedButton(
                        selected = essential,
                        onClick = { essential = true },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                        modifier = Modifier.testTag("settings_mode_essential"),
                    ) { Text("Essentiel") }
                    SegmentedButton(
                        selected = !essential,
                        onClick = { essential = false },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                        modifier = Modifier.testTag("settings_mode_advanced"),
                    ) { Text("Avancé") }
                }
            }
            if (isEssential) {
                Text("Lecture & Sous-titres", modifier = Modifier.testTag("essential_door"))
            }
        }
        rule.onNodeWithTag("settings_mode_essential").assertIsDisplayed()
        rule.onNodeWithTag("settings_mode_advanced").assertIsDisplayed().performClick()
        assertFalse(essential)
    }
}
