package uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.service

import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule
import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import com.microsoft.applicationinsights.TelemetryClient
import jakarta.persistence.EntityNotFoundException
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.Arguments
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.MethodSource
import org.mockito.ArgumentMatchers.anyList
import org.mockito.MockitoAnnotations.openMocks
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.verifyNoMoreInteractions
import org.mockito.kotlin.whenever
import reactor.core.publisher.Mono
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.client.prisonapi.api.PrisonApiClient
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.client.prisonapi.overrides.ReferenceCode
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.client.prisonersearchapi.api.PrisonerSearchApiClient
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.common.TimeSlot
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.common.toPrisonerNumber
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.entity.ActivityScheduleChangeImpact
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.entity.ActivityState
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.entity.Attendance
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.entity.ScheduledInstance
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.entity.refdata.ActivityCategory
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.entity.refdata.PrisonRegime
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.entity.refdata.PrisonRegimeDaysOfWeek
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.entity.toModel
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.entity.toModelLite
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.helpers.MOORLAND_PRISON_CODE
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.helpers.PENTONVILLE_PRISON_CODE
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.helpers.TimeSource
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.helpers.activityCategory
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.helpers.activityCategory2
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.helpers.activityCreateRequest
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.helpers.activityEntity
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.helpers.activityPayCreateRequest
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.helpers.activityPayHistory
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.helpers.activityPayHistoryCreateRequest
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.helpers.activitySchedule
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.helpers.activitySummary
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.helpers.containsExactly
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.helpers.eligibilityRuleFemale
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.helpers.eligibilityRuleOver21
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.helpers.eventOrganiser
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.helpers.eventTier
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.helpers.foundationTier
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.helpers.hasSize
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.helpers.isBool
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.helpers.isEqualTo
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.helpers.locationDetails
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.helpers.lowPayBand
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.helpers.notInWorkCategory
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.helpers.prisonPayBand
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.helpers.prisonPayBandsLowMediumHigh
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.helpers.prisonRegime
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.helpers.read
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.helpers.rotlCategory
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.helpers.runEveryDayOfWeek
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.model.Slot
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.model.request.ActivityCreateRequest
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.model.request.ActivityPayCreateRequest
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.model.request.ActivityUpdateRequest
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.repository.ActivityPayHistoryRepository
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.repository.ActivityRepository
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.repository.ActivityScheduleChangeImpactRepository
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.repository.ActivityScheduleRepository
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.repository.ActivitySummaryRepository
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.repository.refdata.ActivityCategoryRepository
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.repository.refdata.EligibilityRuleRepository
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.repository.refdata.EventOrganiserRepository
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.repository.refdata.EventTierRepository
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.repository.refdata.PrisonPayBandRepository
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.repository.refdata.PrisonRegimeRepository
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.service.events.OutboundEvent
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.service.events.OutboundEventsService
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.service.refdata.BankHolidayService
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.service.refdata.PrisonRegimeService
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.telemetry.ACTIVITY_ID_PROPERTY_KEY
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.telemetry.ACTIVITY_NAME_PROPERTY_KEY
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.telemetry.EVENT_ORGANISER_PROPERTY_KEY
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.telemetry.EVENT_TIER_PROPERTY_KEY
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.telemetry.INTERNAL_LOCATION_DESCRIPTION_PROPERTY_KEY
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.telemetry.PRISON_CODE_PROPERTY_KEY
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.telemetry.TelemetryEvent
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.telemetry.activityMetricsMap
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.util.CaseloadAccessException
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.util.addCaseloadIdToRequestHeader
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.util.clearCaseloadIdFromRequestHeader
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.util.transform
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.TemporalAdjusters
import java.util.*
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.entity.Activity as ActivityEntity
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.entity.refdata.EligibilityRule as EligibilityRuleEntity

class ActivityServiceTest {
  private val activityRepository: ActivityRepository = mock()
  private val activitySummaryRepository: ActivitySummaryRepository = mock()
  private val activityCategoryRepository: ActivityCategoryRepository = mock()
  private val eventTierRepository: EventTierRepository = mock()
  private val eventOrganiserRepository: EventOrganiserRepository = mock()
  private val eligibilityRuleRepository: EligibilityRuleRepository = mock()
  private val activityScheduleRepository: ActivityScheduleRepository = mock()
  private val prisonPayBandRepository: PrisonPayBandRepository = mock()
  private val activityPayHistoryRepository: ActivityPayHistoryRepository = mock()
  private val prisonApiClient: PrisonApiClient = mock()
  private val prisonerSearchApiClient: PrisonerSearchApiClient = mock()
  private val prisonRegimeRepository: PrisonRegimeRepository = mock()
  private val prisonRegimeService: PrisonRegimeService = PrisonRegimeService(
    prisonRegimeRepository = prisonRegimeRepository,
    prisonPayBandRepository = prisonPayBandRepository,
    eventPriorityRepository = mock(),
  )
  private val bankHolidayService: BankHolidayService = mock()
  private val outboundEventsService: OutboundEventsService = mock()
  private val telemetryClient: TelemetryClient = mock()
  private val locationService: LocationService = mock()
  private val allocationsService: AllocationsService = mock()
  private val manageAttendancesService: ManageAttendancesService = mock()
  private val activityScheduleChangeImpactRepository: ActivityScheduleChangeImpactRepository = mock()

  private val educationLevel = ReferenceCode(
    domain = "EDU_LEVEL",
    code = "1",
    description = "Reading Measure 1.0",
    parentCode = "STL",
    activeFlag = "Y",
    listSeq = 6,
    systemDataFlag = "N",
  )

  private val studyArea = ReferenceCode(
    domain = "STUDY_AREA",
    code = "ENGLA",
    description = "English Language",
    activeFlag = "Y",
    listSeq = 99,
    systemDataFlag = "N",
  )

  private val inactiveEducationLevel = ReferenceCode(
    domain = "EDU_LEVEL",
    code = "1",
    description = "Reading Measure 1.0",
    parentCode = "STL",
    activeFlag = "N",
    listSeq = 6,
    systemDataFlag = "N",
  )

  private val mapper: ObjectMapper = jacksonObjectMapper().registerModule(JavaTimeModule())

  private val activityCaptor = argumentCaptor<ActivityEntity>()

  private fun service(
    daysInAdvance: Long = 7L,
  ) = ActivityService(
    activityRepository,
    activitySummaryRepository,
    activityCategoryRepository,
    eventTierRepository,
    eventOrganiserRepository,
    eligibilityRuleRepository,
    activityScheduleRepository,
    prisonPayBandRepository,
    activityPayHistoryRepository,
    prisonApiClient,
    prisonerSearchApiClient,
    prisonRegimeService,
    bankHolidayService,
    telemetryClient,
    TransactionHandler(),
    outboundEventsService,
    locationService,
    allocationsService,
    manageAttendancesService,
    activityScheduleChangeImpactRepository,
    mapper,
    daysInAdvance,
  )

  private val location = locationDetails(
    locationId = 1,
    dpsLocationId = UUID.fromString("99999999-0000-aaaa-bbbb-cccccccccccc"),
    code = "code",
    description = "description",
    agencyId = MOORLAND_PRISON_CODE,
  )

  private val caseLoad = MOORLAND_PRISON_CODE

  @BeforeEach
  fun setUp() {
    openMocks(this)
    whenever(locationService.getLocationDetails(location.dpsLocationId)).thenReturn(location)
    whenever(prisonRegimeRepository.findByPrisonCode(any())).thenReturn(listOf(prisonRegime()))
    val regime = prisonRegime()
    val amTimes = Pair(regime.amStart, regime.amFinish)
    val pmTimes = Pair(regime.pmStart, regime.pmFinish)
    val edTimes = Pair(regime.edStart, regime.edFinish)

    whenever(prisonRegimeRepository.findByPrisonCode("MDI")).thenReturn(
      listOf(
        PrisonRegime(
          prisonCode = "MDI",
          amStart = amTimes.first,
          amFinish = amTimes.second,
          pmStart = pmTimes.first,
          pmFinish = pmTimes.second,
          edStart = edTimes.first,
          edFinish = edTimes.second,
          prisonRegimeDaysOfWeek = listOf(
            PrisonRegimeDaysOfWeek(dayOfWeek = DayOfWeek.MONDAY),
            PrisonRegimeDaysOfWeek(dayOfWeek = DayOfWeek.TUESDAY),
            PrisonRegimeDaysOfWeek(dayOfWeek = DayOfWeek.WEDNESDAY),
            PrisonRegimeDaysOfWeek(dayOfWeek = DayOfWeek.THURSDAY),
            PrisonRegimeDaysOfWeek(dayOfWeek = DayOfWeek.FRIDAY),
            PrisonRegimeDaysOfWeek(dayOfWeek = DayOfWeek.SATURDAY),
            PrisonRegimeDaysOfWeek(dayOfWeek = DayOfWeek.SUNDAY),
          ),
        ),
      ),
    )

    addCaseloadIdToRequestHeader(caseLoad)
  }

  @AfterEach
  fun tearDown() {
    clearCaseloadIdFromRequestHeader()
  }

  @Test
  fun `createActivity - success`() {
    val createActivityRequest = mapper.read<ActivityCreateRequest>("activity/activity-create-request-1.json")
      .copy(startDate = TimeSource.tomorrow())

    whenever(activityCategoryRepository.findById(1)).thenReturn(Optional.of(activityCategory()))
    whenever(eventTierRepository.findByCode("TIER_2")).thenReturn(eventTier())
    whenever(eventOrganiserRepository.findByCode("PRISON_STAFF")).thenReturn(eventOrganiser())
    whenever(eligibilityRuleRepository.findById(eligibilityRuleOver21.eligibilityRuleId)).thenReturn(
      Optional.of(
        eligibilityRuleOver21,
      ),
    )
    whenever(prisonPayBandRepository.findByPrisonCode("MDI")).thenReturn(prisonPayBandsLowMediumHigh())
    whenever(prisonApiClient.getEducationLevel("1")).thenReturn(Mono.just(educationLevel))
    whenever(prisonApiClient.getStudyArea("ENGLA")).thenReturn(Mono.just(studyArea))
    whenever(activityRepository.saveAndFlush(any<ActivityEntity>())).thenAnswer { invocation ->
      invocation.getArgument(0, ActivityEntity::class.java)
    }

    service().createActivity(createActivityRequest, "SCH_ACTIVITY")

    verify(activityRepository).saveAndFlush(activityCaptor.capture())
    verify(activityCategoryRepository).findById(1)
    verify(eventTierRepository).findByCode("TIER_2")
    verify(eventOrganiserRepository).findByCode("PRISON_STAFF")
    verify(eligibilityRuleRepository).findById(any())

    with(activityCaptor.firstValue) {
      assertThat(eligibilityRules()).hasSize(1)
      assertThat(activityPay()).hasSize(2)
      assertThat(activityPayHistory()).hasSize(2)
      assertThat(activityMinimumEducationLevel()).hasSize(1)
      assertThat(activityCategory).isEqualTo(activityCategory())
      assertThat(activityTier).isEqualTo(eventTier())
      assertThat(organiser).isEqualTo(eventOrganiser())
    }

    val metricsPropertiesMap = mapOf(
      PRISON_CODE_PROPERTY_KEY to createActivityRequest.prisonCode,
      ACTIVITY_NAME_PROPERTY_KEY to createActivityRequest.summary,
      EVENT_TIER_PROPERTY_KEY to activityCaptor.firstValue.activityTier.description,
      EVENT_ORGANISER_PROPERTY_KEY to activityCaptor.firstValue.organiser!!.description,
      ACTIVITY_ID_PROPERTY_KEY to "0",
      INTERNAL_LOCATION_DESCRIPTION_PROPERTY_KEY to "description",
    )
    verify(telemetryClient).trackEvent(TelemetryEvent.ACTIVITY_CREATED.value, metricsPropertiesMap, activityMetricsMap())
    verify(outboundEventsService).send(OutboundEvent.ACTIVITY_SCHEDULE_CREATED, 0)
  }

  @Test
  fun `createActivity - success - creates activity with multi-week schedule`() {
    val createActivityRequest = mapper.read<ActivityCreateRequest>("activity/activity-create-request-9.json")
      .copy(startDate = TimeSource.tomorrow())

    whenever(activityCategoryRepository.findById(1)).thenReturn(Optional.of(activityCategory()))
    whenever(eventTierRepository.findByCode("TIER_1")).thenReturn(eventTier())
    whenever(prisonPayBandRepository.findByPrisonCode("MDI")).thenReturn(prisonPayBandsLowMediumHigh())
    whenever(prisonApiClient.getEducationLevel("1")).thenReturn(Mono.just(educationLevel))
    whenever(prisonApiClient.getStudyArea("ENGLA")).thenReturn(Mono.just(studyArea))
    whenever(activityRepository.saveAndFlush(any<ActivityEntity>())).thenReturn(activityEntity())

    service(daysInAdvance = 14).createActivity(createActivityRequest, "SCH_ACTIVITY")

    verify(activityRepository).saveAndFlush(activityCaptor.capture())
    verify(activityCategoryRepository).findById(1)
    verify(eventTierRepository).findByCode("TIER_1")

    with(activityCaptor.firstValue) {
      assertThat(activityPay()).hasSize(2)
      assertThat(activityPayHistory()).hasSize(2)
      assertThat(activityMinimumEducationLevel()).hasSize(1)
      assertThat(activityCategory).isEqualTo(activityCategory())
      assertThat(activityTier).isEqualTo(eventTier())
      with(schedules().first()) {
        assertThat(slots()).hasSize(2)

        // Week one only has AM slots
        assertThat(
          instances().filter {
            getWeekNumber(it.sessionDate) == 1 && it.startTime == LocalTime.of(9, 0)
          },
        ).isNotEmpty
        assertThat(
          instances().filter {
            getWeekNumber(it.sessionDate) == 1 && it.startTime == LocalTime.of(13, 0)
          },
        ).isEmpty()

        // Week two only has PM slots
        assertThat(
          instances().filter {
            getWeekNumber(it.sessionDate) == 2 && it.startTime == LocalTime.of(13, 0)
          },
        ).isNotEmpty
        assertThat(
          instances().filter {
            getWeekNumber(it.sessionDate) == 2 && it.startTime == LocalTime.of(9, 0)
          },
        ).isEmpty()
      }
    }
  }

  @Test
  fun `createActivity - success - with multiple pay rates for the same incentive level and pay band`() {
    val apr1 = activityPayCreateRequest(
      incentiveNomisCode = "BAS",
      incentiveLevel = "Basic",
      payBandId = 1,
      rate = 125,
    )

    val apr2 = activityPayCreateRequest(
      incentiveNomisCode = "BAS",
      incentiveLevel = "Basic",
      payBandId = 1,
      rate = 150,
      startDate = LocalDate.now().plusDays(25),
    )

    val aprh1 = activityPayHistoryCreateRequest(
      incentiveNomisCode = "BAS",
      incentiveLevel = "Basic",
      payBandId = 1,
      rate = 125,
      changedDetails = "New pay rate added: £1.25",
      changedBy = "joebloggs",
    )

    val aprh2 = activityPayHistoryCreateRequest(
      incentiveNomisCode = "BAS",
      incentiveLevel = "Basic",
      payBandId = 1,
      rate = 150,
      startDate = LocalDate.now().plusDays(25),
      changedDetails = "New pay rate added: £1.50",
      changedBy = "joebloggs",
    )

    val createActivityRequest = mapper.read<ActivityCreateRequest>("activity/activity-create-request-1.json")
      .copy(startDate = TimeSource.tomorrow(), pay = listOf(apr1, apr2), payChange = listOf(aprh1, aprh2))

    whenever(activityCategoryRepository.findById(1)).thenReturn(Optional.of(activityCategory()))
    whenever(eventTierRepository.findByCode("TIER_2")).thenReturn(eventTier())
    whenever(eventOrganiserRepository.findByCode("PRISON_STAFF")).thenReturn(eventOrganiser())
    whenever(eligibilityRuleRepository.findById(eligibilityRuleOver21.eligibilityRuleId)).thenReturn(
      Optional.of(
        eligibilityRuleOver21,
      ),
    )
    whenever(prisonPayBandRepository.findByPrisonCode("MDI")).thenReturn(prisonPayBandsLowMediumHigh())
    whenever(prisonApiClient.getEducationLevel("1")).thenReturn(Mono.just(educationLevel))
    whenever(prisonApiClient.getStudyArea("ENGLA")).thenReturn(Mono.just(studyArea))
    whenever(activityRepository.saveAndFlush(any<ActivityEntity>())).thenAnswer { invocation ->
      invocation.getArgument(0, ActivityEntity::class.java)
    }

    service().createActivity(createActivityRequest, "SCH_ACTIVITY")

    verify(activityRepository).saveAndFlush(activityCaptor.capture())
    verify(activityCategoryRepository).findById(1)
    verify(eventTierRepository).findByCode("TIER_2")
    verify(eventOrganiserRepository).findByCode("PRISON_STAFF")
    verify(eligibilityRuleRepository).findById(any())

    with(activityCaptor.firstValue) {
      assertThat(eligibilityRules()).hasSize(1)
      assertThat(activityPay()).hasSize(2)
      assertThat(activityPayHistory()).hasSize(2)
      assertThat(activityMinimumEducationLevel()).hasSize(1)
      assertThat(activityCategory).isEqualTo(activityCategory())
      assertThat(activityTier).isEqualTo(eventTier())
      assertThat(organiser).isEqualTo(eventOrganiser())
    }

    val metricsPropertiesMap = mapOf(
      PRISON_CODE_PROPERTY_KEY to createActivityRequest.prisonCode,
      ACTIVITY_NAME_PROPERTY_KEY to createActivityRequest.summary,
      EVENT_TIER_PROPERTY_KEY to activityCaptor.firstValue.activityTier.description,
      EVENT_ORGANISER_PROPERTY_KEY to activityCaptor.firstValue.organiser!!.description,
      ACTIVITY_ID_PROPERTY_KEY to "0",
      INTERNAL_LOCATION_DESCRIPTION_PROPERTY_KEY to "description",
    )
    verify(telemetryClient).trackEvent(TelemetryEvent.ACTIVITY_CREATED.value, metricsPropertiesMap, activityMetricsMap())
    verify(outboundEventsService).send(OutboundEvent.ACTIVITY_SCHEDULE_CREATED, 0)
  }

  @Test
  fun `createActivity - fails when the pay band, incentive level and start date are not unique`() {
    val apr1 = activityPayCreateRequest(
      incentiveNomisCode = "BAS",
      incentiveLevel = "Basic",
      payBandId = 1,
      rate = 125,
      startDate = LocalDate.now().plusDays(25),
    )

    val apr2 = activityPayCreateRequest(
      incentiveNomisCode = "BAS",
      incentiveLevel = "Basic",
      payBandId = 1,
      rate = 150,
      startDate = LocalDate.now().plusDays(25),
    )

    val createActivityRequest = mapper.read<ActivityCreateRequest>("activity/activity-create-request-1.json")
      .copy(startDate = TimeSource.tomorrow(), pay = listOf(apr1, apr2))

    whenever(activityCategoryRepository.findById(1)).thenReturn(Optional.of(activityCategory()))
    whenever(eventTierRepository.findByCode("TIER_2")).thenReturn(eventTier())
    whenever(eventOrganiserRepository.findByCode("PRISON_STAFF")).thenReturn(eventOrganiser())
    whenever(eligibilityRuleRepository.findById(eligibilityRuleOver21.eligibilityRuleId)).thenReturn(
      Optional.of(
        eligibilityRuleOver21,
      ),
    )
    whenever(prisonPayBandRepository.findByPrisonCode("MDI")).thenReturn(prisonPayBandsLowMediumHigh())
    whenever(prisonApiClient.getEducationLevel("1")).thenReturn(Mono.just(educationLevel))
    whenever(prisonApiClient.getStudyArea("ENGLA")).thenReturn(Mono.just(studyArea))

    assertThatThrownBy {
      service().createActivity(createActivityRequest, "SCH_ACTIVITY")
    }.isInstanceOf(IllegalArgumentException::class.java)
      .hasMessage("The pay band, incentive level and start date combination must be unique for each pay rate")
  }

  @Test
  fun `createActivity - fails when unpaid activity has pay rates`() {
    val createActivityRequestWithPayRates = mapper.read<ActivityCreateRequest>("activity/activity-create-request-1.json")
      .copy(startDate = TimeSource.tomorrow(), paid = false)

    assertThatThrownBy {
      service().createActivity(createActivityRequestWithPayRates, "SCH_ACTIVITY")
    }.isInstanceOf(IllegalArgumentException::class.java)
      .hasMessage("Unpaid activity cannot have pay rates associated with it")
  }

  @Test
  fun `createActivity - start date must be in the future`() {
    assertThatThrownBy {
      service().createActivity(
        activityCreateRequest().copy(startDate = TimeSource.today()),
        "SCH_ACTIVITY",
      )
    }
      .isInstanceOf(IllegalArgumentException::class.java)
      .hasMessage("Activity start date must be in the future")
  }

  @Test
  fun `should fail to create a duplicate activity`() {
    whenever(activityCategoryRepository.findById(any())).thenReturn(Optional.of(activityCategory()))
    whenever(eventTierRepository.findByCode(any())).thenReturn(eventTier())
    whenever(eventOrganiserRepository.findByCode(any())).thenReturn(eventOrganiser())
    whenever(eligibilityRuleRepository.findById(any())).thenReturn(Optional.of(eligibilityRuleFemale))
    whenever(prisonPayBandRepository.findByPrisonCode(any())).thenReturn(prisonPayBandsLowMediumHigh())
    whenever(prisonApiClient.getEducationLevel(educationLevel.code)).thenReturn(Mono.just(educationLevel))
    whenever(prisonApiClient.getStudyArea(studyArea.code)).thenReturn(Mono.just(studyArea))
    whenever(activityRepository.existingLiveActivity(MOORLAND_PRISON_CODE, "Dave's Test", TimeSource.today())).thenReturn(true)

    val createDuplicateActivityRequest = activityCreateRequest(prisonCode = MOORLAND_PRISON_CODE, educationLevel = educationLevel, studyArea = studyArea).copy(summary = "Dave's Test")

    assertThatThrownBy { service().createActivity(createDuplicateActivityRequest, "SCH_ACTIVITY") }
      .isInstanceOf(IllegalArgumentException::class.java)
      .hasMessage("Change the activity name. There is already an activity called '${createDuplicateActivityRequest.summary}'")

    verify(activityRepository, never()).saveAndFlush(any())
  }

  @Test
  fun `createActivity - category id not found`() {
    val activityCreateRequest = activityCreateRequest()

    whenever(activityCategoryRepository.findById(activityCreateRequest.categoryId!!)).thenReturn(Optional.empty())

    assertThatThrownBy { service().createActivity(activityCreateRequest, "SCH_ACTIVITY") }
      .isInstanceOf(IllegalArgumentException::class.java)
      .hasMessage("Activity Category ${activityCreateRequest.categoryId} not found")
  }

  @Test
  fun `createActivity - tier code not found`() {
    val activityCreateRequest = activityCreateRequest()

    whenever(activityCategoryRepository.findById(any())).thenReturn(Optional.of(activityCategory()))
    whenever(eventTierRepository.findByCode(activityCreateRequest.tierCode!!)).thenReturn(null)

    assertThatThrownBy { service().createActivity(activityCreateRequest(), "SCH_ACTIVITY") }
      .isInstanceOf(IllegalArgumentException::class.java)
      .hasMessage("Event tier \"${activityCreateRequest.tierCode}\" not found")
  }

