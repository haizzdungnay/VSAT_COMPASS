package com.vsatcompass.api.service;

import com.vsatcompass.api.dto.request.AiExplainRequest;
import com.vsatcompass.api.dto.response.AiExplainResponse;
import com.vsatcompass.api.entity.Question;
import com.vsatcompass.api.entity.QuestionOption;
import com.vsatcompass.api.entity.enums.Difficulty;
import com.vsatcompass.api.entity.enums.QuestionStatus;
import com.vsatcompass.api.entity.enums.QuestionType;
import com.vsatcompass.api.exception.AppException;
import com.vsatcompass.api.repository.ExamSessionRepository;
import com.vsatcompass.api.repository.QuestionOptionRepository;
import com.vsatcompass.api.repository.QuestionRepository;
import com.vsatcompass.api.service.EntitlementService;
import com.vsatcompass.api.service.impl.AiExplanationServiceImpl;
import com.vsatcompass.api.service.llm.LlmClient;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("AiExplanationService - F4 AI explain")
class AiExplanationServiceTest {

    @Mock QuestionRepository questionRepository;
    @Mock QuestionOptionRepository questionOptionRepository;
    @Mock LlmClient llmClient;
    @InjectMocks AiExplanationServiceImpl service;

    @Test
    @DisplayName("explain builds prompt, calls LLM, then caches by questionId")
    void explain_successThenCached() {
        when(questionRepository.findById(1L)).thenReturn(Optional.of(question(QuestionStatus.PUBLISHED)));
        when(questionOptionRepository.findByQuestionIdOrderByDisplayOrderAscIdAsc(1L))
                .thenReturn(List.of(option(10L, "A", false), option(11L, "B", true)));
        when(llmClient.complete(contains("Dap an dung"))).thenReturn("Giai thich them");

        AiExplainResponse first = service.explain(99L, new AiExplainRequest(1L, 10L));
        AiExplainResponse second = service.explain(99L, new AiExplainRequest(1L, 10L));

        assertThat(first.isCached()).isFalse();
        assertThat(second.isCached()).isTrue();
        assertThat(second.getExplanation()).isEqualTo("Giai thich them");
        verify(llmClient, times(1)).complete(anyString());
    }

    @Test
    @DisplayName("explain rejects hidden question as not found")
    void explain_hiddenRejected() {
        when(questionRepository.findById(1L)).thenReturn(Optional.of(question(QuestionStatus.DRAFT)));

        assertThatThrownBy(() -> service.explain(99L, new AiExplainRequest(1L, null)))
                .isInstanceOf(AppException.class)
                .satisfies(ex -> assertThat(((AppException) ex).getStatus()).isEqualTo(HttpStatus.NOT_FOUND));
    }

    @Test
    @DisplayName("explain propagates LLM configuration 503")
    void explain_llmNotConfigured_returns503() {
        when(questionRepository.findById(1L)).thenReturn(Optional.of(question(QuestionStatus.PUBLISHED)));
        when(questionOptionRepository.findByQuestionIdOrderByDisplayOrderAscIdAsc(1L))
                .thenReturn(List.of(option(10L, "A", false), option(11L, "B", true)));
        when(llmClient.complete(anyString()))
                .thenThrow(AppException.serviceUnavailable("LLM chua duoc cau hinh"));

        assertThatThrownBy(() -> service.explain(99L, new AiExplainRequest(1L, null)))
                .isInstanceOf(AppException.class)
                .satisfies(ex -> assertThat(((AppException) ex).getStatus()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));
    }

    @Test
    @DisplayName("SEC-4: explain blocks question belonging to active/unreleased exam session")
    void explain_lockedQuestion_throwsForbidden() {
        ExamSessionRepository sessionRepo = mock(ExamSessionRepository.class);
        ReflectionTestUtils.setField(service, "examSessionRepository", sessionRepo);
        when(sessionRepo.isQuestionLockedForUser(99L, 1L)).thenReturn(true);

        assertThatThrownBy(() -> service.explain(99L, new AiExplainRequest(1L, 10L)))
                .isInstanceOf(AppException.class)
                .satisfies(ex -> assertThat(((AppException) ex).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));

        verifyNoInteractions(questionRepository, llmClient);
    }

