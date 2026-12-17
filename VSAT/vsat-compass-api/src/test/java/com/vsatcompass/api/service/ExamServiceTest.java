package com.vsatcompass.api.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.vsatcompass.api.dto.response.ExamDetailResponse;
import com.vsatcompass.api.dto.response.ExamDownloadBundleResponse;
import com.vsatcompass.api.dto.response.ExamSummaryResponse;
import com.vsatcompass.api.entity.Exam;
import com.vsatcompass.api.entity.ExamQuestion;
import com.vsatcompass.api.entity.ExamWindow;
import com.vsatcompass.api.entity.Question;
import com.vsatcompass.api.entity.QuestionMatchingChoice;
import com.vsatcompass.api.entity.QuestionOption;
import com.vsatcompass.api.entity.enums.Difficulty;
import com.vsatcompass.api.entity.enums.ExamDeliveryMode;
import com.vsatcompass.api.entity.enums.ExamPricingType;
import com.vsatcompass.api.entity.enums.ExamStatus;
import com.vsatcompass.api.entity.enums.QuestionStatus;
import com.vsatcompass.api.entity.enums.QuestionType;
import com.vsatcompass.api.exception.AppException;
import com.vsatcompass.api.repository.ExamQuestionRepository;
import com.vsatcompass.api.repository.ExamRepository;
import com.vsatcompass.api.repository.ExamWindowRepository;
import com.vsatcompass.api.repository.QuestionGroupRepository;
import com.vsatcompass.api.repository.QuestionMatchingChoiceRepository;
import com.vsatcompass.api.repository.QuestionOptionRepository;
import com.vsatcompass.api.repository.QuestionRepository;
import com.vsatcompass.api.service.EntitlementService;
import com.vsatcompass.api.service.impl.ExamServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("ExamService - Phase C1.2a read-only public API")
class ExamServiceTest {

    @Mock ExamRepository examRepository;
    @Mock ExamQuestionRepository examQuestionRepository;
    @Mock QuestionRepository questionRepository;
    @Mock QuestionOptionRepository questionOptionRepository;
    @Mock QuestionGroupRepository questionGroupRepository;
    @Mock QuestionMatchingChoiceRepository questionMatchingChoiceRepository;
    @Mock ExamWindowRepository examWindowRepository;

    @InjectMocks ExamServiceImpl examService;

    private final ObjectMapper objectMapper = new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

    private Exam algebraExam;
    private Exam geometryExam;

    @BeforeEach
    void setUp() {
        OffsetDateTime now = OffsetDateTime.parse("2026-05-05T00:00:00Z");
        algebraExam = exam(1L, "SMOKE_C1_2A_001", "Algebra Smoke Exam",
                Difficulty.MEDIUM, ExamStatus.PUBLISHED, ExamPricingType.FREE,
                "algebra,smoke", now);
        geometryExam = exam(2L, "SMOKE_C1_2A_002", "Geometry Smoke Exam",
                Difficulty.HARD, ExamStatus.PUBLISHED, ExamPricingType.FREE,
                "geometry,smoke", now.plusDays(1));
    }

    @Test
    @DisplayName("listPublishedFreeExams: maps published free exams to summary DTOs")
    void listPublishedFreeExams_happyPath_returnsMappedPage() {
        Pageable pageable = PageRequest.of(0, 20);
        when(examRepository.findByStatusAndPricingType(
                ExamStatus.PUBLISHED, ExamPricingType.FREE, pageable))
                .thenReturn(new PageImpl<>(List.of(algebraExam, geometryExam), pageable, 2));
        when(examQuestionRepository.countByExamIds(List.of(1L, 2L))).thenReturn(List.of(
                examCount(1L, 12L),
                examCount(2L, 20L)));

        Page<ExamSummaryResponse> result = examService.listPublishedFreeExams(pageable);

        assertThat(result.getTotalElements()).isEqualTo(2);
        assertThat(result.getContent()).hasSize(2);
        ExamSummaryResponse first = result.getContent().get(0);
        assertThat(first.getId()).isEqualTo(1L);
        assertThat(first.getExamCode()).isEqualTo("SMOKE_C1_2A_001");
        assertThat(first.getTitle()).isEqualTo("Algebra Smoke Exam");
        assertThat(first.getSubjectId()).isEqualTo(10L);
        assertThat(first.getDifficulty()).isEqualTo(Difficulty.MEDIUM);
        assertThat(first.getPricingType()).isEqualTo(ExamPricingType.FREE);
        assertThat(first.getQuestionCount()).isEqualTo(12);
    }

    @Test
    @DisplayName("listPublishedFreeExams: empty repository page returns empty page")
    void listPublishedFreeExams_empty_returnsEmptyPage() {
        Pageable pageable = PageRequest.of(0, 20);
        when(examRepository.findByStatusAndPricingType(
                ExamStatus.PUBLISHED, ExamPricingType.FREE, pageable))
                .thenReturn(new PageImpl<>(Collections.emptyList(), pageable, 0));

        Page<ExamSummaryResponse> result = examService.listPublishedFreeExams(pageable);

        assertThat(result).isNotNull();
        assertThat(result.getTotalElements()).isZero();
        assertThat(result.getContent()).isEmpty();
    }

