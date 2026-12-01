package uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.integration

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.http.MediaType
import org.springframework.test.context.jdbc.Sql
import org.springframework.test.web.reactive.server.expectBody
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.resource.ROLE_HMPPS_INTEGRATION_API
import java.time.LocalDate

class AppointmentIdsIntegrationTest : ActivitiesIntegrationTestBase() {

  @Sql("classpath:test_data/seed-appointment-group-repeat-id-5.sql")
  @Test
  fun `returns paged appointment IDs filtered by prisoner prison location and date range`() {
    val fromDate = LocalDate.now().minusDays(4)
    val toDate = LocalDate.now().plusDays(20)

    val firstPage = getAppointmentIds(fromDate, toDate, "prisonerNumber=A1234BC&prisonCode=TPR&locationId=44444444-1111-2222-3333-444444444444&page=0&size=2")
    val secondPage = getAppointmentIds(fromDate, toDate, "prisonerNumber=A1234BC&prisonCode=TPR&locationId=44444444-1111-2222-3333-444444444444&page=1&size=2")

    assertThat(firstPage.content).containsExactly(10L, 11L)
    assertThat(firstPage.page.totalElements).isEqualTo(4)
    assertThat(secondPage.content).containsExactly(12L, 13L)
    assertThat(
      getAppointmentIds(fromDate, toDate, "prisonerNumber=B2345CD").content,
    ).containsExactly(10L, 11L, 12L, 13L)
    assertThat(getAppointmentIds(fromDate, toDate, "prisonerNumber=Z9999ZZ").content).isEmpty()
  }

  @Test
  fun `rejects invalid date range and requires integration API role`() {
    webTestClient.get()
      .uri("/integration-api/appointments/ids?fromDate=2026-11-02&toDate=2026-11-01")
      .headers(setAuthorisationAsClient(roles = listOf(ROLE_HMPPS_INTEGRATION_API)))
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
    .headers(setAuthorisationAsClient(roles = listOf(ROLE_HMPPS_INTEGRATION_API)))
    .exchange()
    .expectStatus().isOk
    .expectBody<IdsResponse>()
    .returnResult().responseBody!!

  data class IdsResponse(val content: List<Long>, val page: PageMetadata)

  data class PageMetadata(val size: Int, val number: Int, val totalElements: Long, val totalPages: Int)
}