    @Test
    @DisplayName("SEC-4: explain is NOT @Transactional so DB connections are not held during LLM HTTP calls")
    void explain_hasNoTransactionalAnnotation() throws NoSuchMethodException {
        var method = AiExplanationServiceImpl.class.getMethod("explain", Long.class, AiExplainRequest.class);
        assertThat(method.isAnnotationPresent(Transactional.class)).isFalse();
    }

    @Test
    @DisplayName("MON-1: Free user hits daily quota on distinct misses while cache hits do not burn quota, and VIP exceeds free quota")
    void explain_vipVsFreeDailyQuota() {
        EntitlementService entitlementService = mock(EntitlementService.class);
        ReflectionTestUtils.setField(service, "entitlementService", entitlementService);
        ReflectionTestUtils.setField(service, "freeDailyQuota", 2);
        ReflectionTestUtils.setField(service, "vipDailyQuota", 5);

        for (long qId = 1L; qId <= 4L; qId++) {
            final long id = qId;
            Question q = question(QuestionStatus.PUBLISHED);
            q.setId(id);
            when(questionRepository.findById(id)).thenReturn(Optional.of(q));
            when(questionOptionRepository.findByQuestionIdOrderByDisplayOrderAscIdAsc(id))
                    .thenReturn(List.of(option(id * 10, id, "A", false), option(id * 10 + 1, id, "B", true)));
        }
        when(llmClient.complete(anyString())).thenReturn("Explanation");

        when(entitlementService.getActiveAiDailyQuota(10L)).thenReturn(null);
        when(entitlementService.isVipUser(10L)).thenReturn(false);
        service.explain(10L, new AiExplainRequest(1L, 10L));
        // Repeated cache hit on q=1 must NOT burn quota
        AiExplainResponse cachedHit = service.explain(10L, new AiExplainRequest(1L, 10L));
        assertThat(cachedHit.isCached()).isTrue();
        service.explain(10L, new AiExplainRequest(2L, 20L));
        // 3rd distinct uncached question exceeds freeDailyQuota=2
        assertThatThrownBy(() -> service.explain(10L, new AiExplainRequest(3L, 30L)))
                .isInstanceOfSatisfying(AppException.class,
                        ex -> assertThat(ex.getStatus()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS));

        when(entitlementService.getActiveAiDailyQuota(20L)).thenReturn(4);
        for (long qId = 1L; qId <= 4L; qId++) {
            assertThat(service.explain(20L, new AiExplainRequest(qId, qId * 10 + 1)).getExplanation())
                    .isEqualTo("Explanation");
        }
    }

