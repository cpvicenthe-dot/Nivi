package com.example

import android.app.Application
import android.content.Context
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.printToString
import androidx.test.core.app.ApplicationProvider
import com.example.ui.NiviRuntimeController
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @get:Rule
  val composeTestRule = createAndroidComposeRule<MainActivity>()

  @org.junit.After
  fun cleanupControllerState() {
    val controller = NiviRuntimeController.getInstance(composeTestRule.activity.application)
    controller.cancelActiveTrip()
    controller.pauseShift(isAuto = false)
    controller.setMiniHudActive(false)
    controller.clearOfferDraft()
    controller.selectManualZone(null)
    controller.dismissFirstUseGuide(markCompleted = false)
    controller.selectTab(com.example.domain.NiviTab.INICIO)
  }

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertTrue("Expected non-blank app_name", appName.isNotBlank())
  }

  @Test
  fun `navigate across all four tabs and verify auto context and segmented bonus`() {
    composeTestRule.onNodeWithTag("nav_tab_inicio").assertExists()
    composeTestRule.onNodeWithTag("inicio_list").performScrollToNode(hasTestTag("inicio_directive_card"))
    composeTestRule.onNodeWithTag("inicio_directive_card").assertExists()
    composeTestRule.onNodeWithTag("operational_state_badge", useUnmergedTree = true).assertExists()
    composeTestRule.onNodeWithTag("directive_certainty_badge", useUnmergedTree = true).assertExists()
    composeTestRule.onNodeWithTag("what_to_expect_text", useUnmergedTree = true).assertExists()
    composeTestRule.onNodeWithTag("inicio_list").performScrollToNode(hasTestTag("bonus_progress_card"))
    composeTestRule.onNodeWithTag("bonus_segmented_bar", useUnmergedTree = true).assertExists()
    composeTestRule.onNodeWithTag("inicio_list").performScrollToNode(hasTestTag("gps_real_street_text"))
    composeTestRule.onNodeWithTag("gps_real_street_text").assertExists()
    composeTestRule.onNodeWithTag("inicio_list").performScrollToNode(hasTestTag("street_readiness_card"))
    composeTestRule.onNodeWithTag("street_readiness_card").assertExists()
    composeTestRule.onNodeWithTag("readiness_overlay_button").assertExists()
    composeTestRule.onNodeWithTag("readiness_foreground_button").assertExists()
    composeTestRule.onNodeWithTag("inicio_list").performScrollToNode(hasTestTag("primary_surveillance_card"))
    composeTestRule.onNodeWithTag("primary_surveillance_card").assertExists()

    composeTestRule.onNodeWithTag("nav_tab_ofertas").performClick()
    composeTestRule.onNodeWithTag("ofertas_hud_frame").assertExists()
    composeTestRule.onNodeWithTag("auto_context_indicator").assertExists()
    composeTestRule.onNodeWithTag("field_offered_fare").assertExists()
    composeTestRule.onNodeWithTag("field_total_min").assertExists()
    composeTestRule.onNodeWithTag("payment_efectivo").assertExists()
    composeTestRule.onNodeWithTag("payment_tarjeta").assertExists()
    composeTestRule.onNodeWithTag("modality_express").assertExists()
    composeTestRule.onNodeWithTag("modality_pon_tu_precio").assertExists()
    composeTestRule.onNodeWithTag("dest_nucleo").assertExists()
    composeTestRule.onNodeWithTag("dest_periferia").assertExists()
    composeTestRule.onNodeWithTag("dest_cdmx").assertExists()
    composeTestRule.onNodeWithTag("primary_eval_start_button").assertExists()
    composeTestRule.onNodeWithTag("quick_presets_row").assertDoesNotExist()
    composeTestRule.onNodeWithTag("field_total_km").assertDoesNotExist()
    composeTestRule.onNodeWithTag("context_base").assertDoesNotExist()

    composeTestRule.onNodeWithTag("nav_tab_viajes").performClick()
    composeTestRule.onNodeWithTag("viajes_idle_directive_card").assertExists()
    composeTestRule.onNodeWithTag("go_to_ofertas_button").assertExists()

    composeTestRule.onNodeWithTag("nav_tab_gestion").performClick()
    composeTestRule.onNodeWithTag("operational_quality_card").assertExists()
    composeTestRule.onNodeWithTag("calibrated_memory_toggle").assertDoesNotExist()
    composeTestRule.onNodeWithTag("gestion_tab_territorio").performClick()
    composeTestRule.onNodeWithTag("time_calibration_card").assertExists()
    composeTestRule.onNodeWithTag("gestion_list").performScrollToNode(hasTestTag("calibrated_memory_toggle"))
    composeTestRule.onNodeWithTag("calibrated_memory_toggle").assertExists()
    composeTestRule.onNodeWithTag("calibrated_memory_toggle").performClick()
    composeTestRule.onNodeWithTag("gestion_list").performScrollToNode(hasTestTag("calibrated_memory_content"))
    composeTestRule.onNodeWithTag("calibrated_memory_content").assertExists()
    composeTestRule.onNodeWithTag("toggle_theme_button").performClick()

    composeTestRule.onNodeWithTag("nav_tab_inicio").performClick()
    composeTestRule.onNodeWithTag("inicio_list").performScrollToNode(hasTestTag("start_shift_button"))
    composeTestRule.onNodeWithTag("start_shift_button").performClick()
  }

  @Test
  fun `contextual hud switches buttons across disconnected, online, and active trip states`() {
    composeTestRule.runOnUiThread {
      val controller = NiviRuntimeController.getInstance(composeTestRule.activity.application)
      controller.cancelActiveTrip()
      controller.pauseShift(isAuto = false)
      controller.selectManualZone(null)
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("reserved_mic_fab").assertExists()
    composeTestRule.onNodeWithTag("contextual_hud_bar").assertExists()
    composeTestRule.onNodeWithTag("ctx_config_bonus_button").assertExists()
    composeTestRule.onNodeWithTag("ctx_extra_income_button").assertExists()
    composeTestRule.onNodeWithTag("ctx_eval_offer_button").assertDoesNotExist()

    // Cambiar switch maestro a EN LÍNEA
    composeTestRule.onNodeWithTag("master_online_switch").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("ctx_eval_offer_button").assertExists()
    composeTestRule.onNodeWithTag("ctx_cold_cell_button").assertExists()
    composeTestRule.onNodeWithTag("ctx_config_bonus_button").assertDoesNotExist()

    // Ir a Ofertas desde el botón contextual y evaluar con 2 entradas ($80, 12 min) -> Iniciar Viaje
    composeTestRule.onNodeWithTag("ctx_eval_offer_button").performClick()
    composeTestRule.onNodeWithTag("key_8").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("key_0").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("field_total_min").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("key_1").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("key_2").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("primary_eval_start_button").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("reflex_result_card").assertExists()

    // Morph a INICIAR VIAJE -> inicia viaje y cambia botonera contextual a EN VIAJE
    composeTestRule.onNodeWithTag("primary_eval_start_button").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("ctx_recta_final_button").assertExists()
    composeTestRule.onNodeWithTag("ctx_trip_cancelled_button").assertExists()
    composeTestRule.onNodeWithTag("ctx_eval_offer_button").assertDoesNotExist()
    composeTestRule.onNodeWithTag("ctx_extra_income_button").assertDoesNotExist()
  }

  @Test
  fun `mini hud bubble mode opens inline tactile evaluator and exits cleanly`() {
    composeTestRule.onNodeWithTag("toggle_mini_hud_button").performClick()
    composeTestRule.onNodeWithTag("mini_hud_single_line_pill").assertExists()
    composeTestRule.onNodeWithTag("mini_hud_engine_card").assertExists()
    composeTestRule.onNodeWithTag("mini_hud_countdown_card").assertExists()
    composeTestRule.onNodeWithTag("mini_hud_bubble_launcher_card").assertExists()
    composeTestRule.onNodeWithTag("launch_system_bubble_button").assertExists()
    composeTestRule.onNodeWithTag("mini_hud_toggle_evaluator_button").performClick()
    composeTestRule.onNodeWithTag("auto_context_indicator").assertExists()
    composeTestRule.onNodeWithTag("primary_eval_start_button").assertExists()
    composeTestRule.onNodeWithTag("mini_hud_toggle_evaluator_button").performClick()
    composeTestRule.onNodeWithTag("exit_mini_hud_button").performClick()
    composeTestRule.onNodeWithTag("nav_tab_inicio").assertExists()
  }

  @Test
  fun `first use guide shows on launch, walks through 5 steps, completes, and reopens from top bar`() {
    composeTestRule.onNodeWithTag("nav_tab_inicio").performClick()
    composeTestRule.onNodeWithTag("inicio_list").performScrollToNode(hasTestTag("first_use_welcome_card"))
    composeTestRule.onNodeWithTag("first_use_welcome_card").assertExists()
    composeTestRule.onNodeWithTag("welcome_step_chip_2").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("open_full_guide_button").performScrollTo().performClick()

    composeTestRule.onNodeWithTag("first_use_guide_dialog").assertExists()
    composeTestRule.onNodeWithTag("guide_jump_tab_button").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("first_use_guide_dialog").assertDoesNotExist()
    composeTestRule.onNodeWithTag("auto_context_indicator").assertExists()

    composeTestRule.onNodeWithTag("open_guide_button").performClick()
    composeTestRule.onNodeWithTag("first_use_guide_dialog").assertExists()
    composeTestRule.onNodeWithTag("guide_step_pill_1").performClick()
    repeat(4) {
      composeTestRule.onNodeWithTag("guide_next_or_done_button").performClick()
    }
    composeTestRule.onNodeWithTag("guide_next_or_done_button").performClick()
    composeTestRule.onNodeWithTag("first_use_guide_dialog").assertDoesNotExist()

    composeTestRule.onNodeWithTag("nav_tab_inicio").performClick()
    composeTestRule.onNodeWithTag("first_use_welcome_card").assertDoesNotExist()

    composeTestRule.onNodeWithTag("open_guide_button").performClick()
    composeTestRule.onNodeWithTag("first_use_guide_dialog").assertExists()
    composeTestRule.onNodeWithTag("close_guide_dialog_button").performClick()
    composeTestRule.onNodeWithTag("first_use_guide_dialog").assertDoesNotExist()
  }

  @Test
  fun `destination radar shows in ofertas and gestion supports raw didi ingestion and dual accounting`() {
    composeTestRule.onNodeWithTag("nav_tab_ofertas").performClick()
    composeTestRule.onNodeWithTag("destination_radar_strip").assertExists()
    composeTestRule.onNodeWithTag("destination_radar_strip").performClick()
    composeTestRule.onNodeWithTag("radar_zone_dropdown").assertExists()

    composeTestRule.onNodeWithTag("nav_tab_gestion").performClick()
    composeTestRule.onNodeWithTag("gestion_list").performScrollToNode(hasTestTag("dual_accounting_extended_card"))
    composeTestRule.onNodeWithTag("dual_accounting_extended_card").assertExists()
    composeTestRule.onNodeWithTag("add_extra_income_button").performScrollTo().assertExists()
    composeTestRule.onNodeWithTag("add_commitment_button").performScrollTo().assertExists()
    composeTestRule.onNodeWithTag("export_csv_button").performScrollTo().assertExists()

    composeTestRule.onNodeWithTag("gestion_tab_territorio").performClick()
    composeTestRule.onNodeWithTag("gestion_list").performScrollToNode(hasTestTag("universal_ingestion_card"))
    composeTestRule.onNodeWithTag("universal_ingestion_card").assertExists()
    composeTestRule.onNodeWithTag("import_history_file_button").performScrollTo().assertExists()
    composeTestRule.onNodeWithTag("export_json_backup_button").performScrollTo().assertExists()
    composeTestRule.onNodeWithTag("raw_didi_text_input").performScrollTo().assertExists()
    composeTestRule.onNodeWithTag("process_raw_didi_button").performScrollTo().assertExists()
    composeTestRule.onNodeWithTag("nav_tab_inicio").performClick()
  }
}