    @Test
    @DisplayName("listPublishedFreeExams: filters by PUBLISHED + FREE and propagates pageable")
    void listPublishedFreeExams_callsRepositoryWithPublishedFreeFilter() {
        Pageable pageable = PageRequest.of(1, 5);
        when(examRepository.findByStatusAndPricingType(
                ExamStatus.PUBLISHED, ExamPricingType.FREE, pageable))
                .thenReturn(new PageImpl<>(Collections.emptyList(), pageable, 0));

        examService.listPublishedFreeExams(pageable);

        verify(examRepository).findByStatusAndPricingType(
                ExamStatus.PUBLISHED, ExamPricingType.FREE, pageable);
    }

    @Test
    @DisplayName("getPublicExam: happy path returns detail DTO with whitelisted fields")
    void getPublicExam_happyPath_returnsDetail() {
        when(examRepository.findByIdAndStatusAndPricingType(
                1L, ExamStatus.PUBLISHED, ExamPricingType.FREE))
                .thenReturn(Optional.of(algebraExam));
        when(examQuestionRepository.countByExamId(1L)).thenReturn(12L);

        ExamDetailResponse result = examService.getPublicExam(1L);

        assertThat(result.getId()).isEqualTo(1L);
        assertThat(result.getExamCode()).isEqualTo("SMOKE_C1_2A_001");
        assertThat(result.getTitle()).isEqualTo("Algebra Smoke Exam");
        assertThat(result.getSubjectId()).isEqualTo(10L);
        assertThat(result.getDescription()).isEqualTo("Published free smoke exam");
        assertThat(result.getQuestionCount()).isEqualTo(12);
        assertThat(result.getDurationMinutes()).isEqualTo(90);
        assertThat(result.getDifficulty()).isEqualTo(Difficulty.MEDIUM);
        assertThat(result.getPricingType()).isEqualTo(ExamPricingType.FREE);
        assertThat(result.getTags()).isEqualTo("algebra,smoke");
        assertThat(result.getPublishDate()).isEqualTo(algebraExam.getPublishDate());
    }

    @Test
    @DisplayName("getPublicExam: missing exam throws RESOURCE_NOT_FOUND")
    void getPublicExam_notFound_throwsResourceNotFound() {
        when(examRepository.findByIdAndStatusAndPricingType(
                404L, ExamStatus.PUBLISHED, ExamPricingType.FREE))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> examService.getPublicExam(404L))
                .isInstanceOf(AppException.class)
                .satisfies(ex -> {
                    AppException ae = (AppException) ex;
                    assertThat(ae.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
                    assertThat(ae.getCode()).isEqualTo("RESOURCE_NOT_FOUND");
                    assertThat(ae.getMessage()).contains("Exam").contains("404");
                });
    }

