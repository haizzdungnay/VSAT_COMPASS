package com.example.v_sat_compass.ui.collaborator;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.v_sat_compass.R;
import com.example.v_sat_compass.data.model.enums.QuestionType;
import com.example.v_sat_compass.data.model.question.QuestionOptionInput;
import com.example.v_sat_compass.data.model.question.QuestionOptionResponse;
import com.example.v_sat_compass.data.validation.QuestionFormValidator;
import com.example.v_sat_compass.databinding.ItemQuestionOptionRowBinding;
import com.example.v_sat_compass.util.UiUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Manages dynamic answer option rows (add, remove, correct-answer toggle, labeling,
 * validation error display, and payload collection) for collaborator question forms.
 */
public final class QuestionOptionEditorController {

    public static final int INITIAL_OPTION_COUNT = 4;
    public static final int MIN_OPTIONS = 2;
    public static final int MAX_OPTIONS = 10;

    private final LayoutInflater inflater;
    private final ViewGroup containerOptions;
    private final View btnAddOption;
    private final List<ItemQuestionOptionRowBinding> optionRows = new ArrayList<>();
    private QuestionType questionType;

    public QuestionOptionEditorController(
            @NonNull LayoutInflater inflater,
            @NonNull ViewGroup containerOptions,
            @NonNull View btnAddOption,
            @Nullable QuestionType initialType
    ) {
        this.inflater = inflater;
        this.containerOptions = containerOptions;
        this.btnAddOption = btnAddOption;
        this.questionType = initialType != null ? initialType : QuestionType.SINGLE_CHOICE;
    }

    public void onQuestionTypeChanged(@Nullable QuestionType nextType) {
        QuestionType resolved = nextType != null ? nextType : QuestionType.SINGLE_CHOICE;
        if (this.questionType != resolved) {
            this.questionType = resolved;
            renderDefaultOptions();
        }
    }

    public void renderDefaultOptions() {
        containerOptions.removeAllViews();
        optionRows.clear();
        Context context = containerOptions.getContext();
        if (questionType == QuestionType.TRUE_FALSE) {
            addOptionRow(context.getString(R.string.ccq_true_label), true, true);
            addOptionRow(context.getString(R.string.ccq_false_label), false, true);
            setCorrectIndex(0);
        } else {
            for (int i = 0; i < INITIAL_OPTION_COUNT; i++) {
                addOptionRow(null, i == 0 && questionType == QuestionType.SINGLE_CHOICE, false);
            }
        }
        updateOptionControls();
    }

    public void renderFromResponses(
            @Nullable List<QuestionOptionResponse> options,
            @Nullable QuestionType type
    ) {
        this.questionType = type != null ? type : QuestionType.SINGLE_CHOICE;
        containerOptions.removeAllViews();
        optionRows.clear();
        if (options == null || options.isEmpty()) {
            renderDefaultOptions();
            return;
        }
        boolean trueFalse = questionType == QuestionType.TRUE_FALSE;
        for (QuestionOptionResponse option : options) {
            addOptionRow(
                    option.getOptionText(),
                    Boolean.TRUE.equals(option.getIsCorrect()),
                    trueFalse
            );
        }
        if ((questionType == QuestionType.SINGLE_CHOICE || questionType == QuestionType.TRUE_FALSE)
                && selectedCorrectCount() == 0
                && !optionRows.isEmpty()) {
            setCorrectIndex(0);
        }
        updateOptionControls();
    }

    public void addBlankOptionRow() {
        addOptionRow(null, false, false);
    }

    public void addOptionRow(@Nullable String presetText, boolean correct, boolean fixedText) {
        if (questionType != QuestionType.TRUE_FALSE && optionRows.size() >= MAX_OPTIONS) {
            return;
        }

        ItemQuestionOptionRowBinding rowBinding = ItemQuestionOptionRowBinding.inflate(
                inflater,
                containerOptions,
                false
        );
        if (presetText != null) {
            rowBinding.inputOptionText.setText(presetText);
        }
        rowBinding.inputOptionText.setEnabled(!fixedText);
        rowBinding.radioCorrect.setChecked(correct && questionType != QuestionType.MULTIPLE_CHOICE);
        rowBinding.checkboxCorrect.setChecked(correct && questionType == QuestionType.MULTIPLE_CHOICE);
        rowBinding.radioCorrect.setOnClickListener(v -> setCorrectIndex(optionRows.indexOf(rowBinding)));
        rowBinding.btnRemoveOption.setOnClickListener(v -> removeOptionRow(rowBinding));

        optionRows.add(rowBinding);
        containerOptions.addView(rowBinding.getRoot());
        updateOptionControls();
    }

