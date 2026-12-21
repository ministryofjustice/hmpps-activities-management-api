package uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.service

import com.fasterxml.jackson.databind.ObjectMapper
import com.microsoft.applicationinsights.TelemetryClient
import jakarta.persistence.EntityNotFoundException
import jakarta.validation.ValidationException
import org.slf4j.Logger
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.client.prisonapi.api.PrisonApiClient
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.client.prisonersearchapi.api.PrisonerSearchApiClient
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.common.TimeSlot
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.common.containsAny
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.entity.Activity
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.entity.ActivityPay
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.entity.ActivitySchedule
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.entity.ActivityScheduleChangeImpact
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.entity.ActivityScheduleSlot
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.entity.ActivityState
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.entity.Allocation
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.entity.ScheduledInstance
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.entity.SlotTimes
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.entity.refdata.EventTierType
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.entity.refdata.PrisonPayBand
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.entity.toModel
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.entity.toModelLite
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.model.ActivityScheduleLite
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.model.ScheduleSession
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.model.Slot
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.model.request.ActivityCreateRequest
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.model.request.ActivityMinimumEducationLevelCreateRequest
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.model.request.ActivityPayCreateRequest
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.model.request.ActivityUpdateRequest
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.repository.ActivityPayHistoryRepository
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.repository.ActivityRepository
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.repository.ActivityScheduleChangeImpactRepository
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.repository.ActivityScheduleRepository
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.repository.ActivitySummaryRepository
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.repository.findOrThrowIllegalArgument
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.repository.findOrThrowNotFound
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.repository.refdata.ActivityCategoryRepository
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.repository.refdata.EligibilityRuleRepository
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.repository.refdata.EventOrganiserRepository
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.repository.refdata.EventTierRepository
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.repository.refdata.PrisonPayBandRepository
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.repository.refdata.findByCodeOrThrowIllegalArgument
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.service.LocationService.LocationDetails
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
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.util.checkCaseloadAccess
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.util.transform
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.*
import kotlin.collections.get
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.model.Activity as ModelActivity
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.model.ActivityPayHistory as ModelActivityPayHistory

typealias AllocationIds = Set<Long>