  @Test
  fun `createActivity - organiser code not found`() {
    val activityCreateRequest = activityCreateRequest()

    whenever(activityCategoryRepository.findById(any())).thenReturn(Optional.of(activityCategory()))
    whenever(eventTierRepository.findByCode(any())).thenReturn(eventTier())
    whenever(eventTierRepository.findByCode(activityCreateRequest.organiserCode!!)).thenReturn(null)

    assertThatThrownBy { service().createActivity(activityCreateRequest(), "SCH_ACTIVITY") }
      .isInstanceOf(IllegalArgumentException::class.java)
      .hasMessage("Event organiser \"${activityCreateRequest.organiserCode}\" not found")
  }

  @Test
  fun `createActivity - eligibility rule not found`() {
    val activityCreateRequest = activityCreateRequest()

    whenever(activityCategoryRepository.findById(any())).thenReturn(Optional.of(activityCategory()))
    whenever(eventTierRepository.findByCode("TIER_2")).thenReturn(eventTier())
    whenever(eventOrganiserRepository.findByCode("PRISON_STAFF")).thenReturn(eventOrganiser())
    whenever(eligibilityRuleRepository.findById(activityCreateRequest.eligibilityRuleIds.first())).thenReturn(Optional.empty())

    assertThatThrownBy {
      service().createActivity(activityCreateRequest, "SCH_ACTIVITY")
    }
      .isInstanceOf(IllegalArgumentException::class.java)
      .hasMessage("Eligibility Rule ${activityCreateRequest.eligibilityRuleIds.first()} not found")
  }

  @Test
  fun `createActivity - fails to add schedule when prison do not match with the activity and location supplied`() {
    val createActivityRequest =
      activityCreateRequest(prisonCode = "DOES_NOT_MATCH", educationLevel = educationLevel, studyArea = studyArea)

    assertThatThrownBy { service().createActivity(createActivityRequest, "SCH_ACTIVITY") }
      .isInstanceOf(CaseloadAccessException::class.java)
  }

  @Test
  fun `createActivity - category not in work and foundation is success`() {
    val createActivityRequest = mapper.read<ActivityCreateRequest>("activity/activity-create-request-11.json")
      .copy(startDate = TimeSource.tomorrow())

    whenever(activityCategoryRepository.findById(8)).thenReturn(Optional.of(notInWorkCategory))
    whenever(eventTierRepository.findByCode("FOUNDATION")).thenReturn(foundationTier())
    whenever(eventOrganiserRepository.findByCode("PRISON_STAFF")).thenReturn(eventOrganiser())
    whenever(eligibilityRuleRepository.findById(eligibilityRuleOver21.eligibilityRuleId)).thenReturn(
      Optional.of(
        eligibilityRuleOver21,
      ),
    )
    whenever(prisonPayBandRepository.findByPrisonCode("MDI")).thenReturn(prisonPayBandsLowMediumHigh())
    whenever(prisonApiClient.getEducationLevel("1")).thenReturn(Mono.just(educationLevel))
    whenever(prisonApiClient.getStudyArea("ENGLA")).thenReturn(Mono.just(studyArea))
    whenever(activityRepository.saveAndFlush(any<ActivityEntity>())).thenAnswer { invocation ->
      invocation.getArgument(0, ActivityEntity::class.java)
    }

    service().createActivity(createActivityRequest, "SCH_ACTIVITY")

    verify(activityRepository).saveAndFlush(activityCaptor.capture())
    verify(activityCategoryRepository).findById(8)
    verify(eventTierRepository).findByCode("FOUNDATION")
    verify(eligibilityRuleRepository).findById(any())

    with(activityCaptor.firstValue) {
      assertThat(eligibilityRules()).hasSize(1)
      assertThat(activityPay()).hasSize(2)
      assertThat(activityPayHistory()).hasSize(2)
      assertThat(activityMinimumEducationLevel()).hasSize(1)
      assertThat(activityCategory).isEqualTo(notInWorkCategory)
      assertThat(activityTier).isEqualTo(foundationTier())
    }

    val metricsPropertiesMap = mapOf(
      PRISON_CODE_PROPERTY_KEY to createActivityRequest.prisonCode,
      ACTIVITY_NAME_PROPERTY_KEY to createActivityRequest.summary,
      EVENT_TIER_PROPERTY_KEY to activityCaptor.firstValue.activityTier.description,
      ACTIVITY_ID_PROPERTY_KEY to "0",
      INTERNAL_LOCATION_DESCRIPTION_PROPERTY_KEY to "description",
    )
    verify(telemetryClient).trackEvent(TelemetryEvent.ACTIVITY_CREATED.value, metricsPropertiesMap, activityMetricsMap())
    verify(outboundEventsService).send(OutboundEvent.ACTIVITY_SCHEDULE_CREATED, 0)
  }

  @Test
  fun `createActivity - category not in work and tier 1 is not allowed`() {
    val activityCreateRequest = mapper.read<ActivityCreateRequest>("activity/activity-create-request-1.json")
      .copy(startDate = TimeSource.tomorrow(), categoryId = 8)

    whenever(activityCategoryRepository.findById(8)).thenReturn(Optional.of(notInWorkCategory))
    whenever(eventTierRepository.findByCode("TIER_2")).thenReturn(eventTier())
    whenever(eventOrganiserRepository.findByCode("PRISON_STAFF")).thenReturn(eventOrganiser())
    whenever(eligibilityRuleRepository.findById(eligibilityRuleOver21.eligibilityRuleId)).thenReturn(
      Optional.of(
        eligibilityRuleOver21,
      ),
    )
    whenever(prisonPayBandRepository.findByPrisonCode("MDI")).thenReturn(prisonPayBandsLowMediumHigh())
    whenever(prisonApiClient.getEducationLevel("1")).thenReturn(Mono.just(educationLevel))
    whenever(prisonApiClient.getStudyArea("ENGLA")).thenReturn(Mono.just(studyArea))
    whenever(activityRepository.saveAndFlush(any<ActivityEntity>())).thenAnswer { invocation ->
      invocation.getArgument(0, ActivityEntity::class.java)
    }

    assertThatThrownBy {
      service().createActivity(activityCreateRequest, "SCH_ACTIVITY")
    }
      .isInstanceOf(IllegalArgumentException::class.java)
      .hasMessage("Activity category NOT IN WORK must be a Foundation Tier")
  }

  @Test
  fun `createActivity - outside work activities must use ROTL category`() {
    val activityCreateRequest = mapper.read<ActivityCreateRequest>("activity/activity-create-request-1.json")
      .copy(startDate = TimeSource.tomorrow(), categoryId = 1, outsideWork = true)

    whenever(activityCategoryRepository.findById(1))
      .thenReturn(Optional.of(activityCategory("SAA_EDUCATION")))
    whenever(eventTierRepository.findByCode("TIER_2")).thenReturn(eventTier())
    whenever(eventOrganiserRepository.findByCode("PRISON_STAFF")).thenReturn(eventOrganiser())
    whenever(eligibilityRuleRepository.findById(eligibilityRuleOver21.eligibilityRuleId)).thenReturn(
      Optional.of(
        eligibilityRuleOver21,
      ),
    )
    whenever(prisonPayBandRepository.findByPrisonCode("MDI")).thenReturn(prisonPayBandsLowMediumHigh())
    whenever(prisonApiClient.getEducationLevel("1")).thenReturn(Mono.just(educationLevel))
    whenever(prisonApiClient.getStudyArea("ENGLA")).thenReturn(Mono.just(studyArea))
    whenever(activityRepository.saveAndFlush(any<ActivityEntity>())).thenAnswer { invocation ->
      invocation.getArgument(0, ActivityEntity::class.java)
    }

    assertThatThrownBy {
      service().createActivity(activityCreateRequest, "SCH_ACTIVITY")
    }
      .isInstanceOf(IllegalArgumentException::class.java)
      .hasMessage("Outside work activities must use the Outside activity (SAA_ROTL) category")
  }

  @Test
  fun `createActivity - ROTL category requires outside work to be true`() {
    val activityCreateRequest = mapper.read<ActivityCreateRequest>("activity/activity-create-request-1.json")
      .copy(startDate = TimeSource.tomorrow(), categoryId = 10, outsideWork = false)

    whenever(activityCategoryRepository.findById(10))
      .thenReturn(Optional.of(rotlCategory))
    whenever(eventTierRepository.findByCode("TIER_2")).thenReturn(eventTier())
    whenever(eventOrganiserRepository.findByCode("PRISON_STAFF")).thenReturn(eventOrganiser())
    whenever(eligibilityRuleRepository.findById(eligibilityRuleOver21.eligibilityRuleId)).thenReturn(
      Optional.of(eligibilityRuleOver21),
    )
    whenever(prisonPayBandRepository.findByPrisonCode("MDI")).thenReturn(prisonPayBandsLowMediumHigh())
    whenever(prisonApiClient.getEducationLevel("1")).thenReturn(Mono.just(educationLevel))
    whenever(prisonApiClient.getStudyArea("ENGLA")).thenReturn(Mono.just(studyArea))
    whenever(activityRepository.saveAndFlush(any<ActivityEntity>())).thenAnswer { invocation ->
      invocation.getArgument(0, ActivityEntity::class.java)
    }

    assertThatThrownBy {
      service().createActivity(activityCreateRequest, "SCH_ACTIVITY")
    }
      .isInstanceOf(IllegalArgumentException::class.java)
      .hasMessage("Outside work activities must use the Outside activity (SAA_ROTL) category")
  }

  @Test
  fun `getActivityPayHistory throws entity not found exception for unknown activity ID`() {
    whenever(activityRepository.findById(1)).thenReturn(Optional.empty())

    assertThatThrownBy { service().getActivityPayHistory(1) }
      .isInstanceOf(EntityNotFoundException::class.java)
      .hasMessage("Activity 1 not found")

    verify(activityRepository).findById(1)
    verify(activityPayHistoryRepository, times(0)).findByActivityOrderByChangedTimeDesc(any())
  }

  @Test
  fun `getActivityPayHistory returns the pay rate history for the given activity ID`() {
    val activity = activityEntity()

    val aprh1 = activityPayHistory(
      activityPayHistoryId = 1,
      activity = activity,
      incentiveNomisCode = "BAS",
      incentiveLevel = "Basic",
      payBand = prisonPayBand(),
      rate = 125,
      changedDetails = "New pay rate added: £1.25",
      changedBy = "joebloggs",
    )

    val aprh2 = activityPayHistory(
      activityPayHistoryId = 2,
      activity = activity,
      incentiveNomisCode = "STD",
      incentiveLevel = "Standard",
      payBand = prisonPayBand(
        prisonPayBandId = 2,
        nomisPayBand = 2,
      ),
      rate = 150,
      startDate = LocalDate.now().plusDays(25),
      changedDetails = "New pay rate added: £1.50",
      changedBy = "joebloggs",
    )

    whenever(activityRepository.findById(1)).thenReturn(Optional.of(activity))
    whenever(activityPayHistoryRepository.findByActivityOrderByChangedTimeDesc(activity))
      .thenReturn(listOf(aprh1, aprh2))

    assertThat(
      service().getActivityPayHistory(1),
    ).isEqualTo(listOf(aprh1.toModel(), aprh2.toModel()))

    verify(activityRepository).findById(1)
    verify(activityPayHistoryRepository).findByActivityOrderByChangedTimeDesc(activity)
  }

  @Test
  fun `getActivityPayHistory returns empty as there are no pay rate history found for the given activity id`() {
    val activity = activityEntity()
    whenever(activityRepository.findById(1)).thenReturn(Optional.of(activity))
    whenever(activityPayHistoryRepository.findByActivityOrderByChangedTimeDesc(activity))
      .thenReturn(listOf())

    assertThat(
      service().getActivityPayHistory(1),
    ).isEmpty()

    verify(activityRepository).findById(1)
    verify(activityPayHistoryRepository).findByActivityOrderByChangedTimeDesc(activity)
  }

  @Test
  fun `getActivitiesInPrison only returns list of live activities`() {
    whenever(activitySummaryRepository.findAllByPrisonCode("MDI"))
      .thenReturn(
        listOf(
          activitySummary(),
          activitySummary(activityName = "English", activityState = ActivityState.ARCHIVED),
        ),
      )

    assertThat(
      service().getActivitiesInPrison(
        "MDI",
        true,
      ),
    ).isEqualTo(listOf(activitySummary()).toModel())

    verify(activitySummaryRepository).findAllByPrisonCode("MDI")
  }

  @Test
  fun `getActivitiesInPrison returns all activities including archived activities`() {
    whenever(activitySummaryRepository.findAllByPrisonCode("MDI"))
      .thenReturn(
        listOf(
          activitySummary(),
          activitySummary(activityName = "English", activityState = ActivityState.ARCHIVED),
        ),
      )

    assertThat(
      service().getActivitiesInPrison(
        "MDI",
        false,
      ),
    ).isEqualTo(
      listOf(
        activitySummary(),
        activitySummary(activityName = "English", activityState = ActivityState.ARCHIVED),
      ).toModel(),
    )

    verify(activitySummaryRepository).findAllByPrisonCode("MDI")
  }

  @Test
  fun `getActivitiesInPrison maps outsideWork field correctly`() {
    whenever(activitySummaryRepository.findAllByPrisonCode("MDI"))
      .thenReturn(listOf(activitySummary(outsideWork = true)))

    val result = service().getActivitiesInPrison("MDI", true)

    assertThat(result.single().outsideWork).isTrue()
    verify(activitySummaryRepository).findAllByPrisonCode("MDI")
  }

  @Test
  fun `getSchedulesForActivity returns list of schedules`() {
    val activity = activityEntity()

    whenever(activityRepository.findById(1)).thenReturn(Optional.of(activity))
    whenever(activityScheduleRepository.getAllByActivity(activity))
      .thenReturn(listOf(activitySchedule(activityEntity())))

    assertThat(service().getSchedulesForActivity(1)).isEqualTo(listOf(activitySchedule(activityEntity())).toModelLite())

    verify(activityScheduleRepository).getAllByActivity(activity)
  }

  @Test
  fun `getSchedulesForActivity throws entity not found exception for unknown activity ID`() {
    whenever(activityRepository.findById(1)).thenReturn(Optional.empty())

    assertThatThrownBy { service().getSchedulesForActivity(1) }
      .isInstanceOf(EntityNotFoundException::class.java)
      .hasMessage("Activity 1 not found")
  }

  @Test
  fun `createActivity - education level description does not match NOMIS`() {
    whenever(activityCategoryRepository.findById(any())).thenReturn(Optional.of(activityCategory()))
    whenever(eventTierRepository.findByCode(any())).thenReturn(eventTier())
    whenever(eventOrganiserRepository.findByCode(any())).thenReturn(eventOrganiser())
    whenever(eligibilityRuleRepository.findById(any())).thenReturn(Optional.of(eligibilityRuleOver21))
    whenever(prisonPayBandRepository.findByPrisonCode(any())).thenReturn(prisonPayBandsLowMediumHigh())
    whenever(prisonApiClient.getEducationLevel("1")).thenReturn(Mono.just(educationLevel.copy(description = "Reading Measure 1.0")))

    assertThatThrownBy {
      service().createActivity(
        activityCreateRequest(educationLevel = educationLevel.copy(description = "Reading Measure 2.0")),
        "SCH_ACTIVITY",
      )
    }
      .isInstanceOf(IllegalArgumentException::class.java)
      .hasMessage("The education level description 'Reading Measure 2.0' does not match the NOMIS education level 'Reading Measure 1.0'")
  }

  @Test
  fun `createActivity - education level is not active in NOMIS`() {
    whenever(activityCategoryRepository.findById(any())).thenReturn(Optional.of(activityCategory()))
    whenever(eventTierRepository.findByCode(any())).thenReturn(eventTier())
    whenever(eventOrganiserRepository.findByCode(any())).thenReturn(eventOrganiser())
    whenever(prisonPayBandRepository.findByPrisonCode(any())).thenReturn(prisonPayBandsLowMediumHigh())
    whenever(eligibilityRuleRepository.findById(any())).thenReturn(Optional.of(eligibilityRuleFemale))
    whenever(prisonApiClient.getEducationLevel(inactiveEducationLevel.code)).thenReturn(Mono.just(inactiveEducationLevel))

    assertThatThrownBy {
      service().createActivity(activityCreateRequest(educationLevel = inactiveEducationLevel), "SCH_ACTIVITY")
    }
      .isInstanceOf(IllegalArgumentException::class.java)
      .hasMessage("The education level code '1' is not active in NOMIS")
  }

  @Test
  fun `createActivity - study area description does not match NOMIS`() {
    whenever(activityCategoryRepository.findById(any())).thenReturn(Optional.of(activityCategory()))
    whenever(eventTierRepository.findByCode(any())).thenReturn(eventTier())
    whenever(eventOrganiserRepository.findByCode(any())).thenReturn(eventOrganiser())
    whenever(prisonPayBandRepository.findByPrisonCode(any())).thenReturn(prisonPayBandsLowMediumHigh())
    whenever(eligibilityRuleRepository.findById(any())).thenReturn(Optional.of(eligibilityRuleFemale))
    whenever(prisonApiClient.getEducationLevel(any())).thenReturn(Mono.just(educationLevel))
    whenever(prisonApiClient.getStudyArea(studyArea.code)).thenReturn(Mono.just(studyArea.copy(description = "DOES NOT MATCH")))

    assertThatThrownBy {
      service().createActivity(
        activityCreateRequest(educationLevel = educationLevel, studyArea = studyArea),
        "SCH_ACTIVITY",
      )
    }
      .isInstanceOf(IllegalArgumentException::class.java)
      .hasMessage("The study area description 'English Language' does not match the NOMIS study area 'DOES NOT MATCH'")
  }

  @Test
  fun `createActivity - study area is not active in NOMIS`() {
    whenever(activityCategoryRepository.findById(any())).thenReturn(Optional.of(activityCategory()))
    whenever(eventTierRepository.findByCode(any())).thenReturn(eventTier())
    whenever(eventOrganiserRepository.findByCode(any())).thenReturn(eventOrganiser())
    whenever(prisonPayBandRepository.findByPrisonCode(any())).thenReturn(prisonPayBandsLowMediumHigh())
    whenever(eligibilityRuleRepository.findById(any())).thenReturn(Optional.of(eligibilityRuleFemale))
    whenever(prisonApiClient.getEducationLevel(any())).thenReturn(Mono.just(educationLevel))
    whenever(prisonApiClient.getStudyArea(studyArea.code)).thenReturn(Mono.just(studyArea.copy(activeFlag = "N")))

    assertThatThrownBy {
      service().createActivity(
        activityCreateRequest(educationLevel = educationLevel, studyArea = studyArea),
        "SCH_ACTIVITY",
      )
    }
      .isInstanceOf(IllegalArgumentException::class.java)
      .hasMessage("The study area code 'ENGLA' is not active in NOMIS")
  }

  @Test
  fun `createActivity - Create In-cell activity`() {
    val createdBy = "SCH_ACTIVITY"

    val createInCellActivityRequest = mapper.read<ActivityCreateRequest>("activity/activity-create-request-6.json")
      .copy(startDate = TimeSource.tomorrow())

    val activityCategory = activityCategory()
    whenever(activityCategoryRepository.findById(1)).thenReturn(Optional.of(activityCategory))
    whenever(eventTierRepository.findByCode("TIER_1")).thenReturn(
      eventTier(
        eventTierId = 1,
        code = "TIER_1",
        description = "Tier 1",
      ),
    )
    whenever(prisonPayBandRepository.findByPrisonCode("MDI")).thenReturn(prisonPayBandsLowMediumHigh())
    whenever(prisonApiClient.getEducationLevel("1")).thenReturn(Mono.just(educationLevel))
    whenever(prisonApiClient.getStudyArea("ENGLA")).thenReturn(Mono.just(studyArea))

    val eligibilityRule = EligibilityRuleEntity(eligibilityRuleId = 1, code = "ER1", "Eligibility rule 1")
    whenever(eligibilityRuleRepository.findById(1L)).thenReturn(Optional.of(eligibilityRule))

    whenever(activityRepository.saveAndFlush(any<ActivityEntity>())).thenReturn(activityEntity())

    service().createActivity(createInCellActivityRequest, createdBy)

    verify(activityRepository).saveAndFlush(activityCaptor.capture())

    with(activityCaptor.firstValue) {
      assertThat(inCell).isTrue

      with(schedules()[0]) {
        assertThat(internalLocationId).isNull()
        assertThat(internalLocationCode).isNull()
        assertThat(internalLocationDescription).isNull()
      }
    }
  }

  @Test
  fun `createActivity - Create off-wing activity`() {
    val createdBy = "SCH_ACTIVITY"

    val createInCellActivityRequest = mapper.read<ActivityCreateRequest>("activity/activity-create-request-6.json")
      .copy(startDate = TimeSource.tomorrow(), inCell = false, offWing = true)

    val activityCategory = activityCategory()
    whenever(activityCategoryRepository.findById(1)).thenReturn(Optional.of(activityCategory))
    whenever(eventTierRepository.findByCode("TIER_1")).thenReturn(eventTier())
    whenever(prisonPayBandRepository.findByPrisonCode("MDI")).thenReturn(prisonPayBandsLowMediumHigh())
    whenever(prisonApiClient.getEducationLevel("1")).thenReturn(Mono.just(educationLevel))
    whenever(prisonApiClient.getStudyArea("ENGLA")).thenReturn(Mono.just(studyArea))

    val eligibilityRule = EligibilityRuleEntity(eligibilityRuleId = 1, code = "ER1", "Eligibility rule 1")
    whenever(eligibilityRuleRepository.findById(1L)).thenReturn(Optional.of(eligibilityRule))

    whenever(activityRepository.saveAndFlush(any<ActivityEntity>())).thenReturn(activityEntity())

    service().createActivity(createInCellActivityRequest, createdBy)

    verify(activityRepository).saveAndFlush(activityCaptor.capture())

    with(activityCaptor.firstValue) {
      assertThat(offWing).isTrue

      with(schedules()[0]) {
        assertThat(internalLocationId).isNull()
        assertThat(internalLocationCode).isNull()
        assertThat(internalLocationDescription).isNull()
      }
    }
  }

  @Test
  fun `create activity - success when external activity with outside work is true and no location`() {
    val createExternalActivityRequest = mapper.read<ActivityCreateRequest>("activity/activity-create-request-6.json")
      .copy(
        startDate = TimeSource.tomorrow(),
        inCell = false,
        onWing = false,
        offWing = false,
        outsideWork = true,
        dpsLocationId = null,
        categoryId = 10,
      )

    whenever(activityCategoryRepository.findById(10)).thenReturn(Optional.of(rotlCategory))
    whenever(eventTierRepository.findByCode("TIER_1")).thenReturn(eventTier())
    whenever(prisonPayBandRepository.findByPrisonCode("MDI")).thenReturn(prisonPayBandsLowMediumHigh())
    whenever(prisonApiClient.getEducationLevel("1")).thenReturn(Mono.just(educationLevel))
    whenever(prisonApiClient.getStudyArea("ENGLA")).thenReturn(Mono.just(studyArea))

    val eligibilityRule = EligibilityRuleEntity(eligibilityRuleId = 1, code = "ER1", "Eligibility rule 1")
    whenever(eligibilityRuleRepository.findById(1L)).thenReturn(Optional.of(eligibilityRule))

    val savedActivity = activityEntity(outsideWork = true)
    whenever(activityRepository.saveAndFlush(any<ActivityEntity>())).thenReturn(savedActivity)

    service().createActivity(createExternalActivityRequest, "SCH_ACTIVITY")

    verify(activityRepository).saveAndFlush(activityCaptor.capture())

    with(activityCaptor.firstValue) {
      assertThat(outsideWork).isTrue
      assertThat(inCell).isFalse
      assertThat(onWing).isFalse
      assertThat(offWing).isFalse

      with(schedules()[0]) {
        assertThat(internalLocationId).isNull()
        assertThat(internalLocationCode).isNull()
        assertThat(internalLocationDescription).isNull()
      }
    }

    val metricsPropertiesMap = mapOf(
      PRISON_CODE_PROPERTY_KEY to savedActivity.prisonCode,
      ACTIVITY_NAME_PROPERTY_KEY to savedActivity.summary,
      ACTIVITY_ID_PROPERTY_KEY to savedActivity.activityId.toString(),
      INTERNAL_LOCATION_DESCRIPTION_PROPERTY_KEY to "Outside Work",
      EVENT_TIER_PROPERTY_KEY to savedActivity.activityTier.description,
      EVENT_ORGANISER_PROPERTY_KEY to savedActivity.organiser!!.description,
    )

    verify(telemetryClient).trackEvent(TelemetryEvent.ACTIVITY_CREATED.value, metricsPropertiesMap, activityMetricsMap())
    verify(outboundEventsService).send(OutboundEvent.ACTIVITY_SCHEDULE_CREATED, 1)
  }

