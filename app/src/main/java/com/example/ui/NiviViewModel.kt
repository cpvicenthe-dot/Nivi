package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.example.data.local.DailyArchiveEntity
import com.example.data.local.OfferRecordEntity
import com.example.data.local.ShiftLogEntity
import com.example.data.local.TerritorialCellEntity
import com.example.data.local.TripRecordEntity
import com.example.domain.CommitmentFrequency
import com.example.domain.ExtraIncomeType
import com.example.domain.Modality
import com.example.domain.NiviTab
import com.example.domain.PaymentMethod
import com.example.domain.PhasedBonusConfig
import com.example.domain.ProfitTier
import com.example.domain.QuickDestinationTarget
import com.example.domain.TariffContext
import com.example.domain.TripLocationAccuracy
import kotlinx.coroutines.flow.StateFlow

class NiviViewModel(application: Application) : AndroidViewModel(application) {

  private val controller = NiviRuntimeController.getInstance(application)

  val todayTrips: StateFlow<List<TripRecordEntity>> = controller.todayTrips
  val todayOffers: StateFlow<List<OfferRecordEntity>> = controller.todayOffers
  val todayShiftLogs: StateFlow<List<ShiftLogEntity>> = controller.todayShiftLogs
  val recentAllTrips: StateFlow<List<TripRecordEntity>> = controller.recentAllTrips
  val recentAllOffers: StateFlow<List<OfferRecordEntity>> = controller.recentAllOffers
  val territorialCells: StateFlow<List<TerritorialCellEntity>> = controller.territorialCells
  val dailyArchives: StateFlow<List<DailyArchiveEntity>> = controller.dailyArchives
  val uiState: StateFlow<NiviMainUiState> = controller.uiState

  fun onLocationPermissionResult(granted: Boolean) = controller.onLocationPermissionResult(granted)
  fun setNotificationPermissionGranted(granted: Boolean) = controller.setNotificationPermissionGranted(granted)
  fun setBubblePinned(pinned: Boolean) = controller.setBubblePinned(pinned)
  fun refreshSystemPermissions() = controller.refreshSystemPermissions()
  fun setOverlayEvaluatorExpanded(expanded: Boolean) = controller.setOverlayEvaluatorExpanded(expanded)

  fun selectTab(tab: NiviTab) = controller.selectTab(tab)
  fun toggleDarkMode() = controller.toggleDarkMode()
  fun toggleVoiceEnabled() = controller.toggleVoiceEnabled()
  fun toggleMiniHudMode() = controller.toggleMiniHudMode()
  fun setMiniHudActive(active: Boolean) = controller.setMiniHudActive(active)
  fun toggleMiniHudEvaluator() = controller.toggleMiniHudEvaluator()
  fun openFirstUseGuide(step: Int = 0) = controller.openFirstUseGuide(step)
  fun setFirstUseGuideStep(step: Int) = controller.setFirstUseGuideStep(step)
  fun dismissFirstUseGuide(markCompleted: Boolean = true) = controller.dismissFirstUseGuide(markCompleted)
  fun selectManualZone(cellId: String?) = controller.selectManualZone(cellId)

  fun startShiftAndConnect() = controller.startShiftAndConnect()
  fun pauseShift(isAuto: Boolean = false) = controller.pauseShift(isAuto)
  fun resumeShift() = controller.resumeShift()
  fun finishShift() = controller.finishShift()
  fun toggleMasterOnlineSwitch() = controller.toggleMasterOnlineSwitch()
  fun togglePeripheryReturnLock() = controller.togglePeripheryReturnLock()
  fun triggerColdCellAction() = controller.triggerColdCellAction()
  fun triggerRectaFinalAction() = controller.triggerRectaFinalAction()
  fun cancelActiveTripAndResetStreak(noResponsibility: Boolean = false) =
    controller.cancelActiveTripAndResetStreak(noResponsibility)
  fun updatePhasedBonusConfig(config: PhasedBonusConfig) = controller.updatePhasedBonusConfig(config)

