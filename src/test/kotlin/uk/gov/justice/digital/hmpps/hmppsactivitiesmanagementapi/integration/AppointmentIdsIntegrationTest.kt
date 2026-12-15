package uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.integration

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.http.MediaType
import org.springframework.test.context.jdbc.Sql
import org.springframework.test.web.reactive.server.expectBody
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.resource.APPOINTMENTS__APPOINTMENTS_INSTANCE_SEARCH
import java.time.LocalDate

class AppointmentIdsIntegrationTest : ActivitiesIntegrationTestBase() {

  @Sql("classpath:test_data/seed-appointment-group-repeat-id-5.sql")
  @Test
  fun `returns paged appointment IDs filtered by prisoner and date range`() {
    val fromDate = LocalDate.now().minusDays(4)
    val toDate = LocalDate.now().plusDays(20)

    val firstPage = getAppointmentIds(fromDate, toDate, "prisonerNumber=A1234BC&prisonCode=TPR&page=0&size=2")
    val secondPage = getAppointmentIds(fromDate, toDate, "prisonerNumber=A1234BC&prisonCode=TPR&page=1&size=2")

    assertThat(firstPage.content).containsExactly(20L, 22L)
    assertThat(firstPage.first).isTrue()
    assertThat(firstPage.last).isFalse()

    assertThat(secondPage.first).isFalse()
    assertThat(secondPage.last).isTrue()
    assertThat(secondPage.content).containsExactly(24L, 26L)
    assertThat(
      getAppointmentIds(fromDate, toDate, "prisonerNumber=A1234BC").content,
    ).containsExactly(20L, 22L, 24L, 26L)
    assertThat(
      getAppointmentIds(
        fromDate,
        toDate,
        "prisonerNumber=B2345CD",
      ).content,
    ).containsExactly(21L, 23L, 25L, 27L)
    assertThat(getAppointmentIds(fromDate, toDate, "prisonerNumber=Z9999ZZ").content).isEmpty()
  }

  @Test
  fun `rejects invalid date range and requires integration API role`() {
    webTestClient.get()
      .uri("/integration-api/appointments/ids?fromDate=2026-11-02&toDate=2026-11-01")
      .headers(setAuthorisationAsClient(roles = listOf(APPOINTMENTS__APPOINTMENTS_INSTANCE_SEARCH)))
      .exchange()
      .expectStatus().isBadRequest

    webTestClient.get()
      .uri("/integration-api/appointments/ids?fromDate=2026-11-01&toDate=2026-11-30")
      .headers(setAuthorisationAsClient(roles = listOf("ACTIVITY_ADMIN")))
      .exchange()
      .expectStatus().isForbidden
  }

  private fun getAppointmentIds(
    fromDate: LocalDate,
    toDate: LocalDate,
    filters: String,
  ): IdsResponse = webTestClient.get()
    .uri("/integration-api/appointments/ids?fromDate=$fromDate&toDate=$toDate&$filters")
    .accept(MediaType.APPLICATION_JSON)
    .headers(setAuthorisationAsClient(roles = listOf(APPOINTMENTS__APPOINTMENTS_INSTANCE_SEARCH)))
    .exchange()
    .expectStatus().isOk
    .expectBody<IdsResponse>()
    .returnResult().responseBody!!

  data class IdsResponse(
    val content: List<Long>,
    val first: Boolean,
    val last: Boolean,
    val size: Int,
    val number: Int,
  )
}
