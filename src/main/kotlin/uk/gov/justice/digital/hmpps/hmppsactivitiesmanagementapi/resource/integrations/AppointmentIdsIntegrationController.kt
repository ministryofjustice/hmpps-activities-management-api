package uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.resource.integrations

import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.Parameter
import io.swagger.v3.oas.annotations.Parameters
import io.swagger.v3.oas.annotations.enums.ParameterIn
import io.swagger.v3.oas.annotations.media.ArraySchema
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.responses.ApiResponses
import io.swagger.v3.oas.annotations.tags.Tag
import org.springdoc.core.annotations.ParameterObject
import org.springframework.data.domain.Pageable
import org.springframework.data.domain.Sort
import org.springframework.data.web.PageableDefault
import org.springframework.data.web.PagedModel
import org.springframework.format.annotation.DateTimeFormat
import org.springframework.http.MediaType
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.service.appointment.AppointmentInstanceService
import java.time.LocalDate
import java.util.UUID

@Tag(name = "Integrations - appointments")
@RestController
@RequestMapping(value = ["/integration-api/appointments"], produces = [MediaType.APPLICATION_JSON_VALUE])
class AppointmentIdsIntegrationController(private val appointmentInstanceService: AppointmentInstanceService) {

  @Operation(
    summary = "Return a paged list of appointment IDs matching the supplied criteria",
    description = "The date range is mandatory and inclusive. All other filters are optional and combined with AND. " +
      "IDs are distinct appointment IDs, even when an appointment has multiple attendees.",
  )
  @GetMapping("/ids")
  @Parameters(
    Parameter(name = "page", `in` = ParameterIn.QUERY, description = "Zero-based page index (0..N)", schema = Schema(type = "integer", defaultValue = "0")),
    Parameter(name = "size", `in` = ParameterIn.QUERY, description = "The size of the page to be returned", schema = Schema(type = "integer", defaultValue = "20")),
    Parameter(
      name = "sort",
      `in` = ParameterIn.QUERY,
      description = "Sort criteria in the format appointmentId,(asc|desc). Defaults to appointmentId,asc.",
      array = ArraySchema(schema = Schema(type = "string")),
    ),
  )
  @ApiResponses(
    value = [
      ApiResponse(responseCode = "200", description = "A paginated list of matching appointment IDs"),
      ApiResponse(responseCode = "400", description = "Invalid request parameters"),
    ],
  )
  @PreAuthorize("hasRole('ACTIVITIES__HMPPS_INTEGRATION_API')")
  fun findAppointmentIds(
    @RequestParam
    @Parameter(description = "The earliest appointment date in ISO format (YYYY-MM-DD)", example = "2026-11-01", required = true)
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    fromDate: LocalDate,
    @RequestParam
    @Parameter(description = "The latest appointment date in ISO format (YYYY-MM-DD)", example = "2026-11-30", required = true)
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    toDate: LocalDate,
    @RequestParam(required = false)
    @Parameter(description = "The prisoner number", example = "A1234AA")
    prisonerNumber: String?,
    @RequestParam(required = false)
    @Parameter(description = "The prison code", example = "MDI")
    prisonCode: String?,
    @RequestParam(required = false)
    @Parameter(description = "The DPS location ID", example = "9485cf4a-750b-4d74-b594-59bacbcda247")
    locationId: UUID?,
    @ParameterObject
    @PageableDefault(size = 20, page = 0, direction = Sort.Direction.ASC, sort = ["appointmentId"])
    pageable: Pageable,
  ): PagedModel<Long> = appointmentInstanceService.searchForAppointmentIds(
    fromDate = fromDate,
    toDate = toDate,
    prisonerNumber = prisonerNumber,
    prisonCode = prisonCode,
    locationId = locationId,
    pageable = pageable,
  )
}
