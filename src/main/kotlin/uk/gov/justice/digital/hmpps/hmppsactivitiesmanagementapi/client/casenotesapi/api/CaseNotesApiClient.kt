package uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.client.casenotesapi.api

import org.slf4j.Logger
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.beans.factory.annotation.Value
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.web.reactive.function.client.WebClient
import reactor.core.publisher.Mono
import reactor.util.context.Context
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.client.RetryApiService
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.client.casenotesapi.model.CaseNote
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.client.casenotesapi.model.NewCaseNote
import uk.gov.justice.digital.hmpps.hmppsactivitiesmanagementapi.util.SecurityUtils
import java.util.UUID

const val USERNAME_HEADER: String = "Username"
const val CASELOAD_ID_HEADER: String = "CaseloadId"
const val CASELOAD_ID_ALL: String = "***"

@Service
class CaseNotesApiClient(
  @Qualifier("caseNotesApiWebClient") private val webClient: WebClient,
  private val retryApiService: RetryApiService,
  @Value("\${case-notes.api.retry.max-retries:2}") private val maxRetryAttempts: Long = 2,
  @Value("\${case-notes.api.retry.backoff-millis:250}") private val backoffMillis: Long = 250,
) {
  companion object {
    private val log: Logger = LoggerFactory.getLogger(this::class.java)
  }

  private val backoffSpec = retryApiService.getBackoffSpec(maxRetryAttempts, backoffMillis)

  fun postCaseNote(prisonCode: String, prisonerNumber: String, caseNote: String, type: CaseNoteType, subType: CaseNoteSubType, caseNotePrefix: String? = null): CaseNote {
    val newCaseNote = NewCaseNote(prisonCode, type.name, subType.name, null, if (caseNotePrefix != null) "$caseNotePrefix\n\n$caseNote".take(4000) else caseNote)
    return webClient.post()
      .uri("/case-notes/{offenderNo}", prisonerNumber)
      .header(CASELOAD_ID_HEADER, CASELOAD_ID_ALL)
      .header(USERNAME_HEADER, SecurityUtils.getUserNameForLoggedInUser())
      .bodyValue(newCaseNote)
      .retrieve()
      .bodyToMono(CaseNote::class.java)
      .retryWhen(backoffSpec.withRetryContext(Context.of("api", "case-notes-api", "path", "/case-notes/{offenderNo}")))
      .block()!!
  }

  fun getCaseNote(prisonerNumber: String, dpsCaseNoteId: UUID): CaseNote = webClient.get()
    .uri("/case-notes/{offenderNo}/{dpsCaseNoteId}", prisonerNumber, dpsCaseNoteId)
    .header(CASELOAD_ID_HEADER, CASELOAD_ID_ALL)
    .retrieve()
    .bodyToMono(CaseNote::class.java)
    .retryWhen(backoffSpec.withRetryContext(Context.of("api", "case-notes-api", "path", "/case-notes/{offenderNo}/{dpsCaseNoteId}")))
    .block()!!

  fun getCaseNoteUUID(prisonerNumber: String, caseNoteId: Long): CaseNote = webClient.get()
    .uri("/case-notes/{offenderNo}/{caseNoteId}", prisonerNumber, caseNoteId)
    .header(CASELOAD_ID_HEADER, CASELOAD_ID_ALL)
    .retrieve()
    .onStatus(
      { httpStatus -> HttpStatus.NOT_FOUND == httpStatus },
      { Mono.error(CaseNoteNotFoundException("CaseNote $caseNoteId not found")) },
    )
    .bodyToMono(CaseNote::class.java)
    .retryWhen(backoffSpec.withRetryContext(Context.of("api", "case-notes-api", "path", "/case-notes/{offenderNo}/{caseNoteId}")))
    .block()!!
}

enum class CaseNoteType(val description: String) {
  GEN("General"),
  NEG("Negative behaviour"),
}

enum class CaseNoteSubType(val description: String) {
  HIS("History sheet entry"),
  NEG_GEN("Negative general"),
  IEP_WARN("Incentive warning"),
}

class CaseNoteNotFoundException(message: String) : RuntimeException(message)
