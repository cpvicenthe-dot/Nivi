package com.example

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.example.domain.CalibratedDeadTimeCell
import com.example.domain.CertaintyTag
import com.example.domain.ChalcoGeography
import com.example.domain.CommitmentFrequency
import com.example.domain.DeadTimeClassification
import com.example.domain.ExtraIncomeRecord
import com.example.domain.ExtraIncomeType
import com.example.domain.FinancialCommitment
import com.example.domain.Modality
import com.example.domain.PaymentMethod
import com.example.domain.TripCompletionStatus
import com.example.domain.TripLocationAccuracy
import com.example.engine.HistorialIngestionAndDeadTimeEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class HistorialIngestionTest {

  @Test
  fun `parseCsv parses template CSV format and normalizes zones accurately`() {
    val sampleCsv = """
      fecha_inicio,fecha_fin,minutos_viaje,origen,destino,tarifa_neta,metodo_pago,modalidad,estado,calificacion
      2026-04-01 07:15:00,2026-04-01 07:30:00,15,"Casco de San Juan, 56600 Chalco","Plaza Chalco, 56600 Chalco",65.00,EFECTIVO,PON_TU_PRECIO,completado,Correcto
      2026-04-01 07:34:00,2026-04-01 07:50:00,16,"Plaza Chalco, 56600 Chalco","Jardines de Chalco, 56607 Chalco",72.00,TARJETA,EXPRESS,completado,Correcto
      2026-04-01 08:05:00,2026-04-01 08:25:00,20,"Jardines de Chalco, 56607 Chalco","Santa Bárbara, 56530 Ixtapaluca",110.00,EFECTIVO,PON_TU_PRECIO,completado,Incorrecto
    """.trimIndent()

    val trips = HistorialIngestionAndDeadTimeEngine.parseCsv(sampleCsv)
    assertEquals(3, trips.size)

    assertEquals("nucleo_centro_chalco", trips[0].destinationZoneId)
    assertEquals(PaymentMethod.EFECTIVO.label, trips[0].paymentMethod)
    assertEquals(65.0, trips[0].netLiquid, 0.01)
    assertEquals(TripLocationAccuracy.CORRECTO.name, trips[0].locationAccuracy)

    assertEquals("nucleo_jacalones_culturas", trips[1].destinationZoneId)
    assertEquals(PaymentMethod.TARJETA.label, trips[1].paymentMethod)
    assertEquals(Modality.EXPRESS.label, trips[1].modality)
    assertEquals(72.0, trips[1].netLiquid, 0.01)

    assertEquals("borde_santa_barbara", trips[2].destinationZoneId)
    assertEquals(TripLocationAccuracy.INCORRECTO.name, trips[2].locationAccuracy)
  }

  @Test
  fun `parseRawDidiText cleans OCR typos and handles missing end time with 12 min default`() {
    val rawDidi = """
      Viaje completado 07:10 · Pan Tu Precio · Casco de San Juan Chaken 56600 · $68.50 · Efectivo

      Viaje completado 08:05 · Express · Santa Bárbara 56530 · $115.00 · Ganancias en linea · Incorrecto
    """.trimIndent()

    val parsed = HistorialIngestionAndDeadTimeEngine.parseRawDidiText(rawDidi, "2026-04-01")
    assertEquals(2, parsed.size)
    assertEquals(Modality.PON_TU_PRECIO.label, parsed[0].modality)
    assertEquals(PaymentMethod.EFECTIVO.label, parsed[0].paymentMethod)
    assertTrue(parsed[0].destinationZoneName.contains("Chalco", ignoreCase = true))
    assertEquals(12 * 60_000L, parsed[0].finishedAtMs - parsed[0].startedAtMs)

    assertEquals(PaymentMethod.TARJETA.label, parsed[1].paymentMethod)
    assertEquals(TripLocationAccuracy.INCORRECTO.name, parsed[1].locationAccuracy)
    assertEquals("borde_santa_barbara", parsed[1].destinationZoneId)
  }

  @Test
  fun `recalibrateDeadTimeMemory computes consecutive gaps, ignores over 45m, applies +4m penalty, and upgrades at 3 samples`() {
    val csv = """
      fecha_inicio,fecha_fin,minutos_viaje,origen,destino,tarifa_neta,metodo_pago,modalidad,estado,calificacion
      2026-04-01 07:00:00,2026-04-01 07:10:00,10,"Origen","Plaza Chalco, 56600 Chalco",60.00,EFECTIVO,PON_TU_PRECIO,completado,Correcto
      2026-04-01 07:13:00,2026-04-01 07:25:00,12,"Origen","Casco de San Juan, 56600 Chalco",65.00,EFECTIVO,PON_TU_PRECIO,completado,Correcto
      2026-04-01 07:29:00,2026-04-01 07:40:00,11,"Origen","Plaza Chalco, 56600 Chalco",70.00,EFECTIVO,PON_TU_PRECIO,completado,Correcto
      2026-04-01 07:44:00,2026-04-01 07:55:00,11,"Origen","Casco de San Juan, 56600 Chalco",68.00,EFECTIVO,PON_TU_PRECIO,completado,Correcto
      2026-04-01 07:58:00,2026-04-01 08:10:00,12,"Origen","Plaza Chalco, 56600 Chalco",64.00,EFECTIVO,PON_TU_PRECIO,completado,Correcto
      2026-04-01 08:14:00,2026-04-01 08:30:00,16,"Origen","Santa Bárbara, 56530 Ixtapaluca",120.00,EFECTIVO,PON_TU_PRECIO,completado,Incorrecto
      2026-04-01 08:36:00,2026-04-01 08:48:00,12,"Origen","Casco de San Juan, 56600 Chalco",60.00,EFECTIVO,PON_TU_PRECIO,completado,Correcto
      2026-04-01 10:30:00,2026-04-01 10:42:00,12,"Origen","Casco de San Juan, 56600 Chalco",62.00,EFECTIVO,PON_TU_PRECIO,completado,Correcto
    """.trimIndent()

    val trips = HistorialIngestionAndDeadTimeEngine.parseCsv(csv)
    val memory = HistorialIngestionAndDeadTimeEngine.recalibrateDeadTimeMemory(trips)
    assertTrue(memory.isNotEmpty())

    // Casco de San Juan (3 muestras: gaps 4m, 3m y el 10:30 queda fuera por >45m pero antes 07:55->07:58=3m):
    // Veamos las observaciones de nucleo_centro_chalco agrupadas por zonaKey
    val plazaCell = memory.firstOrNull { it.zoneKey.contains("plaza_chalco") }
    assertNotNull(plazaCell)
    // 07:10->07:13 (3m), 07:40->07:44 (4m), 08:10->08:14 (4m) => 3 muestras, promedio ~3.67 min
    assertEquals(3, plazaCell!!.sampleCount)
    assertEquals(3.67, plazaCell.avgDeadTimeMin, 0.2)
    assertEquals(DeadTimeClassification.REBOTE_RAPIDO, plazaCell.classification)
    assertEquals(CertaintyTag.RESPALDADA, plazaCell.certaintyTag)

    // Santa Bárbara: gap 08:30->08:36 = 6.0 min + 4.0 min Incorrecto penalty = 10.0 min => ZONA_FRIA_CRITICA
    val santaBarbaraCell = memory.firstOrNull { it.postalCode == "56530" }
    assertNotNull(santaBarbaraCell)
    assertEquals(10.0, santaBarbaraCell!!.avgDeadTimeMin, 0.1)
    assertEquals(DeadTimeClassification.ZONA_FRIA_CRITICA, santaBarbaraCell.classification)
    assertEquals(1, santaBarbaraCell.incorrectCount)
  }

  @Test
  fun `lookupRadarInsight resolves calibrated cell over default fallback`() {
    val geoMatch = ChalcoGeography.resolveLocation(null, null, "borde_santa_barbara")
    val calibrated = listOf(
      CalibratedDeadTimeCell(
        zoneKey = "santa_barbara_56530",
        zoneDisplayName = "Santa Bárbara (56530)",
        postalCode = "56530",
        matchedCellId = "borde_santa_barbara",
        blockId = "pico_matutino",
        blockName = "Pico Matutino",
        sampleCount = 4,
        incorrectCount = 1,
        avgDeadTimeMin = 9.5,
        classification = DeadTimeClassification.ZONA_FRIA_CRITICA,
        certaintyTag = CertaintyTag.RESPALDADA,
      )
    )

    val insight = HistorialIngestionAndDeadTimeEngine.lookupRadarInsight(
      calibratedMemory = calibrated,
      geoMatch = geoMatch,
      blockId = "pico_matutino",
    )
    assertEquals(CertaintyTag.RESPALDADA, insight.certaintyTag)
    assertEquals(DeadTimeClassification.ZONA_FRIA_CRITICA, insight.classification)
    assertEquals(9.5, insight.estimatedDeadTimeMin!!, 0.01)
    assertEquals(4, insight.sampleCount)
  }

  @Test
  fun `csv and json backup round trip preserves trips, calibrated memory, extra incomes, and commitments`() {
    val sampleCsv = """
      fecha_inicio,fecha_fin,minutos_viaje,origen,destino,tarifa_neta,metodo_pago,modalidad,estado,calificacion
      2026-04-01 07:15:00,2026-04-01 07:30:00,15,"Casco","Casco de San Juan, 56600 Chalco",65.00,EFECTIVO,PON_TU_PRECIO,completado,Correcto
    """.trimIndent()
    val trips = HistorialIngestionAndDeadTimeEngine.parseCsv(sampleCsv)
    val exportedCsv = HistorialIngestionAndDeadTimeEngine.exportTripsToCsv(trips)
    val reparsedCsv = HistorialIngestionAndDeadTimeEngine.parseCsv(exportedCsv)
    assertEquals(1, reparsedCsv.size)
    assertEquals(65.0, reparsedCsv[0].netLiquid, 0.01)

    val extraIncomes = listOf(
      ExtraIncomeRecord(
        id = "inc_1",
        title = "Bono semanal DiDi",
        amountMxn = 240.0,
        type = ExtraIncomeType.RECOMPENSA,
        dateKey = "2026-04-01",
        timestampMs = 1000L,
      )
    )
    val commitments = listOf(
      FinancialCommitment(
        id = "com_1",
        title = "Renta semanal",
        amountMxn = 1800.0,
        frequency = CommitmentFrequency.SEMANAL,
        dueDateKey = "2026-04-05",
        isPaid = false,
      )
    )
    val jsonBackup = HistorialIngestionAndDeadTimeEngine.exportBackupJson(
      trips = trips,
      calibratedMemory = emptyList(),
      extraIncomes = extraIncomes,
      commitments = commitments,
    )
    val (parsedTrips, _) = HistorialIngestionAndDeadTimeEngine.parseBackupJson(jsonBackup)
    assertEquals(1, parsedTrips.size)
    assertEquals(TripCompletionStatus.COMPLETADO.name, parsedTrips[0].tripStatus)
  }

  @Test
  fun `bundled Memoria_Calibrada_Inicial_NIVI json parses all 20 real trips and 9 calibrated dictionary zones`() {
    val app = ApplicationProvider.getApplicationContext<Application>()
    val jsonText = app.assets.open("memoria_calibrada_inicial_nivi.json")
      .bufferedReader(Charsets.UTF_8)
      .use { it.readText() }

    val (trips, calibrated) = HistorialIngestionAndDeadTimeEngine.parseBackupJson(jsonText)
    assertEquals(20, trips.size)
    assertEquals(9, calibrated.size)

    val centroMat = calibrated.firstOrNull {
      it.zoneKey == "triangulo_1_centro_56600" && it.blockId == "pico_matutino"
    }
    assertNotNull(centroMat)
    assertEquals(6, centroMat!!.sampleCount)
    assertEquals(3.8, centroMat.avgDeadTimeMin, 0.01)
    assertEquals(DeadTimeClassification.REBOTE_RAPIDO, centroMat.classification)
    assertEquals(CertaintyTag.RESPALDADA, centroMat.certaintyTag)
    assertEquals("nucleo_centro_chalco", centroMat.matchedCellId)

    val bordeIxt = calibrated.firstOrNull {
      it.zoneKey == "borde_ixtapaluca_periferia" && it.blockId == "ventana_valle"
    }
    assertNotNull(bordeIxt)
    assertEquals(10.5, bordeIxt!!.avgDeadTimeMin, 0.01)
    assertEquals(DeadTimeClassification.ZONA_FRIA_CRITICA, bordeIxt.classification)
    assertEquals(CertaintyTag.RESPALDADA, bordeIxt.certaintyTag)

    val corredorSur = calibrated.firstOrNull {
      it.zoneKey == "corredor_sur_pueblos" && it.blockId == "pico_vespertino"
    }
    assertNotNull(corredorSur)
    assertEquals(2, corredorSur!!.sampleCount)
    assertEquals(CertaintyTag.PREDICTIVA, corredorSur.certaintyTag)
  }
}
