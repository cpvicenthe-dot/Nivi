package com.example

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.example.domain.Modality
import com.example.domain.OfferVerdict
import com.example.domain.PaymentMethod
import com.example.domain.TripStage
import com.example.ui.NiviRuntimeController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AutoAdvanceAndTripBubbleRobolectricTest {

  @Test
  fun `auto advance progresses through min and km fields and evaluates automatically`() {
    val app = ApplicationProvider.getApplicationContext<Application>()
    val controller = NiviRuntimeController.getInstance(app)
    controller.clearOfferDraft()
    controller.setOfferModality(Modality.PON_TU_PRECIO)
    controller.setOfferPaymentMethod(PaymentMethod.EFECTIVO)
    assertEquals(0, controller.uiState.value.offerDraft.activeFieldIndex)

    // 17 min totales -> 2 dígitos avanzan automático a KM TOTALES (campo 1)
    controller.onKeypadDigit("1")
    controller.onKeypadDigit("7")
    ShadowLooper.idleMainLooper(380, TimeUnit.MILLISECONDS)
    assertEquals(1, controller.uiState.value.offerDraft.activeFieldIndex)

    // 4.3 km totales -> decimal X.Y evalúa automático sin tocar SIGUIENTE
    controller.onKeypadDigit("4")
    controller.onKeypadDigit(".")
    controller.onKeypadDigit("3")
    ShadowLooper.idleMainLooper(400, TimeUnit.MILLISECONDS)

    val eval = controller.uiState.value.currentEvaluation
    assertNotNull(eval)
    assertEquals(17.0, eval!!.minTotal, 0.01)
    assertEquals(4.3, eval.kmTotal, 0.01)
    assertEquals(OfferVerdict.VERDE, eval.verdict)

    // Limpiar para no afectar pruebas posteriores en el mismo Application
    controller.rejectEvaluatedOffer()
    ShadowLooper.idleMainLooper()
    assertNull(controller.uiState.value.currentEvaluation)
  }

  @Test
  fun `accepted trip tracks backward stage countdown and supports chained evaluation`() {
    val app = ApplicationProvider.getApplicationContext<Application>()
    val controller = NiviRuntimeController.getInstance(app)
    controller.clearOfferDraft()
    controller.setOfferModality(Modality.PON_TU_PRECIO)
    controller.setOfferPaymentMethod(PaymentMethod.EFECTIVO)
    ShadowLooper.idleMainLooper()

    controller.applyQuickPresetAndAdvance("15")
    controller.applyQuickPresetAndAdvance("4")
    ShadowLooper.idleMainLooper()
    assertNotNull(controller.uiState.value.currentEvaluation)

    controller.acceptEvaluatedOffer(navigateToTripsTab = false)
    ShadowLooper.idleMainLooper()
    val active = controller.uiState.value.activeTrip
    assertNotNull(active)
    assertEquals(TripStage.RUMBO_RECOGER, active!!.stage)

    // Mientras va rumbo a recoger (usuario aún NO abordo), NO debe activar encadenado ni alerta de 7 min
    controller.syncTripMilestones(active.pickupStageStartMs + 3 * 60_000L)
    controller.applyQuickPresetAndAdvance("10")
    controller.applyQuickPresetAndAdvance("2.5")
    ShadowLooper.idleMainLooper()
    val preBoardingEval = controller.uiState.value.currentEvaluation
    assertNotNull(preBoardingEval)
    org.junit.Assert.assertFalse(preBoardingEval!!.isChainedEval)
    org.junit.Assert.assertFalse(controller.uiState.value.activeTrip!!.chainedAlertSpoken)
    controller.rejectEvaluatedOffer()

    // Avanzar etapas hasta que el usuario vaya a bordo (EN_VIAJE)
    controller.markArrivedAtPickup()
    controller.startPassengerTrip()
    ShadowLooper.idleMainLooper()
    val aboard = controller.uiState.value.activeTrip!!
    assertEquals(TripStage.EN_VIAJE, aboard.stage)

    // estTripMin ~11.25 min -> a los 6 min a bordo (restan ~5.25 min <= 7 min) se activa el hito encadenado
    controller.syncTripMilestones(aboard.tripStageStartMs + 6 * 60_000L)
    ShadowLooper.idleMainLooper()
    assertTrue(controller.uiState.value.activeTrip!!.chainedAlertSpoken)

    // Evaluar solicitud encadenada con el usuario a bordo
    controller.applyQuickPresetAndAdvance("10")
    controller.applyQuickPresetAndAdvance("2.5")
    ShadowLooper.idleMainLooper()
    val chainedEval = controller.uiState.value.currentEvaluation
    assertNotNull(chainedEval)
    assertTrue(chainedEval!!.isChainedEval)
    assertNotNull(chainedEval.pendingChainedMin)

    controller.rejectEvaluatedOffer()
    controller.cancelActiveTrip()
    ShadowLooper.idleMainLooper()
    assertNull(controller.uiState.value.activeTrip)
  }

  @Test
  fun `pon tu precio supports accepted fare override, long pickup toggle and final fare adjustment`() {
    val app = ApplicationProvider.getApplicationContext<Application>()
    val controller = NiviRuntimeController.getInstance(app)
    controller.clearOfferDraft()
    controller.setOfferModality(Modality.PON_TU_PRECIO)
    controller.setOfferPaymentMethod(PaymentMethod.EFECTIVO)
    ShadowLooper.idleMainLooper()

    controller.toggleLongPickupOver8Min()
    ShadowLooper.idleMainLooper()
    assertTrue(controller.uiState.value.offerDraft.isLongPickupOver8Min)
    controller.toggleLongPickupOver8Min()
    ShadowLooper.idleMainLooper()
    org.junit.Assert.assertFalse(controller.uiState.value.offerDraft.isLongPickupOver8Min)

    controller.applyQuickPresetAndAdvance("15")
    controller.applyQuickPresetAndAdvance("4")
    ShadowLooper.idleMainLooper()
    assertNotNull(controller.uiState.value.currentEvaluation)

    controller.setAcceptedFareOverride("60")
    ShadowLooper.idleMainLooper()
    assertEquals(60.0, controller.uiState.value.currentEvaluation!!.grossShownFare, 0.01)

    controller.adjustAcceptedFareDelta(-5.0)
    ShadowLooper.idleMainLooper()
    assertEquals(55.0, controller.uiState.value.currentEvaluation!!.grossShownFare, 0.01)

    controller.acceptEvaluatedOffer(navigateToTripsTab = false)
    ShadowLooper.idleMainLooper()
    val trip = controller.uiState.value.activeTrip
    assertNotNull(trip)
    assertEquals(55.0, trip!!.agreedGrossFare, 0.01)
    assertEquals(55.0, trip.netLiquidFare, 0.01)

    val tripsJob = CoroutineScope(Dispatchers.Main.immediate).launch {
      controller.todayTrips.collect {}
    }
    controller.markArrivedAtPickup()
    controller.startPassengerTrip()
    controller.finishActiveTrip(actualFareOverride = 75.0, adjustmentReason = "Espera >3m")
    val deadline = System.currentTimeMillis() + 2500L
    while (controller.todayTrips.value.isEmpty() && System.currentTimeMillis() < deadline) {
      ShadowLooper.idleMainLooper(50, TimeUnit.MILLISECONDS)
      Thread.sleep(20)
    }
    assertNull(controller.uiState.value.activeTrip)
    val lastTrip = controller.todayTrips.value.firstOrNull()
    tripsJob.cancel()
    assertNotNull(lastTrip)
    assertEquals(75.0, lastTrip!!.grossShown, 0.01)
    assertEquals(75.0, lastTrip.netLiquid, 0.01)
    assertTrue(lastTrip.destinationZoneName.contains("Espera >3m"))

    controller.clearCurrentShiftOnly()
    ShadowLooper.idleMainLooper(200, TimeUnit.MILLISECONDS)
  }
}