  @CsvSource(
    "true,  false, false",
    "false, true,  false",
    "false, false, true",
    "true,  true,  false",
    "true,  false, true",
    "false, true,  true",
    "true,  true,  true",
  )
  @ParameterizedTest(name = "createActivity - outsideWork=true overrides inCell={0}, onWing={1}, offWing={2} and does not throw")
  fun `createActivity - outsideWork as true bypasses location flag validation regardless of inCell, onWing and offWing and does not throw exception`(
    inCell: Boolean,
    onWing: Boolean,
    offWing: Boolean,
  ) {
    val request = mapper.read<ActivityCreateRequest>("activity/activity-create-request-6.json")
      .copy(
        startDate = TimeSource.tomorrow(),
        outsideWork = true,
        inCell = inCell,
        onWing = onWing,
        offWing = offWing,
        dpsLocationId = null,
        categoryId = 10,
      )

    whenever(activityCategoryRepository.findById(10)).thenReturn(Optional.of(rotlCategory))
    whenever(eventTierRepository.findByCode("TIER_1")).thenReturn(eventTier())
    whenever(prisonPayBandRepository.findByPrisonCode("MDI")).thenReturn(prisonPayBandsLowMediumHigh())
    whenever(prisonApiClient.getEducationLevel("1")).thenReturn(Mono.just(educationLevel))
    whenever(prisonApiClient.getStudyArea("ENGLA")).thenReturn(Mono.just(studyArea))
    val eligibilityRule = EligibilityRuleEntity(eligibilityRuleId = 1, code = "ER1", "Eligibility rule 1")

    whenever(eligibilityRuleRepository.findById(1L)).thenReturn(Optional.of(eligibilityRule))
    whenever(activityRepository.saveAndFlush(any<ActivityEntity>())).thenReturn(activityEntity(outsideWork = true))

    service().createActivity(request, "SCH_ACTIVITY")

    verify(activityRepository).saveAndFlush(activityCaptor.capture())

    with(activityCaptor.firstValue) {
      assertThat(outsideWork).isTrue
    }
  }

  @Test
  fun `createActivity - outsideWork as true takes precedence over a supplied dpsLocationId and schedule location is null`() {
    val dpsLocationId = UUID.randomUUID()
    val request = mapper.read<ActivityCreateRequest>("activity/activity-create-request-6.json")
      .copy(
        startDate = TimeSource.tomorrow(),
        outsideWork = true,
        inCell = false,
        onWing = false,
        offWing = false,
        dpsLocationId = dpsLocationId,
        categoryId = 10,
      )

    whenever(activityCategoryRepository.findById(10)).thenReturn(Optional.of(rotlCategory))
    whenever(eventTierRepository.findByCode("TIER_1")).thenReturn(eventTier())
    whenever(prisonPayBandRepository.findByPrisonCode("MDI")).thenReturn(prisonPayBandsLowMediumHigh())
    whenever(prisonApiClient.getEducationLevel("1")).thenReturn(Mono.just(educationLevel))
    whenever(prisonApiClient.getStudyArea("ENGLA")).thenReturn(Mono.just(studyArea))

    val eligibilityRule = EligibilityRuleEntity(eligibilityRuleId = 1, code = "ER1", "Eligibility rule 1")
    whenever(eligibilityRuleRepository.findById(1L)).thenReturn(Optional.of(eligibilityRule))

    whenever(activityRepository.saveAndFlush(any<ActivityEntity>())).thenReturn(activityEntity(outsideWork = true))

    service().createActivity(request, "SCH_ACTIVITY")

    verify(activityRepository).saveAndFlush(activityCaptor.capture())
    with(activityCaptor.firstValue) {
      assertThat(outsideWork).isTrue
      with(schedules()[0]) {
        assertThat(internalLocationId).isNull()
        assertThat(internalLocationCode).isNull()
        assertThat(internalLocationDescription).isNull()
      }
    }

    verifyNoInteractions(locationService)
  }

  @ParameterizedTest(name = "createActivity - throws an exception for invalid location combination: inCell={0}, onWing={1}, offWing={2}, hasDpsLocationId={3}")
  @MethodSource("invalidCreateLocationCombinations")
  fun `createActivity - throws an exception for invalid location combinations`(inCell: Boolean, onWing: Boolean, offWing: Boolean, hasDpsLocationId: Boolean) {
    val dpsLocationId = if (hasDpsLocationId) UUID.randomUUID() else null
    val request = mapper.read<ActivityCreateRequest>("activity/activity-create-request-6.json")
      .copy(
        startDate = TimeSource.tomorrow(),
        outsideWork = false,
        inCell = inCell,
        onWing = onWing,
        offWing = offWing,
        dpsLocationId = dpsLocationId,
      )

    assertThatThrownBy {
      service().createActivity(request, "SCH_ACTIVITY")
    }
      .isInstanceOf(IllegalArgumentException::class.java)
      .hasMessage("Activity location must be one of offWing, onWing, inCell or a DPS location UUID")

    verifyNoMoreInteractions(activityRepository)
  }

  @ParameterizedTest(name = "createActivity - accepts valid location combination: inCell={0}, onWing={1}, offWing={2}, hasDpsLocationId={3}")
  @MethodSource("validCreateLocationCombinations")
  fun `createActivity - accepts valid location combinations`(inCell: Boolean, onWing: Boolean, offWing: Boolean, hasDpsLocationId: Boolean) {
    val dpsLocationId = if (hasDpsLocationId) UUID.randomUUID() else null
    val request = mapper.read<ActivityCreateRequest>("activity/activity-create-request-6.json")
      .copy(
        startDate = TimeSource.tomorrow(),
        outsideWork = false,
        inCell = inCell,
        onWing = onWing,
        offWing = offWing,
        dpsLocationId = dpsLocationId,
      )

    whenever(activityCategoryRepository.findById(1)).thenReturn(Optional.of(activityCategory()))
    whenever(eventTierRepository.findByCode("TIER_1")).thenReturn(eventTier())
    whenever(prisonPayBandRepository.findByPrisonCode("MDI")).thenReturn(prisonPayBandsLowMediumHigh())
    whenever(prisonApiClient.getEducationLevel("1")).thenReturn(Mono.just(educationLevel))
    whenever(prisonApiClient.getStudyArea("ENGLA")).thenReturn(Mono.just(studyArea))
    val eligibilityRule = EligibilityRuleEntity(eligibilityRuleId = 1, code = "ER1", "Eligibility rule 1")
    whenever(eligibilityRuleRepository.findById(1L)).thenReturn(Optional.of(eligibilityRule))
    if (hasDpsLocationId) {
      whenever(locationService.getLocationDetails(dpsLocationId!!)).thenReturn(locationDetails(locationId = 1L, dpsLocationId = dpsLocationId, agencyId = MOORLAND_PRISON_CODE))
    }
    whenever(activityRepository.saveAndFlush(any<ActivityEntity>())).thenReturn(activityEntity())

    service().createActivity(request, "SCH_ACTIVITY")

    verify(activityRepository).saveAndFlush(any())
  }

  @Test
  fun `updateActivity - success`() {
    val updateActivityRequest: ActivityUpdateRequest = mapper.read<ActivityUpdateRequest>("activity/activity-update-request-1.json").copy(offWing = true)

    whenever(activityCategoryRepository.findById(1)).thenReturn(Optional.of(activityCategory()))
    whenever(eventTierRepository.findByCode("TIER_2")).thenReturn(eventTier())
    whenever(eventOrganiserRepository.findByCode("PRISON_STAFF")).thenReturn(eventOrganiser())

    val savedActivityEntity = activityEntity()

    whenever(
      activityRepository.findByActivityIdAndPrisonCodeWithFilters(
        1,
        MOORLAND_PRISON_CODE,
        LocalDate.now(),
      ),
    ).thenReturn(savedActivityEntity)
    whenever(activityRepository.saveAndFlush(any<ActivityEntity>())).thenReturn(savedActivityEntity)
    whenever(prisonPayBandRepository.findByPrisonCode(MOORLAND_PRISON_CODE)).thenReturn(prisonPayBandsLowMediumHigh())
    whenever(prisonApiClient.getEducationLevel("1")).thenReturn(Mono.just(educationLevel))
    whenever(prisonApiClient.getStudyArea("ENGLA")).thenReturn(Mono.just(studyArea))

    service().updateActivity(MOORLAND_PRISON_CODE, 1, updateActivityRequest, "SCH_ACTIVITY")

    verify(activityCategoryRepository).findById(1)
    verify(eventTierRepository).findByCode("TIER_2")
    verify(eventOrganiserRepository).findByCode("PRISON_STAFF")
    verify(activityRepository).saveAndFlush(activityCaptor.capture())
    verifyNoInteractions(manageAttendancesService)

    with(activityCaptor.firstValue) {
      with(activityCategory) {
        assertThat(activityCategoryId).isEqualTo(1)
        assertThat(code).isEqualTo("category code")
        assertThat(description).isEqualTo("category description")
      }
      with(activityTier) {
        assertThat(eventTierId).isEqualTo(2)
        assertThat(code).isEqualTo("TIER_2")
        assertThat(description).isEqualTo("Tier 2")
      }
      with(organiser!!) {
        assertThat(eventOrganiserId).isEqualTo(1)
        assertThat(code).isEqualTo("PRISON_STAFF")
        assertThat(description).isEqualTo("Prison staff")
      }
    }

    val metricsPropertiesMap = mapOf(
      PRISON_CODE_PROPERTY_KEY to activityCaptor.firstValue.prisonCode,
      ACTIVITY_NAME_PROPERTY_KEY to activityCaptor.firstValue.summary,
      EVENT_TIER_PROPERTY_KEY to "Tier 2",
      EVENT_ORGANISER_PROPERTY_KEY to "Prison staff",
      ACTIVITY_ID_PROPERTY_KEY to "1",
      INTERNAL_LOCATION_DESCRIPTION_PROPERTY_KEY to "Off Wing",
    )
    verify(telemetryClient).trackEvent(TelemetryEvent.ACTIVITY_EDITED.value, metricsPropertiesMap, activityMetricsMap())
    verify(outboundEventsService).send(OutboundEvent.ACTIVITY_SCHEDULE_UPDATED, savedActivityEntity.schedules().first().activityScheduleId)
    verifyNoMoreInteractions(outboundEventsService)
  }

  @Test
  fun `updateActivity - duplicate summary`() {
    val savedActivityEntity: ActivityEntity = mapper.read("activity/activity-entity-1.json")
    whenever(activityCategoryRepository.findById(any())).thenReturn(Optional.of(activityCategory()))
    whenever(eventTierRepository.findByCode(any())).thenReturn(eventTier())
    whenever(prisonPayBandRepository.findByPrisonCode(any())).thenReturn(prisonPayBandsLowMediumHigh())
    whenever(
      activityRepository.findByActivityIdAndPrisonCodeWithFilters(
        1,
        MOORLAND_PRISON_CODE,
        LocalDate.now(),
      ),
    ).thenReturn(savedActivityEntity)
    val updateDuplicateActivityRequest: ActivityUpdateRequest = mapper.read("activity/activity-update-request-5.json")

    whenever(activityRepository.existingLiveActivity(MOORLAND_PRISON_CODE, updateDuplicateActivityRequest.summary!!, TimeSource.today())).thenReturn(true)

    assertThatThrownBy {
      service().updateActivity(
        MOORLAND_PRISON_CODE,
        1,
        updateDuplicateActivityRequest,
        "SCH_ACTIVITY",
      )
    }
      .isInstanceOf(IllegalArgumentException::class.java)
      .hasMessage("Change the activity name. There is already an activity called 'IT level 2'")

    verify(activityRepository, never()).saveAndFlush(any())
    verifyNoInteractions(manageAttendancesService)
  }

  @Test
  fun `updateActivity - category id not found`() {
    val updatedBy = "SCH_ACTIVITY"
    val savedActivityEntity: ActivityEntity = mapper.read("activity/activity-entity-1.json")
    whenever(
      activityRepository.findByActivityIdAndPrisonCodeWithFilters(
        1,
        MOORLAND_PRISON_CODE,
        LocalDate.now(),
      ),
    ).thenReturn(savedActivityEntity)

    val updateActivityRequest: ActivityUpdateRequest = mapper.read("activity/activity-update-request-1.json")

    whenever(activityCategoryRepository.findById(1)).thenReturn(Optional.empty())

    assertThatThrownBy { service().updateActivity(MOORLAND_PRISON_CODE, 1, updateActivityRequest, updatedBy) }
      .isInstanceOf(IllegalArgumentException::class.java)
      .hasMessage("Activity Category 1 not found")

    verifyNoInteractions(manageAttendancesService)
  }

  @Test
  fun `updateActivity - tier code not found`() {
    val updatedBy = "SCH_ACTIVITY"
    val savedActivityEntity: ActivityEntity = mapper.read("activity/activity-entity-1.json")
    whenever(
      activityRepository.findByActivityIdAndPrisonCodeWithFilters(
        1,
        MOORLAND_PRISON_CODE,
        LocalDate.now(),
      ),
    ).thenReturn(savedActivityEntity)

    val updateActivityRequest: ActivityUpdateRequest = mapper.read("activity/activity-update-request-1.json")

    val activityCategory = activityCategory()
    whenever(activityCategoryRepository.findById(1)).thenReturn(Optional.of(activityCategory))
    whenever(eventTierRepository.findByCode("TIER_2")).thenReturn(null)
    whenever(eventOrganiserRepository.findByCode(any())).thenReturn(eventOrganiser())

    assertThatThrownBy { service().updateActivity(MOORLAND_PRISON_CODE, 1, updateActivityRequest, updatedBy) }
      .isInstanceOf(IllegalArgumentException::class.java)
      .hasMessage("Event tier \"TIER_2\" not found")

    verifyNoInteractions(manageAttendancesService)
  }

  @Test
  fun `updateActivity - organiser code not found`() {
    val updatedBy = "SCH_ACTIVITY"
    val savedActivityEntity: ActivityEntity = mapper.read("activity/activity-entity-1.json")
    whenever(
      activityRepository.findByActivityIdAndPrisonCodeWithFilters(
        1,
        MOORLAND_PRISON_CODE,
        LocalDate.now(),
      ),
    ).thenReturn(savedActivityEntity)

    val updateActivityRequest: ActivityUpdateRequest = mapper.read("activity/activity-update-request-1.json")

    val activityCategory = activityCategory()
    whenever(activityCategoryRepository.findById(1)).thenReturn(Optional.of(activityCategory))
    whenever(eventTierRepository.findByCode(any())).thenReturn(eventTier())
    whenever(eventOrganiserRepository.findByCode("PRISON_STAFF")).thenReturn(null)

    assertThatThrownBy { service().updateActivity(MOORLAND_PRISON_CODE, 1, updateActivityRequest, updatedBy) }
      .isInstanceOf(IllegalArgumentException::class.java)
      .hasMessage("Event organiser \"PRISON_STAFF\" not found")

    verifyNoInteractions(manageAttendancesService)
  }

  @Test
  fun `updateActivity - update category`() {
    val updateActivityRequest: ActivityUpdateRequest = mapper.read("activity/activity-update-request-2.json")

    val beforeActivityCategory = activityCategory()
    whenever(activityCategoryRepository.findById(1)).thenReturn(Optional.of(beforeActivityCategory))

    val afterActivityCategory = activityCategory2()
    whenever(activityCategoryRepository.findById(2)).thenReturn(Optional.of(afterActivityCategory))
    whenever(eventTierRepository.findById(1)).thenReturn(Optional.of(eventTier()))
    whenever(eventOrganiserRepository.findById(1)).thenReturn(Optional.of(eventOrganiser()))

    val category1 = ActivityCategory(
      activityCategoryId = 1,
      code = "EDUCATION",
      name = "Education",
      description = "Description",
    )
    val beforeActivityEntity = activityEntity(noPayBands = true, category = category1, noSchedules = true)
    beforeActivityEntity.addSchedule(activitySchedule(beforeActivityEntity, activityScheduleId = beforeActivityEntity.activityId, noAllocations = true))

    whenever(
      activityRepository.findByActivityIdAndPrisonCodeWithFilters(
        1,
        MOORLAND_PRISON_CODE,
        LocalDate.now(),
      ),
    ).thenReturn(beforeActivityEntity)

    val category2 = ActivityCategory(
      activityCategoryId = 2,
      code = "EDUCATION",
      name = "Education",
      description = "Description",
    )
    val afterActivityEntity = activityEntity(noPayBands = true, category = category2, noSchedules = true)
    afterActivityEntity.addSchedule(activitySchedule(afterActivityEntity, activityScheduleId = afterActivityEntity.activityId, noAllocations = true))

    whenever(activityRepository.saveAndFlush(any<ActivityEntity>())).thenReturn(afterActivityEntity)
    whenever(prisonPayBandRepository.findByPrisonCode(MOORLAND_PRISON_CODE)).thenReturn(prisonPayBandsLowMediumHigh())
    whenever(prisonApiClient.getEducationLevel("1")).thenReturn(Mono.just(educationLevel))

    service().updateActivity(MOORLAND_PRISON_CODE, 1, updateActivityRequest, "SCH_ACTIVITY")

    verify(activityCategoryRepository).findById(2)
    verify(activityRepository).saveAndFlush(activityCaptor.capture())
    verifyNoInteractions(manageAttendancesService)

    with(activityCaptor.firstValue.activityCategory) {
      assertThat(activityCategoryId).isEqualTo(2)
      assertThat(code).isEqualTo("category code 2")
      assertThat(description).isEqualTo("category description 2")
    }
  }

  @Test
  fun `updateActivity - update end date`() {
    val newEndDate = TimeSource.today().plusYears(1)
    val beforeActivityEntity: ActivityEntity = mapper.read("activity/activity-entity-3.json")
    val updateActivityRequest = ActivityUpdateRequest(endDate = newEndDate)

    beforeActivityEntity.addSchedule(
      description = "Woodwork",
      internalLocation = locationDetails(
        locationId = 1,
        dpsLocationId = UUID.randomUUID(),
        code = "WW",
        description = "The wood work room description",
        agencyId = "MDI",
      ),
      capacity = 10,
      startDate = beforeActivityEntity.startDate,
      endDate = beforeActivityEntity.endDate,
      runsOnBankHoliday = true,
      scheduleWeeks = 1,
    )

    with(beforeActivityEntity.schedules().first()) {
      allocatePrisoner(
        prisonerNumber = "123456".toPrisonerNumber(),
        payBand = lowPayBand,
        bookingId = 10001,
        allocatedBy = "FRED",
        startDate = LocalDate.now().plusDays(1),
        endDate = updateActivityRequest.endDate?.plusYears(1),
      )

      allocatePrisoner(
        prisonerNumber = "654321".toPrisonerNumber(),
        payBand = lowPayBand,
        bookingId = 20002,
        allocatedBy = "BOB",
        startDate = LocalDate.now().plusDays(2),
        endDate = null,
      )
    }

    val afterActivityEntity: ActivityEntity = mapper.read("activity/updated-activity-entity-1.json")

    whenever(
      activityRepository.findByActivityIdAndPrisonCodeWithFilters(
        1,
        MOORLAND_PRISON_CODE,
        LocalDate.now(),
      ),
    ).thenReturn(beforeActivityEntity)
    whenever(activityRepository.saveAndFlush(any<ActivityEntity>())).thenReturn(afterActivityEntity)

    service().updateActivity(MOORLAND_PRISON_CODE, 1, updateActivityRequest, "SCH_ACTIVITY")

    verify(activityRepository).saveAndFlush(activityCaptor.capture())
    verifyNoInteractions(manageAttendancesService)

    with(activityCaptor.firstValue) {
      endDate isEqualTo newEndDate
      schedules().first().endDate isEqualTo newEndDate
      schedules().first().allocations().single { it.prisonerNumber == "123456" }.endDate isEqualTo newEndDate
      schedules().first().allocations().single { it.prisonerNumber == "654321" }.endDate isEqualTo null
    }
  }

  @Test
  fun `updateActivity - update pay`() {
    val updateActivityRequest: ActivityUpdateRequest = mapper.read("activity/activity-update-request-3.json")
    val activityEntity = activityEntity(noPayBands = true).copy(activityId = 17)
    activityEntity.addSchedule(activitySchedule(activityEntity, activityScheduleId = activityEntity.activityId, noAllocations = true))

    whenever(
      activityRepository.findByActivityIdAndPrisonCodeWithFilters(
        17,
        MOORLAND_PRISON_CODE,
        LocalDate.now(),
      ),
    ).thenReturn(activityEntity)
    whenever(activityRepository.saveAndFlush(any<ActivityEntity>())).thenReturn(activityEntity)
    whenever(prisonPayBandRepository.findByPrisonCode(MOORLAND_PRISON_CODE)).thenReturn(prisonPayBandsLowMediumHigh())

    service().updateActivity(MOORLAND_PRISON_CODE, 17, updateActivityRequest, "SCH_ACTIVITY")

    verify(activityRepository).saveAndFlush(activityCaptor.capture())
    verifyNoInteractions(manageAttendancesService)

    with(activityCaptor.firstValue) {
      assertThat(activityPay()).hasSize(1)
      assertThat(activityPayHistory()).hasSize(1)
    }
  }

  @Test
  fun `updateActivity - update pay with multiple pay rates for the same incentive level and pay band`() {
    val apr1 = activityPayCreateRequest(
      incentiveNomisCode = "BAS",
      incentiveLevel = "Basic",
      payBandId = 1,
      rate = 125,
      pieceRate = 150,
      pieceRateItems = 10,
    )

    val apr2 = activityPayCreateRequest(
      incentiveNomisCode = "BAS",
      incentiveLevel = "Basic",
      payBandId = 1,
      rate = 150,
      pieceRate = 150,
      pieceRateItems = 10,
      startDate = LocalDate.now().plusDays(25),
    )

    val aprh1 = activityPayHistoryCreateRequest(
      incentiveNomisCode = "BAS",
      incentiveLevel = "Basic",
      payBandId = 1,
      rate = 125,
      changedDetails = "New pay rate added: £1.25",
      changedBy = "joebloggs",
    )

    val aprh2 = activityPayHistoryCreateRequest(
      incentiveNomisCode = "BAS",
      incentiveLevel = "Basic",
      payBandId = 1,
      rate = 150,
      startDate = LocalDate.now().plusDays(25),
      changedDetails = "New pay rate added: £1.50",
      changedBy = "joebloggs",
    )

    val updateActivityRequest: ActivityUpdateRequest =
      mapper.read<ActivityUpdateRequest>("activity/activity-update-request-3.json").copy(pay = listOf(apr1, apr2), payChange = listOf(aprh1, aprh2))

    val activityEntity: ActivityEntity = activityEntity(noPayBands = true).copy(activityId = 17)
    activityEntity.addSchedule(activitySchedule(activityEntity, activityScheduleId = activityEntity.activityId, noAllocations = true))

    whenever(
      activityRepository.findByActivityIdAndPrisonCodeWithFilters(
        17,
        MOORLAND_PRISON_CODE,
        LocalDate.now(),
      ),
    ).thenReturn(activityEntity)
    whenever(activityRepository.saveAndFlush(any<ActivityEntity>())).thenReturn(activityEntity)
    whenever(prisonPayBandRepository.findByPrisonCode(MOORLAND_PRISON_CODE)).thenReturn(prisonPayBandsLowMediumHigh())

    service().updateActivity(MOORLAND_PRISON_CODE, 17, updateActivityRequest, "SCH_ACTIVITY")

    verify(activityRepository).saveAndFlush(activityCaptor.capture())
    verifyNoInteractions(manageAttendancesService)

    with(activityCaptor.firstValue) {
      assertThat(activityPay()).hasSize(2)
      assertThat(activityPayHistory()).hasSize(2)
    }

    with(activityCaptor.firstValue.activityPay()) {
      single { it.startDate == null }
      single { it.startDate == LocalDate.now().plusDays(25) }
    }

    with(activityCaptor.firstValue.activityPayHistory()) {
      single { it.startDate == null && it.changedDetails == "New pay rate added: £1.25" }
      single { it.startDate == LocalDate.now().plusDays(25) && it.changedDetails == "New pay rate added: £1.50" }
    }
  }

