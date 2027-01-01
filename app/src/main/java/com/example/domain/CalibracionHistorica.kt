package com.example.domain

/**
 * Memoria Base Pre-Entrenada de NIVI COPILOTO v16.2.
 * Constante en memoria (sin saturar SharedPreferences/localStorage) extraída de la
 * auditoría multi-cuenta completa de Chalco, Valle de Chalco e Ixtapaluca.
 */
data class CalibratedTriangulationPattern(
  val id: String,
  val name: String,
  val cycleNote: String,
  val nodes: List<String>,
  val anchorHints: List<String>,
  val strategy: String,
  val cellIds: Set<String>,
)

data class CalibratedCorridor(
  val id: String,
  val name: String,
  val places: List<String>,
  val rule: String,
  val cellIds: Set<String> = emptySet(),
)

data class CalibratedBlockSummary(
  val window: String,
  val name: String,
  val strategy: String,
)

data class HistoricalCalibrationMemory(
  val versionTag: String,
  val triangulacionOperativa: List<CalibratedTriangulationPattern>,
  val nucleoColonias: List<String>,
  val puntosAncla: List<String>,
  val corredoresPerifericos: List<CalibratedCorridor>,
  val bloquesHorarios: List<CalibratedBlockSummary>,
) {
  fun matchTriangulation(cellId: String): CalibratedTriangulationPattern? {
    return triangulacionOperativa.firstOrNull { cellId in it.cellIds }
  }

  fun matchCorridor(cellId: String): CalibratedCorridor? {
    return corredoresPerifericos.firstOrNull { cellId in it.cellIds }
  }
}