    @Test
    @DisplayName("getDownloadBundle: published free zero-price exam strips all answer keys and exposes maxRawScore + matchingChoices")
    void getDownloadBundle_publishedFreeZeroPrice_returnsKeyFreeBundle() throws Exception {
        Question mcq = question(501L);
        List<QuestionOption> mcqOptions = List.of(
                option(9001L, 501L, "A", false, 1),
                option(9002L, 501L, "B", true, 2));

        Question tf = question(502L);
        tf.setQuestionType(QuestionType.TRUE_FALSE);
        List<QuestionOption> tfOptions = List.of(
                option(9011L, 502L, "a", true, 1),
                option(9012L, 502L, "b", false, 2),
                option(9013L, 502L, "c", true, 3),
                option(9014L, 502L, "d", false, 4));

        Question matching = question(503L);
        matching.setQuestionType(QuestionType.MATCHING);
        List<QuestionOption> matchOptions = List.of(
                QuestionOption.builder().id(9021L).questionId(503L).optionLabel("1").optionText("Ha Noi ⇄ C").isCorrect(true).displayOrder(1).build(),
                QuestionOption.builder().id(9022L).questionId(503L).optionLabel("2").optionText("Hue -> A").isCorrect(true).displayOrder(2).build(),
                QuestionOption.builder().id(9023L).questionId(503L).optionLabel("3").optionText("Da Nang ⇄ D").isCorrect(true).displayOrder(3).build(),
                QuestionOption.builder().id(9024L).questionId(503L).optionLabel("4").optionText("Sai Gon ⇄ B").isCorrect(true).displayOrder(4).build());
        List<QuestionMatchingChoice> matchChoices = List.of(
                QuestionMatchingChoice.builder().id(1L).questionId(503L).choiceKey("A").choiceText("Co do").displayOrder(1).build(),
                QuestionMatchingChoice.builder().id(2L).questionId(503L).choiceKey("B").choiceText("Nam Bo").displayOrder(2).build());

        Question shortAnswer = question(504L);
        shortAnswer.setQuestionType(QuestionType.SHORT_ANSWER);
        List<QuestionOption> saOptions = List.of(
                QuestionOption.builder().id(9031L).questionId(504L).optionLabel("Đáp án").optionText("12.5").isCorrect(true).displayOrder(1).build());

        when(examRepository.findByIdAndStatusAndPricingType(
                1L, ExamStatus.PUBLISHED, ExamPricingType.FREE))
                .thenReturn(Optional.of(algebraExam));
        when(examQuestionRepository.findByExamIdOrderByQuestionOrderAscIdAsc(1L))
                .thenReturn(List.of(
                        ExamQuestion.builder().examId(1L).questionId(501L).questionOrder(1).build(),
                        ExamQuestion.builder().examId(1L).questionId(502L).questionOrder(2).build(),
                        ExamQuestion.builder().examId(1L).questionId(503L).questionOrder(3).build(),
                        ExamQuestion.builder().examId(1L).questionId(504L).questionOrder(4).build()));
        when(questionRepository.findAllById(List.of(501L, 502L, 503L, 504L)))
                .thenReturn(List.of(mcq, tf, matching, shortAnswer));
        List<QuestionOption> allOptions = new java.util.ArrayList<>();
        allOptions.addAll(mcqOptions);
        allOptions.addAll(tfOptions);
        allOptions.addAll(matchOptions);
        allOptions.addAll(saOptions);
        when(questionOptionRepository.findByQuestionIdInOrderByQuestionIdAscDisplayOrderAscIdAsc(
                List.of(501L, 502L, 503L, 504L))).thenReturn(allOptions);
        when(questionMatchingChoiceRepository.findByQuestionIdInOrderByQuestionIdAscDisplayOrderAsc(
                List.of(503L))).thenReturn(matchChoices);

        ExamDownloadBundleResponse result = examService.getDownloadBundle(1L);

        verify(questionRepository, never()).findById(anyLong());
        verify(questionOptionRepository, never()).findByQuestionIdOrderByDisplayOrderAscIdAsc(anyLong());
        verify(questionMatchingChoiceRepository, never()).findByQuestionIdOrderByDisplayOrderAsc(anyLong());

        assertThat(result.getId()).isEqualTo(1L);
        assertThat(result.getExamVersion()).isEqualTo(3);
        assertThat(result.getUpdatedAt()).isEqualTo(algebraExam.getUpdatedAt());
        assertThat(result.getQuestionCount()).isEqualTo(4);
        assertThat(result.getQuestions()).hasSize(4);

        for (ExamDownloadBundleResponse.QuestionBundleItem item : result.getQuestions()) {
            assertThat(item.getMaxRawScore()).isEqualByComparingTo(new BigDecimal("6.00"));
            assertThat(item.getExplanation()).isNull();
            assertThat(item.getExplanationHtml()).isNull();
            assertThat(item.getCorrectAnswer()).isNull();
            assertThat(item.getCorrectOptionIds()).isNull();
            assertThat(item.getOptions()).extracting("isCorrect").containsOnly((Boolean) null);
        }

        ExamDownloadBundleResponse.QuestionBundleItem bundledTf = result.getQuestions().get(1);
        assertThat(bundledTf.getOptions()).extracting("optionLabel").containsExactly("a", "b", "c", "d");

        ExamDownloadBundleResponse.QuestionBundleItem bundledMatch = result.getQuestions().get(2);
        assertThat(bundledMatch.getOptions()).extracting("optionText")
                .containsExactly("Ha Noi", "Hue", "Da Nang", "Sai Gon");
        assertThat(bundledMatch.getMatchingChoices()).extracting("key").containsExactly("A", "B");

        ExamDownloadBundleResponse.QuestionBundleItem bundledSa = result.getQuestions().get(3);
        assertThat(bundledSa.getOptions()).extracting("optionText").containsOnly((String) null);

        String json = objectMapper.writeValueAsString(result);
        assertThat(json).doesNotContain("isCorrect", "correctOptionIds", "correctAnswer",
                "explanation", "explanationHtml", "⇄", "->", "12.5", "Because B is correct");
    }

