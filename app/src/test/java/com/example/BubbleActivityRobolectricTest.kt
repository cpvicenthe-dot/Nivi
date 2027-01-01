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

    // Ingresar 2 datos: $80 -> 15 min totales -> evaluar
    composeTestRule.onNodeWithTag("key_8").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("key_0").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("field_total_min").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("key_1").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("key_5").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("primary_eval_start_button").performScrollTo().performClick()

    composeTestRule.onNodeWithTag("reflex_result_card").assertExists()
    composeTestRule.onNodeWithTag("reject_offer_button").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("primary_eval_start_button").assertExists()
  }

  @Test
  fun `bubble activity evaluates pon tu precio with card +25 percent and resets cleanly`() {
    composeTestRule.onNodeWithTag("modality_pon_tu_precio").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("payment_tarjeta").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("field_total_min").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("key_1").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("key_5").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("primary_eval_start_button").performScrollTo().performClick()

    composeTestRule.onNodeWithTag("reflex_result_card").assertExists()
    composeTestRule.onNodeWithTag("pon_accepted_fare_bar").assertExists()
    composeTestRule.onNodeWithTag("reject_offer_button").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("primary_eval_start_button").assertExists()
  }
}
