package id.esseckers.pursuitofwind.data.internal.mapping

import id.esseckers.pursuitofwind.contract.WindReportDto
import id.esseckers.pursuitofwind.engine.model.SpotId

/** An answer the server has not confirmed yet. [key] stays the same for every attempt, so it is kept there once. */
internal data class UnsentWindReport(
    val spotId: SpotId,
    val key: String,
    val report: WindReportDto,
)
