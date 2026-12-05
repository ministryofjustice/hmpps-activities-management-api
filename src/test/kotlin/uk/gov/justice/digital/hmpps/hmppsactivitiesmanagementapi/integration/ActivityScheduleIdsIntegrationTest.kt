package uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.integration

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.test.context.jdbc.Sql
import org.springframework.test.web.reactive.server.expectBody
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.repository.ActivityRepository
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.repository.ActivityScheduleRepository
import java.time.LocalDate

class ActivityScheduleIdsIntegrationTest : ActivitiesIntegrationTestBase() {

  @Autowired
  private lateinit var activityScheduleRepository: ActivityScheduleRepository

  @Autowired
  private lateinit var activityRepository: ActivityRepository

  @Sql("classpath:test_data/seed-activity-id-1.sql")
  @Test
  fun `returns paged schedule IDs ordered by ID`() {
    val firstPage = getScheduleIds("page=0&size=2")
    val secondPage = getScheduleIds("page=1&size=2")

    assertThat(firstPage.content).containsExactly(1L, 2L)
    assertThat(secondPage.content).containsExactly(4L)
  }

  @Sql("classpath:test_data/seed-activity-id-1.sql")
  @Test
  fun `date range filters schedule start dates inclusively`() {
    assertThat(getScheduleIds(fromDate = "2022-10-10", toDate = "2022-10-10").content).containsExactly(1L)
    assertThat(getScheduleIds(fromDate = "2022-10-11", toDate = "2022-10-11").content).containsExactly(4L)
  }

  @Sql("classpath:test_data/seed-activity-id-1.sql")
  @Test
  fun `rejects an invalid date range and unsupported sort`() {
    getScheduleIds(fromDate = "2026-11-02", toDate = "2026-11-01", expectedStatus = 400)
    getScheduleIds(filters = "sort=prisonCode", expectedStatus = 400)
  }

  @Test
  fun `requires the integration API role`() {
    webTestClient.get()
      .uri("/integrations/schedules/activity-schedules/ids?fromDate=2026-11-01&toDate=2026-11-30")
      .headers(setAuthorisationAsClient(roles = listOf("ACTIVITY_ADMIN")))
      .exchange()
      .expectStatus().isForbidden
  }

  private fun getScheduleIds(
    filters: String = "",
    fromDate: String = "2022-10-10",
    toDate: String = LocalDate.now().toString(),
    expectedStatus: Int = 200,
  ): IdsResponse {
    val response = webTestClient.get()
      .uri("/integrations/schedules/activity-schedules/ids?fromDate=$fromDate&toDate=$toDate&$filters")
      .accept(MediaType.APPLICATION_JSON)
      .headers(setAuthorisationAsClient(roles = listOf("ACTIVITIES__HMPPS_INTEGRATION_API")))
      .exchange()
      .expectStatus().value { assertThat(it).isEqualTo(expectedStatus) }

    return if (expectedStatus == 200) {
      response.expectBody<IdsResponse>().returnResult().responseBody!!
        .also { assertThat(it.content).doesNotHaveDuplicates() }
    } else {
      IdsResponse(emptyList(), 0, 0, true, true, 0, true)
    }
  }

  data class IdsResponse(
    val content: List<Long>,
    val size: Int,
    val number: Int,
    val first: Boolean,
    val last: Boolean,
    val numberOfElements: Int,
    val empty: Boolean,
  )
}
