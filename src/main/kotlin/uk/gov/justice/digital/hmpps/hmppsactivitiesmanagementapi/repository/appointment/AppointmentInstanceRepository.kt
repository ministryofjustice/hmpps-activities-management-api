package uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.repository.appointment

import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.Query
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.entity.appointment.AppointmentInstance
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.repository.ReadOnlyRepository
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID
import org.springframework.stereotype.Repository as RepositoryAnnotation

@RepositoryAnnotation
interface AppointmentInstanceRepository : ReadOnlyRepository<AppointmentInstance, Long> {
  @Query(
    value = """
      SELECT DISTINCT ai.appointmentId
      FROM AppointmentInstance ai
      WHERE ai.appointmentDate BETWEEN :fromDate AND :toDate
        AND (:prisonerNumber IS NULL OR ai.prisonerNumber = :prisonerNumber)
        AND (:prisonCode IS NULL OR ai.prisonCode = :prisonCode)
        AND (:locationId IS NULL OR ai.dpsLocationId = :locationId)
    """,
    countQuery = """
      SELECT COUNT(DISTINCT ai.appointmentId)
      FROM AppointmentInstance ai
      WHERE ai.appointmentDate BETWEEN :fromDate AND :toDate
        AND (:prisonerNumber IS NULL OR ai.prisonerNumber = :prisonerNumber)
        AND (:prisonCode IS NULL OR ai.prisonCode = :prisonCode)
        AND (:locationId IS NULL OR ai.dpsLocationId = :locationId)
    """,
  )
  fun findAppointmentIdsBy(
    fromDate: LocalDate,
    toDate: LocalDate,
    prisonerNumber: String?,
    prisonCode: String?,
    locationId: UUID?,
    pageable: Pageable,
  ): Page<Long>

  @Query(
    value =
    "FROM AppointmentInstance ai " +
      "WHERE ai.bookingId = :bookingId" +
      "  AND ai.appointmentDate BETWEEN :startDate AND :endDate",
  )
  fun findByBookingIdAndDateRange(bookingId: Long, startDate: LocalDate, endDate: LocalDate): List<AppointmentInstance>

  @Query(
    value =
    "FROM AppointmentInstance ai " +
      "WHERE ai.prisonCode = :prisonCode" +
      "  AND ai.prisonerNumber IN :prisonerNumbers" +
      "  AND ai.appointmentDate = :date" +
      "  AND ai.startTime BETWEEN :earliestStartTime AND :latestStartTime",
  )
  fun findByPrisonCodeAndPrisonerNumberAndDateAndTime(
    prisonCode: String,
    prisonerNumbers: Set<String>,
    date: LocalDate,
    earliestStartTime: LocalTime,
    latestStartTime: LocalTime,
  ): List<AppointmentInstance>

  @Query(
    value =
    "FROM AppointmentInstance ai " +
      "WHERE ai.prisonCode = :prisonCode" +
      "  AND ai.prisonerNumber = :prisonerNumber" +
      "  AND ai.appointmentDate >= CURRENT_DATE " +
      "  AND ((ai.appointmentDate > CURRENT_DATE) OR ai.startTime > CURRENT_TIME)",
  )
  fun findByPrisonCodeAndPrisonerNumberFromNow(
    prisonCode: String,
    prisonerNumber: String,
  ): List<AppointmentInstance>

  @Query(
    value =
    "FROM AppointmentInstance ai " +
      "WHERE ai.prisonCode = :prisonCode" +
      "  AND ai.internalLocationId IN :internalLocationIds" +
      "  AND ai.appointmentDate = :date" +
      "  AND ai.startTime BETWEEN :earliestStartTime AND :latestStartTime",
  )
  fun findByPrisonCodeAndInternalLocationIdsAndDateAndTime(
    prisonCode: String,
    internalLocationIds: Set<Long>,
    date: LocalDate,
    earliestStartTime: LocalTime,
    latestStartTime: LocalTime,
  ): List<AppointmentInstance>
}