    @Test
    @DisplayName("getDownloadBundle: batches QuestionGroup lookup using findAllById")
    void getDownloadBundle_withQuestionGroups_batchesLookup() {
        Question q1 = question(501L);
        q1.setQuestionGroupId(99L);
        Question q2 = question(502L);
        q2.setQuestionGroupId(99L);

        when(examRepository.findByIdAndStatusAndPricingType(
                1L, ExamStatus.PUBLISHED, ExamPricingType.FREE))
                .thenReturn(Optional.of(algebraExam));
        when(examQuestionRepository.findByExamIdOrderByQuestionOrderAscIdAsc(1L))
                .thenReturn(List.of(
                        ExamQuestion.builder().examId(1L).questionId(501L).questionOrder(1).build(),
                        ExamQuestion.builder().examId(1L).questionId(502L).questionOrder(2).build()
                ));
        when(questionRepository.findAllById(List.of(501L, 502L))).thenReturn(List.of(q1, q2));
        when(questionOptionRepository.findByQuestionIdInOrderByQuestionIdAscDisplayOrderAscIdAsc(List.of(501L, 502L)))
                .thenReturn(List.of(option(9001L, 501L, "A", true, 1), option(9002L, 502L, "B", true, 1)));

        com.vsatcompass.api.entity.QuestionGroup group = com.vsatcompass.api.entity.QuestionGroup.builder()
                .id(99L)
                .code("GRP_01")
                .subjectId(10L)
                .title("Passage 1")
                .passageText("Shared text")
                .build();
        when(questionGroupRepository.findAllById(java.util.Set.of(99L)))
                .thenReturn(List.of(group));

        ExamDownloadBundleResponse result = examService.getDownloadBundle(1L);

        assertThat(result.getQuestions()).hasSize(2);
        assertThat(result.getQuestions().get(0).getQuestionGroup()).isNotNull();
        assertThat(result.getQuestions().get(0).getQuestionGroup().getTitle()).isEqualTo("Passage 1");
        assertThat(result.getQuestions().get(1).getQuestionGroup()).isNotNull();
        assertThat(result.getQuestions().get(1).getQuestionGroup().getTitle()).isEqualTo("Passage 1");
        verify(questionGroupRepository).findAllById(java.util.Set.of(99L));
        verify(questionGroupRepository, never()).findById(anyLong());
    }

    @Test
    @DisplayName("getDownloadBundle: non-free exam is invisible and returns RESOURCE_NOT_FOUND")
    void getDownloadBundle_nonFree_returns404() {
        when(examRepository.findByIdAndStatusAndPricingType(
                100L, ExamStatus.PUBLISHED, ExamPricingType.FREE))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> examService.getDownloadBundle(100L))
                .isInstanceOf(AppException.class)
                .satisfies(ex -> {
                    AppException ae = (AppException) ex;
                    assertThat(ae.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
                    assertThat(ae.getCode()).isEqualTo("RESOURCE_NOT_FOUND");
                });
        verify(examQuestionRepository, never()).findByExamIdOrderByQuestionOrderAscIdAsc(anyLong());
    }

    @Test
    @DisplayName("getDownloadBundle: non-published exam is invisible and returns RESOURCE_NOT_FOUND")
    void getDownloadBundle_nonPublished_returns404() {
        when(examRepository.findByIdAndStatusAndPricingType(
                201L, ExamStatus.PUBLISHED, ExamPricingType.FREE))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> examService.getDownloadBundle(201L))
                .isInstanceOf(AppException.class)
                .satisfies(ex -> {
                    AppException ae = (AppException) ex;
                    assertThat(ae.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
                    assertThat(ae.getCode()).isEqualTo("RESOURCE_NOT_FOUND");
                });
        verify(examQuestionRepository, never()).findByExamIdOrderByQuestionOrderAscIdAsc(anyLong());
    }

