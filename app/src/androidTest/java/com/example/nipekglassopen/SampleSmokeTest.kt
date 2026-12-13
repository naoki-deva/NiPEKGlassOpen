package com.example.nipekglassopen

import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import org.junit.Rule
import org.junit.Test

class SampleSmokeTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun canOpenComposeAndXmlShowcaseTabs() {
        compose.onNodeWithContentDescription("Spec").assertIsSelected()
        compose.onNodeWithContentDescription("Components").performClick().assertIsSelected()
        compose.onNodeWithContentDescription("View XML").performClick().assertIsSelected()
    }
}
