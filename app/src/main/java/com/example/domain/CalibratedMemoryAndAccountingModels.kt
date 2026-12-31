package com.example.domain

enum class DeadTimeClassification(val label: String) {
  REBOTE_RAPIDO("Rebote Rápido"),
  ESPERA_MODERADA("Espera Moderada"),
  ZONA_FRIA_CRITICA("Zona Fría Crítica"),
}

data class CalibratedDeadTimeCell(
  val zoneKey: String,
  val zoneDisplayName: String,
  val postalCode: String? = null,
  val matchedCellId: String? = null,
  val blockId: String,
  val blockName: String,
  val sampleCount: Int,
  val incorrectCount: Int = 0,
  val avgDeadTimeMin: Double,
  val classification: DeadTimeClassification,
  val certaintyTag: CertaintyTag,
  val lastUpdatedMs: Long = 0L,
)

enum class CommitmentFrequency(val label: String) {
  SEMANAL("Semanal"),
  MENSUAL("Mensual"),
  UNICO("Único"),
}

data class FinancialCommitment(
  val id: String,
  val title: String,
  val amountMxn: Double,
  val frequency: CommitmentFrequency,
  val dueDateKey: String, // yyyy-MM-dd
  val isPaid: Boolean = false,
)

enum class ExtraIncomeType(val label: String) {
  RECOMPENSA("Recompensa 100%"),
  EXTERNO("Ingreso Externo"),
  GASTO_GASOLINA("Gasto / Gasolina"),
  ;

  val isExpense: Boolean get() = this == GASTO_GASOLINA
}

data class ExtraIncomeRecord(
  val id: String,
  val title: String,
  val amountMxn: Double,
  val type: ExtraIncomeType,
  val dateKey: String,
  val timestampMs: Long,
)

data class IngestionSummary(
  val importedCount: Int,
  val skippedDuplicates: Int,
  val calibratedCellsCount: Int,
  val sourceLabel: String,
)

data class DestinationRadarInsight(
  val zoneName: String,
  val classification: DeadTimeClassification,
  val certaintyTag: CertaintyTag,
  val estimatedDeadTimeMin: Double?,
  val sampleCount: Int,
  val summaryText: String,
)