    @Test
    @DisplayName("getDownloadBundle: FREE exam with non-zero price is invisible")
    void getDownloadBundle_nonZeroPrice_returns404() {
        Exam pricedFree = exam(301L, "SMOKE_PRICE_001", "Priced Free Exam",
                Difficulty.MEDIUM, ExamStatus.PUBLISHED, ExamPricingType.FREE,
                "priced", OffsetDateTime.parse("2026-05-05T00:00:00Z"));
        pricedFree.setPrice(new BigDecimal("10.00"));
        when(examRepository.findByIdAndStatusAndPricingType(
                301L, ExamStatus.PUBLISHED, ExamPricingType.FREE))
                .thenReturn(Optional.of(pricedFree));

        assertThatThrownBy(() -> examService.getDownloadBundle(301L))
                .isInstanceOf(AppException.class)
                .satisfies(ex -> {
                    AppException ae = (AppException) ex;
                    assertThat(ae.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
                    assertThat(ae.getCode()).isEqualTo("RESOURCE_NOT_FOUND");
                });
        verify(examQuestionRepository, never()).findByExamIdOrderByQuestionOrderAscIdAsc(anyLong());
    }

    @Test
    @DisplayName("getPublicExam: anti-leak lookup filters by PUBLISHED + FREE")
    void getPublicExam_callsFilteredRepositoryNotPlainFindById() {
        when(examRepository.findByIdAndStatusAndPricingType(
                1L, ExamStatus.PUBLISHED, ExamPricingType.FREE))
                .thenReturn(Optional.of(algebraExam));
        when(examQuestionRepository.countByExamId(1L)).thenReturn(12L);

        examService.getPublicExam(1L);

        verify(examRepository).findByIdAndStatusAndPricingType(
                1L, ExamStatus.PUBLISHED, ExamPricingType.FREE);
        verify(examRepository, never()).findById(anyLong());
    }

    @Test
    @DisplayName("ExamSummaryResponse JSON uses camelCase whitelist only")
    void summaryDto_serializedJson_excludesForbiddenFields() throws Exception {
        ExamSummaryResponse dto = ExamSummaryResponse.builder()
                .id(1L)
                .examCode("SMOKE_C1_2A_001")
                .title("Algebra Smoke Exam")
                .subjectId(10L)
                .description("Published free smoke exam")
                .questionCount(12)
                .durationMinutes(90)
                .difficulty(Difficulty.MEDIUM)
                .pricingType(ExamPricingType.FREE)
                .tags("algebra,smoke")
                .build();

        String json = objectMapper.writeValueAsString(dto);

        assertThat(json).contains("\"examCode\"", "\"subjectId\"", "\"questionCount\"",
                "\"durationMinutes\"", "\"pricingType\":\"FREE\"", "\"price\"", "\"hasAccess\"");
        assertThat(json).doesNotContain("\"status\"", "\"publishDate\"",
                "\"createdBy\"", "\"reviewedBy\"", "\"version\"", "\"totalAttempts\"",
                "\"avgScore\"", "\"createdAt\"", "\"updatedAt\"");
        assertThat(java.util.Arrays.stream(ExamSummaryResponse.class.getDeclaredFields())
                .filter(f -> !java.lang.reflect.Modifier.isStatic(f.getModifiers()))
                .map(java.lang.reflect.Field::getName))
                .containsExactlyInAnyOrder("id", "examCode", "title", "subjectId",
                        "description", "questionCount", "durationMinutes", "difficulty",
                        "pricingType", "price", "hasAccess", "tags");
    }

    @Test
    @DisplayName("ExamDetailResponse JSON uses camelCase whitelist, allows publishDate, excludes questions")
    void detailDto_serializedJson_excludesForbiddenFields() throws Exception {
        ExamDetailResponse dto = ExamDetailResponse.builder()
                .id(1L)
                .examCode("SMOKE_C1_2A_001")
                .title("Algebra Smoke Exam")
                .subjectId(10L)
                .description("Published free smoke exam")
                .questionCount(12)
                .durationMinutes(90)
                .difficulty(Difficulty.MEDIUM)
                .pricingType(ExamPricingType.FREE)
                .tags("algebra,smoke")
                .publishDate(OffsetDateTime.parse("2026-05-05T00:00:00Z"))
                .build();

        String json = objectMapper.writeValueAsString(dto);

        assertThat(json).contains("\"examCode\"", "\"subjectId\"", "\"questionCount\"",
                "\"durationMinutes\"", "\"pricingType\":\"FREE\"", "\"price\"", "\"hasAccess\"", "\"publishDate\"");
        assertThat(json).doesNotContain("\"questions\"", "\"status\"",
                "\"createdBy\"", "\"reviewedBy\"", "\"version\"", "\"totalAttempts\"",
                "\"avgScore\"", "\"createdAt\"", "\"updatedAt\"");
        assertThat(java.util.Arrays.stream(ExamDetailResponse.class.getDeclaredFields())
                .filter(f -> !java.lang.reflect.Modifier.isStatic(f.getModifiers()))
                .map(java.lang.reflect.Field::getName))
                .containsExactlyInAnyOrder("id", "examCode", "title", "subjectId",
                        "description", "questionCount", "durationMinutes", "difficulty",
                        "pricingType", "price", "hasAccess", "tags", "publishDate");
    }

    @Test
    @DisplayName("getPublicExam: hidden exam is invisible and returns same 404")
    void getPublicExam_hiddenExam_returns404() {
        when(examRepository.findByIdAndStatusAndPricingType(
                99L, ExamStatus.PUBLISHED, ExamPricingType.FREE))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> examService.getPublicExam(99L))
                .isInstanceOf(AppException.class)
                .satisfies(ex -> {
                    AppException ae = (AppException) ex;
                    assertThat(ae.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
                    assertThat(ae.getCode()).isEqualTo("RESOURCE_NOT_FOUND");
                });

        verify(examRepository, never()).findById(any());
    }

    @Test
    @DisplayName("getPublicExam: paid exam is invisible and returns same 404")
    void getPublicExam_paidExam_returns404() {
        when(examRepository.findByIdAndStatusAndPricingType(
                100L, ExamStatus.PUBLISHED, ExamPricingType.FREE))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> examService.getPublicExam(100L))
                .isInstanceOf(AppException.class)
                .satisfies(ex -> {
                    AppException ae = (AppException) ex;
                    assertThat(ae.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
                    assertThat(ae.getCode()).isEqualTo("RESOURCE_NOT_FOUND");
                });

        verify(examRepository, never()).findById(any());
    }

    @Test
    @DisplayName("listPublishedFreeExams: difficulty enum round-trips through summary DTO")
    void listPublishedFreeExams_difficultyEnumPropagated() {
        Pageable pageable = PageRequest.of(0, 20);
        when(examRepository.findByStatusAndPricingType(
                ExamStatus.PUBLISHED, ExamPricingType.FREE, pageable))
                .thenReturn(new PageImpl<>(List.of(geometryExam), pageable, 1));
        when(examQuestionRepository.countByExamIds(List.of(2L))).thenReturn(List.of(examCount(2L, 20L)));

        Page<ExamSummaryResponse> result = examService.listPublishedFreeExams(pageable);

        assertThat(result.getContent().get(0).getDifficulty()).isEqualTo(Difficulty.HARD);
    }

    @Test
    @DisplayName("getPublicExam: tags string is propagated as-is")
    void getPublicExam_tagsPropagatedAsIs() {
        when(examRepository.findByIdAndStatusAndPricingType(
                1L, ExamStatus.PUBLISHED, ExamPricingType.FREE))
                .thenReturn(Optional.of(algebraExam));
        when(examQuestionRepository.countByExamId(1L)).thenReturn(12L);

        ExamDetailResponse result = examService.getPublicExam(1L);

        assertThat(result.getTags()).isEqualTo("algebra,smoke");
    }

    @Test
    @DisplayName("Pub-01 DRAFT exam not in GET /exams or /exams/{id}")
    void pub01_draftExamNotVisible() {
        assertPublicInvisible(201L, ExamStatus.DRAFT);
    }

    @Test
    @DisplayName("Pub-02 PENDING_REVIEW exam not visible")
    void pub02_pendingReviewExamNotVisible() {
        assertPublicInvisible(202L, ExamStatus.PENDING_REVIEW);
    }

    @Test
    @DisplayName("Pub-03 HIDDEN exam not visible")
    void pub03_hiddenExamNotVisible() {
        assertPublicInvisible(203L, ExamStatus.HIDDEN);
    }

    @Test
    @DisplayName("Pub-04 ARCHIVED exam not visible")
    void pub04_archivedExamNotVisible() {
        assertPublicInvisible(204L, ExamStatus.ARCHIVED);
    }

    @Test
    @DisplayName("Pub-05 PUBLISHED + FREE visible")
    void pub05_publishedFreeVisible() {
        Pageable pageable = PageRequest.of(0, 20);
        when(examRepository.findByStatusAndPricingType(
                ExamStatus.PUBLISHED, ExamPricingType.FREE, pageable))
                .thenReturn(new PageImpl<>(List.of(algebraExam), pageable, 1));
        when(examQuestionRepository.countByExamIds(List.of(1L))).thenReturn(List.of(examCount(1L, 12L)));
        when(examQuestionRepository.countByExamId(1L)).thenReturn(12L);
        when(examRepository.findByIdAndStatusAndPricingType(
                1L, ExamStatus.PUBLISHED, ExamPricingType.FREE))
                .thenReturn(Optional.of(algebraExam));

        Page<ExamSummaryResponse> listResult = examService.listPublishedFreeExams(pageable);
        ExamDetailResponse detailResult = examService.getPublicExam(1L);

        assertThat(listResult.getContent()).hasSize(1);
        assertThat(listResult.getContent().get(0).getId()).isEqualTo(1L);
        assertThat(detailResult.getId()).isEqualTo(1L);
    }

    @Test
    @DisplayName("Pub-06 Public DTO does not contain questions/options/correct answers/explanations/composition internals")
    void pub06_publicDtoDoesNotExposeCompositionInternals() throws Exception {
        ExamDetailResponse detail = ExamDetailResponse.builder()
                .id(1L)
                .examCode("SMOKE_C1_2A_001")
                .title("Algebra Smoke Exam")
                .subjectId(10L)
                .description("Published free smoke exam")
                .questionCount(12)
                .durationMinutes(90)
                .difficulty(Difficulty.MEDIUM)
                .pricingType(ExamPricingType.FREE)
                .tags("algebra,smoke")
                .publishDate(OffsetDateTime.parse("2026-05-05T00:00:00Z"))
                .build();

        String json = objectMapper.writeValueAsString(detail);

        assertThat(json).doesNotContain("questions", "correctOptionId", "explanation",
                "options", "exam_questions", "examQuestions", "questionOrder");
        assertThat(ExamDetailResponse.class.getDeclaredFields())
                .extracting(java.lang.reflect.Field::getName)
                .doesNotContain("questions", "correctOptionId", "explanation",
                        "options", "examQuestions", "questionOrder");
    }

    private void assertPublicInvisible(Long examId, ExamStatus sourceStatus) {
        Pageable pageable = PageRequest.of(0, 20);
        when(examRepository.findByStatusAndPricingType(
                ExamStatus.PUBLISHED, ExamPricingType.FREE, pageable))
                .thenReturn(new PageImpl<>(Collections.emptyList(), pageable, 0));
        when(examRepository.findByIdAndStatusAndPricingType(
                examId, ExamStatus.PUBLISHED, ExamPricingType.FREE))
                .thenReturn(Optional.empty());

        Page<ExamSummaryResponse> listResult = examService.listPublishedFreeExams(pageable);

        assertThat(listResult.getContent()).isEmpty();
        assertThatThrownBy(() -> examService.getPublicExam(examId))
                .isInstanceOf(AppException.class)
                .satisfies(ex -> {
                    AppException ae = (AppException) ex;
                    assertThat(ae.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
                    assertThat(ae.getCode()).isEqualTo("RESOURCE_NOT_FOUND");
                });
        verify(examRepository, never()).findById(any());
        assertThat(sourceStatus).isNotEqualTo(ExamStatus.PUBLISHED);
    }

    @Test
    @DisplayName("SEC-4: getDownloadBundle blocks SCHEDULED_MOCK exam before endAt when allowOffline=false")
    void getDownloadBundle_scheduledMockNotOffline_throwsForbidden() {
        when(examRepository.findByIdAndStatusAndPricingType(
                1L, ExamStatus.PUBLISHED, ExamPricingType.FREE))
                .thenReturn(Optional.of(algebraExam));
        when(examWindowRepository.findByExamIdOrderByCreatedAtDesc(1L)).thenReturn(List.of(
                ExamWindow.builder()
                        .id(90L)
                        .examId(1L)
                        .mode(ExamDeliveryMode.SCHEDULED_MOCK)
                        .allowOffline(false)
                        .endAt(OffsetDateTime.now().plusHours(2))
                        .build()
        ));

        assertThatThrownBy(() -> examService.getDownloadBundle(1L))
                .isInstanceOfSatisfying(AppException.class, ex -> assertThat(ex.getStatus()).isEqualTo(HttpStatus.FORBIDDEN));

        verify(examQuestionRepository, never()).findByExamIdOrderByQuestionOrderAscIdAsc(anyLong());
    }

    @Test
    @DisplayName("SEC-4: getDownloadBundle allows SCHEDULED_MOCK exam when allowOffline=true")
    void getDownloadBundle_scheduledMockAllowOffline_succeeds() {
        when(examRepository.findByIdAndStatusAndPricingType(
                1L, ExamStatus.PUBLISHED, ExamPricingType.FREE))
                .thenReturn(Optional.of(algebraExam));
        when(examWindowRepository.findByExamIdOrderByCreatedAtDesc(1L)).thenReturn(List.of(
                ExamWindow.builder()
                        .id(91L)
                        .examId(1L)
                        .mode(ExamDeliveryMode.SCHEDULED_MOCK)
                        .allowOffline(true)
                        .endAt(OffsetDateTime.now().plusHours(2))
                        .build()
        ));
        when(examQuestionRepository.findByExamIdOrderByQuestionOrderAscIdAsc(1L))
                .thenReturn(Collections.emptyList());

        ExamDownloadBundleResponse result = examService.getDownloadBundle(1L);
        assertThat(result.getId()).isEqualTo(1L);
    }

    @Test
    @DisplayName("MON-1: listPublishedExamsForUser returns FREE and PAID exams with per-user hasAccess")
    void listPublishedExamsForUser_marksAccessCorrectly() {
        EntitlementService entitlementService = org.mockito.Mockito.mock(EntitlementService.class);
        ReflectionTestUtils.setField(examService, "entitlementService", entitlementService);

        Exam paidOwned = exam(3L, "PAID_OWNED", "Paid Owned", Difficulty.HARD,
                ExamStatus.PUBLISHED, ExamPricingType.PAID, "paid", OffsetDateTime.now());
        paidOwned.setPrice(new BigDecimal("50000.00"));
        Exam paidLocked = exam(4L, "PAID_LOCKED", "Paid Locked", Difficulty.HARD,
                ExamStatus.PUBLISHED, ExamPricingType.PAID, "paid", OffsetDateTime.now());
        paidLocked.setPrice(new BigDecimal("60000.00"));

        Pageable pageable = PageRequest.of(0, 20);
        when(entitlementService.getAccessibleExamIds(7L)).thenReturn(java.util.Set.of(3L));
        when(examRepository.findByStatus(ExamStatus.PUBLISHED, pageable))
                .thenReturn(new PageImpl<>(List.of(algebraExam, paidOwned, paidLocked), pageable, 3));
        when(examQuestionRepository.countByExamIds(List.of(1L, 3L, 4L))).thenReturn(List.of(
                examCount(1L, 25L),
                examCount(3L, 25L),
                examCount(4L, 25L)));

        Page<ExamSummaryResponse> result = examService.listPublishedExamsForUser(pageable, 7L);

        assertThat(result.getContent()).hasSize(3);
        assertThat(result.getContent().get(0).getHasAccess()).isTrue();
        assertThat(result.getContent().get(1).getHasAccess()).isTrue();
        assertThat(result.getContent().get(1).getPrice()).isEqualByComparingTo("50000.00");
        assertThat(result.getContent().get(2).getHasAccess()).isFalse();
    }

    @Test
    @DisplayName("MON-1: getDownloadBundleForUser blocks unentitled PAID exam with 403 and allows entitled user")
    void getDownloadBundleForUser_checksEntitlement() {
        EntitlementService entitlementService = org.mockito.Mockito.mock(EntitlementService.class);
        ReflectionTestUtils.setField(examService, "entitlementService", entitlementService);

        Exam paidExam = exam(5L, "PAID_EX", "Paid Exam", Difficulty.MEDIUM,
                ExamStatus.PUBLISHED, ExamPricingType.PAID, "paid", OffsetDateTime.now());
        paidExam.setPrice(new BigDecimal("50000.00"));

        when(examRepository.findByIdAndStatus(5L, ExamStatus.PUBLISHED)).thenReturn(Optional.of(paidExam));
        when(entitlementService.hasExamAccess(7L, paidExam)).thenReturn(false);

        assertThatThrownBy(() -> examService.getDownloadBundleForUser(5L, 7L))
                .isInstanceOfSatisfying(AppException.class, ex -> assertThat(ex.getStatus()).isEqualTo(HttpStatus.FORBIDDEN));

        when(entitlementService.hasExamAccess(8L, paidExam)).thenReturn(true);
        when(examQuestionRepository.findByExamIdOrderByQuestionOrderAscIdAsc(5L)).thenReturn(Collections.emptyList());

        ExamDownloadBundleResponse bundle = examService.getDownloadBundleForUser(5L, 8L);
        assertThat(bundle.getId()).isEqualTo(5L);
        assertThat(bundle.getPricingType()).isEqualTo(ExamPricingType.PAID);
    }

    @Test
    @DisplayName("P1-5: getDownloadBundleForUser delegates to selfProxy.getCachedDownloadBundleBase after entitlement & window checks")
    void getDownloadBundleForUser_usesSelfProxyCacheAfterAuth() {
        EntitlementService entitlementService = org.mockito.Mockito.mock(EntitlementService.class);
        ExamService proxy = org.mockito.Mockito.mock(ExamService.class);
        ReflectionTestUtils.setField(examService, "entitlementService", entitlementService);
        ReflectionTestUtils.setField(examService, "selfProxy", proxy);

        Exam paidExam = exam(6L, "PAID_CACHED", "Cached Exam", Difficulty.MEDIUM,
                ExamStatus.PUBLISHED, ExamPricingType.PAID, "paid", OffsetDateTime.now());
        paidExam.setPrice(new BigDecimal("50000.00"));
        ExamDownloadBundleResponse cached = ExamDownloadBundleResponse.builder()
                .id(6L).examCode("PAID_CACHED").questions(Collections.emptyList()).build();

        when(examRepository.findByIdAndStatus(6L, ExamStatus.PUBLISHED)).thenReturn(Optional.of(paidExam));
        when(entitlementService.hasExamAccess(8L, paidExam)).thenReturn(true);
        when(examWindowRepository.findByExamIdOrderByCreatedAtDesc(6L)).thenReturn(Collections.emptyList());
        when(proxy.getCachedDownloadBundleBase(6L)).thenReturn(cached);

        ExamDownloadBundleResponse actual = examService.getDownloadBundleForUser(6L, 8L);
        assertThat(actual).isSameAs(cached);
        verify(proxy).getCachedDownloadBundleBase(6L);
        verify(examQuestionRepository, never()).findByExamIdOrderByQuestionOrderAscIdAsc(anyLong());
    }

    private Exam exam(
            Long id,
            String examCode,
            String title,
            Difficulty difficulty,
            ExamStatus status,
            ExamPricingType pricingType,
            String tags,
            OffsetDateTime publishDate) {
        OffsetDateTime now = OffsetDateTime.parse("2026-05-05T00:00:00Z");
        return Exam.builder()
                .id(id)
                .examCode(examCode)
                .title(title)
                .subjectId(10L)
                .description("Published free smoke exam")
                .questionCount(999)
                .durationMinutes(90)
                .difficulty(difficulty)
                .pricingType(pricingType)
                .price(BigDecimal.ZERO)
                .status(status)
                .tags(tags)
                .publishDate(publishDate)
                .createdBy(901L)
                .reviewedBy(902L)
                .version(3)
                .totalAttempts(123)
                .avgScore(new BigDecimal("81.25"))
                .createdAt(now.minusDays(1))
                .updatedAt(now)
                .build();
    }

    private Question question(Long id) {
        OffsetDateTime now = OffsetDateTime.parse("2026-05-05T00:00:00Z");
        return Question.builder()
                .id(id)
                .questionCode("Q" + id)
                .subjectId(10L)
                .topicId(20L)
                .subtopicId(30L)
                .difficulty(Difficulty.MEDIUM)
                .questionType(QuestionType.SINGLE_CHOICE)
                .questionText("Question text")
                .explanation("Because B is correct")
                .status(QuestionStatus.PUBLISHED)
                .version(1)
                .createdBy(901L)
                .publishedAt(now)
                .createdAt(now.minusDays(1))
                .updatedAt(now)
                .build();
    }

    private com.vsatcompass.api.repository.ExamQuestionRepository.ExamQuestionCount examCount(Long examId, long count) {
        return new com.vsatcompass.api.repository.ExamQuestionRepository.ExamQuestionCount() {
            @Override public Long getExamId() { return examId; }
            @Override public Long getCount() { return count; }
        };
    }

    private QuestionOption option(Long id, Long questionId, String label, boolean correct, int order) {
        return QuestionOption.builder()
                .id(id)
                .questionId(questionId)
                .optionLabel(label)
                .optionText("Option " + label)
                .isCorrect(correct)
                .displayOrder(order)
                .build();
    }
}