    @Test
    @DisplayName("P0-4: APPROVED (unpublished) question is rejected and invalid selectedOptionId throws 400 before cache/quota")
    void explain_rejectsApprovedStatusAndForeignSelectedOption() {
        when(questionRepository.findById(1L)).thenReturn(Optional.of(question(QuestionStatus.APPROVED)));
        assertThatThrownBy(() -> service.explain(99L, new AiExplainRequest(1L, null)))
                .isInstanceOfSatisfying(AppException.class,
                        ex -> assertThat(ex.getStatus()).isEqualTo(HttpStatus.NOT_FOUND));

        Question pubQ2 = question(QuestionStatus.PUBLISHED);
        pubQ2.setId(2L);
        when(questionRepository.findById(2L)).thenReturn(Optional.of(pubQ2));
        when(questionOptionRepository.findByQuestionIdOrderByDisplayOrderAscIdAsc(2L))
                .thenReturn(List.of(option(20L, 2L, "A", false), option(21L, 2L, "B", true)));

        assertThatThrownBy(() -> service.explain(99L, new AiExplainRequest(2L, 9999L)))
                .isInstanceOfSatisfying(AppException.class,
                        ex -> assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
        verifyNoInteractions(llmClient);
    }

    @Test
    @DisplayName("P0-4: upstream LLM failure refunds daily quota slot so retry succeeds")
    void explain_llmErrorRefundsQuota() {
        ReflectionTestUtils.setField(service, "freeDailyQuota", 1);
        when(questionRepository.findById(1L)).thenReturn(Optional.of(question(QuestionStatus.PUBLISHED)));
        when(questionOptionRepository.findByQuestionIdOrderByDisplayOrderAscIdAsc(1L))
                .thenReturn(List.of(option(10L, 1L, "A", false), option(11L, 1L, "B", true)));
        when(llmClient.complete(anyString()))
                .thenThrow(new RuntimeException("Upstream 502"))
                .thenReturn("Recovered explanation");

        assertThatThrownBy(() -> service.explain(33L, new AiExplainRequest(1L, 10L)))
                .isInstanceOf(RuntimeException.class);

        // Slot was refunded, so user 33 can retry once and succeed
        AiExplainResponse retry = service.explain(33L, new AiExplainRequest(1L, 10L));
        assertThat(retry.getExplanation()).isEqualTo("Recovered explanation");
    }

    @Test
    @DisplayName("P1-2: buildPrompt formats TRUE_FALSE, MATCHING, and SHORT_ANSWER with full structured answer keys")
    void explain_formatsAllVsatQuestionTypes() {
        var matchingRepo = mock(com.vsatcompass.api.repository.QuestionMatchingChoiceRepository.class);
        var shortKeyRepo = mock(com.vsatcompass.api.repository.QuestionShortAnswerKeyRepository.class);
        ReflectionTestUtils.setField(service, "questionMatchingChoiceRepository", matchingRepo);
        ReflectionTestUtils.setField(service, "questionShortAnswerKeyRepository", shortKeyRepo);

        Question tfQ = question(QuestionStatus.PUBLISHED);
        tfQ.setId(50L);
        tfQ.setQuestionType(QuestionType.TRUE_FALSE);
        when(questionRepository.findById(50L)).thenReturn(Optional.of(tfQ));
        when(questionOptionRepository.findByQuestionIdOrderByDisplayOrderAscIdAsc(50L))
                .thenReturn(List.of(option(501L, 50L, "a", true), option(502L, 50L, "b", false)));

        Question matchQ = question(QuestionStatus.PUBLISHED);
        matchQ.setId(51L);
        matchQ.setQuestionType(QuestionType.MATCHING);
        when(questionRepository.findById(51L)).thenReturn(Optional.of(matchQ));
        when(questionOptionRepository.findByQuestionIdOrderByDisplayOrderAscIdAsc(51L))
                .thenReturn(List.of(QuestionOption.builder()
                        .id(511L).questionId(51L).optionLabel("1").optionText("Ha Noi ⇄ A")
                        .isCorrect(true).displayOrder(1).build()));
        when(matchingRepo.findByQuestionIdOrderByDisplayOrderAsc(51L))
                .thenReturn(List.of(com.vsatcompass.api.entity.QuestionMatchingChoice.builder()
                        .id(1L).questionId(51L).choiceKey("A").choiceText("Thu do").displayOrder(1).build()));

        Question saQ = question(QuestionStatus.PUBLISHED);
        saQ.setId(52L);
        saQ.setQuestionType(QuestionType.SHORT_ANSWER);
        when(questionRepository.findById(52L)).thenReturn(Optional.of(saQ));
        when(questionOptionRepository.findByQuestionIdOrderByDisplayOrderAscIdAsc(52L)).thenReturn(List.of());
        when(shortKeyRepo.findById(52L))
                .thenReturn(Optional.of(com.vsatcompass.api.entity.QuestionShortAnswerKey.builder()
                        .questionId(52L).acceptedAnswers(List.of("42", "42.0")).build()));

        org.mockito.ArgumentCaptor<String> promptCap = org.mockito.ArgumentCaptor.forClass(String.class);
        when(llmClient.complete(promptCap.capture())).thenReturn("OK");

        service.explain(88L, new AiExplainRequest(50L, null));
        service.explain(88L, new AiExplainRequest(51L, null));
        service.explain(88L, new AiExplainRequest(52L, null));

        List<String> prompts = promptCap.getAllValues();
        assertThat(prompts.get(0)).contains("TRUE_FALSE").contains("a: Dung").contains("b: Sai");
        assertThat(prompts.get(1)).contains("MATCHING").contains("Cot B").contains("A. Thu do").contains("1 -> A");
        assertThat(prompts.get(2)).contains("SHORT_ANSWER").contains("42");
    }

    @Test
    @DisplayName("P2-4: appendTrueFalsePrompt falls back to question_true_false_items when question_options is empty")
    void explain_trueFalseFallsBackToTrueFalseItemRepo() {
        var tfRepo = mock(com.vsatcompass.api.repository.QuestionTrueFalseItemRepository.class);
        ReflectionTestUtils.setField(service, "questionTrueFalseItemRepository", tfRepo);

        Question tfQ = question(QuestionStatus.PUBLISHED);
        tfQ.setId(60L);
        tfQ.setQuestionType(QuestionType.TRUE_FALSE);
        when(questionRepository.findById(60L)).thenReturn(Optional.of(tfQ));
        when(questionOptionRepository.findByQuestionIdOrderByDisplayOrderAscIdAsc(60L)).thenReturn(List.of());
        when(tfRepo.findByQuestionIdOrderByDisplayOrderAsc(60L)).thenReturn(List.of(
                com.vsatcompass.api.entity.QuestionTrueFalseItem.builder()
                        .id(1L).questionId(60L).itemKey("a").statementText("Dinh parabol la I(1,2)")
                        .isCorrect(true).displayOrder(1).build(),
                com.vsatcompass.api.entity.QuestionTrueFalseItem.builder()
                        .id(2L).questionId(60L).itemKey("b").statementText("Min la 3")
                        .isCorrect(false).displayOrder(2).build()
        ));
        org.mockito.ArgumentCaptor<String> promptCap = org.mockito.ArgumentCaptor.forClass(String.class);
        when(llmClient.complete(promptCap.capture())).thenReturn("Giai thich TF");

        AiExplainResponse resp = service.explain(89L, new AiExplainRequest(60L, null));
        assertThat(resp.getExplanation()).isEqualTo("Giai thich TF");
        assertThat(promptCap.getValue())
                .contains("a) Dinh parabol la I(1,2)")
                .contains("b) Min la 3")
                .contains("a: Dung")
                .contains("b: Sai");
    }

    @Test
    @DisplayName("R2: HINT and TRAP_ANALYSIS modes use distinct prompts, distinct cache keys, and include studentAnswerSummary")
    void explain_modesAndStudentSummary_cacheDistinctly() {
        when(questionRepository.findById(1L)).thenReturn(Optional.of(question(QuestionStatus.PUBLISHED)));
        when(questionOptionRepository.findByQuestionIdOrderByDisplayOrderAscIdAsc(1L))
                .thenReturn(List.of(option(10L, "A", false), option(11L, "B", true)));

        org.mockito.ArgumentCaptor<String> promptCap = org.mockito.ArgumentCaptor.forClass(String.class);
        when(llmClient.complete(promptCap.capture()))
                .thenReturn("Goi y tung buoc")
                .thenReturn("Phan tich bay thi");

        AiExplainResponse hintResp = service.explain(77L, new AiExplainRequest(1L, 10L, "HINT", "a=Dung, b=Sai"));
        AiExplainResponse trapResp = service.explain(77L, new AiExplainRequest(1L, 10L, "TRAP_ANALYSIS", "a=Dung, b=Sai"));
        AiExplainResponse hintCached = service.explain(77L, new AiExplainRequest(1L, 10L, "HINT", "a=Dung, b=Sai"));

        assertThat(hintResp.isCached()).isFalse();
        assertThat(trapResp.isCached()).isFalse();
        assertThat(hintCached.isCached()).isTrue();
        assertThat(trapResp.getExplanation()).isEqualTo("Phan tich bay thi");

        List<String> prompts = promptCap.getAllValues();
        assertThat(prompts).hasSize(2);
        assertThat(prompts.get(0)).contains("Socratic").contains("Bai lam hoc sinh da nhap:").contains("a=Dung, b=Sai");
        assertThat(prompts.get(1)).contains("15 giay").contains("Dap an dung:");
    }

    private Question question(QuestionStatus status) {
        return Question.builder()
                .id(1L)
                .questionCode("Q1")
                .subjectId(10L)
                .topicId(20L)
                .subtopicId(30L)
                .difficulty(Difficulty.MEDIUM)
                .questionType(QuestionType.SINGLE_CHOICE)
                .questionText("What is 2 + 2?")
                .explanation("Basic addition")
                .status(status)
                .version(1)
                .createdBy(99L)
                .build();
    }

    private QuestionOption option(Long id, String label, boolean correct) {
        return option(id, 1L, label, correct);
    }

    private QuestionOption option(Long id, Long questionId, String label, boolean correct) {
        return QuestionOption.builder()
                .id(id)
                .questionId(questionId)
                .optionLabel(label)
                .optionText("Option " + label)
                .isCorrect(correct)
                .displayOrder(correct ? 2 : 1)
                .build();
    }
}