@Service
@Transactional(readOnly = true)
class ActivityService(
  private val activityRepository: ActivityRepository,
  private val activitySummaryRepository: ActivitySummaryRepository,
  private val activityCategoryRepository: ActivityCategoryRepository,
  private val eventTierRepository: EventTierRepository,
  private val eventOrganiserRepository: EventOrganiserRepository,
  private val eligibilityRuleRepository: EligibilityRuleRepository,
  private val activityScheduleRepository: ActivityScheduleRepository,
  private val prisonPayBandRepository: PrisonPayBandRepository,
  private val activityPayHistoryRepository: ActivityPayHistoryRepository,
  private val prisonApiClient: PrisonApiClient,
  private val prisonerSearchApiClient: PrisonerSearchApiClient,
  private val prisonRegimeService: PrisonRegimeService,
  private val bankHolidayService: BankHolidayService,
  private val telemetryClient: TelemetryClient,
  private val transactionHandler: TransactionHandler,
  private val outboundEventsService: OutboundEventsService,
  private val locationService: LocationService,
  private val allocationsService: AllocationsService,
  private val manageAttendancesService: ManageAttendancesService,
  private val activityScheduleChangeImpactRepository: ActivityScheduleChangeImpactRepository,
  private val objectMapper: ObjectMapper,
  @Value("\${online.create-scheduled-instances.days-in-advance}") private val daysInAdvance: Long = 14L,
) {
  companion object {
    val log: Logger = LoggerFactory.getLogger(this::class.java)
  }

  fun getActivityByIdWithFilters(activityId: Long, earliestSessionDate: LocalDate?, includeScheduledInstances: Boolean = true): ModelActivity {
    // TODO: Caseload check
    val earliestSession = earliestSessionDate ?: LocalDate.now().minusMonths(1)
    val activity = activityRepository.getActivityByIdWithFilters(activityId, earliestSession)
      ?: throw (EntityNotFoundException("Activity $activityId not found"))
    return transform(activity, includeScheduledInstances)
  }

  fun getActivityPayHistory(activityId: Long): List<ModelActivityPayHistory> {
    val activity = activityRepository.findOrThrowNotFound(activityId)
    return activityPayHistoryRepository
      .findByActivityOrderByChangedTimeDesc(activity)
      .map { it.toModel() }
  }

  fun getActivitiesInPrison(
    prisonCode: String,
    excludeArchived: Boolean,
    nameSearch: String? = null,
  ) = activitySummaryRepository.findAllByPrisonCode(prisonCode)
    .filter { !excludeArchived || it.activityState != ActivityState.ARCHIVED }
    .filter { nameSearch.isNullOrBlank() || it.activityName.contains(nameSearch, ignoreCase = true) }
    .toModel()

  fun getSchedulesForActivity(activityId: Long): List<ActivityScheduleLite> {
    val activity = activityRepository.findById(activityId)
      .orElseThrow { EntityNotFoundException("Activity $activityId not found") }
    return activityScheduleRepository.getAllByActivity(activity).toModelLite()
  }

  private fun failDuplicateActivity(prisonCode: String, summary: String) {
    val duplicateActivity = activityRepository.existingLiveActivity(prisonCode, summary, LocalDate.now())

    if (duplicateActivity) {
      throw IllegalArgumentException("Change the activity name. There is already an activity called '$summary'")
    }
  }

  @Transactional
  fun createActivity(request: ActivityCreateRequest, createdBy: String): ModelActivity {
    checkCaseloadAccess(request.prisonCode!!)

    require(request.startDate!! > LocalDate.now()) { "Activity start date must be in the future" }

    require(
      request.outsideWork ||
        listOf(
          request.dpsLocationId != null,
          request.offWing,
          request.onWing,
          request.inCell,
        ).count { it } == 1,
    ) { "Activity location must be one of offWing, onWing, inCell or a DPS location UUID" }

    if (request.paid.not() && request.pay.isNotEmpty()) throw IllegalArgumentException("Unpaid activity cannot have pay rates associated with it")
    if (request.paid && request.pay.isEmpty()) throw IllegalArgumentException("Paid activity must have at least one pay rate associated with it")

    return transactionHandler.newSpringTransaction {
      val category = activityCategoryRepository.findOrThrowIllegalArgument(request.categoryId!!)
      val tier = eventTierRepository.findByCodeOrThrowIllegalArgument(request.tierCode!!)

      if (category.isNotInWork() && !tier.isFoundation()) throw IllegalArgumentException("Activity category NOT IN WORK must be a Foundation Tier")

      require(request.outsideWork == category.isOutsideWork()) {
        "Outside work activities must use the Outside activity (SAA_ROTL) category"
      }

      val organiser = request.organiserCode?.let { eventOrganiserRepository.findByCodeOrThrowIllegalArgument(it) }
      val eligibilityRules = request.eligibilityRuleIds.map { eligibilityRuleRepository.findOrThrowIllegalArgument(it) }
      val prisonPayBands = prisonPayBandRepository.findByPrisonCode(request.prisonCode)
        .associateBy { it.prisonPayBandId }
        .ifEmpty { throw IllegalArgumentException("No pay bands found for prison '${request.prisonCode}'") }
      failDuplicateActivity(request.prisonCode, request.summary!!)
      checkEducationLevels(request.minimumEducationLevel)

      val activity = Activity(
        prisonCode = request.prisonCode,
        activityCategory = category,
        activityTier = tier,
        attendanceRequired = request.attendanceRequired,
        summary = request.summary,
        description = request.description,
        inCell = request.inCell,
        onWing = request.onWing,
        offWing = request.offWing,
        startDate = request.startDate,
        riskLevel = request.riskLevel!!,
        createdTime = LocalDateTime.now(),
        createdBy = createdBy,
        isPaid = request.paid,
        outsideWork = request.outsideWork,
      ).apply {
        this.organiser = organiser
        endDate = request.endDate
        eligibilityRules.forEach { this.addEligibilityRule(it) }

        request.pay.forEach {
          this.addPay(
            incentiveNomisCode = it.incentiveNomisCode!!,
            incentiveLevel = it.incentiveLevel!!,
            payBand = prisonPayBands[it.payBandId]
              ?: throw IllegalArgumentException("Pay band not found for prison '${request.prisonCode}'"),
            rate = it.rate,
            pieceRate = it.pieceRate,
            pieceRateItems = it.pieceRateItems,
            startDate = it.startDate,
          )
        }

        request.payChange?.forEach {
          this.addPayHistory(
            incentiveNomisCode = it.incentiveNomisCode,
            incentiveLevel = it.incentiveLevel,
            payBand = prisonPayBands[it.payBandId]
              ?: throw IllegalArgumentException("Pay band not found for prison '${request.prisonCode}'"),
            rate = it.rate,
            startDate = it.startDate,
            changedDetails = it.changedDetails,
            changedTime = LocalDateTime.now(),
            changedBy = it.changedBy,
          )
        }

        request.minimumEducationLevel.forEach {
          this.addMinimumEducationLevel(
            educationLevelCode = it.educationLevelCode!!,
            educationLevelDescription = it.educationLevelDescription!!,
            studyAreaCode = it.studyAreaCode!!,
            studyAreaDescription = it.studyAreaDescription!!,
          )
        }
      }

      activity.let {
        val scheduleLocation = if (request.outsideWork || request.inCell || request.onWing || request.offWing) null else getLocationForSchedule(it, request.dpsLocationId!!)
        val usesPrisonRegimeTime = request.slots?.all { s -> s.customStartTime == null && s.customEndTime == null } == true
        activity.addSchedule(
          description = request.description!!,
          internalLocation = scheduleLocation,
          capacity = request.capacity!!,
          startDate = request.startDate,
          endDate = request.endDate,
          runsOnBankHoliday = request.runsOnBankHoliday,
          scheduleWeeks = request.scheduleWeeks,
          usesPrisonRegimeTime = request.slots == null || usesPrisonRegimeTime,
        ).let { schedule ->
          schedule.addSlots(request.slots!!)
          schedule.addInstances()

          val activityModel = transform(activityRepository.saveAndFlush(activity))

          publishCreateTelemetryEvent(activityModel)

          activityModel
        }
      }
    }.also { outboundEventsService.send(OutboundEvent.ACTIVITY_SCHEDULE_CREATED, it.schedules.single().id) }
  }

  private fun ModelActivity.toTelemetryPropertiesMap() = mutableMapOf(
    PRISON_CODE_PROPERTY_KEY to this.prisonCode,
    ACTIVITY_NAME_PROPERTY_KEY to this.summary,
    ACTIVITY_ID_PROPERTY_KEY to this.id.toString(),
    INTERNAL_LOCATION_DESCRIPTION_PROPERTY_KEY to (
      if (this.inCell) {
        "In Cell"
      } else if (this.offWing) {
        "Off Wing"
      } else if (this.onWing) {
        "On Wing"
      } else if (this.outsideWork) {
        "Outside Work"
      } else {
        this.schedules[0].internalLocation!!.description
      }
      ),
  ).also { propsMap ->
    this.tier?.let { propsMap[EVENT_TIER_PROPERTY_KEY] = it.description }
    this.organiser?.let { propsMap[EVENT_ORGANISER_PROPERTY_KEY] = it.description }
  }

  private fun publishCreateTelemetryEvent(activity: ModelActivity) = telemetryClient.trackEvent(TelemetryEvent.ACTIVITY_CREATED.value, activity.toTelemetryPropertiesMap(), activityMetricsMap())

  private fun publishUpdateTelemetryEvent(activity: ModelActivity) = telemetryClient.trackEvent(TelemetryEvent.ACTIVITY_EDITED.value, activity.toTelemetryPropertiesMap(), activityMetricsMap())

  private fun checkEducationLevels(minimumEducationLevels: List<ActivityMinimumEducationLevelCreateRequest>) {
    minimumEducationLevels.forEach {
      prisonApiClient.getEducationLevel(it.educationLevelCode!!).block()!!.also { educationLevel ->
        require(educationLevel.isActive()) { "The education level code '${educationLevel.code}' is not active in NOMIS" }
        require(it.educationLevelDescription!! == educationLevel.description) {
          "The education level description '${it.educationLevelDescription}' does not match the NOMIS education level '${educationLevel.description}'"
        }
      }

      prisonApiClient.getStudyArea(it.studyAreaCode!!).block()!!.also { studyArea ->
        require(studyArea.isActive()) { "The study area code '${studyArea.code}' is not active in NOMIS" }
        require(it.studyAreaDescription!! == studyArea.description) {
          "The study area description '${it.studyAreaDescription}' does not match the NOMIS study area '${studyArea.description}'"
        }
      }
    }
  }

  private fun ActivitySchedule.addSlots(slots: List<Slot>) {
    slots.forEach { slot ->
      if (slot.customStartTime != null && slot.customEndTime != null) {
        this.addCustomSlot(slot = slot)
      } else {
        prisonRegimeService.getSlotTimesForDaysOfWeek(
          prisonCode = activity.prisonCode,
          daysOfWeek = slot.daysOfWeek,
        )?.filter { it.key.containsAny(slot.daysOfWeek) }?.forEach { timeSlot ->
          this.addRegimeSlot(
            slot = slot,
            timeSlot = timeSlot.value,
            daysOfWeekToApply = timeSlot.key.filter { slot.daysOfWeek.contains(it) }.toSet(),
          )
        } ?: throw ValidationException("unable to add $slot as no applicable timeslots found")
      }
    }
  }

  private fun ActivitySchedule.addCustomSlot(slot: Slot) {
    this.addSlot(
      weekNumber = slot.weekNumber,
      slotTimes = Pair(slot.customStartTime!!, slot.customEndTime!!),
      daysOfWeek = slot.daysOfWeek,
      timeSlot = slot.timeSlot,
    )
  }

  private fun ActivitySchedule.addRegimeSlot(slot: Slot, timeSlot: Map<TimeSlot, SlotTimes>, daysOfWeekToApply: Set<DayOfWeek>) {
    this.addSlot(
      weekNumber = slot.weekNumber,
      slotTimes = timeSlot[slot.timeSlot]!!,
      daysOfWeek = daysOfWeekToApply,
      timeSlot = slot.timeSlot,
    )
  }

  fun addScheduleInstances(
    schedule: ActivitySchedule,
    daysToSchedule: List<LocalDate>? = null,
  ) = schedule.addInstances(daysToSchedule)

  /*
   * Note: we add instances even if the activity hasn't started for unlock list purposes.
   */
  private fun ActivitySchedule.addInstances(daysToSchedule: List<LocalDate>? = null, firstTimeSlotForToday: TimeSlot? = null): List<ScheduledInstance> {
    val today = LocalDate.now()
    val startDate = firstTimeSlotForToday?.let { today } ?: today.plusDays(1)

    val possibleDaysToSchedule = daysToSchedule ?: startDate.let { day ->
      day.datesUntil(day.plusDays(daysInAdvance)).toList()
    }

    fun canAddInstanceOn(day: LocalDate, slot: ActivityScheduleSlot) = day.dayOfWeek in slot.getDaysOfWeek() &&
      hasNoInstancesOnDate(day, slot) &&
      (runsOnBankHoliday || !bankHolidayService.isEnglishBankHoliday(day)) &&
      (firstTimeSlotForToday == null || slot.timeSlot >= firstTimeSlotForToday)

    return possibleDaysToSchedule
      .filter(::isActiveOn)
      .map { activeDay ->
        val scheduleWeekNumber = this.getWeekNumber(activeDay)

        slots(weekNumber = scheduleWeekNumber)
          .filter { slot -> canAddInstanceOn(activeDay, slot) }
          .map { slot ->
            addInstance(sessionDate = activeDay, slot = slot)
          }
      }
      .flatMap { it }
  }

  private fun getLocationForSchedule(activity: Activity, dpsLocationId: UUID): LocationDetails = locationService.getLocationDetails(dpsLocationId).apply {
    failIfPrisonsDiffer(activity, this)
  }

  private fun failIfPrisonsDiffer(activity: Activity, location: LocationDetails) {
    if (activity.prisonCode != location.agencyId) {
      throw IllegalArgumentException("The activities prison '${activity.prisonCode}' does not match that of the locations '${location.agencyId}'")
    }
  }

  @Transactional
  fun remapLocation(activityId: Long, mapping: LocationRemap, today: LocalDate, updatedBy: String): Int {
    val location = getLocationForSchedule(activityRepository.findOrThrowNotFound(activityId), mapping.chosenChildId)
    val changes = transactionHandler.newSpringTransaction {
      val activity = activityRepository.findOrThrowNotFound(activityId)
      require(activity.prisonCode == mapping.prisonId) { "Activity prison does not match mapping" }
      val schedules = activity.schedules().filter {
        it.dpsLocationId == mapping.locationId &&
          (it.endDate == null || !it.endDate!!.isBefore(today)) &&
          (activity.endDate == null || !activity.endDate!!.isBefore(today))
      }
      val changes = schedules.map {
        LocationRemapChange(
          objectType = "ACTIVITY_SCHEDULE",
          objectId = it.activityScheduleId,
          prisonCode = activity.prisonCode,
          name = activity.summary,
          description = it.description,
          activityId = activity.activityId,
          oldDpsLocationId = it.dpsLocationId,
          newDpsLocationId = location.dpsLocationId,
          oldLocationName = it.internalLocationDescription ?: mapping.locationName ?: it.internalLocationCode ?: "Unavailable",
          newLocationName = location.description,
          oldNomisLocationId = it.internalLocationId?.toLong(),
          newNomisLocationId = location.locationId,
        )
      }
      schedules.forEach {
        it.internalLocationId = Math.toIntExact(location.locationId)
        it.internalLocationCode = location.code
        it.internalLocationDescription = location.description
        it.dpsLocationId = location.dpsLocationId
        it.updatedBy = updatedBy
        it.updatedTime = LocalDateTime.now()
      }
      if (schedules.isNotEmpty()) {
        activity.updatedBy = updatedBy
        activity.updatedTime = LocalDateTime.now()
        activityRepository.saveAndFlush(activity)
      }
      changes
    }
    changes.forEach { it.logCommitted() }
    changes.forEach { outboundEventsService.send(OutboundEvent.ACTIVITY_SCHEDULE_UPDATED, it.objectId) }
    return changes.size
  }

  @Transactional
  fun updateActivity(
    prisonCode: String,
    activityId: Long,
    request: ActivityUpdateRequest,
    updatedBy: String,
    adminMode: Boolean? = false,
  ): ModelActivity {
    if (adminMode == false) checkCaseloadAccess(prisonCode)
    val today = LocalDate.now()

    transactionHandler.newSpringTransaction {
      val activity = activityRepository.findByActivityIdAndPrisonCodeWithFilters(activityId, prisonCode, today)
        ?: throw EntityNotFoundException("Activity $activityId not found.")
      val updatedAllocationIds = mutableSetOf<Long>()

      require(activity.state(ActivityState.ARCHIVED).not()) {
        "Activity cannot be updated because it is now archived."
      }

      applyCategoryUpdate(request, activity)
      applyTierUpdate(request, activity)
      applyOrganiserUpdate(request, activity)
      applySummaryUpdate(request, activity)
      applyStartDateUpdate(request, activity)
      applyEndDateUpdate(request, activity)
      applyRunsOnBankHolidayUpdate(request, activity)
      applyCapacityUpdate(request, activity)
      applyRiskLevelUpdate(request, activity)
      applyLocationUpdate(request, activity)
      applyAttendanceRequiredUpdate(request, activity)
      applyMinimumEducationLevelUpdate(request, activity)
      applyPayUpdate(request, activity).let { updatedAllocationIds.addAll(it) }
      applyPayHistoryUpdate(request, activity)
      applyScheduleWeeksUpdate(request, activity)
      applySlotsUpdate(request, activity, updatedBy).let { updatedAllocationIds.addAll(it) }

      if (activity.paid && !activity.attendanceRequired) {
        throw IllegalArgumentException("Activity '$activityId' cannot be paid as attendance is not required.")
      }

      recordChanges(activity, updatedBy, LocalDateTime.now(), request.firstTimeSlotForToday)

      activityRepository.saveAndFlush(activity)

      val newAttendances = if (request.firstTimeSlotForToday != null) {
        manageAttendancesService.findAttendancesToCreate(today, prisonCode)
          .also { newAttendances ->
            manageAttendancesService.saveAttendances(newAttendances, activity.schedules().first().description)
          }
      } else {
        emptyList()
      }

      Triple(updatedAllocationIds, transform(activity), newAttendances)
    }.let { (updatedAllocationIds, activity, newAttendances) ->
      publishUpdateTelemetryEvent(activity)

      activity.schedules.forEach {
        outboundEventsService.send(OutboundEvent.ACTIVITY_SCHEDULE_UPDATED, it.id)
      }

      updatedAllocationIds.forEach {
        outboundEventsService.send(OutboundEvent.PRISONER_ALLOCATION_AMENDED, it)
      }

      newAttendances.forEach { manageAttendancesService.sendCreatedEvent(it) }

      return activity
    }
  }

  private fun recordChanges(activity: Activity, updatedBy: String, updatedTime: LocalDateTime, firstTimeSlotForToday: TimeSlot? = null): List<ScheduledInstance> {
    activity.updatedTime = updatedTime
    activity.updatedBy = updatedBy

    return activity.schedules().flatMap {
      val updatedInstances = it.updateInstances(firstTimeSlotForToday)
      it.markAsUpdated(updatedTime, updatedBy)
      updatedInstances
    }
  }

  @Transactional(propagation = Propagation.NOT_SUPPORTED)
  fun moveStartDates(prisonCode: String, newStartDate: LocalDate, updatedBy: String): List<String> {
    val warnings = mutableListOf<String>()
    val activitiesUpdated = mutableListOf<Activity>()
    val allocationsUpdated = mutableListOf<Allocation>()

    transactionHandler.newSpringTransaction {
      val activities = activityRepository.findByPrisonCodeAndStartDateLessThan(prisonCode, newStartDate)

      activities.forEach { activity ->
        runCatching {
          activity.schedules().forEach { schedule ->
            schedule.allocations()
              .filter { allocation -> allocation.startDate < newStartDate }
              .forEach { allocation ->
                try {
                  allocationsService.updateStartDateIgnoringValidationErrors(allocation, newStartDate)
                } catch (e: IllegalArgumentException) {
                  warnings.add("'${activity.description}' - ${allocation.prisonerNumber} - ${e.message!!}")
                }
                allocationsUpdated.add(allocation)
              }
          }

          applyStartDateUpdate(activity, newStartDate)

          recordChanges(activity, updatedBy, LocalDateTime.now())
        }.onFailure { e ->
          when (e) {
            is IllegalArgumentException -> warnings.add("'${activity.description}' - ${e.message!!}")
            else -> throw e
          }
        }.onSuccess {
          activitiesUpdated.add(activity)
        }
      }
      activityRepository.saveAll(activitiesUpdated)
    }

    activitiesUpdated.forEach { activity ->
      activity.schedules().forEach { schedule ->

        allocationsUpdated
          .filter { allocation -> allocation.activitySchedule == schedule }
          .forEach { allocation -> outboundEventsService.send(OutboundEvent.PRISONER_ALLOCATION_AMENDED, allocation.allocationId) }

        outboundEventsService.send(OutboundEvent.ACTIVITY_SCHEDULE_UPDATED, schedule.activityScheduleId)
      }
    }

    return warnings
  }

  private fun ActivitySchedule.markAsUpdated(
    updated: LocalDateTime,
    updatedBy: String,
  ) {
    this.updatedTime = updated
    this.updatedBy = updatedBy
  }

  private fun applyCategoryUpdate(
    request: ActivityUpdateRequest,
    activity: Activity,
  ) {
    request.categoryId?.apply {
      val newCategory = activityCategoryRepository.findOrThrowIllegalArgument(this)

      require(activity.outsideWork == newCategory.isOutsideWork()) {
        "Outside work activities must use the Outside activity (SAA_ROTL) category"
      }

      activity.activityCategory = newCategory
    }
  }

  private fun applyTierUpdate(
    request: ActivityUpdateRequest,
    activity: Activity,
  ) {
    request.tierCode?.apply {
      if (activity.activityCategory.isNotInWork() && EventTierType.valueOf(request.tierCode) != EventTierType.FOUNDATION) {
        throw IllegalArgumentException("Activity category NOT IN WORK for activity '${activity.activityId}' must be a Foundation Tier.")
      }

      activity.activityTier = eventTierRepository.findByCodeOrThrowIllegalArgument(this)
      if (!activity.activityTier.isTierTwo()) {
        activity.organiser = null
      }
    }
  }

  private fun applyOrganiserUpdate(
    request: ActivityUpdateRequest,
    activity: Activity,
  ) {
    request.organiserCode?.apply {
      activity.organiser = eventOrganiserRepository.findByCodeOrThrowIllegalArgument(this)
    }
  }

  private fun applySummaryUpdate(
    request: ActivityUpdateRequest,
    activity: Activity,
  ) {
    if (activity.summary != request.summary) {
      request.summary?.apply {
        failDuplicateActivity(activity.prisonCode, this)
        activity.summary = this
        activity.description = this
        activity.schedules().forEach { it.description = this }
      }
    }
  }

  private fun applyStartDateUpdate(
    request: ActivityUpdateRequest,
    activity: Activity,
  ) {
    request.startDate?.let { newStartDate -> applyStartDateUpdate(activity, newStartDate) }
  }

  private fun applyStartDateUpdate(
    activity: Activity,
    newStartDate: LocalDate,
  ) {
    val now = LocalDate.now()

    require(activity.startDate.isAfter(now)) { "Activity start date cannot be changed. Activity already started." }
    require(newStartDate.isAfter(now)) { "Activity start date cannot be changed. Start date must be in the future." }
    require(activity.endDate == null || newStartDate <= activity.endDate) {
      "Activity start date cannot be changed. Start date cannot be after the end date."
    }
    require(
      activity.schedules()
        .flatMap { it.allocations(excludeEnded = true) }
        .none { allocation -> newStartDate.isAfter(allocation.startDate) },
    ) {
      "Activity start date cannot be changed. One or more allocations start before the new start date."
    }

    activity.startDate = newStartDate
    activity.schedules().forEach { it.startDate = newStartDate }
  }

  private fun applyEndDateUpdate(
    request: ActivityUpdateRequest,
    activity: Activity,
  ) {
    require(request.endDate == null || !request.removeEndDate) {
      "removeEndDate flag cannot be true when an endDate is also supplied."
    }

    if (request.removeEndDate) {
      activity.endDate = null
      activity.schedules().forEach { it.endDate = null }
    } else {
      request.endDate?.let { newEndDate ->
        activity.endDate = newEndDate
        activity.schedules().forEach { it.endDate = newEndDate }
      }
    }
  }

  private fun applyRunsOnBankHolidayUpdate(
    request: ActivityUpdateRequest,
    activity: Activity,
  ) {
    request.runsOnBankHoliday?.let { runsOnBankHoliday ->
      activity.schedules().forEach { it.runsOnBankHoliday = runsOnBankHoliday }
    }
  }

  private fun ActivitySchedule.updateInstances(firstTimeSlotForToday: TimeSlot?): List<ScheduledInstance> {
    this.removeRedundantInstances()
    activityRepository.flush()
    return this.addInstances(firstTimeSlotForToday = firstTimeSlotForToday)
  }

  private fun ActivitySchedule.removeRedundantInstances() {
    // Remove any instances that are in the future (not included today) and are no longer required
    // Considers start date, end date, slots and bank holidays
    val instancesToRemove = this.instances().filter {
      it.sessionDate > LocalDate.now()
    }.filter {
      !this.isActiveOn(it.sessionDate) ||
        this.slots(
          weekNumber = this.getWeekNumber(it.sessionDate),
          dayOfWeek = it.dayOfWeek(),
          slotTimes = it.slotTimes(),
          timeSlot = it.timeSlot,

        ).isEmpty() ||
        !this.runsOnBankHoliday &&
        bankHolidayService.isEnglishBankHoliday(it.sessionDate)
    }

    if (instancesToRemove.isNotEmpty()) this.removeInstances(instancesToRemove)
  }

  private fun applyCapacityUpdate(
    request: ActivityUpdateRequest,
    activity: Activity,
  ) {
    request.capacity?.apply {
      activity.schedules().forEach { it.capacity = this }
    }
  }

  private fun applyRiskLevelUpdate(
    request: ActivityUpdateRequest,
    activity: Activity,
  ) {
    request.riskLevel?.apply {
      activity.riskLevel = this
    }
  }

  private fun applyLocationUpdate(
    request: ActivityUpdateRequest,
    activity: Activity,
  ) {
    if (request.dpsLocationId == null && request.onWing == null && request.offWing == null && request.inCell == null) {
      return
    }

    if (activity.outsideWork) {
      require(request.dpsLocationId == null && request.inCell != true && request.onWing != true && request.offWing != true) {
        "Activity location cannot be updated for an external activity"
      }
      return
    }

    require(
      listOf(
        request.dpsLocationId != null,
        request.onWing == true,
        request.offWing == true,
        request.inCell == true,
      ).count { it } == 1,
    ) {
      "Activity location must be one of offWing, onWing, inCell or a DPS location UUID"
    }

    if (request.dpsLocationId == null) {
      activity.schedules().forEach {
        it.removeLocationDetails()

        request.inCell?.apply {
          activity.inCell = this
        }

        request.onWing?.apply {
          activity.onWing = this
        }

        request.offWing?.apply {
          activity.offWing = this
        }
      }
    } else {
      val scheduleLocation = getLocationForSchedule(activity, request.dpsLocationId)

      activity.schedules().forEach {
        it.internalLocationId = scheduleLocation.locationId.toInt()
        it.internalLocationCode = scheduleLocation.code
        it.internalLocationDescription = scheduleLocation.description
        it.dpsLocationId = scheduleLocation.dpsLocationId
      }
      activity.inCell = false
      activity.onWing = false
      activity.offWing = false
    }
  }

  private fun applyAttendanceRequiredUpdate(
    request: ActivityUpdateRequest,
    activity: Activity,
  ) {
    request.attendanceRequired?.apply {
      activity.activityTier.let { tier ->
        val updateNotAllowed = !tier.isFoundation() &&
          activity.attendanceRequired &&
          request.attendanceRequired == false

        require(!updateNotAllowed) {
          "Attendance cannot be from YES to NO for a '${activity.activityTier.description}' activity."
        }
      }
      activity.attendanceRequired = this
    }
  }

  private fun applyMinimumEducationLevelUpdate(
    request: ActivityUpdateRequest,
    activity: Activity,
  ) {
    request.minimumEducationLevel?.let { minimumEducationLevel ->
      checkEducationLevels(minimumEducationLevel)

      activity.activityMinimumEducationLevel().filter {
        minimumEducationLevel.none { newEducation ->
          it.studyAreaCode == newEducation.studyAreaCode && it.educationLevelCode == newEducation.educationLevelCode
        }
      }.forEach { activity.removeMinimumEducationLevel(it) }

      minimumEducationLevel.filter {
        activity.activityMinimumEducationLevel().none { activityEducation ->
          it.studyAreaCode == activityEducation.studyAreaCode && it.educationLevelCode == activityEducation.educationLevelCode
        }
      }.forEach {
        activity.addMinimumEducationLevel(
          educationLevelCode = it.educationLevelCode!!,
          educationLevelDescription = it.educationLevelDescription!!,
          studyAreaCode = it.studyAreaCode!!,
          studyAreaDescription = it.studyAreaDescription!!,
        )
      }
    }
  }

  private fun applyPayUpdate(
    request: ActivityUpdateRequest,
    activity: Activity,
  ): AllocationIds {
    if (activity.outsideWork) {
      require(request.paid == null || request.paid == activity.paid) {
        "Paid status cannot be updated for an external activity"
      }

      if (!activity.paid) {
        require(request.pay.isNullOrEmpty()) {
          "Pay rates cannot be updated for an unpaid external activity"
        }
        return emptySet()
      }
    } else {
      request.paid?.let { activity.paid = it }
    }

    request.pay?.let { pay ->
      val prisonPayBands = prisonPayBandRepository.findByPrisonCode(activity.prisonCode)
        .associateBy { it.prisonPayBandId }
        .ifEmpty { throw IllegalArgumentException("No pay bands found for prison '${activity.prisonCode}'") }

      validatePayRemoval(activity, pay)

      return replacePayBandAllocationBeforePayRemoval(activity.prisonCode, pay, activity, prisonPayBands).also {
        activity.removePay()
        pay.forEach {
          activity.addPay(
            incentiveNomisCode = it.incentiveNomisCode!!,
            incentiveLevel = it.incentiveLevel!!,
            payBand = prisonPayBands[it.payBandId]
              ?: throw IllegalArgumentException("Pay band not found for prison '${activity.prisonCode}'"),
            rate = it.rate,
            pieceRate = it.pieceRate,
            pieceRateItems = it.pieceRateItems,
            startDate = it.startDate,
          )
        }
      }
    }

    if (request.paid != null && activity.paid && activity.activityPay().isEmpty()) throw IllegalStateException("Activity '${activity.activityId}' must have at least one pay rate.")

    return emptySet()
  }

  private fun validatePayRemoval(
    activity: Activity,
    newPay: List<ActivityPayCreateRequest>,
  ) {
    val oldPay = activity.activityPay()
    val replacement = newPay.find { newRate ->
      oldPay.none { existing ->
        existing.payBand.prisonPayBandId == newRate.payBandId &&
          existing.incentiveNomisCode == newRate.incentiveNomisCode
      }
    }
    val hasReplacement = replacement != null &&
      oldPay.all { existing ->
        newPay.any {
          it.payBandId == existing.payBand.prisonPayBandId &&
            it.incentiveNomisCode == existing.incentiveNomisCode
        } ||
          existing.incentiveNomisCode == replacement.incentiveNomisCode
      }

    if (hasReplacement) return

    val removedPay = oldPay.filter { existing ->
      newPay.none {
        it.payBandId == existing.payBand.prisonPayBandId &&
          it.incentiveNomisCode == existing.incentiveNomisCode
      }
    }

    requireNoAllocationsOn(activity, removedPay)
  }

  private fun requireNoAllocationsOn(
    activity: Activity,
    removedPay: List<ActivityPay>,
  ) {
    val activeAllocations = activity.schedules()
      .flatMap { it.allocations(excludeEnded = true) }

    if (removedPay.isNotEmpty() && activeAllocations.isNotEmpty()) {
      val prisoners = prisonerSearchApiClient
        .findByPrisonerNumbers(activeAllocations.map { it.prisonerNumber }.distinct())
        .associateBy { it.prisonerNumber }

      require(
        activeAllocations.none { allocation ->
          val prisoner = prisoners.getValue(allocation.prisonerNumber)
          removedPay.any {
            it.payBand.prisonPayBandId == allocation.payBand?.prisonPayBandId &&
              it.incentiveNomisCode == prisoner.currentIncentive?.level?.code
          }
        },
      ) {
        "You cannot remove this pay rate because people are allocated to it."
      }
    }
  }

  private fun applyPayHistoryUpdate(
    request: ActivityUpdateRequest,
    activity: Activity,
  ) {
    request.payChange?.let { pay ->
      val prisonPayBands = prisonPayBandRepository.findByPrisonCode(activity.prisonCode)
        .associateBy { it.prisonPayBandId }
        .ifEmpty { throw IllegalArgumentException("No pay bands found for prison '${activity.prisonCode}'") }

      pay.forEach {
        activity.addPayHistory(
          incentiveNomisCode = it.incentiveNomisCode,
          incentiveLevel = it.incentiveLevel,
          payBand = prisonPayBands[it.payBandId]
            ?: throw IllegalArgumentException("Pay band not found for prison '${activity.prisonCode}'"),
          rate = it.rate,
          startDate = it.startDate,
          changedDetails = it.changedDetails,
          changedTime = LocalDateTime.now(),
          changedBy = it.changedBy,
        )
      }
    }
  }

  private fun replacePayBandAllocationBeforePayRemoval(
    prisonCode: String,
    newPay: List<ActivityPayCreateRequest>,
    activity: Activity,
    prisonPayBands: Map<Long, PrisonPayBand>,
  ): AllocationIds {
    val updatedAllocationIds = mutableSetOf<Long>()
    val oldPay = activity.activityPay()
    val deltaPayBand = newPay.find {
      oldPay.none { p -> p.incentiveNomisCode == it.incentiveNomisCode && p.payBand.prisonPayBandId == it.payBandId }
    }

    deltaPayBand?.let {
      activity.schedules().forEach { schedule ->
        val activeAllocations = schedule.allocations(excludeEnded = true)
        val prisoners = prisonerSearchApiClient.findByPrisonerNumbers(activeAllocations.map { it.prisonerNumber })

        activeAllocations.forEach { allocation ->
          val prisoner = prisoners.single { it.prisonerNumber == allocation.prisonerNumber }
          if (newPay.none { pay -> pay.incentiveNomisCode == prisoner.currentIncentive?.level?.code && pay.payBandId == allocation.payBand!!.prisonPayBandId }) {
            allocation.apply {
              this.payBand = prisonPayBands[it.payBandId]
                ?: throw IllegalArgumentException("Pay band not found for prison '$prisonCode'")
            }
            updatedAllocationIds.add(allocation.allocationId)
          }
        }
      }
    }

    return updatedAllocationIds
  }

  private fun applyScheduleWeeksUpdate(
    request: ActivityUpdateRequest,
    activity: Activity,
  ) {
    request.scheduleWeeks?.let { scheduleWeeks ->
      activity.schedules().forEach { it.scheduleWeeks = scheduleWeeks }
    }
  }

  private fun applySlotsUpdate(
    request: ActivityUpdateRequest,
    activity: Activity,
    updatedBy: String,
  ): AllocationIds {
    val updatedAllocationIds = mutableSetOf<Long>()
    request.slots?.let { slots ->
      require(slots.isNotEmpty()) { "Must have at least 1 active slot across the schedule" }

      val changedAt = LocalDateTime.now()

      activity.schedules().forEach { schedule ->
        schedule.usePrisonRegimeTime = slots.all { s -> s.customStartTime == null && s.customEndTime == null }

        val oldSessions = schedule.scheduleSessions()
        schedule.removeSlots()
        schedule.addSlots(slots)
        val newSessions = schedule.scheduleSessions()

        val addedSessions = newSessions - oldSessions
        val removedSessions = oldSessions - newSessions

        val activeAllocations = schedule.allocations(excludeEnded = true)
        val changeImpacts = mutableListOf<ActivityScheduleChangeImpact>()

        // this has been disabled in lieu of review around exclusions and two week activities
        //   if (schedule.scheduleWeeks == 1) {
        activeAllocations.forEach { allocation ->
          // Determine impact using the exclusion state as it stands before the sync below mutates it,
          // otherwise a session this allocation was attending would look "not excluded" only because the
          // sync has already removed/ended the now-defunct exclusion. Filter down to only the sessions that
          // are actually relevant to this allocation - e.g. a session added/removed that the prisoner is
          // excluded from should not appear in their impact record.
          val allocationAddedSessions = addedSessions.filter { !allocation.isExcludedFromSession(it.weekNumber, it.timeSlot, it.dayOfWeek) }.toSet()
          val allocationRemovedSessions = removedSessions.filter { !allocation.isExcludedFromSession(it.weekNumber, it.timeSlot, it.dayOfWeek) }.toSet()

          allocation.syncExclusionsWithScheduleSlots(schedule.slots())?.let { updatedAllocationIds.add(it) }

          // One row is written per affected week (rather than a single row spanning all weeks) so that the
          // latest impact for each week of a two-week schedule can be queried directly - see
          // ActivityScheduleChangeImpactRepository.findLatestImpactPerWeekByAllocationId().
          val affectedWeekNumbers = (allocationAddedSessions + allocationRemovedSessions).map { it.weekNumber }.toSortedSet()

          affectedWeekNumbers.forEach { weekNumber ->
            changeImpacts += ActivityScheduleChangeImpact(
              activityId = activity.activityId,
              activityScheduleId = schedule.activityScheduleId,
              allocationId = allocation.allocationId,
              prisonerNumber = allocation.prisonerNumber,
              weekNumber = weekNumber,
              changedAt = changedAt,
              changedBy = updatedBy,
              addedSessionsJson = allocationAddedSessions.filter { it.weekNumber == weekNumber }.toSet().toJsonOrNull(),
              removedSessionsJson = allocationRemovedSessions.filter { it.weekNumber == weekNumber }.toSet().toJsonOrNull(),
            )
          }
        }
        //  }

        if (changeImpacts.isNotEmpty()) activityScheduleChangeImpactRepository.saveAll(changeImpacts)
      }
    }
    return updatedAllocationIds
  }

  private fun Set<ScheduleSession>.toJsonOrNull(): String? = takeIf { isNotEmpty() }?.let { sessions ->
    objectMapper.writeValueAsString(
      sessions.sortedWith(
        compareBy<ScheduleSession>(
          { it.weekNumber },
          { it.dayOfWeek },
          { it.timeSlot },
        ),
      ),
    )
  }
}
