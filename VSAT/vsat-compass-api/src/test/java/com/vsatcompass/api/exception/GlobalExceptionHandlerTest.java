package com.vsatcompass.api.exception;

import com.vsatcompass.api.dto.common.ApiResponse;
import com.vsatcompass.api.entity.Exam;
import com.vsatcompass.api.entity.Question;
import com.vsatcompass.api.repository.ExamRepository;
import com.vsatcompass.api.repository.ExamVariantQuestionRepository;
import com.vsatcompass.api.repository.QuestionMatchingChoiceRepository;
import com.vsatcompass.api.repository.QuestionMatchingItemRepository;
import com.vsatcompass.api.repository.QuestionOptionRepository;
import com.vsatcompass.api.repository.QuestionRepository;
import com.vsatcompass.api.repository.QuestionTrueFalseItemRepository;
import com.vsatcompass.api.repository.SessionAnswerRepository;
import com.vsatcompass.api.repository.UserRepository;
import jakarta.persistence.Column;
import jakarta.persistence.Version;
import org.hibernate.query.hql.internal.HqlParseTreeBuilder;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.util.TypeInformation;
import org.springframework.data.mapping.PropertyReferenceException;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.net.URL;
import java.util.Collection;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("GlobalExceptionHandler - Optimistic Locking & TD-2/TD-4 Integrity Tests")
class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    @DisplayName("handleOptimisticLocking with ObjectOptimisticLockingFailureException returns 409 and CONCURRENT_MODIFICATION")
    void handleOptimisticLocking_withObjectOptimisticLockingFailureException_returnsConflict() {
        ObjectOptimisticLockingFailureException ex =
                new ObjectOptimisticLockingFailureException(Exam.class, 100L);

        ResponseEntity<ApiResponse<Void>> response = handler.handleOptimisticLocking(ex);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().isSuccess()).isFalse();
        assertThat(response.getBody().getError()).isNotNull();
        assertThat(response.getBody().getError().getCode()).isEqualTo("CONCURRENT_MODIFICATION");
        assertThat(response.getBody().getError().getMessage())
                .isEqualTo("Dữ liệu vừa được cập nhật bởi một phiên làm việc khác. Vui lòng tải lại trang.");
    }

    @Test
    @DisplayName("handleOptimisticLocking with OptimisticLockingFailureException returns 409 and CONCURRENT_MODIFICATION")
    void handleOptimisticLocking_withOptimisticLockingFailureException_returnsConflict() {
        OptimisticLockingFailureException ex =
                new OptimisticLockingFailureException("Concurrent modification detected");

        ResponseEntity<ApiResponse<Void>> response = handler.handleOptimisticLocking(ex);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getError()).isNotNull();
        assertThat(response.getBody().getError().getCode()).isEqualTo("CONCURRENT_MODIFICATION");
    }

    @Test
    @DisplayName("Exam and Question entities have @Version annotation on lockVersion field")
    void examAndQuestion_haveVersionAnnotationOnLockVersion() throws NoSuchFieldException {
        // Exam verification
        Field examLockVersion = Exam.class.getDeclaredField("lockVersion");
        assertThat(examLockVersion.isAnnotationPresent(Version.class))
                .as("Exam.lockVersion must be annotated with @Version")
                .isTrue();
        Column examColumn = examLockVersion.getAnnotation(Column.class);
        assertThat(examColumn).isNotNull();
        assertThat(examColumn.name()).isEqualTo("lock_version");
        assertThat(examColumn.nullable()).isFalse();

        Field examBusinessVersion = Exam.class.getDeclaredField("version");
        assertThat(examBusinessVersion.isAnnotationPresent(Version.class))
                .as("Exam.version is a business field and must NOT have @Version")
                .isFalse();

        // Question verification
        Field questionLockVersion = Question.class.getDeclaredField("lockVersion");
        assertThat(questionLockVersion.isAnnotationPresent(Version.class))
                .as("Question.lockVersion must be annotated with @Version")
                .isTrue();
        Column questionColumn = questionLockVersion.getAnnotation(Column.class);
        assertThat(questionColumn).isNotNull();
        assertThat(questionColumn.name()).isEqualTo("lock_version");
        assertThat(questionColumn.nullable()).isFalse();

        Field questionBusinessVersion = Question.class.getDeclaredField("version");
        assertThat(questionBusinessVersion.isAnnotationPresent(Version.class))
                .as("Question.version is a business field and must NOT have @Version")
                .isFalse();
    }

    @Test
    @DisplayName("handleMaxUploadSizeExceeded returns 413 and MEDIA_FILE_TOO_LARGE")
    void handleMaxUploadSizeExceeded_returnsPayloadTooLarge() {
        MaxUploadSizeExceededException ex = new MaxUploadSizeExceededException(10L * 1024 * 1024);

        ResponseEntity<ApiResponse<Void>> response = handler.handleMaxUploadSizeExceeded(ex);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.PAYLOAD_TOO_LARGE);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().isSuccess()).isFalse();
        assertThat(response.getBody().getError()).isNotNull();
        assertThat(response.getBody().getError().getCode()).isEqualTo("MEDIA_FILE_TOO_LARGE");
    }

    @Test
    @DisplayName("P2-6: handleInvalidSortField returns 400 and INVALID_SORT_FIELD")
    void handleInvalidSortField_returnsBadRequest() {
        PropertyReferenceException ex = new PropertyReferenceException(
                "nonExistentField",
                TypeInformation.of(Exam.class),
                List.of()
        );

        ResponseEntity<ApiResponse<Void>> response = handler.handleInvalidSortField(ex);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getError().getCode()).isEqualTo("INVALID_SORT_FIELD");
        assertThat(response.getBody().getError().getMessage()).contains("nonExistentField");
    }

    @Test
    @DisplayName("P2-6: handleNoResourceFound returns 404 and RESOURCE_NOT_FOUND")
    void handleNoResourceFound_returnsNotFound() {
        NoResourceFoundException ex = new NoResourceFoundException(HttpMethod.GET, "/api/v1/does-not-exist");

        ResponseEntity<ApiResponse<Void>> response = handler.handleNoResourceFound(ex);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getError().getCode()).isEqualTo("RESOURCE_NOT_FOUND");
    }

    @Test
    @DisplayName("All 26 Flyway migration files (V0..V25) exist in classpath db/migration/")
    void flywayMigrationFiles_allV0ThroughV25ExistOnClasspath() {
        List<String> expectedFiles = List.of(
                "V0__base_schema.sql",
                "V1__create_tickets.sql",
                "V2__add_leaderboard_opt_in.sql",
                "V3__add_vsat_domain_types.sql",
                "V4__extend_questions_for_vsat.sql",
                "V5__create_vsat_question_tables.sql",
                "V6__create_vsat_scoring_and_sections.sql",
                "V7__create_exam_blueprints_and_variants.sql",
                "V8__backfill_legacy_data.sql",
                "V9__add_vsat_constraints.sql",
                "V10__seed_vsat_blueprints.sql",
                "V11__add_exam_window_title.sql",
                "V12__add_lock_version.sql",
                "V13__create_admission_benchmarks.sql",
                "V14__add_question_group_audio.sql",
                "V15__add_proctoring_columns.sql",
                "V16__add_session_audio_play_counts.sql",
                "V17__add_blueprint_cells_json.sql",
                "V18__seed_all_vsat_subjects_and_blueprint_links.sql",
                "V19__release_policy_and_session_variant.sql",
                "V20__harden_exam_sessions.sql",
                "V21__commerce_entitlements_and_vietqr_prep.sql",
                "V22__commercial_auth_lifecycle.sql",
                "V23__media_object_storage_and_protected_audio.sql",
                "V24__audit_logs_and_commerce_hardening.sql",
                "V25__payment_webhook_events.sql"
        );

        ClassLoader classLoader = getClass().getClassLoader();
        for (String fileName : expectedFiles) {
            URL resource = classLoader.getResource("db/migration/" + fileName);
            assertThat(resource)
                    .as("Flyway migration file db/migration/" + fileName + " must exist on classpath")
                    .isNotNull();
        }
    }

    @Test
    @DisplayName("P1-1: IDENTITY-entity bulk deletes use @Modifying(flushAutomatically=true, clearAutomatically=false) + explicit JPQL DELETE")
    void identityChildBulkDeletes_useFlushAutomaticallyWithoutClearAutomatically() throws NoSuchMethodException {
        List<Method> bulkDeleteMethods = List.of(
                SessionAnswerRepository.class.getMethod("deleteBySessionId", Long.class),
                QuestionMatchingItemRepository.class.getMethod("deleteByQuestionId", Long.class),
                QuestionOptionRepository.class.getMethod("deleteByQuestionId", Long.class),
                QuestionMatchingChoiceRepository.class.getMethod("deleteByQuestionId", Long.class),
                QuestionTrueFalseItemRepository.class.getMethod("deleteByQuestionId", Long.class)
        );

        for (Method m : bulkDeleteMethods) {
            Modifying modifying = m.getAnnotation(Modifying.class);
            Query query = m.getAnnotation(Query.class);
            assertThat(modifying)
                    .as(m.getDeclaringClass().getSimpleName() + "." + m.getName() + " must be annotated with @Modifying")
                    .isNotNull();
            assertThat(modifying.flushAutomatically())
                    .as(m.getDeclaringClass().getSimpleName() + "." + m.getName() + " must flush before bulk delete")
                    .isTrue();
            assertThat(modifying.clearAutomatically())
                    .as(m.getDeclaringClass().getSimpleName() + "." + m.getName() + " must NOT clear persistence context (keeps parent managed)")
                    .isFalse();
            assertThat(query)
                    .as(m.getDeclaringClass().getSimpleName() + "." + m.getName() + " must declare explicit bulk JPQL @Query")
                    .isNotNull();
            assertThat(query.value()).startsWith("DELETE FROM ");
            assertValidHql(query.value());
        }
    }

    @Test
    @DisplayName("P2-1 & P2-6: Practice lock SQL handles null end_at in Branch 1 and new JPQL queries parse cleanly")
    void repositoryQueries_integrityAndHqlParseCheck() throws NoSuchMethodException {
        Method practiceMethod = QuestionRepository.class.getMethod(
                "findAccessiblePracticeQuestionsForUser",
                Long.class, Long.class, Long.class, String.class, Collection.class, int.class
        );
        Query practiceQuery = practiceMethod.getAnnotation(Query.class);
        assertThat(practiceQuery).isNotNull();
        assertThat(practiceQuery.value())
                .doesNotContain("ew.result_policy = 'AFTER_WINDOW_FULL' AND ew.end_at IS NOT NULL")
                .contains("ew.result_policy = 'AFTER_WINDOW_FULL' AND (ew.end_at IS NULL OR NOW() < ew.end_at)");

        List<Method> jpqlMethods = List.of(
                ExamVariantQuestionRepository.class.getMethod("countByVariantIds", Collection.class),
                ExamRepository.class.getMethod("findIdsByKeyword", String.class),
                UserRepository.class.getMethod("findIdsByKeyword", String.class)
        );
        for (Method m : jpqlMethods) {
            Query query = m.getAnnotation(Query.class);
            assertThat(query).isNotNull();
            assertValidHql(query.value());
        }
    }

    private static void assertValidHql(String hql) {
        var lexer = HqlParseTreeBuilder.INSTANCE.buildHqlLexer(hql);
        var parser = HqlParseTreeBuilder.INSTANCE.buildHqlParser(hql, lexer);
        parser.statement();
        assertThat(parser.getNumberOfSyntaxErrors())
                .as("HQL must have zero syntax errors: " + hql)
                .isZero();
    }
}