  @Test
  fun `updateActivity - update pay with multiple pay rates for the same incentive level, pay band and start date fails`() {
    val apr1 = activityPayCreateRequest(
      incentiveNomisCode = "BAS",
      incentiveLevel = "Basic",
      payBandId = 1,
      rate = 125,
      pieceRate = 150,
      pieceRateItems = 10,
      startDate = LocalDate.now().plusDays(25),
    )

    val apr2 = activityPayCreateRequest(
      incentiveNomisCode = "BAS",
      incentiveLevel = "Basic",
      payBandId = 1,
      rate = 150,
      pieceRate = 150,
      pieceRateItems = 10,
      startDate = LocalDate.now().plusDays(25),
    )

    val aprh1 = activityPayHistoryCreateRequest(
      incentiveNomisCode = "BAS",
      incentiveLevel = "Basic",
      payBandId = 1,
      rate = 125,
      startDate = LocalDate.now().plusDays(25),
      changedDetails = "New pay rate added: £1.25",
      changedBy = "joebloggs",
    )

    val aprh2 = activityPayHistoryCreateRequest(
      incentiveNomisCode = "BAS",
      incentiveLevel = "Basic",
      payBandId = 1,
      rate = 150,
      startDate = LocalDate.now().plusDays(25),
      changedDetails = "New pay rate added: £1.50",
      changedBy = "joebloggs",
    )

    val updateActivityRequest: ActivityUpdateRequest =
      mapper.read<ActivityUpdateRequest>("activity/activity-update-request-3.json").copy(pay = listOf(apr1, apr2), payChange = listOf(aprh1, aprh2))

    val activityEntity: ActivityEntity = activityEntity(noPayBands = true).copy(activityId = 17)

    whenever(
      activityRepository.findByActivityIdAndPrisonCodeWithFilters(
        17,
        MOORLAND_PRISON_CODE,
        LocalDate.now(),
      ),
    ).thenReturn(activityEntity)
    whenever(activityRepository.saveAndFlush(any<ActivityEntity>())).thenReturn(activityEntity)
    whenever(prisonPayBandRepository.findByPrisonCode(MOORLAND_PRISON_CODE)).thenReturn(prisonPayBandsLowMediumHigh())

    assertThatThrownBy {
      service().updateActivity(MOORLAND_PRISON_CODE, 17, updateActivityRequest, "TEST")
    }.isInstanceOf(IllegalArgumentException::class.java)
      .hasMessage("The pay band, incentive level and start date combination must be unique for each pay rate")

    verifyNoInteractions(manageAttendancesService)
  }

  @Test
  fun `updateActivity - cannot delete a pay rate with someone allocated`() {
    val activity = activityEntity(activityId = 17)
    val allocations = activity.schedules().flatMap { it.allocations(excludeEnded = true) }
    val prisonerNumbers = allocations.map { it.prisonerNumber }.distinct()
    val request = ActivityUpdateRequest(pay = emptyList())

    whenever(
      activityRepository.findByActivityIdAndPrisonCodeWithFilters(17, MOORLAND_PRISON_CODE, LocalDate.now()),
    ).thenReturn(activity)
    whenever(prisonPayBandRepository.findByPrisonCode(MOORLAND_PRISON_CODE)).thenReturn(prisonPayBandsLowMediumHigh())
    whenever(prisonerSearchApiClient.findByPrisonerNumbers(prisonerNumbers))
      .thenReturn(prisonerNumbers.map { PrisonerSearchPrisonerFixture.instance(prisonerNumber = it) })

    assertThatThrownBy {
      service().updateActivity(MOORLAND_PRISON_CODE, 17, request, "TEST")
    }.isInstanceOf(IllegalArgumentException::class.java)
      .hasMessage("You cannot remove this pay rate because people are allocated to it.")
  }

  @Test
  fun `updateActivity - cannot remove an allocated pay rate without a replacement for its incentive level`() {
    val activity = activityEntity(activityId = 17)
    val allocations = activity.schedules().flatMap { it.allocations(excludeEnded = true) }
    val prisonerNumbers = allocations.map { it.prisonerNumber }.distinct()
    val request = ActivityUpdateRequest(
      pay = listOf(activityPayCreateRequest(incentiveNomisCode = "STD", incentiveLevel = "Standard", payBandId = 2)),
    )

    whenever(
      activityRepository.findByActivityIdAndPrisonCodeWithFilters(17, MOORLAND_PRISON_CODE, LocalDate.now()),
    ).thenReturn(activity)
    whenever(prisonPayBandRepository.findByPrisonCode(MOORLAND_PRISON_CODE)).thenReturn(prisonPayBandsLowMediumHigh())
    whenever(prisonerSearchApiClient.findByPrisonerNumbers(prisonerNumbers))
      .thenReturn(prisonerNumbers.map { PrisonerSearchPrisonerFixture.instance(prisonerNumber = it) })

    assertThatThrownBy {
      service().updateActivity(MOORLAND_PRISON_CODE, 17, request, "TEST")
    }.isInstanceOf(IllegalArgumentException::class.java)
      .hasMessage("You cannot remove this pay rate because people are allocated to it.")
  }

  @Test
  fun `updateActivity - cannot delete a current pay rate with someone allocated when only a future rate is kept`() {
    val tomorrow = LocalDate.now().plusDays(1)
    val payBand = prisonPayBandsLowMediumHigh().first()
    val activity = activityEntity(activityId = 17)
    activity.addPay(
      incentiveNomisCode = "BAS",
      incentiveLevel = "Basic",
      payBand = payBand,
      rate = 35,
      pieceRate = 40,
      pieceRateItems = 50,
      startDate = tomorrow,
    )
    val allocations = activity.schedules().flatMap { it.allocations(excludeEnded = true) }
    val prisonerNumbers = allocations.map { it.prisonerNumber }.distinct()
    val request = ActivityUpdateRequest(
      pay = listOf(
        activityPayCreateRequest(
          incentiveNomisCode = "BAS",
          incentiveLevel = "Basic",
          payBandId = payBand.prisonPayBandId,
          rate = 35,
          startDate = tomorrow,
        ),
      ),
    )

    whenever(
      activityRepository.findByActivityIdAndPrisonCodeWithFilters(17, MOORLAND_PRISON_CODE, LocalDate.now()),
    ).thenReturn(activity)
    whenever(prisonPayBandRepository.findByPrisonCode(MOORLAND_PRISON_CODE)).thenReturn(prisonPayBandsLowMediumHigh())
    whenever(prisonerSearchApiClient.findByPrisonerNumbers(prisonerNumbers))
      .thenReturn(prisonerNumbers.map { PrisonerSearchPrisonerFixture.instance(prisonerNumber = it) })

    assertThatThrownBy {
      service().updateActivity(MOORLAND_PRISON_CODE, 17, request, "TEST")
    }.isInstanceOf(IllegalArgumentException::class.java)
      .hasMessage("You cannot remove this pay rate because people are allocated to it.")
  }

  @Test
  fun `updateActivity - update pay band where someone is allocated to it`() {
    val updateActivityRequest: ActivityUpdateRequest = mapper.read("activity/activity-update-request-6.json")
    val activityEntity: ActivityEntity = activityEntity()

    whenever(
      activityRepository.findByActivityIdAndPrisonCodeWithFilters(
        17,
        MOORLAND_PRISON_CODE,
        LocalDate.now(),
      ),
    ).thenReturn(activityEntity)
    whenever(activityRepository.saveAndFlush(any<ActivityEntity>())).thenReturn(activityEntity)
    whenever(prisonPayBandRepository.findByPrisonCode(MOORLAND_PRISON_CODE)).thenReturn(prisonPayBandsLowMediumHigh())

    val prisonerNumbers = activityEntity.schedules().first().allocations().map { it.prisonerNumber }
    val prisoners = prisonerNumbers.map { PrisonerSearchPrisonerFixture.instance(prisonerNumber = it) }
    whenever(prisonerSearchApiClient.findByPrisonerNumbers(prisonerNumbers)).thenReturn(prisoners)

    service().updateActivity(MOORLAND_PRISON_CODE, 17, updateActivityRequest, "SCH_ACTIVITY")

    verify(activityRepository).saveAndFlush(activityCaptor.capture())
    verifyNoInteractions(manageAttendancesService)

    with(activityCaptor.firstValue) {
      assertThat(activityPay()).hasSize(1)
      assertThat(activityPayHistory()).hasSize(1)
      assertThat(schedules().first().allocations().first().payBand?.prisonPayBandId).isEqualTo(updateActivityRequest.pay!!.first().payBandId)
    }
    verify(outboundEventsService).send(OutboundEvent.ACTIVITY_SCHEDULE_UPDATED, 1L)
    verify(outboundEventsService).send(OutboundEvent.PRISONER_ALLOCATION_AMENDED, 0L)
  }

  @Test
  fun `updateActivity - update pay band where there is multiple pays for the same incentive level and nomic code and someone is allocated to it`() {
    val updateActivityRequest: ActivityUpdateRequest = mapper.read("activity/activity-update-request-7.json")
    val activityEntity: ActivityEntity = activityEntity()

    whenever(
      activityRepository.findByActivityIdAndPrisonCodeWithFilters(
        17,
        MOORLAND_PRISON_CODE,
        LocalDate.now(),
      ),
    ).thenReturn(activityEntity)
    whenever(activityRepository.saveAndFlush(any<ActivityEntity>())).thenReturn(activityEntity)
    whenever(prisonPayBandRepository.findByPrisonCode(MOORLAND_PRISON_CODE)).thenReturn(prisonPayBandsLowMediumHigh())

    val prisonerNumbers = activityEntity.schedules().first().allocations().map { it.prisonerNumber }
    val prisoners = prisonerNumbers.map { PrisonerSearchPrisonerFixture.instance(prisonerNumber = it) }
    whenever(prisonerSearchApiClient.findByPrisonerNumbers(prisonerNumbers)).thenReturn(prisoners)

    service().updateActivity(MOORLAND_PRISON_CODE, 17, updateActivityRequest, "SCH_ACTIVITY")

    verify(activityRepository).saveAndFlush(activityCaptor.capture())
    verifyNoInteractions(manageAttendancesService)

    with(activityCaptor.firstValue) {
      assertThat(activityPay()).hasSize(2)
      assertThat(activityPayHistory()).hasSize(2)
      assertThat(schedules().first().allocations().first().payBand?.prisonPayBandId).isEqualTo(updateActivityRequest.pay!!.last().payBandId)
    }
    verify(outboundEventsService).send(OutboundEvent.ACTIVITY_SCHEDULE_UPDATED, 1L)
    verify(outboundEventsService).send(OutboundEvent.PRISONER_ALLOCATION_AMENDED, 0L)
  }

  @Test
  fun `updateActivity - update start date fails if new date not in future`() {
    val activity = activityEntity(startDate = TimeSource.tomorrow(), endDate = TimeSource.tomorrow().plusDays(1))

    whenever(
      activityRepository.findByActivityIdAndPrisonCodeWithFilters(
        1,
        MOORLAND_PRISON_CODE,
        LocalDate.now(),
      ),
    ).thenReturn(activity)

    assertThatThrownBy {
      service().updateActivity(MOORLAND_PRISON_CODE, 1, ActivityUpdateRequest(startDate = TimeSource.today()), "TEST")
    }.isInstanceOf(IllegalArgumentException::class.java)
      .hasMessage("Activity start date cannot be changed. Start date must be in the future.")

    verifyNoInteractions(manageAttendancesService)
  }

  @Test
  fun `updateActivity - update start date fails if new date after end date`() {
    val activity = activityEntity(startDate = TimeSource.tomorrow(), endDate = TimeSource.tomorrow().plusDays(1))

    whenever(
      activityRepository.findByActivityIdAndPrisonCodeWithFilters(
        1,
        MOORLAND_PRISON_CODE,
        LocalDate.now(),
      ),
    ).thenReturn(activity)

    assertThatThrownBy {
      service().updateActivity(
        MOORLAND_PRISON_CODE,
        1,
        ActivityUpdateRequest(startDate = activity.endDate?.plusDays(1)),
        "TEST",
      )
    }.isInstanceOf(IllegalArgumentException::class.java)
      .hasMessage("Activity start date cannot be changed. Start date cannot be after the end date.")

    verifyNoInteractions(manageAttendancesService)
  }

  @Test
  fun `updateActivity - update start date fails if activity has already started`() {
    val activity = activityEntity(startDate = TimeSource.today(), endDate = TimeSource.tomorrow().plusWeeks(1))

    whenever(
      activityRepository.findByActivityIdAndPrisonCodeWithFilters(
        1,
        MOORLAND_PRISON_CODE,
        LocalDate.now(),
      ),
    ).thenReturn(activity)

    assertThatThrownBy {
      service().updateActivity(MOORLAND_PRISON_CODE, 1, ActivityUpdateRequest(startDate = TimeSource.tomorrow()), "TEST")
    }.isInstanceOf(IllegalArgumentException::class.java)
      .hasMessage("Activity start date cannot be changed. Activity already started.")

    verifyNoInteractions(manageAttendancesService)
  }

  @Test
  fun `updateActivity - update start date fails if activity has allocations already started`() {
    val activity = activityEntity(startDate = TimeSource.today(), endDate = TimeSource.tomorrow().plusWeeks(1))

    whenever(
      activityRepository.findByActivityIdAndPrisonCodeWithFilters(
        1,
        MOORLAND_PRISON_CODE,
        LocalDate.now(),
      ),
    ).thenReturn(activity)

    assertThatThrownBy {
      service().updateActivity(MOORLAND_PRISON_CODE, 1, ActivityUpdateRequest(startDate = TimeSource.tomorrow()), "TEST")
    }.isInstanceOf(IllegalArgumentException::class.java)
      .hasMessage("Activity start date cannot be changed. Activity already started.")

    verifyNoInteractions(manageAttendancesService)
  }

  @Test
  fun `updateActivity - update end date fails if removeEndDate is also true`() {
    val activity = activityEntity(startDate = TimeSource.tomorrow(), endDate = TimeSource.tomorrow().plusDays(1))

    whenever(
      activityRepository.findByActivityIdAndPrisonCodeWithFilters(
        1,
        MOORLAND_PRISON_CODE,
        LocalDate.now(),
      ),
    ).thenReturn(activity)

    assertThatThrownBy {
      service().updateActivity(
        MOORLAND_PRISON_CODE,
        1,
        ActivityUpdateRequest(endDate = activity.endDate?.plusDays(1), removeEndDate = true),
        "TEST",
      )
    }.isInstanceOf(IllegalArgumentException::class.java)
      .hasMessage("removeEndDate flag cannot be true when an endDate is also supplied.")

    verifyNoInteractions(manageAttendancesService)
  }

  @Test
  fun `updateActivity - removal of the end date is successful`() {
    val activity = activityEntity(
      startDate = TimeSource.tomorrow(),
      endDate = TimeSource.tomorrow().plusDays(1),
      noSchedules = true,
    ).apply {
      this.addSchedule(
        activitySchedule(
          this,
          activityScheduleId = 1,
          daysOfWeek = DayOfWeek.entries.toSet(),
        ),
      )
    }

    whenever(
      activityRepository.findByActivityIdAndPrisonCodeWithFilters(
        1,
        MOORLAND_PRISON_CODE,
        LocalDate.now(),
      ),
    ).thenReturn(activity)

    assertThat(activity.endDate).isEqualTo(TimeSource.tomorrow().plusDays(1))
    activity.schedules().forEach { activitySchedule ->
      assertThat(
        activitySchedule.instances().find { i -> i.sessionDate > TimeSource.tomorrow().plusDays(1) },
      ).isNull()
    }

    service().updateActivity(MOORLAND_PRISON_CODE, 1, ActivityUpdateRequest(removeEndDate = true), "TEST")

    verify(activityRepository).saveAndFlush(activityCaptor.capture())
    verifyNoInteractions(manageAttendancesService)

    with(activityCaptor.firstValue) {
      assertThat(endDate).isNull()
      schedules().forEach { s ->
        // assert end date set to null and instances are scheduled into the future
        assertThat(s.endDate).isNull()
        assertThat(s.instances().find { i -> i.sessionDate > TimeSource.tomorrow().plusDays(1) }).isNotNull
      }
    }
  }

  @Test
  fun `updateActivity - setting of the end date is successful`() {
    val activity = activityEntity(startDate = TimeSource.tomorrow())
    activity.schedules().forEach {
      val everydaySlot = it.addSlot(1, LocalTime.NOON to LocalTime.NOON.plusHours(1), DayOfWeek.entries.toSet(), TimeSlot.PM)
      it.addInstance(TimeSource.tomorrow().plusDays(1), everydaySlot)
      it.addInstance(TimeSource.tomorrow().plusDays(2), everydaySlot)
      it.addInstance(TimeSource.tomorrow().plusDays(3), everydaySlot)
      it.addInstance(TimeSource.tomorrow().plusDays(4), everydaySlot)
    }

    whenever(
      activityRepository.findByActivityIdAndPrisonCodeWithFilters(
        1,
        MOORLAND_PRISON_CODE,
        LocalDate.now(),
      ),
    ).thenReturn(activity)

    service().updateActivity(MOORLAND_PRISON_CODE, 1, ActivityUpdateRequest(endDate = TimeSource.tomorrow()), "TEST")

    verify(activityRepository).saveAndFlush(activityCaptor.capture())
    verifyNoInteractions(manageAttendancesService)

    with(activityCaptor.firstValue) {
      // assert end date set and future instances ahead of the new end date are removed
      assertThat(endDate).isEqualTo(TimeSource.tomorrow())
      schedules().forEach { s ->
        assertThat(s.endDate).isEqualTo(TimeSource.tomorrow())
        assertThat(s.instances().find { i -> i.sessionDate > TimeSource.tomorrow() }).isNull()
        assertThat(s.instances().find { i -> i.sessionDate == TimeSource.tomorrow() }).isNotNull
      }
    }
  }

  @Test
  fun `updateActivity - prolonging the end date into the future is successful`() {
    val activity =
      activityEntity(startDate = TimeSource.tomorrow(), endDate = TimeSource.tomorrow().plusDays(1)).also { activity ->
        activity.schedules().forEach { schedule -> schedule.slots().onEach { slot -> slot.runEveryDayOfWeek() } }
      }

    whenever(
      activityRepository.findByActivityIdAndPrisonCodeWithFilters(
        1,
        MOORLAND_PRISON_CODE,
        LocalDate.now(),
      ),
    ).thenReturn(activity)

    val newEndDate = activity.endDate!!.plusDays(4)

    service().updateActivity(MOORLAND_PRISON_CODE, 1, ActivityUpdateRequest(endDate = newEndDate), "TEST")

    verify(activityRepository).saveAndFlush(activityCaptor.capture())
    verifyNoInteractions(manageAttendancesService)

    with(activityCaptor.firstValue) {
      assertThat(endDate).isEqualTo(TimeSource.tomorrow().plusDays(5))
      schedules().forEach { s ->
        // assert end date set and future instances ahead of the new end date are created
        assertThat(s.endDate).isEqualTo(newEndDate)
        assertThat(s.instances().find { i -> i.sessionDate == newEndDate }).isNotNull
        assertThat(s.instances().find { i -> i.sessionDate > newEndDate.plusDays(1) }).isNull()
      }
    }
  }

  @Test
  fun `updateActivity - bringing the end date closer is successful`() {
    val activity = activityEntity(startDate = TimeSource.tomorrow(), endDate = TimeSource.tomorrow().plusDays(5))
    activity.schedules().forEach {
      val everydaySlot = it.addSlot(1, LocalTime.NOON to LocalTime.NOON.plusHours(1), DayOfWeek.entries.toSet(), TimeSlot.PM)
      it.addInstance(TimeSource.tomorrow().plusDays(1), everydaySlot)
      it.addInstance(TimeSource.tomorrow().plusDays(2), everydaySlot)
      it.addInstance(TimeSource.tomorrow().plusDays(3), everydaySlot)
      it.addInstance(TimeSource.tomorrow().plusDays(4), everydaySlot)
      it.addInstance(TimeSource.tomorrow().plusDays(5), everydaySlot)
    }

    whenever(
      activityRepository.findByActivityIdAndPrisonCodeWithFilters(
        1,
        MOORLAND_PRISON_CODE,
        LocalDate.now(),
      ),
    ).thenReturn(activity)

    service().updateActivity(
      MOORLAND_PRISON_CODE,
      1,
      ActivityUpdateRequest(endDate = TimeSource.tomorrow().plusDays(1)),
      "TEST",
    )

    verify(activityRepository).saveAndFlush(activityCaptor.capture())
    verifyNoInteractions(manageAttendancesService)

    with(activityCaptor.firstValue) {
      // assert end date set and future instances ahead of the new end date are removed
      assertThat(endDate).isEqualTo(TimeSource.tomorrow().plusDays(1))
      schedules().forEach { s ->
        assertThat(s.endDate).isEqualTo(TimeSource.tomorrow().plusDays(1))
        assertThat(s.instances().find { i -> i.sessionDate == TimeSource.tomorrow().plusDays(1) }).isNotNull
        assertThat(s.instances().find { i -> i.sessionDate > TimeSource.tomorrow().plusDays(1) }).isNull()
      }
    }
  }

  @Test
  fun `updateActivity - fails if activity has already ended (archived)`() {
    val activity = activityEntity(
      startDate = TimeSource.yesterday().minusDays(1),
      endDate = TimeSource.yesterday(),
    )

    whenever(
      activityRepository.findByActivityIdAndPrisonCodeWithFilters(
        1,
        MOORLAND_PRISON_CODE,
        LocalDate.now(),
      ),
    ).thenReturn(activity)

    assertThatThrownBy {
      service().updateActivity(MOORLAND_PRISON_CODE, 1, ActivityUpdateRequest(endDate = TimeSource.tomorrow()), "TEST")
    }.isInstanceOf(IllegalArgumentException::class.java)
      .hasMessage("Activity cannot be updated because it is now archived.")

    verifyNoInteractions(manageAttendancesService)
  }

  @Test
  fun `updateActivity - fails if activity not found`() {
    whenever(activityRepository.findByActivityIdAndPrisonCode(1, MOORLAND_PRISON_CODE)).thenReturn(null)

    assertThatThrownBy {
      service().updateActivity(PENTONVILLE_PRISON_CODE, 1, ActivityUpdateRequest(endDate = TimeSource.tomorrow()), "TEST")
    }.isInstanceOf(CaseloadAccessException::class.java)

    verifyNoInteractions(manageAttendancesService)
  }

