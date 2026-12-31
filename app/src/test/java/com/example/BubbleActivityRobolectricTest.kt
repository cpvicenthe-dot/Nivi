package com.example

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BubbleActivityRobolectricTest {

  @get:Rule
  val composeTestRule = createAndroidComposeRule<BubbleActivity>()

  @Test
  fun `bubble activity renders compact evaluator directly without full app tabs and evaluates offer`() {
    composeTestRule.onNodeWithTag("bubble_activity_header").assertExists()
    composeTestRule.onNodeWithTag("bubble_idle_directive_strip").assertExists()
    composeTestRule.onNodeWithTag("nav_tab_inicio").assertDoesNotExist()
    composeTestRule.onNodeWithTag("auto_context_indicator").assertExists()

    // Ingresar 2 datos totales: 15 min totales -> 4 km totales -> evaluar
    composeTestRule.onNodeWithTag("key_1").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("key_5").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("key_advance_button").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("key_4").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("key_advance_button").performScrollTo().performClick()

    composeTestRule.onNodeWithTag("reflex_result_card").performScrollTo().assertExists()
    composeTestRule.onNodeWithTag("pon_accepted_fare_bar").performScrollTo().assertExists()
    composeTestRule.onNodeWithTag("accepted_fare_edit_toggle").performScrollTo().assertExists()
    composeTestRule.onNodeWithTag("accept_offer_button").performScrollTo().assertExists()
    composeTestRule.onNodeWithTag("reject_offer_button").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("key_advance_button").performScrollTo().assertExists()
  }

  @Test
  fun `bubble activity evaluates pon tu precio in two quick preset taps and resets`() {
    composeTestRule.onNodeWithTag("quick_presets_row").performScrollTo().assertExists()
    composeTestRule.onNodeWithTag("preset_chip_15").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("preset_chip_4").performScrollTo().performClick()

    composeTestRule.onNodeWithTag("reflex_result_card").performScrollTo().assertExists()
    composeTestRule.onNodeWithTag("reject_offer_button").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("key_advance_button").performScrollTo().assertExists()
  }
}