  fun setOfferModality(modality: Modality) = controller.setOfferModality(modality)
  fun setOfferPaymentMethod(paymentMethod: PaymentMethod) = controller.setOfferPaymentMethod(paymentMethod)
  fun setOfferDestinationTarget(target: QuickDestinationTarget) = controller.setOfferDestinationTarget(target)
  fun setOfferContext(context: TariffContext) = controller.setOfferContext(context)
  fun setProfitTier(tier: ProfitTier?) = controller.setProfitTier(tier)
  fun toggleNoResponsibility() = controller.toggleNoResponsibility()
  fun toggleLongPickupOver8Min() = controller.toggleLongPickupOver8Min()
  fun selectOfferField(index: Int) = controller.selectOfferField(index)
  fun onKeypadDigit(char: String) = controller.onKeypadDigit(char)
  fun onKeypadBackspace() = controller.onKeypadBackspace()
  fun onKeypadAdvance() = controller.onKeypadAdvance()
  fun applyQuickPresetAndAdvance(presetValue: String) = controller.applyQuickPresetAndAdvance(presetValue)
  fun setAcceptedFareOverride(fareText: String?) = controller.setAcceptedFareOverride(fareText)
  fun adjustAcceptedFareDelta(deltaMxn: Double) = controller.adjustAcceptedFareDelta(deltaMxn)
  fun reevaluateOffer() = controller.reevaluateOffer()
  fun editOfferData() = controller.editOfferData()
  fun clearOfferDraft() = controller.clearOfferDraft()
  fun acceptEvaluatedOffer(navigateToTripsTab: Boolean = true) = controller.acceptEvaluatedOffer(navigateToTripsTab)
  fun startTripFromQuickEvaluation() = controller.startTripFromQuickEvaluation()
  fun rejectEvaluatedOffer() = controller.rejectEvaluatedOffer()
  fun rejectOfferNoResponsibilityImmediate() = controller.rejectOfferNoResponsibilityImmediate()

  fun markArrivedAtPickup() = controller.markArrivedAtPickup()
  fun startPassengerTrip() = controller.startPassengerTrip()
  fun finishActiveTrip(
    actualFareOverride: Double? = null,
    adjustmentReason: String? = null,
    locationAccuracy: TripLocationAccuracy? = null,
  ) = controller.finishActiveTrip(actualFareOverride, adjustmentReason, locationAccuracy)
  fun cancelActiveTrip(noResponsibility: Boolean = false) = controller.cancelActiveTrip(noResponsibility)

  fun rateTripLocationAccuracy(tripId: Long, zoneId: String, accuracy: TripLocationAccuracy) =
    controller.rateTripLocationAccuracy(tripId, zoneId, accuracy)

  fun selectRadarZone(cellId: String?) = controller.selectRadarZone(cellId)
  fun importHistoryContent(fileName: String, content: String) = controller.importHistoryContent(fileName, content)
  fun importRawDidiText(rawText: String) = controller.importRawDidiText(rawText)
  suspend fun buildCsvExport(): String = controller.buildCsvExport()
  suspend fun buildJsonBackupExport(): String = controller.buildJsonBackupExport()

  fun addExtraIncome(title: String, amountMxn: Double, type: ExtraIncomeType) =
    controller.addExtraIncome(title, amountMxn, type)
  fun deleteExtraIncome(id: String) = controller.deleteExtraIncome(id)
  fun addCommitment(
    title: String,
    amountMxn: Double,
    frequency: CommitmentFrequency,
    dueDateKey: String,
  ) = controller.addCommitment(title, amountMxn, frequency, dueDateKey)
  fun toggleCommitmentPaid(id: String) = controller.toggleCommitmentPaid(id)
  fun deleteCommitment(id: String) = controller.deleteCommitment(id)

  fun clearCurrentShiftOnly() = controller.clearCurrentShiftOnly()
  fun clearAllLocalDatabase() = controller.clearAllLocalDatabase()

  companion object {
    fun factory(application: Application): ViewModelProvider.Factory =
      object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
          return NiviViewModel(application) as T
        }
      }
  }
}
