package uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.service.appointment

import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Pageable
import org.springframework.data.domain.Sort
import org.springframework.data.web.PagedModel
import org.springframework.stereotype.Service
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.model.AppointmentInstance
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.repository.appointment.AppointmentInstanceRepository
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.repository.findOrThrowNotFound
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.util.checkCaseloadAccess
import java.time.LocalDate
import java.util.UUID

@Service
class AppointmentInstanceService(private val appointmentInstanceRepository: AppointmentInstanceRepository) {

  private companion object {
    const val APPOINTMENT_ID = "appointmentId"
  }

  fun searchForAppointmentIds(
    fromDate: LocalDate,
    toDate: LocalDate,
    prisonerNumber: String?,
    prisonCode: String?,
    locationId: UUID?,
    pageable: Pageable,
  ): PagedModel<Long> {
    require(toDate >= fromDate) { "To date must be on or after the from date" }
    pageable.sort.forEach { require(it.property == APPOINTMENT_ID) { "Invalid sort property '${it.property}'" } }

    val sort = pageable.sort.takeIf { it.isSorted } ?: Sort.by(APPOINTMENT_ID)

    return PagedModel(
      appointmentInstanceRepository.findAppointmentIdsBy(
        fromDate = fromDate,
        toDate = toDate,
        prisonerNumber = prisonerNumber?.nullIfBlank(),
        prisonCode = prisonCode?.nullIfBlank(),
        locationId = locationId,
        pageable = PageRequest.of(pageable.pageNumber, pageable.pageSize, sort),
      ),
    )
  }

  fun getAppointmentInstanceById(appointmentInstanceId: Long): AppointmentInstance {
    val appointmentInstance = appointmentInstanceRepository.findOrThrowNotFound(appointmentInstanceId).toModel()
    checkCaseloadAccess(appointmentInstance.prisonCode)

    return appointmentInstance
  }

  private fun String?.nullIfBlank() = this?.trim()?.takeIf { it.isNotEmpty() }
}
