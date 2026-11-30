package uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.service

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.springframework.data.domain.PageImpl
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Pageable
import org.springframework.data.domain.Sort
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.repository.ActivityScheduleRepository
import java.time.LocalDate
import java.util.UUID

class ActivityScheduleSearchServiceTest {

  private val repository: ActivityScheduleRepository = mock()
  private val service = ActivityScheduleSearchService(repository)

  @Test
  fun `searches schedule IDs with trimmed filters and a stable sort`() {
    val fromDate = LocalDate.parse("2026-11-01")
    val toDate = LocalDate.parse("2026-11-30")
    val locationId = UUID.fromString("9485cf4a-750b-4d74-b594-59bacbcda247")
    whenever(repository.findActivityScheduleIdsBy(any(), any(), any(), any(), any(), any(), any()))
      .thenReturn(PageImpl(listOf(1L)))

    val response = service.searchForActivityScheduleIds(
      fromDate = fromDate,
      toDate = toDate,
      prisonCode = " MDI ",
      prisonerNumber = " A1234AA ",
      locationId = locationId,
      activityCategoryCode = " SAA_EDUCATION ",
      pageable = PageRequest.of(0, 20, Sort.by(Sort.Order.desc("startDate"))),
    )

    assertThat(response.content).containsExactly(1L)
    val pageable = argumentCaptor<Pageable>()
    verify(repository).findActivityScheduleIdsBy(
      eq(fromDate),
      eq(toDate),
      eq("MDI"),
      eq("A1234AA"),
      eq(locationId),
      eq("SAA_EDUCATION"),
      pageable.capture(),
    )
    assertThat(pageable.firstValue.sort.map { it.property }).containsExactly("startDate", "activityScheduleId")
  }

  @Test
  fun `rejects a to date before the from date`() {
    assertThatThrownBy {
      service.searchForActivityScheduleIds(
        fromDate = LocalDate.parse("2026-11-02"),
        toDate = LocalDate.parse("2026-11-01"),
        prisonCode = null,
        prisonerNumber = null,
        locationId = null,
        activityCategoryCode = null,
        pageable = PageRequest.of(0, 20),
      )
    }.isInstanceOf(IllegalArgumentException::class.java)
      .hasMessage("To date must be on or after the from date")
  }

  @Test
  fun `rejects an unsupported sort property`() {
    assertThatThrownBy {
      service.searchForActivityScheduleIds(
        fromDate = LocalDate.parse("2026-11-01"),
        toDate = LocalDate.parse("2026-11-30"),
        prisonCode = null,
        prisonerNumber = null,
        locationId = null,
        activityCategoryCode = null,
        pageable = PageRequest.of(0, 20, Sort.by("prisonCode")),
      )
    }.isInstanceOf(IllegalArgumentException::class.java)
      .hasMessage("Invalid sort property 'prisonCode'")
  }
}
