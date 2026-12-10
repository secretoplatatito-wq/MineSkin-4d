package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class MineSkinRobolectricCujTest {

  @get:Rule
  val composeTestRule = createAndroidComposeRule<MainActivity>()

  @Test
  fun `onboarding navigates to dashboard and opens compatibility center`() {
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("onboarding_continue_button").assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("new_import_button").assertIsDisplayed()
    composeTestRule.onNodeWithTag("dashboard_compat_button").performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("compat_version_input").assertIsDisplayed()
  }
}