    @NonNull
    public List<QuestionOptionInput> collectOptions() {
        List<QuestionOptionInput> options = new ArrayList<>();
        boolean trueFalse = questionType == QuestionType.TRUE_FALSE;
        for (int i = 0; i < optionRows.size(); i++) {
            ItemQuestionOptionRowBinding row = optionRows.get(i);
            boolean correct = questionType == QuestionType.MULTIPLE_CHOICE
                    ? row.checkboxCorrect.isChecked()
                    : row.radioCorrect.isChecked();
            options.add(new QuestionOptionInput(
                    optionLabel(i, trueFalse),
                    UiUtils.safeText(row.inputOptionText),
                    null,
                    null,
                    correct,
                    i + 1
            ));
        }
        return options;
    }

    public void applyOptionErrors(@NonNull Context context, @Nullable Map<String, String> errors) {
        if (errors == null) {
            return;
        }
        for (int i = 0; i < optionRows.size(); i++) {
            int resId = QuestionFormErrorMapper.resolveOptionTextError(
                    errors.get(QuestionFormValidator.optionTextKey(i))
            );
            optionRows.get(i).layoutOptionText.setError(resId != 0 ? context.getString(resId) : null);
        }
    }

    public void clearErrors() {
        for (ItemQuestionOptionRowBinding row : optionRows) {
            row.layoutOptionText.setError(null);
        }
    }

    @NonNull
    public static String optionLabel(int index, boolean trueFalse) {
        if (trueFalse) {
            return index == 0 ? "\u0110" : "S";
        }
        return String.valueOf((char) ('A' + index));
    }

    private void removeOptionRow(@NonNull ItemQuestionOptionRowBinding row) {
        if (questionType == QuestionType.TRUE_FALSE || optionRows.size() <= MIN_OPTIONS) {
            return;
        }
        containerOptions.removeView(row.getRoot());
        optionRows.remove(row);
        if (questionType == QuestionType.SINGLE_CHOICE
                && selectedCorrectCount() == 0
                && !optionRows.isEmpty()) {
            optionRows.get(0).radioCorrect.setChecked(true);
        }
        updateOptionControls();
    }

    private void setCorrectIndex(int index) {
        if (index < 0 || index >= optionRows.size()) {
            return;
        }
        for (int i = 0; i < optionRows.size(); i++) {
            optionRows.get(i).radioCorrect.setChecked(i == index);
        }
    }

    private void updateOptionControls() {
        boolean trueFalse = questionType == QuestionType.TRUE_FALSE;
        boolean multipleChoice = questionType == QuestionType.MULTIPLE_CHOICE;
        for (int i = 0; i < optionRows.size(); i++) {
            ItemQuestionOptionRowBinding row = optionRows.get(i);
            row.textOptionLabel.setText(optionLabel(i, trueFalse));
            row.radioCorrect.setVisibility(multipleChoice ? View.GONE : View.VISIBLE);
            row.checkboxCorrect.setVisibility(multipleChoice ? View.VISIBLE : View.GONE);
            row.btnRemoveOption.setVisibility(
                    !trueFalse && optionRows.size() > MIN_OPTIONS ? View.VISIBLE : View.INVISIBLE
            );
        }
        btnAddOption.setVisibility(trueFalse ? View.GONE : View.VISIBLE);
        btnAddOption.setEnabled(!trueFalse && optionRows.size() < MAX_OPTIONS);
    }

    private int selectedCorrectCount() {
        int count = 0;
        for (ItemQuestionOptionRowBinding row : optionRows) {
            if (row.radioCorrect.isChecked() || row.checkboxCorrect.isChecked()) {
                count++;
            }
        }
        return count;
    }
}