val CALIBRACION_HISTORICA_VICENTE = HistoricalCalibrationMemory(
  versionTag = "Auditoría Multi-Cuenta Chalco · Valle de Chalco · Ixtapaluca (Triangulación)",
  triangulacionOperativa = listOf(
    CalibratedTriangulationPattern(
      id = "triangulo_1_nucleo_central",
      name = "Triángulo 1 — Núcleo Central",
      cycleNote = "Máxima frecuencia · ciclos de 8–15 min · espera 4–6 min",
      nodes = listOf(
        "Casco de San Juan / Chalco Centro (56600)",
        "Emiliano Zapata (56608)",
        "La Conchita / Portal Chalco (56600)",
      ),
      anchorHints = listOf("Soriana Mercado Chalco", "Plaza Chalco", "Secundaria 110", "IACH"),
      strategy = "Rotación continua intra-núcleo con espera estratégica 4–6 min y motor apagado.",
      cellIds = setOf("nucleo_centro_chalco"),
    ),
    CalibratedTriangulationPattern(
      id = "triangulo_2_sur_oriente",
      name = "Triángulo 2 — Extensión Sur-Oriente",
      cycleNote = "Rebote rápido hacia el núcleo · espera 4–6 min",
      nodes = listOf(
        "Jardines de Chalco / Culturas de México (56607)",
        "Nueva San Antonio / Nueva San Isidro (56605)",
        "San Miguel Jacalones (56604) / Unión de Guadalupe (56606)",
      ),
      anchorHints = listOf("UMF 180 IMSS", "UMF 195 IMSS", "Primaria Ignacio Manuel Altamirano"),
      strategy = "Captura demanda residencial densa y encadena rebote inmediato hacia Chalco Centro.",
      cellIds = setOf("nucleo_jacalones_culturas"),
    ),
    CalibratedTriangulationPattern(
      id = "eje_troncal_alimentador",
      name = "Eje Troncal Alimentador",
      cycleNote = "Corredor comercial e industrial · rebote directo al centro",
      nodes = listOf(
        "La Bomba / Zona Industrial (56600/56500)",
        "Villas Chalco / San Sebastián (56600)",
        "Walmart / Krispy Kreme (Carr. México-Cuautla)",
      ),
      anchorHints = listOf("Walmart / Krispy Kreme", "HGZ No. 71 IMSS", "Secundaria 104", "Secundaria 856"),
      strategy = "Conecta clínicas IMSS, escuelas y plazas sobre Carr. México-Cuautla sin fugas vacías.",
      cellIds = setOf("nucleo_plaza_patio_chalco", "nucleo_solidaridad_chalco"),
    ),
  ),
  nucleoColonias = listOf(
    "Chalco Centro / Casco de San Juan (56600)",
    "Emiliano Zapata (56608)",
    "La Conchita / Portal Chalco (56600)",
    "La Bomba / Zona Industrial (56600/56500)",
    "Jardines de Chalco / Culturas de México (56607)",
    "San Miguel Jacalones (56604)",
    "Nueva San Antonio / Nueva San Isidro (56605)",
    "Unión de Guadalupe (56606)",
    "Villas Chalco (56600)",
    "San Sebastián (56600)",
    "Covadonga",
    "Granjas de Chalco",
    "Salitrería",
    "Tres Marías",
    "21 de Marzo",
    "Marco Antonio Sosa Balderas",
  ),
  puntosAncla = listOf(
    "Soriana Mercado Chalco",
    "Walmart / Krispy Kreme Chalco (Carr. México-Cuautla)",
    "Plaza Chalco",
    "HGZ No. 71 IMSS",
    "UMF 180 IMSS",
    "UMF 195 IMSS",
    "Secundaria 110",
    "Secundaria 856",
    "Secundaria 104",
    "Primaria Ignacio Manuel Altamirano",
    "IACH",
  ),
  corredoresPerifericos = listOf(
    CalibratedCorridor(
      id = "corr_ixtapaluca",
      name = "Corredor Ixtapaluca / Carr. México-Cuautla",
      places = listOf(
        "Santa Bárbara (56530)",
        "Hacienda Las Palmas I y II (56535)",
        "Geovillas Jesús María (56586)",
        "La Venta",
        "Pueblo Nuevo / Portal de la Luz (56644)",
        "San Marcos Huixtoco (56643)",
      ),
      rule = "Tolerancia máx 8 min sin viaje -> retorno al núcleo; exigir FORÁNEA en hora valle.",
      cellIds = setOf(
        "borde_santa_barbara",
        "borde_hacienda_palmas",
        "borde_geovillas_jesus_maria",
        "borde_pueblo_nuevo_huixtoco",
      ),
    ),
    CalibratedCorridor(
      id = "corr_sur_autopista",
      name = "Corredor Sur / Pueblos y Autopista",
      places = listOf(
        "San Gregorio Cuautzingo (56640)",
        "San Lucas Amalinalco / Paraje Altamirano (56641/56609)",
        "San Martín Cuautlalpan (56644)",
        "San Lorenzo Chimalpa (56625)",
        "San Pablo Atlazalpan (56620)",
        "San Mateo Huitzilzingo (56625/56624)",
        "Santa Catarina Ayotzingo (56623)",
        "Caseta Chalco Autopista México-Puebla",
      ),
      rule = "Tolerancia máx 8 min sin viaje -> retorno al núcleo; exigir FORÁNEA en hora valle.",
      cellIds = setOf(
        "borde_caseta_autopista",
        "borde_altamirano_san_lucas",
        "borde_cuautzingo_cuautlalpan",
        "borde_chimalpa",
        "borde_huitzilzingo_ayotzingo",
      ),
    ),
    CalibratedCorridor(
      id = "corr_valle_tlahuac",
      name = "Corredor Valle de Chalco / Tláhuac",
      places = listOf(
        "Providencia (56616)",
        "Xico / San Miguel Xico / María Isabel (56613/56615/56617)",
        "Darío Martínez (56619)",
        "Niños Héroes (56610)",
        "Alfredo Baranda",
        "Valle de los Volcanes",
        "Paseos de Chalco",
        "Los Héroes Chalco",
        "Tláhuac (56618)",
      ),
      rule = "Tolerancia máx 8 min sin viaje -> retorno al núcleo; exigir FORÁNEA en hora valle.",
      cellIds = setOf(
        "borde_los_heroes",
        "borde_valle_volcanes",
        "borde_paseos_chalco",
        "borde_providencia_xico",
        "borde_patio_valle",
        "borde_paradero_tlahuac",
      ),
    ),
  ),
  bloquesHorarios = listOf(
    CalibratedBlockSummary(
      window = "04:00 – 05:59",
      name = "Madrugada / Inversión Geográfica",
      strategy = "Nodos: San Pablo Atlazalpan, Chimalpa, Héroes Chalco, San Buenaventura (evitar Emiliano Zapata). Exigir ≥ $200/h, ≥ $10/km y viajes >20 min hacia autopista/CDMX.",
    ),
    CalibratedBlockSummary(
      window = "06:00 – 09:59",
      name = "Pico Matutino",
      strategy = "Nodos: Caseta Chalco, Puente Rojo, Av. Cuauhtémoc, Av. Tezozómoc (Valle), Caseta San Marcos Ixtapaluca. Racha limpia TVF (3 viajes) y prioridad $300/h hacia CDMX.",
    ),
    CalibratedBlockSummary(
      window = "10:00 – 12:59",
      name = "Valle Matutino",
      strategy = "Nodos: Centro Chalco, Mercado Acapol, Plaza Patio/Sendero, Hospital General, Av. Alfredo del Mazo. Motor apagado en anclas, exigir ≥ $160–$200/h y espera máx 7 min en calles secundarias.",
    ),
    CalibratedBlockSummary(
      window = "13:00 – 16:59",
      name = "Pico Escolar / Comida",
      strategy = "Nodos: Portal Chalco, La Bomba, Centro Valle/Xico, Galerías Ixtapaluca. Alta frecuencia de viajes cortos (8–14 min) en cuadrícula plana con candado estricto a periferia.",
    ),
    CalibratedBlockSummary(
      window = "17:00 – 20:59",
      name = "Pico Vespertino / Retorno",
      strategy = "Nodos: Paradero Santa Marta, Caseta Chalco, Puente Blanco, Av. Solidaridad, Los Héroes. Retorno dirigido, contraoferta +25% con tarjeta (0.899) y evitar trampa Valle de los Volcanes / San Lucas.",
    ),
    CalibratedBlockSummary(
      window = "21:00 – 03:59",
      name = "Noche / Cierre de Turno",
      strategy = "Nodos: avenidas iluminadas (Centro Chalco, Av. Cuauhtémoc, Blvd. Cuauhtémoc). Candado en bordes oscuros, exigir ≥ $250–$300/h y aplicar Corte Limpio al cierre.",
    ),
  ),
)
