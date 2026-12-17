package com.example.v_sat_compass.ui.collaborator;

import static org.junit.Assert.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import android.content.Context;

import com.example.v_sat_compass.R;
import com.example.v_sat_compass.data.model.enums.Difficulty;
import com.example.v_sat_compass.data.model.enums.QuestionType;
import com.example.v_sat_compass.data.model.question.CreateQuestionRequest;
import com.example.v_sat_compass.data.model.question.QuestionOptionInput;
import com.example.v_sat_compass.data.validation.QuestionFormValidator;
import com.example.v_sat_compass.data.validation.QuestionFormValidator.ValidationResult;
import com.google.android.material.textfield.TextInputLayout;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class QuestionFormErrorMapperTest {

    private static final int FALLBACK_RES = R.string.ccq_error_generic;

    @Test
    public void resolveRequired_mapsOnlyRequiredErrorCode() {
        assertEquals(R.string.ccq_validation_subject_required,
                QuestionFormErrorMapper.resolveRequired(
                        QuestionFormValidator.ERROR_REQUIRED,
                        R.string.ccq_validation_subject_required));
        assertEquals(0, QuestionFormErrorMapper.resolveRequired(
                QuestionFormValidator.ERROR_TOO_LONG,
                R.string.ccq_validation_subject_required));
        assertEquals(0, QuestionFormErrorMapper.resolveRequired(
                null, R.string.ccq_validation_subject_required));
    }

    @Test
    public void resolveQuestionTextError_mapsRequiredTooLongAndUnknown() {
        assertEquals(R.string.ccq_validation_question_text_required,
                QuestionFormErrorMapper.resolveQuestionTextError(QuestionFormValidator.ERROR_REQUIRED));
        assertEquals(R.string.ccq_validation_question_text_too_long,
                QuestionFormErrorMapper.resolveQuestionTextError(QuestionFormValidator.ERROR_TOO_LONG));
        assertEquals(0, QuestionFormErrorMapper.resolveQuestionTextError("unknown_code"));
        assertEquals(0, QuestionFormErrorMapper.resolveQuestionTextError(null));
    }

    @Test
    public void resolveOptionTextError_mapsRequiredTooLongAndUnknown() {
        assertEquals(R.string.ccq_validation_option_text_required,
                QuestionFormErrorMapper.resolveOptionTextError(QuestionFormValidator.ERROR_REQUIRED));
        assertEquals(R.string.ccq_validation_option_text_too_long,
                QuestionFormErrorMapper.resolveOptionTextError(QuestionFormValidator.ERROR_TOO_LONG));
        assertEquals(0, QuestionFormErrorMapper.resolveOptionTextError("other"));
        assertEquals(0, QuestionFormErrorMapper.resolveOptionTextError(null));
    }

    @Test
    public void resolveTooLongError_mapsOnlyTooLongCode() {
        assertEquals(FALLBACK_RES,
                QuestionFormErrorMapper.resolveTooLongError(
                        QuestionFormValidator.ERROR_TOO_LONG, FALLBACK_RES));
        assertEquals(0, QuestionFormErrorMapper.resolveTooLongError(
                QuestionFormValidator.ERROR_REQUIRED, FALLBACK_RES));
        assertEquals(0, QuestionFormErrorMapper.resolveTooLongError(null, FALLBACK_RES));
    }

    @Test
    public void resolveOptionsError_mapsMinMaxAndFallback() {
        assertEquals(R.string.ccq_validation_options_min,
                QuestionFormErrorMapper.resolveOptionsError(
                        QuestionFormValidator.ERROR_OPTIONS_MIN, FALLBACK_RES));
        assertEquals(R.string.ccq_validation_options_max,
                QuestionFormErrorMapper.resolveOptionsError(
                        QuestionFormValidator.ERROR_OPTIONS_MAX, FALLBACK_RES));
        assertEquals(FALLBACK_RES,
                QuestionFormErrorMapper.resolveOptionsError("unexpected", FALLBACK_RES));
        assertEquals(FALLBACK_RES,
                QuestionFormErrorMapper.resolveOptionsError(null, FALLBACK_RES));
    }

    @Test
    public void resolveFormError_mapsAllFormErrorCodesAndFallback() {
        assertEquals(R.string.ccq_validation_single_choice_correct,
                QuestionFormErrorMapper.resolveFormError(
                        QuestionFormValidator.ERROR_SINGLE_CHOICE_CORRECT, FALLBACK_RES));
        assertEquals(R.string.ccq_validation_multi_choice_correct,
                QuestionFormErrorMapper.resolveFormError(
                        QuestionFormValidator.ERROR_MULTI_CHOICE_CORRECT, FALLBACK_RES));
        assertEquals(R.string.ccq_validation_true_false_correct,
                QuestionFormErrorMapper.resolveFormError(
                        QuestionFormValidator.ERROR_TRUE_FALSE_SIZE, FALLBACK_RES));
        assertEquals(R.string.ccq_validation_true_false_correct,
                QuestionFormErrorMapper.resolveFormError(
                        QuestionFormValidator.ERROR_TRUE_FALSE_CORRECT, FALLBACK_RES));
        assertEquals(FALLBACK_RES,
                QuestionFormErrorMapper.resolveFormError("unknown_form_error", FALLBACK_RES));
        assertEquals(FALLBACK_RES,
                QuestionFormErrorMapper.resolveFormError(null, FALLBACK_RES));
    }

    @Test
    public void resolveToastError_returnsZeroForNullOrValidResult() {
        assertEquals(0, QuestionFormErrorMapper.resolveToastError(null, FALLBACK_RES));

        QuestionFormValidator validator = new QuestionFormValidator();
        CreateQuestionRequest validReq = buildValidSingleChoiceRequest();
        ValidationResult validResult = validator.validateCreate(validReq);
        assertEquals(0, QuestionFormErrorMapper.resolveToastError(validResult, FALLBACK_RES));
    }

    @Test
    public void resolveToastError_prioritizesFormErrorOverOptionsFieldError() {
        QuestionFormValidator validator = new QuestionFormValidator();
        CreateQuestionRequest req = buildValidSingleChoiceRequest();
        // 1 incorrect option triggers BOTH FIELD_OPTIONS=options_min AND formError=single_choice_correct
        req.setOptions(Collections.singletonList(
                new QuestionOptionInput("A", "Only one", null, null, false, 1)));

        ValidationResult result = validator.validateCreate(req);
        assertEquals(R.string.ccq_validation_single_choice_correct,
                QuestionFormErrorMapper.resolveToastError(result, FALLBACK_RES));
    }

    @Test
    public void resolveToastError_mapsOptionsMinAndOptionsMaxWhenNoFormError() {
        QuestionFormValidator validator = new QuestionFormValidator();

        CreateQuestionRequest minReq = buildValidSingleChoiceRequest();
        minReq.setQuestionType(QuestionType.MATCHING);
        minReq.setOptions(Collections.singletonList(
                new QuestionOptionInput("1", "Item 1", null, null, false, 1)));
        assertEquals(R.string.ccq_validation_options_min,
                QuestionFormErrorMapper.resolveToastError(
                        validator.validateCreate(minReq), FALLBACK_RES));

        CreateQuestionRequest maxReq = buildValidSingleChoiceRequest();
        maxReq.setQuestionType(QuestionType.MATCHING);
        List<QuestionOptionInput> eleven = new ArrayList<>();
        for (int i = 0; i < 11; i++) {
            eleven.add(new QuestionOptionInput("L" + i, "Opt " + i, null, null, false, i));
        }
        maxReq.setOptions(eleven);
        assertEquals(R.string.ccq_validation_options_max,
                QuestionFormErrorMapper.resolveToastError(
                        validator.validateCreate(maxReq), FALLBACK_RES));
    }

    @Test
    public void applyErrors_setsTaxonomyAndFieldErrorsWhenIncludeTaxonomyTrue() {
        Context context = mock(Context.class);
        when(context.getString(anyInt())).thenAnswer(inv -> "res:" + inv.getArgument(0));
        QuestionFormErrorMapper.FieldLayouts layouts = mockFieldLayouts();
        QuestionOptionEditorController optionController = mock(QuestionOptionEditorController.class);

        CreateQuestionRequest req = new CreateQuestionRequest();
        // Null taxonomy + blank questionText + overlong optional fields + valid options (so no toast)
        req.setQuestionText("   ");
        req.setSource(repeat('s', 201));
        req.setTags(repeat('t', 501));
        req.setImageUrl(repeat('u', 501));
        req.setExplanation(repeat('e', 5001));
        req.setOptions(Arrays.asList(
                new QuestionOptionInput("A", "Opt A", null, null, true, 1),
                new QuestionOptionInput("B", "Opt B", null, null, false, 2)
        ));

        ValidationResult result = new QuestionFormValidator().validateCreate(req);
        QuestionFormErrorMapper.applyErrors(
                context, layouts, optionController, result, FALLBACK_RES, true);

        verify(layouts.layoutSubject).setError("res:" + R.string.ccq_validation_subject_required);
        verify(layouts.layoutTopic).setError("res:" + R.string.ccq_validation_topic_required);
        verify(layouts.layoutDifficulty).setError("res:" + R.string.ccq_validation_difficulty_required);
        verify(layouts.layoutQuestionType).setError("res:" + R.string.ccq_validation_type_required);
        verify(layouts.layoutQuestionText).setError("res:" + R.string.ccq_validation_question_text_required);
        verify(layouts.layoutExplanation).setError("res:" + FALLBACK_RES);
        verify(layouts.layoutSource).setError("res:" + FALLBACK_RES);
        verify(layouts.layoutTags).setError("res:" + FALLBACK_RES);
        verify(layouts.layoutImageUrl).setError("res:" + FALLBACK_RES);
        verify(optionController).applyOptionErrors(context, result.getFieldErrors());
    }

    @Test
    public void applyErrors_skipsTaxonomyLayoutsWhenIncludeTaxonomyFalse() {
        Context context = mock(Context.class);
        when(context.getString(anyInt())).thenAnswer(inv -> "res:" + inv.getArgument(0));
        QuestionFormErrorMapper.FieldLayouts layouts = mockFieldLayouts();
        QuestionOptionEditorController optionController = mock(QuestionOptionEditorController.class);

        CreateQuestionRequest req = new CreateQuestionRequest();
        req.setQuestionText(repeat('q', 5001));
        req.setOptions(Arrays.asList(
                new QuestionOptionInput("A", "Opt A", null, null, true, 1),
                new QuestionOptionInput("B", "Opt B", null, null, false, 2)
        ));

        ValidationResult result = new QuestionFormValidator().validateCreate(req);
        QuestionFormErrorMapper.applyErrors(
                context, layouts, optionController, result, FALLBACK_RES, false);

        verify(layouts.layoutSubject, never()).setError(any());
        verify(layouts.layoutTopic, never()).setError(any());
        verify(layouts.layoutDifficulty, never()).setError(any());
        verify(layouts.layoutQuestionType, never()).setError(any());
        verify(layouts.layoutQuestionText).setError("res:" + R.string.ccq_validation_question_text_too_long);
        verify(layouts.layoutExplanation).setError(null);
        verify(optionController).applyOptionErrors(context, result.getFieldErrors());
    }

    @Test
    public void clearErrors_clearsAllLayoutsAndOptionController() {
        QuestionFormErrorMapper.FieldLayouts layouts = mockFieldLayouts();
        QuestionOptionEditorController optionController = mock(QuestionOptionEditorController.class);

        QuestionFormErrorMapper.clearErrors(layouts, optionController);

        verify(layouts.layoutSubject).setError(null);
        verify(layouts.layoutTopic).setError(null);
        verify(layouts.layoutDifficulty).setError(null);
        verify(layouts.layoutQuestionType).setError(null);
        verify(layouts.layoutQuestionText).setError(null);
        verify(layouts.layoutExplanation).setError(null);
        verify(layouts.layoutSource).setError(null);
        verify(layouts.layoutTags).setError(null);
        verify(layouts.layoutImageUrl).setError(null);
        verify(optionController).clearErrors();
    }

    private static QuestionFormErrorMapper.FieldLayouts mockFieldLayouts() {
        return new QuestionFormErrorMapper.FieldLayouts(
                mock(TextInputLayout.class),
                mock(TextInputLayout.class),
                mock(TextInputLayout.class),
                mock(TextInputLayout.class),
                mock(TextInputLayout.class),
                mock(TextInputLayout.class),
                mock(TextInputLayout.class),
                mock(TextInputLayout.class),
                mock(TextInputLayout.class)
        );
    }

    private static CreateQuestionRequest buildValidSingleChoiceRequest() {
        CreateQuestionRequest req = new CreateQuestionRequest();
        req.setSubjectId(1L);
        req.setTopicId(2L);
        req.setDifficulty(Difficulty.MEDIUM);
        req.setQuestionType(QuestionType.SINGLE_CHOICE);
        req.setQuestionText("2 + 2 = ?");
        req.setOptions(Arrays.asList(
                new QuestionOptionInput("A", "3", null, null, false, 1),
                new QuestionOptionInput("B", "4", null, null, true, 2)
        ));
        return req;
    }

    private static String repeat(char ch, int count) {
        char[] arr = new char[count];
        Arrays.fill(arr, ch);
        return new String(arr);
    }
}
