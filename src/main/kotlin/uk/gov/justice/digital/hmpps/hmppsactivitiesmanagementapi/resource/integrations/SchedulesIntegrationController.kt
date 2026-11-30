package uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.resource.integrations

import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.Parameter
import io.swagger.v3.oas.annotations.Parameters
import io.swagger.v3.oas.annotations.enums.ParameterIn
import io.swagger.v3.oas.annotations.media.ArraySchema
import io.swagger.v3.oas.annotations.media.Content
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
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.service.ActivityScheduleSearchService
import java.time.LocalDate
import java.util.UUID

@Tag(name = "Integrations - schedules")
@RestController
@RequestMapping(value = ["integrations/schedules"], produces = [MediaType.APPLICATION_JSON_VALUE])
class SchedulesIntegrationController(private val searchService: ActivityScheduleSearchService) {

  @Operation(
    summary = "Return a paged list of activity schedule IDs matching the supplied criteria",
    description = "The date range is mandatory and matches schedule start dates inclusively. All other filters are optional and combined with AND.",
  )
  @GetMapping("/activity-schedules/ids")
  @Parameters(
    Parameter(name = "page", `in` = ParameterIn.QUERY, description = "Zero-based page index (0..N)", schema = Schema(type = "integer", defaultValue = "0")),
    Parameter(name = "size", `in` = ParameterIn.QUERY, description = "The size of the page to be returned", schema = Schema(type = "integer", defaultValue = "20")),
    Parameter(
      name = "sort",
      `in` = ParameterIn.QUERY,
      description = "Sort criteria in the format property,(asc|desc). Sortable properties: activityScheduleId, startDate. Defaults to activityScheduleId,asc. If activityScheduleId is not explicitly specified, it is automatically appended as a secondary sort key in ascending order.",
      array = ArraySchema(schema = Schema(type = "string")),
    ),
  )
  @ApiResponses(
    value = [
      ApiResponse(
        responseCode = "200",
        description = "A paginated list of matching activity schedule IDs",
        content = [
          Content(
            schema = Schema(implementation = PagedModel::class),
          ),
        ],
      ),
      ApiResponse(responseCode = "400", description = "Invalid request parameters"),
    ],
  )
  @PreAuthorize("hasAnyRole('ACTIVITIES__HMPPS_INTEGRATION_API')")
  fun findActivityScheduleIds(
    @RequestParam
    @Parameter(description = "The earliest schedule start date in ISO format (YYYY-MM-DD)", example = "2026-11-01", required = true)
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    fromDate: LocalDate,
    @RequestParam
    @Parameter(description = "The latest schedule start date in ISO format (YYYY-MM-DD)", example = "2026-11-30", required = true)
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    toDate: LocalDate,
    @RequestParam(required = false)
    @Parameter(description = "The prison code", example = "MDI")
    prisonCode: String?,
    @RequestParam(required = false)
    @Parameter(description = "The prisoner number", example = "A1234AA")
    prisonerNumber: String?,
    @RequestParam(required = false)
    @Parameter(description = "The DPS location ID", example = "9485cf4a-750b-4d74-b594-59bacbcda247")
    locationId: UUID?,
    @RequestParam(required = false)
    @Parameter(description = "The activity category code", example = "SAA_EDUCATION")
    activityCategoryCode: String?,
    @ParameterObject
    @PageableDefault(size = 20, page = 0, direction = Sort.Direction.ASC, sort = ["activityScheduleId"])
    pageable: Pageable,
  ): PagedModel<Long> = searchService.searchForActivityScheduleIds(
    fromDate = fromDate,
    toDate = toDate,
    prisonCode = prisonCode,
    prisonerNumber = prisonerNumber,
    locationId = locationId,
    activityCategoryCode = activityCategoryCode,
    pageable = pageable,
  )
}