  @Test
  fun `updateActivity - add new slot (adds new instances)`() {
    val activity = activityEntity(noSchedules = true).also {
      whenever(
        activityRepository.findByActivityIdAndPrisonCodeWithFilters(
          it.activityId,
          it.prisonCode,
          LocalDate.now(),
        ),
      ) doReturn (it)
    }

    val schedule = activity.addSchedule(activitySchedule(activity, noInstances = true, noSlots = true))

    schedule.slots() hasSize 0
    schedule.instances() hasSize 0

    val tomorrow = LocalDate.now().plusDays(1)

    service().updateActivity(
      activity.prisonCode,
      activity.activityId,
      ActivityUpdateRequest(
        slots = listOf(
          Slot(
            weekNumber = 1,
            timeSlot = TimeSlot.AM,
            monday = tomorrow.dayOfWeek == DayOfWeek.MONDAY,
            tuesday = tomorrow.dayOfWeek == DayOfWeek.TUESDAY,
            wednesday = tomorrow.dayOfWeek == DayOfWeek.WEDNESDAY,
            thursday = tomorrow.dayOfWeek == DayOfWeek.THURSDAY,
            friday = tomorrow.dayOfWeek == DayOfWeek.FRIDAY,
            saturday = tomorrow.dayOfWeek == DayOfWeek.SATURDAY,
            sunday = tomorrow.dayOfWeek == DayOfWeek.SUNDAY,
          ),
        ),
      ),
      "TEST",
    )

    schedule.slots() hasSize 1
    schedule.instances() hasSize 1

    verifyNoInteractions(manageAttendancesService)
  }

  @Test
  fun `updateActivity - remove slots (removes instances)`() {
    val activity = activityEntity(noSchedules = true).also {
      whenever(
        activityRepository.findByActivityIdAndPrisonCodeWithFilters(
          it.activityId,
          it.prisonCode,
          LocalDate.now(),
        ),
      ) doReturn (it)
    }

    val tomorrow = LocalDate.now().plusDays(1)

    val schedule = activity.addSchedule(activitySchedule(activity, noInstances = true, noSlots = true))
    val slot1 = schedule.addSlot(
      1,
      prisonRegime().amStart to prisonRegime().amFinish,
      setOf(tomorrow.dayOfWeek),
      TimeSlot.AM,
    )
    val slot2 = schedule.addSlot(
      1,
      prisonRegime().pmStart to prisonRegime().pmFinish,
      setOf(tomorrow.plusDays(1).dayOfWeek),
      TimeSlot.PM,
    )
    val instance1 = schedule.addInstance(tomorrow, slot1)
    val instance2 = schedule.addInstance(tomorrow.plusDays(1), slot2)

    schedule.slots() hasSize 2
    schedule.instances() hasSize 2
    assertThat(schedule.slots()).containsAll(listOf(slot1, slot2))
    assertThat(schedule.instances()).containsAll(listOf(instance1, instance2))

    service().updateActivity(
      activity.prisonCode,
      activity.activityId,
      ActivityUpdateRequest(
        slots = listOf(
          Slot(
            weekNumber = 1,
            timeSlot = TimeSlot.AM,
            monday = tomorrow.dayOfWeek == DayOfWeek.MONDAY,
            tuesday = tomorrow.dayOfWeek == DayOfWeek.TUESDAY,
            wednesday = tomorrow.dayOfWeek == DayOfWeek.WEDNESDAY,
            thursday = tomorrow.dayOfWeek == DayOfWeek.THURSDAY,
            friday = tomorrow.dayOfWeek == DayOfWeek.FRIDAY,
            saturday = tomorrow.dayOfWeek == DayOfWeek.SATURDAY,
            sunday = tomorrow.dayOfWeek == DayOfWeek.SUNDAY,
          ),
        ),
      ),
      "TEST",
    )

    schedule.slots() hasSize 1
    schedule.instances() hasSize 1
    assertThat(schedule.slots()).contains(slot1)
    assertThat(schedule.instances()).contains(instance1)

    verifyNoInteractions(manageAttendancesService)
  }

  @Test
  fun `updateActivity - update existing slot (adds & removes instances)`() {
    val activity = activityEntity(noSchedules = true).also {
      whenever(
        activityRepository.findByActivityIdAndPrisonCodeWithFilters(
          it.activityId,
          it.prisonCode,
          LocalDate.now(),
        ),
      ) doReturn (it)
    }

    val tomorrow = LocalDate.now().plusDays(1)

    val schedule = activity.addSchedule(activitySchedule(activity, noInstances = true, noSlots = true))

    val slot1 = schedule.addSlot(
      1,
      prisonRegime().amStart to prisonRegime().amFinish,
      setOf(tomorrow.dayOfWeek),
      TimeSlot.AM,
    )
    val slot2 = schedule.addSlot(
      1,
      prisonRegime().pmStart to prisonRegime().pmFinish,
      setOf(tomorrow.plusDays(1).dayOfWeek),
      TimeSlot.PM,
    )
    val instance1 = schedule.addInstance(tomorrow, slot1)
    val instance2 = schedule.addInstance(tomorrow.plusDays(1), slot2)

    assertThat(schedule.slots()).containsAll(listOf(slot1, slot2))
    assertThat(schedule.instances()).containsAll(listOf(instance1, instance2))

    service().updateActivity(
      activity.prisonCode,
      activity.activityId,
      ActivityUpdateRequest(
        slots = listOf(
          Slot(
            weekNumber = 1,
            timeSlot = TimeSlot.ED,
            monday = tomorrow.dayOfWeek == DayOfWeek.MONDAY,
            tuesday = tomorrow.dayOfWeek == DayOfWeek.TUESDAY,
            wednesday = tomorrow.dayOfWeek == DayOfWeek.WEDNESDAY,
            thursday = tomorrow.dayOfWeek == DayOfWeek.THURSDAY,
            friday = tomorrow.dayOfWeek == DayOfWeek.FRIDAY,
            saturday = tomorrow.dayOfWeek == DayOfWeek.SATURDAY,
            sunday = tomorrow.dayOfWeek == DayOfWeek.SUNDAY,
          ),
          Slot(
            weekNumber = 1,
            timeSlot = TimeSlot.PM,
            monday = tomorrow.plusDays(1).dayOfWeek == DayOfWeek.MONDAY,
            tuesday = tomorrow.plusDays(1).dayOfWeek == DayOfWeek.TUESDAY,
            wednesday = tomorrow.plusDays(1).dayOfWeek == DayOfWeek.WEDNESDAY,
            thursday = tomorrow.plusDays(1).dayOfWeek == DayOfWeek.THURSDAY,
            friday = tomorrow.plusDays(1).dayOfWeek == DayOfWeek.FRIDAY,
            saturday = tomorrow.plusDays(1).dayOfWeek == DayOfWeek.SATURDAY,
            sunday = tomorrow.plusDays(1).dayOfWeek == DayOfWeek.SUNDAY,
          ),
        ),
      ),
      "TEST",
    )

    // One slot and instance should be removed and replaced with one new slot and instance
    schedule.slots() hasSize 2
    schedule.instances() hasSize 2
    assertThat(schedule.instances()).doesNotContain(instance1)
    assertThat(schedule.instances()).contains(instance2)

    verifyNoInteractions(manageAttendancesService)
  }

  @Test
  fun `updateActivity - update existing slot (adds & removes instances) with custom times and different time slots`() {
    val activity = activityEntity(noSchedules = true).also {
      whenever(
        activityRepository.findByActivityIdAndPrisonCodeWithFilters(
          it.activityId,
          it.prisonCode,
          LocalDate.now(),
        ),
      ) doReturn (it)
    }

    val schedule = activity.addSchedule(activitySchedule(activity, noInstances = true, noSlots = true))
    // original slot was for the wrong timeSlot
    val slot1 = schedule.addSlot(
      1,
      Pair<LocalTime, LocalTime>(LocalTime.of(9, 45), LocalTime.of(11, 45)),
      setOf(DayOfWeek.WEDNESDAY),
      TimeSlot.PM,
    )

    val nextWed = LocalDate.now().with(TemporalAdjusters.next(DayOfWeek.WEDNESDAY))
    val instance1 = schedule.addInstance(nextWed, slot1)
    // val instance2 = schedule.addInstance(tomorrow.plusDays(1), slot2)

    assertThat(schedule.slots()).containsAll(listOf(slot1))
    assertThat(schedule.instances()).containsAll(listOf(instance1))

    // updating to change the timeslot only
    service().updateActivity(
      activity.prisonCode,
      activity.activityId,
      ActivityUpdateRequest(
        slots = listOf(
          Slot(
            weekNumber = 1,
            timeSlot = TimeSlot.AM,
            monday = false,
            tuesday = false,
            wednesday = true,
            thursday = false,
            friday = false,
            saturday = false,
            sunday = false,
            customStartTime = LocalTime.of(9, 45),
            customEndTime = LocalTime.of(11, 45),
          ),
        ),
      ),
      "TEST",
    )

    val expectedScheduledInstance = ScheduledInstance(
      activitySchedule = schedule,
      sessionDate = nextWed,
      startTime = LocalTime.of(9, 45),
      endTime = LocalTime.of(11, 45),
      timeSlot = TimeSlot.AM,
    )

    // One slot and instance should be removed and replaced with one new slot and instance
    schedule.slots() hasSize 1
    assertThat(schedule.slots().first().timeSlot).isEqualTo(TimeSlot.AM)
    schedule.instances() hasSize 1
    assertThat(schedule.instances()).doesNotContain(instance1)
    assertThat(schedule.instances() containsExactly listOf(expectedScheduledInstance))

    verifyNoInteractions(manageAttendancesService)
  }

  @Test
  fun `updateActivity - now runs on bank holiday`() {
    val bankHoliday = TimeSource.tomorrow().also { whenever(bankHolidayService.isEnglishBankHoliday(it)) doReturn true }
    val dayAfterBankHoliday = bankHoliday.plusDays(1)

    val activity = activityEntity(startDate = bankHoliday, noSchedules = true).also {
      whenever(
        activityRepository.findByActivityIdAndPrisonCodeWithFilters(
          it.activityId,
          it.prisonCode,
          LocalDate.now(),
        ),
      ) doReturn (it)
    }

    val schedule =
      activity.addSchedule(activitySchedule(activity, runsOnBankHolidays = false, noInstances = true, noSlots = true))
        .apply {
          addSlot(
            1,
            LocalTime.NOON to LocalTime.NOON.plusHours(1),
            setOf(bankHoliday.dayOfWeek, dayAfterBankHoliday.dayOfWeek),
            TimeSlot.PM,
          )
        }

    schedule.instances() hasSize 0

    service().updateActivity(
      activity.prisonCode,
      activity.activityId,
      ActivityUpdateRequest(runsOnBankHoliday = true),
      updatedBy = "TEST",
    )

    schedule.instances() hasSize 2
    schedule.instances()[0].sessionDate isEqualTo bankHoliday
    schedule.instances()[1].sessionDate isEqualTo dayAfterBankHoliday

    verifyNoInteractions(manageAttendancesService)
  }

  @Test
  fun `updateActivity - no longer runs on bank holiday`() {
    val bankHoliday = TimeSource.tomorrow().also { whenever(bankHolidayService.isEnglishBankHoliday(it)) doReturn true }
    val dayAfterBankHoliday = bankHoliday.plusDays(1)

    val activity = activityEntity(startDate = bankHoliday, noSchedules = true).also {
      whenever(
        activityRepository.findByActivityIdAndPrisonCodeWithFilters(
          it.activityId,
          it.prisonCode,
          LocalDate.now(),
        ),
      ) doReturn (it)
    }

    val schedule =
      activity.addSchedule(activitySchedule(activity, runsOnBankHolidays = false, noInstances = true, noSlots = true))
        .apply {
          addSlot(
            1,
            LocalTime.NOON to LocalTime.NOON.plusHours(1),
            setOf(bankHoliday.dayOfWeek, dayAfterBankHoliday.dayOfWeek),
            TimeSlot.PM,
          )
        }

    schedule.instances() hasSize 0

    // Set up bank holiday first so it can be removed
    service().updateActivity(
      activity.prisonCode,
      activity.activityId,
      ActivityUpdateRequest(runsOnBankHoliday = true),
      updatedBy = "TEST",
    )
    assertThat(schedule.instances()).hasSize(2)

    service().updateActivity(
      activity.prisonCode,
      activity.activityId,
      ActivityUpdateRequest(runsOnBankHoliday = false),
      updatedBy = "TEST",
    )

    schedule.instances() hasSize 1
    schedule.instances().first().sessionDate isEqualTo dayAfterBankHoliday

    verifyNoInteractions(manageAttendancesService)
  }

  @Test
  fun `updateActivity - update start date of multi-week schedule`() {
    val tomorrow = LocalDate.now().plusDays(1)

    val activity = activityEntity(
      startDate = tomorrow.plusDays(14),
      noSchedules = true,
    ).also {
      whenever(
        activityRepository.findByActivityIdAndPrisonCodeWithFilters(
          it.activityId,
          it.prisonCode,
          LocalDate.now(),
        ),
      ) doReturn (it)
    }

    val schedule = activity.addSchedule(
      activitySchedule(activity, scheduleWeeks = 2, noSlots = true, noInstances = true, noAllocations = true),
    ).apply {
      addSlot(
        weekNumber = 1,
        slotTimes = LocalTime.NOON to LocalTime.NOON.plusHours(1),
        daysOfWeek = setOf(tomorrow.dayOfWeek, tomorrow.plusDays(2).dayOfWeek),
        TimeSlot.PM,
      )
      addSlot(
        weekNumber = 2,
        slotTimes = LocalTime.NOON to LocalTime.NOON.plusHours(1),
        daysOfWeek = setOf(tomorrow.plusDays(1).dayOfWeek, tomorrow.plusDays(3).dayOfWeek),
        TimeSlot.PM,
      )
    }

    schedule.instances() hasSize 0

    val daysToSchedule = 14L

    service(daysInAdvance = daysToSchedule).updateActivity(
      activity.prisonCode,
      activity.activityId,
      ActivityUpdateRequest(startDate = tomorrow),
      updatedBy = "TEST",
    )

    val week1Instances = schedule.instances().filter { schedule.getWeekNumber(it.sessionDate) == 1 }
    assertThat(week1Instances.size).isEqualTo(2)
    week1Instances.all {
      listOf(
        tomorrow.dayOfWeek,
        tomorrow.plusDays(2).dayOfWeek,
      ).contains(it.dayOfWeek())
    }

    val week2Instances = schedule.instances().filter { schedule.getWeekNumber(it.sessionDate) == 2 }
    assertThat(week2Instances.size).isEqualTo(2)
    week2Instances.all {
      listOf(
        tomorrow.plusDays(1).dayOfWeek,
        tomorrow.plusDays(3).dayOfWeek,
      ).contains(it.dayOfWeek())
    }
  }

  @Test
  fun `updateActivity - update slots of multi-week schedule`() {
    val tomorrow = LocalDate.now().plusDays(1)

    val activity = activityEntity(
      startDate = tomorrow,
      noSchedules = true,
    ).also {
      whenever(
        activityRepository.findByActivityIdAndPrisonCodeWithFilters(
          it.activityId,
          it.prisonCode,
          LocalDate.now(),
        ),
      ) doReturn (it)
    }

    val schedule = activity.addSchedule(
      activitySchedule(activity, scheduleWeeks = 2, noSlots = true, noInstances = true, noAllocations = true),
    ).apply {
      addSlot(
        weekNumber = 1,
        slotTimes = LocalTime.of(9, 0) to LocalTime.of(12, 0),
        daysOfWeek = setOf(tomorrow.dayOfWeek),
        TimeSlot.AM,
      )
    }

    schedule.instances() hasSize 0

    val week2SlotDay = tomorrow.plusDays(1).dayOfWeek

    val daysToSchedule = 14L
    service(daysInAdvance = daysToSchedule).updateActivity(
      activity.prisonCode,
      activity.activityId,
      ActivityUpdateRequest(
        slots = listOf(
          Slot(
            weekNumber = 1,
            timeSlot = TimeSlot.AM,
            monday = tomorrow.dayOfWeek == DayOfWeek.MONDAY,
            tuesday = tomorrow.dayOfWeek == DayOfWeek.TUESDAY,
            wednesday = tomorrow.dayOfWeek == DayOfWeek.WEDNESDAY,
            thursday = tomorrow.dayOfWeek == DayOfWeek.THURSDAY,
            friday = tomorrow.dayOfWeek == DayOfWeek.FRIDAY,
            saturday = tomorrow.dayOfWeek == DayOfWeek.SATURDAY,
            sunday = tomorrow.dayOfWeek == DayOfWeek.SUNDAY,
          ),
          Slot(
            weekNumber = 2,
            timeSlot = TimeSlot.AM,
            monday = week2SlotDay == DayOfWeek.MONDAY,
            tuesday = week2SlotDay == DayOfWeek.TUESDAY,
            wednesday = week2SlotDay == DayOfWeek.WEDNESDAY,
            thursday = week2SlotDay == DayOfWeek.THURSDAY,
            friday = week2SlotDay == DayOfWeek.FRIDAY,
            saturday = week2SlotDay == DayOfWeek.SATURDAY,
            sunday = week2SlotDay == DayOfWeek.SUNDAY,
          ),
        ),
      ),
      updatedBy = "TEST",
    )

    val week1Instances = schedule.instances().filter { schedule.getWeekNumber(it.sessionDate) == 1 }
    assertThat(week1Instances.size).isEqualTo(1)
    week1Instances.all {
      listOf(tomorrow.dayOfWeek).contains(it.dayOfWeek())
    }

    val week2Schedules = schedule.instances().filter { schedule.getWeekNumber(it.sessionDate) == 2 }
    assertThat(week2Schedules.size).isEqualTo(1)
    week2Schedules.all {
      listOf(tomorrow.plusDays(1).dayOfWeek).contains(it.dayOfWeek())
    }
  }

  @Test
  fun `updateActivity - update slots where there is an exclusion`() {
    val tomorrow = LocalDate.now().plusDays(1)

    val activity = activityEntity(
      startDate = tomorrow,
      noSchedules = true,
    ).also {
      whenever(
        activityRepository.findByActivityIdAndPrisonCodeWithFilters(
          it.activityId,
          it.prisonCode,
          LocalDate.now(),
        ),
      ) doReturn (it)
    }

    activity.addSchedule(
      activitySchedule(
        activity,
        scheduleWeeks = 1,
        noSlots = true,
        noInstances = true,
        noAllocations = true,
      ),
    ).apply {
      val slot = addSlot(
        weekNumber = 1,
        slotTimes = LocalTime.of(9, 0) to LocalTime.of(12, 0),
        daysOfWeek = setOf(tomorrow.dayOfWeek),
        TimeSlot.AM,
      )
      allocatePrisoner(
        prisonerNumber = "A1111BB".toPrisonerNumber(),
        bookingId = 20002,
        payBand = lowPayBand,
        allocatedBy = "Mr Blogs",
        startDate = startDate,
      ).apply {
        this.updateExclusion(
          exclusionSlot = Slot(
            weekNumber = slot.weekNumber,
            timeSlot = slot.timeSlot,
            monday = tomorrow.dayOfWeek == DayOfWeek.MONDAY,
            tuesday = tomorrow.dayOfWeek == DayOfWeek.TUESDAY,
            wednesday = tomorrow.dayOfWeek == DayOfWeek.WEDNESDAY,
            thursday = tomorrow.dayOfWeek == DayOfWeek.THURSDAY,
            friday = tomorrow.dayOfWeek == DayOfWeek.FRIDAY,
            saturday = tomorrow.dayOfWeek == DayOfWeek.SATURDAY,
            sunday = tomorrow.dayOfWeek == DayOfWeek.SUNDAY,
          ),
          startDate = tomorrow,
        )
      }
    }

    service().updateActivity(
      activity.prisonCode,
      activity.activityId,
      ActivityUpdateRequest(
        slots = listOf(
          Slot(
            weekNumber = 1,
            timeSlot = TimeSlot.AM,
            monday = tomorrow.dayOfWeek != DayOfWeek.MONDAY,
            tuesday = tomorrow.dayOfWeek != DayOfWeek.TUESDAY,
            wednesday = tomorrow.dayOfWeek != DayOfWeek.WEDNESDAY,
            thursday = tomorrow.dayOfWeek != DayOfWeek.THURSDAY,
            friday = tomorrow.dayOfWeek != DayOfWeek.FRIDAY,
            saturday = tomorrow.dayOfWeek != DayOfWeek.SATURDAY,
            sunday = tomorrow.dayOfWeek != DayOfWeek.SUNDAY,
          ),
        ),
      ),
      updatedBy = "TEST",
    )

    verify(outboundEventsService).send(OutboundEvent.PRISONER_ALLOCATION_AMENDED, 0L)
    verifyNoInteractions(manageAttendancesService)
  }

  @Test
  fun `updateActivity with new slots for today - success`() {
    val today = LocalDate.now()

    val activity = activityEntity(noSchedules = true).also {
      whenever(
        activityRepository.findByActivityIdAndPrisonCodeWithFilters(
          it.activityId,
          it.prisonCode,
          today,
        ),
      ) doReturn (it)
    }

    val schedule = activity.addSchedule(activitySchedule(activity, noInstances = true, noSlots = true))

    schedule.slots() hasSize 0
    schedule.instances() hasSize 0

    val newAttendance1 = mock<Attendance>()
    val newAttendance2 = mock<Attendance>()
    val newAttendances = listOf(newAttendance1, newAttendance2)

    whenever(manageAttendancesService.findAttendancesToCreate(today, activity.prisonCode)).thenReturn(newAttendances)

    service().updateActivity(
      activity.prisonCode,
      activity.activityId,
      ActivityUpdateRequest(
        slots = listOf(
          Slot(
            weekNumber = 1,
            timeSlot = TimeSlot.PM,
            monday = today.dayOfWeek == DayOfWeek.MONDAY,
            tuesday = today.dayOfWeek == DayOfWeek.TUESDAY,
            wednesday = today.dayOfWeek == DayOfWeek.WEDNESDAY,
            thursday = today.dayOfWeek == DayOfWeek.THURSDAY,
            friday = today.dayOfWeek == DayOfWeek.FRIDAY,
            saturday = today.dayOfWeek == DayOfWeek.SATURDAY,
            sunday = today.dayOfWeek == DayOfWeek.SUNDAY,
          ),
        ),
        firstTimeSlotForToday = TimeSlot.AM,
      ),
      "TEST",
    )

    schedule.slots() hasSize 1
    schedule.instances() hasSize 1

    verify(manageAttendancesService).findAttendancesToCreate(today, activity.prisonCode)
    verify(manageAttendancesService).saveAttendances(newAttendances, activity.schedules().first().description)
    verify(manageAttendancesService).sendCreatedEvent(newAttendance1)
    verify(manageAttendancesService).sendCreatedEvent(newAttendance2)
    verifyNoMoreInteractions(manageAttendancesService)
  }

