package uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.resource

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest
import org.springframework.http.MediaType
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.test.context.ContextConfiguration
import org.springframework.test.context.bean.override.mockito.MockitoBean
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.post
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.helpers.activityEntity
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.service.AllocationsService
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.util.toModelPrisonerAllocations
import uk.gov.justice.hmpps.test.kotlin.auth.WithMockAuthUser

@WebMvcTest(controllers = [PrisonerAllocationController::class])
@ContextConfiguration(classes = [PrisonerAllocationController::class])
class PrisonerAllocationControllerTest : ControllerTestBase() {

  @MockitoBean
  private lateinit var service: AllocationsService

  @Test
  fun `prisoner allocations requires exactly ACTIVITY_HUB or ACTIVITY_ADMIN`() {
    val endpoint = PrisonerAllocationController::class.java.methods.single { it.name == "prisonerAllocations" }

    assertThat(endpoint.getAnnotation(PreAuthorize::class.java)?.value)
      .isEqualTo("hasAnyRole('ACTIVITY_HUB', 'ACTIVITY_ADMIN')")
  }

  @Test
  @WithMockAuthUser(roles = ["ACTIVITY_ADMIN"])
  fun `ACTIVITY_ADMIN can post prison numbers`() {
    val allocations = activityEntity().schedules().flatMap { it.allocations() }.toModelPrisonerAllocations()
    val prisonNumbers = allocations.map { it.prisonerNumber }.toSet()

    whenever(service.findByPrisonCodeAndPrisonerNumbers("MDI", prisonNumbers)).thenReturn(allocations)

    val response = mockMvc.postPrisonerNumbers("MDI", prisonNumbers)
      .andDo { print() }
      .andExpect { content { contentType(MediaType.APPLICATION_JSON_VALUE) } }
      .andExpect { status { isOk() } }
      .andReturn().response

    assertThat(response.contentAsString).isEqualTo(mapper.writeValueAsString(allocations))

    verify(service).findByPrisonCodeAndPrisonerNumbers("MDI", prisonNumbers)
  }

  @Test
  @WithMockAuthUser(roles = ["ACTIVITY_HUB"])
  fun `ACTIVITY_HUB can post prison numbers`() {
    whenever(service.findByPrisonCodeAndPrisonerNumbers("MDI", emptySet())).thenReturn(emptyList())

    mockMvc.postPrisonerNumbers("MDI", emptySet())
      .andExpect { status { isOk() } }
  }

  @Test
  @WithMockAuthUser(roles = ["PRISON"])
  fun `PRISON cannot post prison numbers`() {
    mockMvc.postPrisonerNumbers("MDI", emptySet())
      .andExpect { status { isForbidden() } }
  }

  private fun MockMvc.postPrisonerNumbers(prisonCode: String, prisonerNumbers: Collection<String>) = post("/prisons/$prisonCode/prisoner-allocations") {
    content = mapper.writeValueAsString(prisonerNumbers)
    contentType = MediaType.APPLICATION_JSON
  }
}
