package uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.service

import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Pageable
import org.springframework.data.domain.Sort
import org.springframework.data.web.PagedModel
import org.springframework.stereotype.Service
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.repository.ActivityScheduleRepository
import java.time.LocalDate
import java.util.UUID

@Service
class ActivityScheduleSearchService(private val repository: ActivityScheduleRepository) {

  private companion object {
    const val ACTIVITY_SCHEDULE_ID = "activityScheduleId"
    val SORTABLE_PROPERTIES = setOf(ACTIVITY_SCHEDULE_ID, "startDate")
  }

  fun searchForActivityScheduleIds(
    fromDate: LocalDate,
    toDate: LocalDate,
    prisonCode: String?,
    prisonerNumber: String?,
    locationId: UUID?,
    activityCategoryCode: String?,
    pageable: Pageable,
  ): PagedModel<Long> {
    require(toDate >= fromDate) { "To date must be on or after the from date" }
    pageable.sort.forEach { require(it.property in SORTABLE_PROPERTIES) { "Invalid sort property '${it.property}'" } }

    val sort = pageable.sort
      .takeIf { it.getOrderFor(ACTIVITY_SCHEDULE_ID) != null }
      ?: pageable.sort.and(Sort.by(ACTIVITY_SCHEDULE_ID))

    return PagedModel(
      repository.findActivityScheduleIdsBy(
        fromDate = fromDate,
        toDate = toDate,
        prisonCode = prisonCode?.nullIfBlank(),
        prisonerNumber = prisonerNumber?.nullIfBlank(),
        locationId = locationId,
        activityCategoryCode = activityCategoryCode?.nullIfBlank(),
        pageable = PageRequest.of(pageable.pageNumber, pageable.pageSize, sort),
      ),
    )
  }

  private fun String?.nullIfBlank() = this?.trim()?.takeIf { it.isNotEmpty() }
}