  @Test
  fun `updateActivity - update slots where there is an exclusion - event not emitted if exclusion is not affected`() {
    val tomorrow = LocalDate.now().plusDays(1)

    val activity = activityEntity(
      startDate = tomorrow,
      noSchedules = true,
    ).also {
      whenever(
        activityRepository.findByActivityIdAndPrisonCodeWithFilters(
          it.activityId,
          it.prisonCode,
          LocalDate.now(),
        ),
      ) doReturn (it)
    }

    activity.addSchedule(
      activitySchedule(
        activity,
        scheduleWeeks = 1,
        noSlots = true,
        noInstances = true,
        noAllocations = true,
      ),
    ).apply {
      val slot = addSlot(
        weekNumber = 1,
        slotTimes = LocalTime.of(9, 0) to LocalTime.of(12, 0),
        daysOfWeek = setOf(tomorrow.dayOfWeek),
        TimeSlot.AM,
      )
      allocatePrisoner(
        prisonerNumber = "A1111BB".toPrisonerNumber(),
        bookingId = 20002,
        payBand = lowPayBand,
        allocatedBy = "Mr Blogs",
        startDate = startDate,
      ).apply {
        this.updateExclusion(
          exclusionSlot = Slot(
            weekNumber = slot.weekNumber,
            timeSlot = slot.timeSlot,
            monday = tomorrow.dayOfWeek == DayOfWeek.MONDAY,
            tuesday = tomorrow.dayOfWeek == DayOfWeek.TUESDAY,
            wednesday = tomorrow.dayOfWeek == DayOfWeek.WEDNESDAY,
            thursday = tomorrow.dayOfWeek == DayOfWeek.THURSDAY,
            friday = tomorrow.dayOfWeek == DayOfWeek.FRIDAY,
            saturday = tomorrow.dayOfWeek == DayOfWeek.SATURDAY,
            sunday = tomorrow.dayOfWeek == DayOfWeek.SUNDAY,
          ),
          startDate = tomorrow,
        )
      }
    }

    service().updateActivity(
      activity.prisonCode,
      activity.activityId,
      ActivityUpdateRequest(
        slots = listOf(
          Slot(
            weekNumber = 1,
            timeSlot = TimeSlot.AM,
            monday = true,
            tuesday = true,
            wednesday = true,
            thursday = true,
            friday = true,
            saturday = true,
            sunday = true,
          ),
        ),
      ),
      updatedBy = "TEST",
    )

    verify(outboundEventsService, never()).send(OutboundEvent.PRISONER_ALLOCATION_AMENDED, 0L)
    verifyNoInteractions(manageAttendancesService)
  }

  @Nested
  inner class ScheduleLastChangedImpact {

    private fun buildActivityWithAllocation(
      allocationStartDate: LocalDate = LocalDate.now().minusDays(10),
      initialSlotDaysOfWeek: Set<DayOfWeek> = setOf(DayOfWeek.TUESDAY),
      initialSlotTimeSlot: TimeSlot = TimeSlot.AM,
      initialSlotTimes: Pair<LocalTime, LocalTime> = LocalTime.of(9, 0) to LocalTime.of(12, 0),
    ): ActivityEntity {
      val activity = activityEntity(
        startDate = allocationStartDate,
        noSchedules = true,
      ).also {
        whenever(
          activityRepository.findByActivityIdAndPrisonCodeWithFilters(
            it.activityId,
            it.prisonCode,
            LocalDate.now(),
          ),
        ) doReturn (it)
      }

      activity.addSchedule(
        activitySchedule(
          activity,
          scheduleWeeks = 1,
          noSlots = true,
          noInstances = true,
          noAllocations = true,
        ),
      ).apply {
        // Existing session - present both before and after every update below.
        addSlot(
          weekNumber = 1,
          slotTimes = initialSlotTimes,
          daysOfWeek = initialSlotDaysOfWeek,
          initialSlotTimeSlot,
        )
        allocatePrisoner(
          prisonerNumber = "A1111BB".toPrisonerNumber(),
          bookingId = 20002,
          payBand = lowPayBand,
          allocatedBy = "Mr Blogs",
          startDate = allocationStartDate,
        )
      }

      return activity
    }

    private fun tuesdayAmSlot() = Slot(
      weekNumber = 1,
      timeSlot = TimeSlot.AM,
      monday = false,
      tuesday = true,
      wednesday = false,
      thursday = false,
      friday = false,
      saturday = false,
      sunday = false,
    )

    private fun tuesdayAndMondayAmSlot() = Slot(
      weekNumber = 1,
      timeSlot = TimeSlot.AM,
      monday = true,
      tuesday = true,
      wednesday = false,
      thursday = false,
      friday = false,
      saturday = false,
      sunday = false,
    )

    @Test
    fun `adding Monday AM and prisoner is not excluded records a schedule change impact`() {
      val activity = buildActivityWithAllocation()
      val schedule = activity.schedules().first()
      val allocation = schedule.allocations().first()

      // Add Monday AM alongside the existing Tuesday AM session - no exclusions exist.
      service().updateActivity(
        activity.prisonCode,
        activity.activityId,
        ActivityUpdateRequest(slots = listOf(tuesdayAndMondayAmSlot())),
        updatedBy = "TEST",
      )

      val captor = argumentCaptor<List<ActivityScheduleChangeImpact>>()
      verify(activityScheduleChangeImpactRepository).saveAll(captor.capture())

      with(captor.firstValue.single()) {
        assertThat(allocationId).isEqualTo(allocation.allocationId)
        assertThat(activityScheduleId).isEqualTo(schedule.activityScheduleId)
        // Only Monday AM is genuinely new - Tuesday AM already existed before this update, so it must not appear as added.
        assertThat(addedSessionsJson).contains("MONDAY").doesNotContain("TUESDAY")
        assertThat(removedSessionsJson).isNull()
      }
    }

    @Test
    fun `removing Monday AM whilst the prisoner is attending records a schedule change impact`() {
      val activity = buildActivityWithAllocation()
      val schedule = activity.schedules().first()

      // Start with both Monday AM and Tuesday AM, prisoner has no exclusions.
      service().updateActivity(
        activity.prisonCode,
        activity.activityId,
        ActivityUpdateRequest(slots = listOf(tuesdayAndMondayAmSlot())),
        updatedBy = "TEST",
      )
      val allocation = schedule.allocations().first()

      // Now remove Monday AM, leaving just Tuesday AM.
      service().updateActivity(
        activity.prisonCode,
        activity.activityId,
        ActivityUpdateRequest(slots = listOf(tuesdayAmSlot())),
        updatedBy = "TEST",
      )

      val captor = argumentCaptor<List<ActivityScheduleChangeImpact>>()
      verify(activityScheduleChangeImpactRepository, times(2)).saveAll(captor.capture())

      with(captor.secondValue.single()) {
        assertThat(allocationId).isEqualTo(allocation.allocationId)
        assertThat(removedSessionsJson).contains("MONDAY")
        assertThat(addedSessionsJson).isNull()
      }
    }

    @Test
    fun `removing Monday AM whilst the prisoner is already excluded from it does not record a schedule change impact`() {
      val activity = buildActivityWithAllocation()
      val schedule = activity.schedules().first()

      // Start with both Monday AM and Tuesday AM.
      service().updateActivity(
        activity.prisonCode,
        activity.activityId,
        ActivityUpdateRequest(slots = listOf(tuesdayAndMondayAmSlot())),
        updatedBy = "TEST",
      )
      val allocation = schedule.allocations().first()

      // Prisoner is excluded from Monday AM before it is removed - i.e. they were not attending it.
      allocation.updateExclusion(
        exclusionSlot = Slot(
          weekNumber = 1,
          timeSlot = TimeSlot.AM,
          monday = true,
          tuesday = false,
          wednesday = false,
          thursday = false,
          friday = false,
          saturday = false,
          sunday = false,
        ),
        startDate = LocalDate.now(),
      )

      // Now remove Monday AM, leaving just Tuesday AM.
      service().updateActivity(
        activity.prisonCode,
        activity.activityId,
        ActivityUpdateRequest(slots = listOf(tuesdayAmSlot())),
        updatedBy = "TEST",
      )

      val captor = argumentCaptor<List<ActivityScheduleChangeImpact>>()
      // saveAll is only invoked when there is something to save - the first update (adding Monday AM,
      // no exclusions) produces one impact row; the second update (removing an already-excluded Monday AM)
      // must not produce a second invocation at all as the prisoner is already excluded from Monday AM.
      verify(activityScheduleChangeImpactRepository, times(1)).saveAll(captor.capture())
      assertThat(captor.firstValue).hasSize(1)
      with(captor.firstValue.single()) {
        assertThat(allocationId).isEqualTo(allocation.allocationId)
        assertThat(addedSessionsJson).contains("MONDAY")
        assertThat(addedSessionsJson).doesNotContain("TUESDAY")
        assertThat(removedSessionsJson).isNull()
      }
    }

    @Test
    fun `swapping a session the prisoner is excluded from for a new session only records the added session`() {
      // Existing session - Tuesday PM - which will be swapped for Tuesday AM below.
      val activity = buildActivityWithAllocation(
        initialSlotDaysOfWeek = setOf(DayOfWeek.TUESDAY),
        initialSlotTimeSlot = TimeSlot.PM,
        initialSlotTimes = LocalTime.of(13, 0) to LocalTime.of(16, 0),
      )
      val schedule = activity.schedules().first()
      val allocation = schedule.allocations().first()

      // Prisoner is excluded from Tuesday PM before it is removed - i.e. they were not attending it.
      allocation.updateExclusion(
        exclusionSlot = Slot(
          weekNumber = 1,
          timeSlot = TimeSlot.PM,
          tuesday = true,
          daysOfWeek = setOf(DayOfWeek.TUESDAY),
        ),
        startDate = LocalDate.now(),
      )

      // Remove Tuesday PM (excluded, so not actually attended) and add Tuesday AM (not excluded).
      service().updateActivity(
        activity.prisonCode,
        activity.activityId,
        ActivityUpdateRequest(slots = listOf(tuesdayAmSlot())),
        updatedBy = "TEST",
      )

      val captor = argumentCaptor<List<ActivityScheduleChangeImpact>>()
      verify(activityScheduleChangeImpactRepository).saveAll(captor.capture())

      with(captor.firstValue.single()) {
        assertThat(allocationId).isEqualTo(allocation.allocationId)
        assertThat(addedSessionsJson).contains("AM")
        assertThat(removedSessionsJson).isNull()
      }
    }

    @Test
    fun `activity schedule change before allocation start date still records the impact`() {
      // Impacts are recorded for any non-ended allocation (including allocations that haven't started yet)
      // AllocationsService.getScheduleLastChanged always shows the latest impact for the allocation.
      val allocationStartDate = LocalDate.now().plusDays(5)
      val activity = buildActivityWithAllocation(allocationStartDate = allocationStartDate)

      service().updateActivity(
        activity.prisonCode,
        activity.activityId,
        ActivityUpdateRequest(slots = listOf(tuesdayAndMondayAmSlot())),
        updatedBy = "TEST",
      )

      verify(activityScheduleChangeImpactRepository).saveAll(anyList<ActivityScheduleChangeImpact>())
    }

    private fun buildTwoWeekActivityWithAllocation(
      allocationStartDate: LocalDate = LocalDate.now().minusDays(10),
    ): ActivityEntity {
      val activity = activityEntity(
        startDate = allocationStartDate,
        noSchedules = true,
      ).also {
        whenever(
          activityRepository.findByActivityIdAndPrisonCodeWithFilters(
            it.activityId,
            it.prisonCode,
            LocalDate.now(),
          ),
        ) doReturn (it)
      }

      activity.addSchedule(
        activitySchedule(
          activity,
          scheduleWeeks = 2,
          noSlots = true,
          noInstances = true,
          noAllocations = true,
        ),
      ).apply {
        // Existing sessions - week 1 Tuesday AM, week 2 Wednesday AM - present both before and after every update below.
        addSlot(
          weekNumber = 1,
          slotTimes = LocalTime.of(9, 0) to LocalTime.of(12, 0),
          daysOfWeek = setOf(DayOfWeek.TUESDAY),
          TimeSlot.AM,
        )
        addSlot(
          weekNumber = 2,
          slotTimes = LocalTime.of(9, 0) to LocalTime.of(12, 0),
          daysOfWeek = setOf(DayOfWeek.WEDNESDAY),
          TimeSlot.AM,
        )
        allocatePrisoner(
          prisonerNumber = "A1111BB".toPrisonerNumber(),
          bookingId = 20002,
          payBand = lowPayBand,
          allocatedBy = "Mr Blogs",
          startDate = allocationStartDate,
        )
      }

      return activity
    }

    @Test
    fun `a single request that changes both weeks of a two-week schedule records a separate row per affected week`() {
      // The current UI always submits separate per-week requests (separate "Update Week 1"/"Update Week 2" buttons),
      // but nothing at the API/schema level prevents a single request from containing slots for both weeks. This
      // test guards against that ever producing a combined row - each affected week must get its own row
      val activity = buildTwoWeekActivityWithAllocation()
      val schedule = activity.schedules().first()
      val allocation = schedule.allocations().first()

      // Add Monday AM alongside the existing Tuesday AM (week 1), and Thursday AM alongside the existing Wednesday AM (week 2) - in one request.
      service().updateActivity(
        activity.prisonCode,
        activity.activityId,
        ActivityUpdateRequest(
          slots = listOf(
            Slot(weekNumber = 1, timeSlot = TimeSlot.AM, monday = true, tuesday = true, daysOfWeek = setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY)),
            Slot(weekNumber = 2, timeSlot = TimeSlot.AM, wednesday = true, thursday = true, daysOfWeek = setOf(DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY)),
          ),
        ),
        updatedBy = "TEST",
      )

      val captor = argumentCaptor<List<ActivityScheduleChangeImpact>>()
      verify(activityScheduleChangeImpactRepository).saveAll(captor.capture())

      // Each week's addition is recorded on its own row, tagged with its own week number.
      assertThat(captor.firstValue).hasSize(2)
      with(captor.firstValue.single { it.weekNumber == 1 }) {
        assertThat(allocationId).isEqualTo(allocation.allocationId)
        assertThat(removedSessionsJson).isNull()
        assertThat(addedSessionsJson).contains(""""dayOfWeek":"MONDAY"""").doesNotContain("THURSDAY")
      }
      with(captor.firstValue.single { it.weekNumber == 2 }) {
        assertThat(allocationId).isEqualTo(allocation.allocationId)
        assertThat(removedSessionsJson).isNull()
        assertThat(addedSessionsJson).contains(""""dayOfWeek":"THURSDAY"""").doesNotContain("MONDAY")
      }
    }

    @Test
    fun `separate update requests for each week of a two-week schedule each record their own row tagged with their own week number`() {
      // Matches the actual UI flow - separate "Update Week 1"/"Update Week 2" buttons each submit their own PATCH
      // request. Note that removeSlots()/addSlots() replace the schedule's entire slot set, so every request must
      // still carry the full slot list (both weeks) - only the content of the week being edited actually changes.
      val activity = buildTwoWeekActivityWithAllocation()
      val schedule = activity.schedules().first()
      val allocation = schedule.allocations().first()

      // "Update Week 1" - add Monday AM alongside the existing Tuesday AM in week 1; week 2 is resubmitted unchanged.
      service().updateActivity(
        activity.prisonCode,
        activity.activityId,
        ActivityUpdateRequest(
          slots = listOf(
            Slot(weekNumber = 1, timeSlot = TimeSlot.AM, monday = true, tuesday = true, daysOfWeek = setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY)),
            Slot(weekNumber = 2, timeSlot = TimeSlot.AM, wednesday = true, daysOfWeek = setOf(DayOfWeek.WEDNESDAY)),
          ),
        ),
        updatedBy = "TEST",
      )

      // "Update Week 2" - separately, add Thursday AM alongside the existing Wednesday AM in week 2; week 1 is resubmitted unchanged (now including Monday AM from above).
      service().updateActivity(
        activity.prisonCode,
        activity.activityId,
        ActivityUpdateRequest(
          slots = listOf(
            Slot(weekNumber = 1, timeSlot = TimeSlot.AM, monday = true, tuesday = true, daysOfWeek = setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY)),
            Slot(weekNumber = 2, timeSlot = TimeSlot.AM, wednesday = true, thursday = true, daysOfWeek = setOf(DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY)),
          ),
        ),
        updatedBy = "TEST",
      )

      val captor = argumentCaptor<List<ActivityScheduleChangeImpact>>()
      verify(activityScheduleChangeImpactRepository, times(2)).saveAll(captor.capture())

      with(captor.firstValue.single()) {
        assertThat(allocationId).isEqualTo(allocation.allocationId)
        assertThat(weekNumber).isEqualTo(1)
        assertThat(removedSessionsJson).isNull()
        assertThat(addedSessionsJson).contains(""""dayOfWeek":"MONDAY"""")
      }
      with(captor.secondValue.single()) {
        assertThat(allocationId).isEqualTo(allocation.allocationId)
        assertThat(weekNumber).isEqualTo(2)
        assertThat(removedSessionsJson).isNull()
        assertThat(addedSessionsJson).contains(""""dayOfWeek":"THURSDAY"""")
      }
    }

    @Test
    fun `KNOWN NOMIS CONSTRAINT - adding a session for same day and same slot to a week for which exclusion exists in other week`() {
      // This documents a side effect of the Nomis cross-week exclusion constraint in
      // Allocation.syncExclusionsWithScheduleSlots(). Nomis cannot represent an exclusion that only applies to one week
      // when the same day/time-slot also runs in another week, so any exclusion sharing that day-of-week and time-slot gets ended/removed as soon as the other week's session
      // is added. If a later, unrelated request then removes the original session, the removal is recorded as a genuine schedule change impact
      // as the exclusion was removed when a same day + slot was added to another week.
      val activity = buildTwoWeekActivityWithAllocation()
      val schedule = activity.schedules().first()
      val allocation = schedule.allocations().first()

      // Step 1: add week 1 Monday AM (alongside the existing Tuesday AM) so there is a session to exclude from.
      service().updateActivity(
        activity.prisonCode,
        activity.activityId,
        ActivityUpdateRequest(
          slots = listOf(
            Slot(weekNumber = 1, timeSlot = TimeSlot.AM, monday = true, tuesday = true, daysOfWeek = setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY)),
            Slot(weekNumber = 2, timeSlot = TimeSlot.AM, wednesday = true, daysOfWeek = setOf(DayOfWeek.WEDNESDAY)),
          ),
        ),
        updatedBy = "TEST",
      )

      // Step 2: exclude the prisoner from week 1 Monday AM - they are not attending it.
      allocation.updateExclusion(
        exclusionSlot = Slot(weekNumber = 1, timeSlot = TimeSlot.AM, monday = true, daysOfWeek = setOf(DayOfWeek.MONDAY)),
        startDate = LocalDate.now(),
      )
      assertThat(allocation.isExcludedFromSession(1, TimeSlot.AM, DayOfWeek.MONDAY)).isTrue()

      // Step 3: add week 2 Monday AM (alongside the existing Wednesday AM) - week 1 is resubmitted unchanged.
      // This should only be a week 2 impact. This ends the week 1 Monday AM exclusion set up in step 2
      // because Nomis cannot support an exclusion on a day/time-slot that also runs in another week.
      service().updateActivity(
        activity.prisonCode,
        activity.activityId,
        ActivityUpdateRequest(
          slots = listOf(
            Slot(weekNumber = 1, timeSlot = TimeSlot.AM, monday = true, tuesday = true, daysOfWeek = setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY)),
            Slot(weekNumber = 2, timeSlot = TimeSlot.AM, monday = true, wednesday = true, daysOfWeek = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY)),
          ),
        ),
        updatedBy = "TEST",
      )

      // The week 1 Monday AM exclusion has been silently cleared as a side effect of the week 2 change above.
      assertThat(allocation.isExcludedFromSession(1, TimeSlot.AM, DayOfWeek.MONDAY)).isFalse()

