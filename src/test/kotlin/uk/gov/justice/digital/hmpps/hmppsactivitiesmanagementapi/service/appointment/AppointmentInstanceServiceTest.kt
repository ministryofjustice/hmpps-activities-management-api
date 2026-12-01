package uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.service.appointment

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
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.repository.appointment.AppointmentInstanceRepository
import java.time.LocalDate
import java.util.UUID

class AppointmentInstanceServiceTest {

  private val repository: AppointmentInstanceRepository = mock()
  private val service = AppointmentInstanceService(repository)

  @Test
  fun `searches distinct appointment IDs using trimmed criteria and stable sorting`() {
    val fromDate = LocalDate.parse("2026-11-01")
    val toDate = LocalDate.parse("2026-11-30")
    val locationId = UUID.fromString("9485cf4a-750b-4d74-b594-59bacbcda247")
    whenever(repository.findAppointmentIdsBy(any(), any(), any(), any(), any(), any()))
      .thenReturn(PageImpl(listOf(10L)))

    val result = service.searchForAppointmentIds(
      fromDate = fromDate,
      toDate = toDate,
      prisonerNumber = " A1234AA ",
      prisonCode = " MDI ",
      locationId = locationId,
      pageable = PageRequest.of(0, 20, Sort.by("appointmentId")),
    )

    assertThat(result.content).containsExactly(10L)
    val pageable = argumentCaptor<Pageable>()
    verify(repository).findAppointmentIdsBy(
      eq(fromDate),
      eq(toDate),
      eq("A1234AA"),
      eq("MDI"),
      eq(locationId),
      pageable.capture(),
    )
    assertThat(pageable.firstValue.sort.getOrderFor("appointmentId")).isNotNull
  }

  @Test
  fun `rejects a to date before the from date`() {
    assertThatThrownBy {
      service.searchForAppointmentIds(
        fromDate = LocalDate.parse("2026-11-02"),
        toDate = LocalDate.parse("2026-11-01"),
        prisonerNumber = null,
        prisonCode = null,
        locationId = null,
        pageable = PageRequest.of(0, 20),
      )
    }.isInstanceOf(IllegalArgumentException::class.java)
      .hasMessage("To date must be on or after the from date")
  }

  @Test
  fun `rejects unsupported sort property`() {
    assertThatThrownBy {
      service.searchForAppointmentIds(
        fromDate = LocalDate.parse("2026-11-01"),
        toDate = LocalDate.parse("2026-11-30"),
        prisonerNumber = null,
        prisonCode = null,
        locationId = null,
        pageable = PageRequest.of(0, 20, Sort.by("appointmentDate")),
      )
    }.isInstanceOf(IllegalArgumentException::class.java)
      .hasMessage("Invalid sort property 'appointmentDate'")
  }
}