      // Step 4: remove week 1 Monday AM (leaving just Tuesday AM) in a separate request.
      service().updateActivity(
        activity.prisonCode,
        activity.activityId,
        ActivityUpdateRequest(
          slots = listOf(
            Slot(weekNumber = 1, timeSlot = TimeSlot.AM, tuesday = true, daysOfWeek = setOf(DayOfWeek.TUESDAY)),
            Slot(weekNumber = 2, timeSlot = TimeSlot.AM, monday = true, wednesday = true, daysOfWeek = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY)),
          ),
        ),
        updatedBy = "TEST",
      )

      val captor = argumentCaptor<List<ActivityScheduleChangeImpact>>()
      verify(activityScheduleChangeImpactRepository, times(3)).saveAll(captor.capture())

      // The final request records a week 1 impact for the Monday AM removal as the exclusion was removed when we added Mon AM to week 2.
      with(captor.thirdValue.single()) {
        assertThat(allocationId).isEqualTo(allocation.allocationId)
        assertThat(weekNumber).isEqualTo(1)
        assertThat(addedSessionsJson).isNull()
        assertThat(removedSessionsJson).contains(""""dayOfWeek":"MONDAY"""")
      }
    }

    @Test
    fun `changing only week 2 of a two-week schedule does not record any impact for week 1`() {
      val activity = buildTwoWeekActivityWithAllocation()
      val schedule = activity.schedules().first()
      val allocation = schedule.allocations().first()

      // Only add Thursday AM alongside the existing Wednesday AM in week 2 - week 1 is resubmitted unchanged.
      service().updateActivity(
        activity.prisonCode,
        activity.activityId,
        ActivityUpdateRequest(
          slots = listOf(
            Slot(weekNumber = 1, timeSlot = TimeSlot.AM, tuesday = true, daysOfWeek = setOf(DayOfWeek.TUESDAY)),
            Slot(weekNumber = 2, timeSlot = TimeSlot.AM, wednesday = true, thursday = true, daysOfWeek = setOf(DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY)),
          ),
        ),
        updatedBy = "TEST",
      )

      val captor = argumentCaptor<List<ActivityScheduleChangeImpact>>()
      verify(activityScheduleChangeImpactRepository).saveAll(captor.capture())

      with(captor.firstValue.single()) {
        assertThat(allocationId).isEqualTo(allocation.allocationId)
        assertThat(weekNumber).isEqualTo(2)
        assertThat(removedSessionsJson).isNull()
        assertThat(addedSessionsJson).contains(""""dayOfWeek":"THURSDAY"""")
      }
    }

    @Test
    fun `swapping a session in week 2 that the prisoner is excluded from only records the added session for that week`() {
      val activity = buildTwoWeekActivityWithAllocation()
      val schedule = activity.schedules().first()
      val allocation = schedule.allocations().first()

      // Prisoner is excluded from week 2 Wednesday AM before it is removed - i.e. they were not attending it.
      allocation.updateExclusion(
        exclusionSlot = Slot(
          weekNumber = 2,
          timeSlot = TimeSlot.AM,
          wednesday = true,
          daysOfWeek = setOf(DayOfWeek.WEDNESDAY),
        ),
        startDate = LocalDate.now(),
      )

      // "Update Week 2" - swap week 2 Wednesday AM (excluded, so not actually attended) for Thursday AM (not excluded); week 1 is resubmitted unchanged.
      service().updateActivity(
        activity.prisonCode,
        activity.activityId,
        ActivityUpdateRequest(
          slots = listOf(
            Slot(weekNumber = 1, timeSlot = TimeSlot.AM, tuesday = true, daysOfWeek = setOf(DayOfWeek.TUESDAY)),
            Slot(weekNumber = 2, timeSlot = TimeSlot.AM, thursday = true, daysOfWeek = setOf(DayOfWeek.THURSDAY)),
          ),
        ),
        updatedBy = "TEST",
      )

      val captor = argumentCaptor<List<ActivityScheduleChangeImpact>>()
      verify(activityScheduleChangeImpactRepository).saveAll(captor.capture())

      // The excluded week 2 Wednesday AM removal is not attributable to this allocation, so only the week 2
      // Thursday AM addition is recorded - week 1 (untouched) contributes nothing.
      with(captor.firstValue.single()) {
        assertThat(allocationId).isEqualTo(allocation.allocationId)
        assertThat(weekNumber).isEqualTo(2)
        assertThat(removedSessionsJson).isNull()
        assertThat(addedSessionsJson).contains(""""dayOfWeek":"THURSDAY"""")
      }
    }
  }

  @Nested
  inner class UpdateToNonInternalLocationId {
    lateinit var activity: ActivityEntity

    @BeforeEach
    fun setUp() {
      val activity = activityEntity()

      whenever(
        activityRepository.findByActivityIdAndPrisonCodeWithFilters(
          1,
          MOORLAND_PRISON_CODE,
          LocalDate.now(),
        ),
      ).thenReturn(activity)
    }

    @AfterEach
    fun afterEach() {
      with(activityCaptor.firstValue) {
        with(schedules().first()) {
          assertThat(internalLocationId).isNull()
          assertThat(internalLocationCode).isNull()
          assertThat(internalLocationDescription).isNull()
          assertThat(dpsLocationId).isNull()
        }
      }
    }

    @Test
    fun `updateActivity - update to off-wing`() {
      service().updateActivity(MOORLAND_PRISON_CODE, 1, ActivityUpdateRequest(offWing = true), "TEST")

      verify(activityRepository).saveAndFlush(activityCaptor.capture())
      verifyNoInteractions(manageAttendancesService)

      with(activityCaptor.firstValue) {
        assertThat(offWing).isTrue
      }
    }

    @Test
    fun `updateActivity - update to on-wing`() {
      service().updateActivity(MOORLAND_PRISON_CODE, 1, ActivityUpdateRequest(onWing = true), "TEST")

      verify(activityRepository).saveAndFlush(activityCaptor.capture())
      verifyNoInteractions(manageAttendancesService)

      with(activityCaptor.firstValue) {
        assertThat(onWing).isTrue
      }
    }

    @Test
    fun `updateActivity - update to in-cell`() {
      service().updateActivity(MOORLAND_PRISON_CODE, 1, ActivityUpdateRequest(inCell = true), "TEST")

      verify(activityRepository).saveAndFlush(activityCaptor.capture())
      verifyNoInteractions(manageAttendancesService)

      with(activityCaptor.firstValue) {
        assertThat(inCell).isTrue
      }
    }
  }

  @Nested
  inner class UpdateToInternalLocationId {
    @AfterEach
    fun afterEach() {
      verify(activityRepository).saveAndFlush(activityCaptor.capture())

      with(activityCaptor.firstValue) {
        onWing isBool false
        offWing isBool false
        inCell isBool false

        with(schedules().first()) {
          internalLocationId isEqualTo location.locationId.toInt()
          internalLocationCode isEqualTo location.code
          internalLocationDescription isEqualTo location.description
          dpsLocationId isEqualTo location.dpsLocationId
        }
      }
    }

    @Test
    fun `updateActivity - update using DPS location from on-wing`() {
      val activity = activityEntity(onWing = true)
      activity.schedules().first().removeLocationDetails()

      activity.onWing isBool true

      whenever(
        activityRepository.findByActivityIdAndPrisonCodeWithFilters(
          1,
          MOORLAND_PRISON_CODE,
          LocalDate.now(),
        ),
      ).thenReturn(activity)

      service().updateActivity(MOORLAND_PRISON_CODE, 1, ActivityUpdateRequest(dpsLocationId = location.dpsLocationId), "TEST")

      verifyNoInteractions(manageAttendancesService)
    }

    @Test
    fun `updateActivity - update using DPS location from off-wing`() {
      val activity = activityEntity(offWing = true)

      activity.offWing isBool true

      whenever(
        activityRepository.findByActivityIdAndPrisonCodeWithFilters(
          1,
          MOORLAND_PRISON_CODE,
          LocalDate.now(),
        ),
      ).thenReturn(activity)

      service().updateActivity(MOORLAND_PRISON_CODE, 1, ActivityUpdateRequest(dpsLocationId = location.dpsLocationId), "TEST")

      verifyNoInteractions(manageAttendancesService)
    }

    @Test
    fun `updateActivity - update to DPS location from in-cell`() {
      val activity = activityEntity(inCell = true)

      activity.inCell isBool true

      whenever(
        activityRepository.findByActivityIdAndPrisonCodeWithFilters(
          1,
          MOORLAND_PRISON_CODE,
          LocalDate.now(),
        ),
      ).thenReturn(activity)

      service().updateActivity(MOORLAND_PRISON_CODE, 1, ActivityUpdateRequest(dpsLocationId = location.dpsLocationId), "TEST")

      verifyNoInteractions(manageAttendancesService)
    }
  }

  @ParameterizedTest(name = "updateActivity - throws an exception for invalid location combination: inCell={0}, onWing={1}, offWing={2}, dpsLocationId={3}")
  @MethodSource("invalidLocationCombinations")
  fun `updateActivity - throws an exception for invalid location combinations`(inCell: Boolean?, onWing: Boolean?, offWing: Boolean?, hasDpsLocationId: Boolean) {
    val activity = activityEntity()

    whenever(
      activityRepository.findByActivityIdAndPrisonCodeWithFilters(
        1,
        MOORLAND_PRISON_CODE,
        LocalDate.now(),
      ),
    ).thenReturn(activity)

    val dpsLocationId = if (hasDpsLocationId) UUID.randomUUID() else null

    assertThatThrownBy {
      service().updateActivity(MOORLAND_PRISON_CODE, 1, ActivityUpdateRequest(inCell = inCell, onWing = onWing, offWing = offWing, dpsLocationId = dpsLocationId), "TEST")
    }
      .isInstanceOf(IllegalArgumentException::class.java)
      .hasMessage("Activity location must be one of offWing, onWing, inCell or a DPS location UUID")

    verifyNoInteractions(manageAttendancesService)
  }

  @Test
  fun `updateActivity - add organiser`() {
    val activity = activityEntity(
      organiser = eventOrganiser(
        eventOrganiserId = 1,
        code = "PRISON_STAFF",
        description = "Prison staff",
      ),
    )

    whenever(eventOrganiserRepository.findByCode("PRISONER")).thenReturn(
      eventOrganiser(
        eventOrganiserId = 2,
        code = "PRISONER",
        description = "A prisoner or group of prisoners",
      ),
    )
    whenever(eventTierRepository.findByCode("TIER_2")).thenReturn(eventTier())

    whenever(
      activityRepository.findByActivityIdAndPrisonCodeWithFilters(
        1,
        MOORLAND_PRISON_CODE,
        LocalDate.now(),
      ),
    ).thenReturn(activity)

    activity.organiser isEqualTo eventOrganiser(
      eventOrganiserId = 1,
      code = "PRISON_STAFF",
      description = "Prison staff",
    )

    service().updateActivity(
      MOORLAND_PRISON_CODE,
      1,
      ActivityUpdateRequest(tierCode = "TIER_2", organiserCode = "PRISONER"),
      "TEST",
    )

    verify(activityRepository).saveAndFlush(activityCaptor.capture())

    with(activityCaptor.firstValue) {
      this.organiser!! isEqualTo eventOrganiser(
        eventOrganiserId = 2,
        code = "PRISONER",
        description = "A prisoner or group of prisoners",
      )
    }

    val metricsPropertiesMap = mapOf(
      PRISON_CODE_PROPERTY_KEY to activityCaptor.firstValue.prisonCode,
      ACTIVITY_NAME_PROPERTY_KEY to activityCaptor.firstValue.summary,
      EVENT_TIER_PROPERTY_KEY to "Tier 2",
      EVENT_ORGANISER_PROPERTY_KEY to "A prisoner or group of prisoners",
      ACTIVITY_ID_PROPERTY_KEY to "1",
      INTERNAL_LOCATION_DESCRIPTION_PROPERTY_KEY to "Education - R1",
    )

    verify(telemetryClient).trackEvent(TelemetryEvent.ACTIVITY_EDITED.value, metricsPropertiesMap, activityMetricsMap())
    verifyNoInteractions(manageAttendancesService)
  }

  @Test
  fun `updateActivity - add organiser fails if activity not tier 2`() {
    val activity = activityEntity()

    whenever(eventOrganiserRepository.findByCode("PRISON_STAFF")).thenReturn(eventOrganiser())
    whenever(eventTierRepository.findByCode("TIER_1")).thenReturn(
      eventTier(
        eventTierId = 1,
        code = "TIER_1",
        description = "Tier 1",
      ),
    )

    whenever(
      activityRepository.findByActivityIdAndPrisonCodeWithFilters(
        1,
        MOORLAND_PRISON_CODE,
        LocalDate.now(),
      ),
    ).thenReturn(activity)

    assertThatThrownBy {
      service().updateActivity(
        MOORLAND_PRISON_CODE,
        1,
        ActivityUpdateRequest(tierCode = "TIER_1", organiserCode = "PRISON_STAFF"),
        "TEST",
      )
    }.isInstanceOf(IllegalArgumentException::class.java)
      .hasMessage("Cannot add activity organiser unless activity is Tier 2.")

    verify(activityRepository, times(0)).saveAndFlush(any())
    verifyNoInteractions(manageAttendancesService)
  }

  @Test
  fun `updateActivity - remove organiser if not tier 2`() {
    val activity = activityEntity()

    assertThat(activity.organiser).isNotNull

    whenever(eventTierRepository.findByCode("TIER_1")).thenReturn(
      eventTier(
        eventTierId = 1,
        code = "TIER_1",
        description = "Tier 1",
      ),
    )

    whenever(
      activityRepository.findByActivityIdAndPrisonCodeWithFilters(
        1,
        MOORLAND_PRISON_CODE,
        LocalDate.now(),
      ),
    ).thenReturn(activity)

    service().updateActivity(MOORLAND_PRISON_CODE, 1, ActivityUpdateRequest(tierCode = "TIER_1"), "TEST")

    verify(activityRepository).saveAndFlush(activityCaptor.capture())
    verifyNoInteractions(manageAttendancesService)

    with(activityCaptor.firstValue) {
      assertThat(this.organiser).isNull()
    }
  }

  @Test
  fun `addScheduleInstances - should add new schedule instances where required`() {
    val tomorrow = LocalDate.now().plusDays(1)

    val activity = activityEntity(
      startDate = tomorrow,
      noSchedules = true,
    )

    val schedule = activity.addSchedule(
      activitySchedule(activity, scheduleWeeks = 2, noSlots = true, noInstances = true, noAllocations = true),
    ).apply {
      addSlot(
        weekNumber = 1,
        slotTimes = LocalTime.of(9, 0) to LocalTime.of(12, 0),
        daysOfWeek = setOf(tomorrow.dayOfWeek),
        TimeSlot.AM,
      )
      addSlot(
        weekNumber = 2,
        slotTimes = LocalTime.of(9, 0) to LocalTime.of(12, 0),
        daysOfWeek = setOf(tomorrow.dayOfWeek),
        TimeSlot.AM,
      )
    }

    assertThat(schedule.instances()).isEmpty()

    service(7).addScheduleInstances(schedule)

    schedule.instances() hasSize 1

    service(14).addScheduleInstances(schedule)

    schedule.instances() hasSize 2
  }

  @Test
  fun `updateActivity - paid to unpaid when no allocations`() {
    val activity = activityEntity(paid = true, noSchedules = true)
    activity.addSchedule(activitySchedule(activity, activityScheduleId = activity.activityId, paid = false, noAllocations = true))

    activity.paid isBool true

    whenever(
      activityRepository.findByActivityIdAndPrisonCodeWithFilters(
        1,
        MOORLAND_PRISON_CODE,
        LocalDate.now(),
      ),
    ).thenReturn(activity)

    service().updateActivity(MOORLAND_PRISON_CODE, 1, ActivityUpdateRequest(paid = false), "SCH_ACTIVITY")

    activity.paid isBool false
    activity.activityPay() hasSize 0
    activity.activityPayHistory() hasSize 0

    verifyNoInteractions(manageAttendancesService)
  }

  @Test
  fun `updateActivity - unpaid to paid when no allocations`() {
    val activity = activityEntity(paid = false, noSchedules = true, noPayBands = true)
    activity.addSchedule(activitySchedule(activity, activityScheduleId = activity.activityId, paid = false, noAllocations = true))

    activity.paid isBool false

    whenever(
      activityRepository.findByActivityIdAndPrisonCodeWithFilters(
        1,
        MOORLAND_PRISON_CODE,
        LocalDate.now(),
      ),
    ).thenReturn(activity)

    whenever(prisonPayBandRepository.findByPrisonCode("MDI")).thenReturn(prisonPayBandsLowMediumHigh())

    service().updateActivity(MOORLAND_PRISON_CODE, 1, ActivityUpdateRequest(paid = true, pay = listOf(ActivityPayCreateRequest(incentiveNomisCode = "123", incentiveLevel = "level", payBandId = 1))), "SCH_ACTIVITY")

    activity.paid isBool true

    verifyNoInteractions(manageAttendancesService)
  }

  @Test
  fun `updateActivity - must include pay rates when changing from unpaid to paid`() {
    val activity = activitySchedule(activityEntity(paid = false, noSchedules = true, noPayBands = true), noAllocations = true).activity

    activity.paid isBool false

    whenever(
      activityRepository.findByActivityIdAndPrisonCodeWithFilters(
        1,
        MOORLAND_PRISON_CODE,
        LocalDate.now(),
      ),
    ).thenReturn(activity)

    assertThatThrownBy {
      service().updateActivity(MOORLAND_PRISON_CODE, 1, ActivityUpdateRequest(paid = true), "SCH_ACTIVITY")
    }.isInstanceOf(IllegalStateException::class.java)
      .hasMessage("Activity '1' must have at least one pay rate.")

    verifyNoInteractions(manageAttendancesService)
  }

  @Test
  fun `updateActivity - attendance required from NO to YES for tier 1 is successful`() {
    val savedActivityEntity: ActivityEntity = activityEntity()
    savedActivityEntity.attendanceRequired = false
    val eventTier = eventTier(eventTierId = 1, code = "TIER_1", description = "Tier 1")
    savedActivityEntity.activityTier = eventTier

    whenever(
      activityRepository.findByActivityIdAndPrisonCodeWithFilters(
        1,
        MOORLAND_PRISON_CODE,
        LocalDate.now(),
      ),
    ).thenReturn(savedActivityEntity)

    val afterActivityEntity: ActivityEntity = activityEntity()
    afterActivityEntity.attendanceRequired = true
    afterActivityEntity.activityTier = eventTier

    whenever(activityRepository.saveAndFlush(any<ActivityEntity>())).thenReturn(afterActivityEntity)
    whenever(prisonPayBandRepository.findByPrisonCode(MOORLAND_PRISON_CODE)).thenReturn(prisonPayBandsLowMediumHigh())
    whenever(prisonApiClient.getEducationLevel("1")).thenReturn(Mono.just(educationLevel))

    service().updateActivity(MOORLAND_PRISON_CODE, 1, ActivityUpdateRequest(attendanceRequired = true), "SCH_ACTIVITY")

    verify(activityRepository).saveAndFlush(activityCaptor.capture())
    verifyNoInteractions(manageAttendancesService)

    with(activityCaptor.firstValue) {
      assertThat(attendanceRequired).isTrue()
    }
  }

  @Test
  fun `updateActivity - attendance required from NO to YES for tier 2 is successful`() {
    val savedActivityEntity: ActivityEntity = activityEntity()
    savedActivityEntity.attendanceRequired = false

    whenever(
      activityRepository.findByActivityIdAndPrisonCodeWithFilters(
        1,
        MOORLAND_PRISON_CODE,
        LocalDate.now(),
      ),
    ).thenReturn(savedActivityEntity)

    val afterActivityEntity: ActivityEntity = activityEntity()
    afterActivityEntity.attendanceRequired = true
    afterActivityEntity.activityTier = eventTier()

    whenever(activityRepository.saveAndFlush(any<ActivityEntity>())).thenReturn(afterActivityEntity)
    whenever(prisonPayBandRepository.findByPrisonCode(MOORLAND_PRISON_CODE)).thenReturn(prisonPayBandsLowMediumHigh())
    whenever(prisonApiClient.getEducationLevel("1")).thenReturn(Mono.just(educationLevel))

    service().updateActivity(MOORLAND_PRISON_CODE, 1, ActivityUpdateRequest(attendanceRequired = true), "SCH_ACTIVITY")

    verify(activityRepository).saveAndFlush(activityCaptor.capture())
    verifyNoInteractions(manageAttendancesService)

    with(activityCaptor.firstValue) {
      assertThat(attendanceRequired).isTrue()
    }
  }

  @Test
  fun `updateActivity - attendance required from YES to NO for tier 1 is unsuccessful`() {
    val eventTier = eventTier(eventTierId = 1, code = "TIER_1", description = "Tier 1")
    val savedActivityEntity: ActivityEntity = activityEntity()
    savedActivityEntity.attendanceRequired = true
    savedActivityEntity.activityTier = eventTier

    whenever(
      activityRepository.findByActivityIdAndPrisonCodeWithFilters(
        1,
        MOORLAND_PRISON_CODE,
        LocalDate.now(),
      ),
    ).thenReturn(savedActivityEntity)

    whenever(activityCategoryRepository.findById(1)).thenReturn(Optional.of(activityCategory()))
    whenever(eventTierRepository.findByCode("TIER_1")).thenReturn(eventTier)
    whenever(eventOrganiserRepository.findByCode("PRISON_STAFF")).thenReturn(eventOrganiser())

    assertThatThrownBy {
      service().updateActivity(MOORLAND_PRISON_CODE, 1, ActivityUpdateRequest(attendanceRequired = false), "TEST")
    }.isInstanceOf(IllegalArgumentException::class.java)
      .hasMessage("Attendance cannot be from YES to NO for a 'Tier 1' activity.")

    verifyNoInteractions(manageAttendancesService)
  }

  @Test
  fun `Removing last slot from schedule throws exception`() {
    val savedActivityEntity: ActivityEntity = activityEntity()

    whenever(
      activityRepository.findByActivityIdAndPrisonCodeWithFilters(
        1,
        MOORLAND_PRISON_CODE,
        LocalDate.now(),
      ),
    ).thenReturn(savedActivityEntity)

    assertThatThrownBy {
      service().updateActivity(MOORLAND_PRISON_CODE, 1, ActivityUpdateRequest(slots = emptyList()), "TEST")
    }.isInstanceOf(IllegalArgumentException::class.java)
      .hasMessage("Must have at least 1 active slot across the schedule")

    verifyNoInteractions(manageAttendancesService)
  }

  @Test
  fun `updateActivity - attendance required from YES to NO for tier 2 is unsuccessful`() {
    val savedActivityEntity: ActivityEntity = activityEntity()
    savedActivityEntity.attendanceRequired = true

    whenever(
      activityRepository.findByActivityIdAndPrisonCodeWithFilters(
        1,
        MOORLAND_PRISON_CODE,
        LocalDate.now(),
      ),
    ).thenReturn(savedActivityEntity)

    whenever(activityCategoryRepository.findById(2)).thenReturn(Optional.of(activityCategory()))
    whenever(eventTierRepository.findByCode("TIER_2")).thenReturn(eventTier())
    whenever(eventOrganiserRepository.findByCode("PRISON_STAFF")).thenReturn(eventOrganiser())

    assertThatThrownBy {
      service().updateActivity(MOORLAND_PRISON_CODE, 1, ActivityUpdateRequest(attendanceRequired = false), "TEST")
    }.isInstanceOf(IllegalArgumentException::class.java)
      .hasMessage("Attendance cannot be from YES to NO for a 'Tier 2' activity.")

    verifyNoInteractions(manageAttendancesService)
  }

  @Test
  fun `updateActivity - attendance required from YES to NO for unpaid foundation tier is successful`() {
    val eventTier = eventTier(eventTierId = 3, code = "FOUNDATION", description = "Foundation")
    val savedActivityEntity: ActivityEntity = activityEntity(paid = false, noSchedules = true, noPayBands = true)
    savedActivityEntity.addSchedule(activitySchedule(savedActivityEntity, activityScheduleId = savedActivityEntity.activityId, noAllocations = true, paid = false))

    savedActivityEntity.attendanceRequired = true
    savedActivityEntity.activityTier = eventTier

    whenever(
      activityRepository.findByActivityIdAndPrisonCodeWithFilters(
        1,
        MOORLAND_PRISON_CODE,
        LocalDate.now(),
      ),
    ).thenReturn(savedActivityEntity)

    val afterActivityEntity: ActivityEntity = activityEntity()
    afterActivityEntity.attendanceRequired = false
    afterActivityEntity.activityTier = eventTier

    whenever(activityRepository.saveAndFlush(any<ActivityEntity>())).thenReturn(afterActivityEntity)
    whenever(prisonPayBandRepository.findByPrisonCode(MOORLAND_PRISON_CODE)).thenReturn(prisonPayBandsLowMediumHigh())
    whenever(prisonApiClient.getEducationLevel("1")).thenReturn(Mono.just(educationLevel))

    service().updateActivity(MOORLAND_PRISON_CODE, 1, ActivityUpdateRequest(attendanceRequired = false), "SCH_ACTIVITY")

    verify(activityRepository).saveAndFlush(activityCaptor.capture())
    verifyNoInteractions(manageAttendancesService)

    with(activityCaptor.firstValue) {
      assertThat(attendanceRequired).isFalse()
    }
  }

  @Test
  fun `updateActivity - unpaid to paid where existing entity set to attendance required is successful`() {
    val eventTier = eventTier(eventTierId = 3, code = "FOUNDATION", description = "Foundation")

    val savedActivityEntity = activityEntity(paid = false, noSchedules = true, noPayBands = true)
    savedActivityEntity.addSchedule(activitySchedule(savedActivityEntity, activityScheduleId = savedActivityEntity.activityId, paid = false, noAllocations = true))
    savedActivityEntity.attendanceRequired = true
    savedActivityEntity.activityTier = eventTier

    whenever(
      activityRepository.findByActivityIdAndPrisonCodeWithFilters(
        1,
        MOORLAND_PRISON_CODE,
        LocalDate.now(),
      ),
    ).thenReturn(savedActivityEntity)

    val afterActivityEntity = activityEntity(noSchedules = true)
    afterActivityEntity.addSchedule(activitySchedule(afterActivityEntity, activityScheduleId = afterActivityEntity.activityId, noAllocations = true))
    afterActivityEntity.attendanceRequired = false
    afterActivityEntity.activityTier = eventTier

    whenever(activityRepository.saveAndFlush(any<ActivityEntity>())).thenReturn(afterActivityEntity)
    whenever(prisonPayBandRepository.findByPrisonCode(MOORLAND_PRISON_CODE)).thenReturn(prisonPayBandsLowMediumHigh())
    whenever(prisonApiClient.getEducationLevel("1")).thenReturn(Mono.just(educationLevel))

    service().updateActivity(MOORLAND_PRISON_CODE, 1, ActivityUpdateRequest(attendanceRequired = false), "SCH_ACTIVITY")

    verify(activityRepository).saveAndFlush(activityCaptor.capture())
    verifyNoInteractions(manageAttendancesService)

    with(activityCaptor.firstValue) {
      assertThat(attendanceRequired).isFalse()
    }
  }

  @Test
  fun `updateActivity - unpaid to paid where existing entity not set to attendance required is unsuccessful`() {
    val savedActivityEntity: ActivityEntity = activityEntity(paid = false, noSchedules = true, noPayBands = true)
    savedActivityEntity.attendanceRequired = false

    whenever(
      activityRepository.findByActivityIdAndPrisonCodeWithFilters(
        1,
        MOORLAND_PRISON_CODE,
        LocalDate.now(),
      ),
    ).thenReturn(savedActivityEntity)

    whenever(prisonPayBandRepository.findByPrisonCode(MOORLAND_PRISON_CODE)).thenReturn(prisonPayBandsLowMediumHigh())
    whenever(prisonApiClient.getEducationLevel("1")).thenReturn(Mono.just(educationLevel))

    var activityUpdateRequest = ActivityUpdateRequest(paid = true, pay = listOf(ActivityPayCreateRequest(incentiveNomisCode = "123", incentiveLevel = "level", payBandId = 1)))

    assertThatThrownBy {
      service().updateActivity(MOORLAND_PRISON_CODE, 1, activityUpdateRequest, "TEST")
    }.isInstanceOf(IllegalArgumentException::class.java)
      .hasMessage("Activity '1' cannot be paid as attendance is not required.")

    verifyNoInteractions(manageAttendancesService)
  }

  @Test
  fun `updateActivity - unpaid to paid and attendance required where existing entity not set to attendance required is successful`() {
    val savedActivityEntity = activityEntity(noPayBands = true, noSchedules = true)
    savedActivityEntity.attendanceRequired = false
    savedActivityEntity.addSchedule(activitySchedule(savedActivityEntity, activityScheduleId = savedActivityEntity.activityId, noAllocations = true))

    whenever(
      activityRepository.findByActivityIdAndPrisonCodeWithFilters(
        1,
        MOORLAND_PRISON_CODE,
        LocalDate.now(),
      ),
    ).thenReturn(savedActivityEntity)

    val afterActivityEntity: ActivityEntity = activityEntity()
    afterActivityEntity.attendanceRequired = false

    whenever(activityRepository.saveAndFlush(any<ActivityEntity>())).thenReturn(afterActivityEntity)
    whenever(prisonPayBandRepository.findByPrisonCode(MOORLAND_PRISON_CODE)).thenReturn(prisonPayBandsLowMediumHigh())
    whenever(prisonApiClient.getEducationLevel("1")).thenReturn(Mono.just(educationLevel))

    service().updateActivity(MOORLAND_PRISON_CODE, 1, ActivityUpdateRequest(paid = true, pay = listOf(ActivityPayCreateRequest(incentiveNomisCode = "123", incentiveLevel = "level", payBandId = 1)), attendanceRequired = true), "TEST")

    verify(activityRepository).saveAndFlush(activityCaptor.capture())
    verifyNoInteractions(manageAttendancesService)

    with(activityCaptor.firstValue) {
      assertThat(attendanceRequired).isTrue()
      assertThat(paid).isTrue()
    }
  }

  @Test
  fun `updateActivity - category not in work and foundation tier is success`() {
    val savedActivityEntity: ActivityEntity = activityEntity()

    whenever(
      activityRepository.findByActivityIdAndPrisonCodeWithFilters(
        1,
        MOORLAND_PRISON_CODE,
        LocalDate.now(),
      ),
    ).thenReturn(savedActivityEntity)

    val afterActivityEntity: ActivityEntity = activityEntity()

    whenever(activityRepository.saveAndFlush(any<ActivityEntity>())).thenReturn(afterActivityEntity)
    whenever(prisonPayBandRepository.findByPrisonCode(MOORLAND_PRISON_CODE)).thenReturn(prisonPayBandsLowMediumHigh())
    whenever(prisonApiClient.getEducationLevel("1")).thenReturn(Mono.just(educationLevel))
    whenever(activityCategoryRepository.findById(8)).thenReturn(Optional.of(notInWorkCategory))
    whenever(eventTierRepository.findByCode("FOUNDATION")).thenReturn(foundationTier())

    service().updateActivity(MOORLAND_PRISON_CODE, 1, ActivityUpdateRequest(tierCode = "FOUNDATION", categoryId = 8), "TEST")

    verify(activityRepository).saveAndFlush(activityCaptor.capture())
    verifyNoInteractions(manageAttendancesService)

    with(activityCaptor.firstValue) {
      assertThat(attendanceRequired).isTrue()
      assertThat(paid).isTrue()
    }
  }

  @Test
  fun `updateActivity - change tier to tier 1 with category not in work is not allowed`() {
    val savedActivityEntity: ActivityEntity = activityEntity(category = notInWorkCategory)
    savedActivityEntity.organiser = null
    savedActivityEntity.activityTier = foundationTier()

    whenever(
      activityRepository.findByActivityIdAndPrisonCodeWithFilters(
        1,
        MOORLAND_PRISON_CODE,
        LocalDate.now(),
      ),
    ).thenReturn(savedActivityEntity)

    whenever(eventTierRepository.findByCode("TIER_1")).thenReturn(eventTier(eventTierId = 1, code = "TIER_1", description = "Tier 1"))

    assertThatThrownBy {
      service().updateActivity(MOORLAND_PRISON_CODE, 1, ActivityUpdateRequest(tierCode = "TIER_1"), "TEST")
    }.isInstanceOf(IllegalArgumentException::class.java)
      .hasMessage("Activity category NOT IN WORK for activity '1' must be a Foundation Tier.")

    verifyNoInteractions(manageAttendancesService)
  }

  @Test
  fun `updateActivity - change tier to tier 2 with category not in work is not allowed`() {
    val savedActivityEntity: ActivityEntity = activityEntity(category = notInWorkCategory)
    savedActivityEntity.organiser = null
    savedActivityEntity.activityTier = foundationTier()

    whenever(
      activityRepository.findByActivityIdAndPrisonCodeWithFilters(
        1,
        MOORLAND_PRISON_CODE,
        LocalDate.now(),
      ),
    ).thenReturn(savedActivityEntity)

    whenever(eventTierRepository.findByCode("TIER_2")).thenReturn(eventTier(eventTierId = 2, code = "TIER_2", description = "Tier 2"))

    assertThatThrownBy {
      service().updateActivity(MOORLAND_PRISON_CODE, 1, ActivityUpdateRequest(tierCode = "TIER_2"), "TEST")
    }.isInstanceOf(IllegalArgumentException::class.java)
      .hasMessage("Activity category NOT IN WORK for activity '1' must be a Foundation Tier.")

    verifyNoInteractions(manageAttendancesService)
  }

  @Test
  fun `moveStartDates - will move start date for activity and allocations`() {
    val mathsActivity = activityEntity(startDate = LocalDate.now().plusDays(1), noSchedules = true, paid = false, noPayBands = true)
      .apply {
        addSchedule(activitySchedule(this, activityScheduleId = activityId, paid = false, noAllocations = true)).apply {
          allocatePrisoner(
            prisonerNumber = "A1111BB".toPrisonerNumber(),
            bookingId = 20002,
            payBand = null,
            allocatedBy = "Mr Blogs",
            startDate = activity.startDate.plusDays(1),
          )
        }
      }

    val matchedActivities = listOf(mathsActivity)

    val newStartDate = LocalDate.now().plusDays(3)

    whenever(allocationsService.updateStartDateIgnoringValidationErrors(any(), any())).thenCallRealMethod()

    whenever(activityRepository.findByPrisonCodeAndStartDateLessThan(MOORLAND_PRISON_CODE, newStartDate)).thenReturn(matchedActivities)

    val warnings = service().moveStartDates(MOORLAND_PRISON_CODE, newStartDate, "SCH_ACTIVITY")

    assertThat(warnings).isEmpty()

    verify(allocationsService).updateStartDateIgnoringValidationErrors(mathsActivity.schedules().first().allocations().first(), newStartDate)
    verify(activityRepository).saveAll(matchedActivities)
    verify(outboundEventsService).send(OutboundEvent.ACTIVITY_SCHEDULE_UPDATED, 1)
    verify(outboundEventsService).send(OutboundEvent.PRISONER_ALLOCATION_AMENDED, 0)
  }

  @Test
  fun `moveStartDates - will move start date for activity but not allocation`() {
    val mathsActivity = activityEntity(startDate = LocalDate.now().plusDays(1), noSchedules = true, paid = false, noPayBands = true)
      .apply {
        addSchedule(activitySchedule(this, activityScheduleId = activityId, paid = false, noAllocations = true)).apply {
          allocatePrisoner(
            prisonerNumber = "A1111BB".toPrisonerNumber(),
            bookingId = 20002,
            payBand = null,
            allocatedBy = "Mr Blogs",
            startDate = activity.startDate,
          )
        }
      }

    val firstMathsAllocation = mathsActivity.schedules().first().allocations().first()

    val matchedActivities = listOf(mathsActivity)

    val newStartDate = LocalDate.now().plusDays(2)

    whenever(activityRepository.findByPrisonCodeAndStartDateLessThan(MOORLAND_PRISON_CODE, newStartDate)).thenReturn(matchedActivities)

    whenever(allocationsService.updateStartDateIgnoringValidationErrors(firstMathsAllocation, newStartDate)).thenThrow(
      IllegalArgumentException("Cannot update allocation"),
    )

    val warnings = service().moveStartDates(MOORLAND_PRISON_CODE, newStartDate, "SCH_ACTIVITY")

    assertThat(warnings).containsOnly(
      "'Maths basic' - A1111BB - Cannot update allocation",
      "'Maths basic' - Activity start date cannot be changed. One or more allocations start before the new start date.",
    )

    verify(allocationsService).updateStartDateIgnoringValidationErrors(firstMathsAllocation, newStartDate)
    verify(activityRepository).saveAll(emptyList())
    verifyNoInteractions(outboundEventsService)
  }

  @Test
  fun `moveStartDates - will not move start date for activity or allocation`() {
    val mathsActivity = activityEntity(startDate = LocalDate.now().minusDays(1), noSchedules = true, paid = false, noPayBands = true)
      .apply {
        addSchedule(activitySchedule(this, activityScheduleId = activityId, paid = false, noAllocations = true)).apply {
          allocatePrisoner(
            prisonerNumber = "A1111BB".toPrisonerNumber(),
            bookingId = 20002,
            payBand = null,
            allocatedBy = "Mr Blogs",
            startDate = activity.startDate,
          )
        }
      }

    val firstMathsAllocation = mathsActivity.schedules().first().allocations().first()

    val matchedActivities = listOf(mathsActivity)

    val newStartDate = LocalDate.now().plusDays(2)

    whenever(activityRepository.findByPrisonCodeAndStartDateLessThan(MOORLAND_PRISON_CODE, newStartDate)).thenReturn(matchedActivities)

    val warnings = service().moveStartDates(MOORLAND_PRISON_CODE, newStartDate, "SCH_ACTIVITY")

    assertThat(warnings).containsOnly(
      "'Maths basic' - Activity start date cannot be changed. Activity already started.",
    )

    verify(allocationsService).updateStartDateIgnoringValidationErrors(firstMathsAllocation, newStartDate)
    verify(activityRepository).saveAll(emptyList())
    verifyNoInteractions(outboundEventsService)
  }

  @Test
  fun `moveStartDates - will not move any start dates because an unexpected exception occurred`() {
    val newStartDate = LocalDate.now().plusDays(2)

    whenever(activityRepository.findByPrisonCodeAndStartDateLessThan(MOORLAND_PRISON_CODE, newStartDate)).thenThrow(RuntimeException("Unexpect exception"))

    assertThatThrownBy {
      service().moveStartDates(MOORLAND_PRISON_CODE, newStartDate, "SCH_ACTIVITY")
    }.isInstanceOf(RuntimeException::class.java)
      .hasMessage("Unexpect exception")

    verifyNoInteractions(allocationsService)
    verify(activityRepository, never()).saveAll(anyList())
    verifyNoInteractions(outboundEventsService)
  }

  @Test
  fun `getActivityByIdWithFilters returns activity with instances`() {
    val activity = activityEntity()
    val earliestSessionDate = LocalDate.now().minusDays(10)

    whenever(activityRepository.getActivityByIdWithFilters(activity.activityId, earliestSessionDate)).thenReturn(activity)

    val result = service().getActivityByIdWithFilters(activity.activityId, earliestSessionDate, true)

    assertThat(result).isEqualTo(transform(activity))

    verify(activityRepository).getActivityByIdWithFilters(activity.activityId, earliestSessionDate)
  }

  @Test
  fun `getActivityByIdWithFilters returns activity without instances`() {
    val activity = activityEntity()
    val earliestSessionDate = LocalDate.now().minusDays(10)

    whenever(activityRepository.getActivityByIdWithFilters(activity.activityId, earliestSessionDate)).thenReturn(activity)

    val result = service().getActivityByIdWithFilters(activity.activityId, earliestSessionDate, false)

    assertThat(result).isEqualTo(transform(activity, false))

    verify(activityRepository).getActivityByIdWithFilters(activity.activityId, earliestSessionDate)
  }

  @Nested
  inner class ExternalActivityValidationsForUpdate {

    private val externalActivity = activityEntity(outsideWork = true, noSchedules = true, paid = true).also {
      it.addSchedule(activitySchedule(it, activityScheduleId = it.activityId, noAllocations = true))
    }

    @BeforeEach
    fun setup() {
      whenever(
        activityRepository.findByActivityIdAndPrisonCodeWithFilters(1, MOORLAND_PRISON_CODE, LocalDate.now()),
      ).thenReturn(externalActivity)
    }

    @ParameterizedTest
    @CsvSource(
      "SAA_NOT_IN_WORK, Not in work, Not in work",
      "SAA_INDUCTION, Induction, Induction",
      "SAA_PRISON_JOBS, Prison jobs, Prison jobs",
    )
    fun `activity category cannot be updated to a non ROTL category for an external activity`(
      categoryCode: String,
      categoryName: String,
      categoryDescription: String,
    ) {
      val newActivityCategory = ActivityCategory(
        activityCategoryId = 100,
        code = categoryCode,
        name = categoryName,
        description = categoryDescription,
      )
      whenever(activityCategoryRepository.findById(100)).thenReturn(Optional.of(newActivityCategory))

      assertThatThrownBy {
        service().updateActivity(MOORLAND_PRISON_CODE, 1, ActivityUpdateRequest(categoryId = 100), "TEST")
      }
        .isInstanceOf(IllegalArgumentException::class.java)
        .hasMessage("Outside work activities must use the Outside activity (SAA_ROTL) category")

      verify(activityCategoryRepository).findById(100)
      verify(activityRepository, never()).saveAndFlush(any())
      verifyNoInteractions(manageAttendancesService)
    }

    @Test
    fun `activity category can be updated to ROTL category for an external activity`() {
      whenever(activityCategoryRepository.findById(10)).thenReturn(Optional.of(rotlCategory))
      whenever(prisonPayBandRepository.findByPrisonCode(MOORLAND_PRISON_CODE)).thenReturn(prisonPayBandsLowMediumHigh())
      whenever(activityRepository.saveAndFlush(any<ActivityEntity>())).thenReturn(externalActivity)

      service().updateActivity(MOORLAND_PRISON_CODE, 1, ActivityUpdateRequest(categoryId = 10), "TEST")

      verify(activityCategoryRepository).findById(10)
      verify(activityRepository).saveAndFlush(activityCaptor.capture())
      verifyNoInteractions(manageAttendancesService)

      with(activityCaptor.firstValue.activityCategory) {
        assertThat(code).isEqualTo(rotlCategory.code)
        assertThat(name).isEqualTo(rotlCategory.name)
      }
    }

    @Test
    fun `activity category cannot be updated to ROTL for a non-external activity`() {
      val nonExternalActivity = activityEntity(noPayBands = true, outsideWork = false, noSchedules = true).also {
        it.addSchedule(activitySchedule(it, activityScheduleId = it.activityId, noAllocations = true))
      }
      whenever(
        activityRepository.findByActivityIdAndPrisonCodeWithFilters(1, MOORLAND_PRISON_CODE, LocalDate.now()),
      ).thenReturn(nonExternalActivity)
      whenever(activityCategoryRepository.findById(10)).thenReturn(Optional.of(rotlCategory))

      assertThatThrownBy {
        service().updateActivity(MOORLAND_PRISON_CODE, 1, ActivityUpdateRequest(categoryId = 10), "TEST")
      }
        .isInstanceOf(IllegalArgumentException::class.java)
        .hasMessage("Outside work activities must use the Outside activity (SAA_ROTL) category")

      verify(activityCategoryRepository).findById(10)
      verify(activityRepository, never()).saveAndFlush(any())
      verifyNoInteractions(manageAttendancesService)
    }

    @ParameterizedTest
    @CsvSource(
      "true, false, false",
      "true, true, false",
      "true, true, true",
      "false, true, false",
      "false, false, true",
      "true, false, true",
      "false, true, true",
    )
    fun `activity location cannot be updated for an external activity`(
      inCell: Boolean,
      onWing: Boolean,
      offWing: Boolean,
    ) {
      assertThatThrownBy {
        service().updateActivity(
          MOORLAND_PRISON_CODE,
          1,
          ActivityUpdateRequest(inCell = inCell, onWing = onWing, offWing = offWing),
          "TEST",
        )
      }
        .isInstanceOf(IllegalArgumentException::class.java)
        .hasMessage("Activity location cannot be updated for an external activity")

      verify(activityRepository, never()).saveAndFlush(any())
      verifyNoInteractions(manageAttendancesService)
    }

    @Test
    fun `dpsLocationId cannot be set to any location other than null for an external activity`() {
      assertThatThrownBy {
        service().updateActivity(
          MOORLAND_PRISON_CODE,
          1,
          ActivityUpdateRequest(dpsLocationId = UUID.randomUUID()),
          "TEST",
        )
      }
        .isInstanceOf(IllegalArgumentException::class.java)
        .hasMessage("Activity location cannot be updated for an external activity")

      verify(activityRepository, never()).saveAndFlush(any())
      verifyNoInteractions(manageAttendancesService)
    }

    @Test
    fun `activity location with all flags false and no dpsLocationId is allowed for an external activity`() {
      whenever(prisonPayBandRepository.findByPrisonCode(MOORLAND_PRISON_CODE)).thenReturn(prisonPayBandsLowMediumHigh())
      whenever(activityRepository.saveAndFlush(any<ActivityEntity>())).thenReturn(externalActivity)

      val result = service().updateActivity(
        MOORLAND_PRISON_CODE,
        1,
        ActivityUpdateRequest(inCell = false, onWing = false, offWing = false),
        "TEST",
      )

      verify(activityRepository).saveAndFlush(any())
      assertThat(result).isNotNull
      verifyNoInteractions(locationService)
    }

    @Test
    fun `paid status is unchanged and throws an exception for a prison paid (paid = true) external activity when request paid is false`() {
      assertThatThrownBy {
        service().updateActivity(
          MOORLAND_PRISON_CODE,
          1,
          ActivityUpdateRequest(paid = false),
          "TEST",
        )
      }
        .isInstanceOf(IllegalArgumentException::class.java)
        .hasMessage("Paid status cannot be updated for an external activity")

      assertThat(externalActivity.paid).isTrue()
      verify(activityRepository, never()).saveAndFlush(any())
    }

    @Test
    fun `pay rates can be updated for a prison paid (paid = true) external activity when request paid is null`() {
      whenever(prisonPayBandRepository.findByPrisonCode(MOORLAND_PRISON_CODE)).thenReturn(prisonPayBandsLowMediumHigh())
      whenever(activityRepository.saveAndFlush(any<ActivityEntity>())).thenReturn(externalActivity)

      service().updateActivity(
        MOORLAND_PRISON_CODE,
        1,
        ActivityUpdateRequest(
          pay = listOf(
            ActivityPayCreateRequest(
              incentiveNomisCode = "123",
              incentiveLevel = "level",
              payBandId = 1,
              rate = 100,
            ),
          ),
        ),
        "TEST",
      )

      assertThat(externalActivity.paid).isTrue
      assertThat(externalActivity.activityPay()).isNotEmpty()
      verify(activityRepository).saveAndFlush(any())
    }

    @Test
    fun `pay rates can be updated for a prison paid (paid = true) external activity when request paid is true`() {
      whenever(prisonPayBandRepository.findByPrisonCode(MOORLAND_PRISON_CODE)).thenReturn(prisonPayBandsLowMediumHigh())
      whenever(activityRepository.saveAndFlush(any<ActivityEntity>())).thenReturn(externalActivity)

      service().updateActivity(
        MOORLAND_PRISON_CODE,
        1,
        ActivityUpdateRequest(
          paid = true,
          pay = listOf(
            ActivityPayCreateRequest(
              incentiveNomisCode = "123",
              incentiveLevel = "level",
              payBandId = 1,
              rate = 100,
            ),
          ),
        ),
        "TEST",
      )

      assertThat(externalActivity.paid).isTrue
      assertThat(externalActivity.activityPay()).isNotEmpty()
      verify(activityRepository).saveAndFlush(any())
    }

    @Test
    fun `paid status is unchanged and throws an exception for an employer paid (paid = false) external activity`() {
      val externalActivity = activityEntity(
        paid = false,
        noPayBands = true,
        outsideWork = true,
      )

      whenever(
        activityRepository.findByActivityIdAndPrisonCodeWithFilters(1, MOORLAND_PRISON_CODE, LocalDate.now()),
      ).thenReturn(externalActivity)

      assertThatThrownBy {
        service().updateActivity(
          MOORLAND_PRISON_CODE,
          1,
          ActivityUpdateRequest(paid = true),
          "TEST",
        )
      }
        .isInstanceOf(IllegalArgumentException::class.java)
        .hasMessage("Paid status cannot be updated for an external activity")

      assertThat(externalActivity.paid).isFalse()
      verify(activityRepository, never()).saveAndFlush(any())
    }

    @Test
    fun `pay rates cannot be updated and throws an exception for an employer paid (paid = false) external activity`() {
      val externalActivity = activityEntity(
        paid = false,
        noPayBands = true,
        outsideWork = true,
      )

      whenever(
        activityRepository.findByActivityIdAndPrisonCodeWithFilters(1, MOORLAND_PRISON_CODE, LocalDate.now()),
      ).thenReturn(externalActivity)

      assertThatThrownBy {
        service().updateActivity(
          MOORLAND_PRISON_CODE,
          1,
          ActivityUpdateRequest(
            pay = listOf(
              ActivityPayCreateRequest(
                incentiveNomisCode = "BAS",
                incentiveLevel = "Basic",
                payBandId = 1,
                rate = 100,
              ),
            ),
          ),
          "TEST",
        )
      }
        .isInstanceOf(IllegalArgumentException::class.java)
        .hasMessage("Pay rates cannot be updated for an unpaid external activity")

      assertThat(externalActivity.paid).isFalse()
      verify(activityRepository, never()).saveAndFlush(any())
    }
  }

  companion object {
    @JvmStatic
    fun invalidCreateLocationCombinations() = listOf(
      // inCell, onWing, offWing, hasDpsLocationId
      Arguments.of(false, false, false, false),
      Arguments.of(true, true, false, false),
      Arguments.of(true, false, true, false),
      Arguments.of(false, true, true, false),
      Arguments.of(true, true, true, false),
      Arguments.of(true, false, false, true),
      Arguments.of(false, true, false, true),
      Arguments.of(false, false, true, true),
      Arguments.of(true, true, false, true),
      Arguments.of(true, false, true, true),
      Arguments.of(false, true, true, true),
      Arguments.of(true, true, true, true),
    )

    @JvmStatic
    fun validCreateLocationCombinations() = listOf(
      // inCell, onWing, offWing, hasDpsLocationId
      Arguments.of(true, false, false, false),
      Arguments.of(false, true, false, false),
      Arguments.of(false, false, true, false),
      Arguments.of(false, false, false, true),
    )

    @JvmStatic
    fun invalidLocationCombinations() = listOf(
      // inCell, onWing, offWing, hasDpsLocationId
      Arguments.of(true, true, null, false),
      Arguments.of(true, null, true, false),
      Arguments.of(null, true, true, false),
      Arguments.of(true, true, true, false),
      Arguments.of(true, null, null, true),
      Arguments.of(null, true, null, true),
      Arguments.of(null, null, true, true),
      Arguments.of(true, true, null, true),
      Arguments.of(true, true, true, true),
    )
  }
}
