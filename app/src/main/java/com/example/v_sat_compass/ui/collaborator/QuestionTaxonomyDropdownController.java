package com.example.v_sat_compass.ui.collaborator;

import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.appcompat.app.AppCompatActivity;

import com.example.v_sat_compass.R;
import com.example.v_sat_compass.data.model.SubjectResponse;
import com.example.v_sat_compass.data.model.SubtopicResponse;
import com.example.v_sat_compass.data.model.TopicResponse;
import com.example.v_sat_compass.data.model.enums.Difficulty;
import com.example.v_sat_compass.data.model.enums.QuestionType;
import com.example.v_sat_compass.data.repository.Resource;
import com.example.v_sat_compass.data.repository.SubjectRepository;
import com.example.v_sat_compass.util.UiUtils;
import com.google.android.material.textfield.TextInputLayout;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Shared cascading dropdown controller for Subject -> Topic -> Subtopic, Difficulty,
 * and QuestionType across collaborator create and edit question screens.
 */
public final class QuestionTaxonomyDropdownController {

    public static final class Views {
        public final AutoCompleteTextView dropdownSubject;
        public final TextInputLayout layoutSubject;
        public final AutoCompleteTextView dropdownTopic;
        public final TextInputLayout layoutTopic;
        public final AutoCompleteTextView dropdownSubtopic;
        public final AutoCompleteTextView dropdownDifficulty;
        public final TextInputLayout layoutDifficulty;
        public final AutoCompleteTextView dropdownQuestionType;
        public final TextInputLayout layoutQuestionType;

        public Views(
                AutoCompleteTextView dropdownSubject, TextInputLayout layoutSubject,
                AutoCompleteTextView dropdownTopic, TextInputLayout layoutTopic,
                AutoCompleteTextView dropdownSubtopic,
                AutoCompleteTextView dropdownDifficulty, TextInputLayout layoutDifficulty,
                AutoCompleteTextView dropdownQuestionType, TextInputLayout layoutQuestionType
        ) {
            this.dropdownSubject = dropdownSubject;
            this.layoutSubject = layoutSubject;
            this.dropdownTopic = dropdownTopic;
            this.layoutTopic = layoutTopic;
            this.dropdownSubtopic = dropdownSubtopic;
            this.dropdownDifficulty = dropdownDifficulty;
            this.layoutDifficulty = layoutDifficulty;
            this.dropdownQuestionType = dropdownQuestionType;
            this.layoutQuestionType = layoutQuestionType;
        }
    }

    public interface Listener {
        void onQuestionTypeChanged(@NonNull QuestionType nextType);

        void onCascadeStateChanged(boolean hasError, @Nullable String errorMessage);
    }

    private final AppCompatActivity activity;
    private final CollaboratorQuestionViewModel viewModel;
    private final SubjectRepository subjectRepository;
    private final Views views;
    private final Listener listener;
    @StringRes
    private final int genericErrorRes;

    private final List<SubjectResponse> subjects = new ArrayList<>();
    private final List<TopicResponse> topics = new ArrayList<>();
    private final List<SubtopicResponse> subtopics = new ArrayList<>();
    private final List<DropdownItem<Difficulty>> difficultyItems;
    private final List<DropdownItem<QuestionType>> typeItems;

    private Long selectedSubjectId;
    private Long selectedTopicId;
    private Long selectedSubtopicId;
    private Difficulty selectedDifficulty;
    private QuestionType selectedQuestionType;
    private boolean pendingTopicSelection;
    private boolean pendingSubtopicSelection;
    private boolean cascadeError;

    public QuestionTaxonomyDropdownController(
            @NonNull AppCompatActivity activity,
            @NonNull CollaboratorQuestionViewModel viewModel,
            @NonNull SubjectRepository subjectRepository,
            @NonNull Views views,
            @NonNull Listener listener,
            @StringRes int genericErrorRes
    ) {
        this.activity = activity;
        this.viewModel = viewModel;
        this.subjectRepository = subjectRepository;
        this.views = views;
        this.listener = listener;
        this.genericErrorRes = genericErrorRes;

        this.difficultyItems = Arrays.asList(
                new DropdownItem<>(activity.getString(R.string.cq_difficulty_easy), Difficulty.EASY),
                new DropdownItem<>(activity.getString(R.string.cq_difficulty_medium), Difficulty.MEDIUM),
                new DropdownItem<>(activity.getString(R.string.cq_difficulty_hard), Difficulty.HARD),
                new DropdownItem<>(activity.getString(R.string.cq_difficulty_very_hard), Difficulty.VERY_HARD)
        );
        this.typeItems = Arrays.asList(
                new DropdownItem<>(activity.getString(R.string.cq_type_single_choice),
                        QuestionType.SINGLE_CHOICE),
                new DropdownItem<>(activity.getString(R.string.cq_type_multiple_choice),
                        QuestionType.MULTIPLE_CHOICE),
                new DropdownItem<>(activity.getString(R.string.cq_type_true_false),
                        QuestionType.TRUE_FALSE)
        );
    }

    public void initStaticDropdowns(
            @Nullable Difficulty initialDifficulty,
            @Nullable QuestionType initialQuestionType
    ) {
        selectedDifficulty = initialDifficulty;
        selectedQuestionType = initialQuestionType;

        views.dropdownDifficulty.setAdapter(labelAdapter(difficultyItems));
        if (selectedDifficulty != null) {
            views.dropdownDifficulty.setText(labelFor(difficultyItems, selectedDifficulty), false);
        }
        views.dropdownDifficulty.setOnItemClickListener((parent, view, position, id) -> {
            selectedDifficulty = difficultyItems.get(position).value;
            views.layoutDifficulty.setError(null);
        });

        views.dropdownQuestionType.setAdapter(labelAdapter(typeItems));
        if (selectedQuestionType != null) {
            views.dropdownQuestionType.setText(labelFor(typeItems, selectedQuestionType), false);
        }
        views.dropdownQuestionType.setOnItemClickListener((parent, view, position, id) -> {
            QuestionType nextType = typeItems.get(position).value;
            views.layoutQuestionType.setError(null);
            if (selectedQuestionType != nextType) {
                selectedQuestionType = nextType;
                listener.onQuestionTypeChanged(nextType);
            }
        });
    }

    public void observeTaxonomyStreams() {
        viewModel.getTopicListState().observe(activity, resource -> {
            if (resource == null) {
                return;
            }
            if (resource.getStatus() == Resource.Status.SUCCESS && resource.getData() != null) {
                cascadeError = false;
                populateTopics(resource.getData());
                listener.onCascadeStateChanged(false, null);
            } else if (resource.getStatus() == Resource.Status.ERROR) {
                cascadeError = true;
                listener.onCascadeStateChanged(true, messageOrGeneric(resource.getMessage()));
            }
        });

        viewModel.getSubtopicListState().observe(activity, resource -> {
            if (resource == null) {
                return;
            }
            if (resource.getStatus() == Resource.Status.SUCCESS && resource.getData() != null) {
                cascadeError = false;
                populateSubtopics(resource.getData());
                listener.onCascadeStateChanged(false, null);
            } else if (resource.getStatus() == Resource.Status.ERROR) {
                cascadeError = true;
                listener.onCascadeStateChanged(true, messageOrGeneric(resource.getMessage()));
            }
        });
    }

    public void loadSubjects() {
        subjectRepository.getSubjects(new SubjectRepository.SubjectCallback() {
            @Override
            public void onSuccess(List<SubjectResponse> data) {
                if (!isActivityAlive()) {
                    return;
                }
                populateSubjects(data);
            }

            @Override
            public void onError(SubjectRepository.SubjectError error) {
                if (!isActivityAlive()) {
                    return;
                }
                cascadeError = true;
                String msg = error != null && !UiUtils.isBlank(error.getMessage())
                        ? error.getMessage()
                        : activity.getString(genericErrorRes);
                listener.onCascadeStateChanged(true, msg);
            }
        });
    }

    public void bindExistingSelection(
            @Nullable Long subjectId,
            @Nullable Long topicId,
            @Nullable Long subtopicId,
            @Nullable Difficulty difficulty,
            @Nullable QuestionType questionType
    ) {
        cascadeError = false;
        selectedSubjectId = subjectId;
        selectedTopicId = topicId;
        selectedSubtopicId = subtopicId;
        selectedDifficulty = difficulty;
        selectedQuestionType = questionType != null ? questionType : QuestionType.SINGLE_CHOICE;
        pendingTopicSelection = selectedTopicId != null;
        pendingSubtopicSelection = selectedSubtopicId != null;

        views.dropdownDifficulty.setText(labelFor(difficultyItems, selectedDifficulty), false);
        views.dropdownQuestionType.setText(labelFor(typeItems, selectedQuestionType), false);
        bindSubjectSelection();
        resetTopicSelection(false);
        resetSubtopicSelection(false);
        if (selectedSubjectId != null) {
            viewModel.listTopics(selectedSubjectId);
        }
    }

    @Nullable public Long getSelectedSubjectId() { return selectedSubjectId; }
    @Nullable public Long getSelectedTopicId() { return selectedTopicId; }
    @Nullable public Long getSelectedSubtopicId() { return selectedSubtopicId; }
    @Nullable public Difficulty getSelectedDifficulty() { return selectedDifficulty; }
    @Nullable public QuestionType getSelectedQuestionType() { return selectedQuestionType; }
    public boolean hasCascadeError() { return cascadeError; }

    private void populateSubjects(@Nullable List<SubjectResponse> data) {
        subjects.clear();
        if (data != null) {
            subjects.addAll(data);
        }
        List<DropdownItem<SubjectResponse>> items = new ArrayList<>();
        for (SubjectResponse subject : subjects) {
            items.add(new DropdownItem<>(displayName(subject.getName(), subject.getCode()), subject));
        }
        views.dropdownSubject.setAdapter(labelAdapter(items));
        views.dropdownSubject.setOnItemClickListener((parent, view, position, id) -> {
            selectedSubjectId = items.get(position).value.getId();
            pendingTopicSelection = false;
            pendingSubtopicSelection = false;
            views.layoutSubject.setError(null);
            resetTopicSelection(true);
            resetSubtopicSelection(true);
            if (selectedSubjectId != null) {
                viewModel.listTopics(selectedSubjectId);
            }
        });
        if (selectedSubjectId != null) {
            bindSubjectSelection();
        }
    }

    private void populateTopics(@Nullable List<TopicResponse> data) {
        topics.clear();
        if (data != null) {
            topics.addAll(data);
        }
        List<DropdownItem<TopicResponse>> items = new ArrayList<>();
        for (TopicResponse topic : topics) {
            items.add(new DropdownItem<>(displayName(topic.getName(), topic.getCode()), topic));
        }
        views.dropdownTopic.setAdapter(labelAdapter(items));
        views.dropdownTopic.setOnItemClickListener((parent, view, position, id) -> {
            selectedTopicId = items.get(position).value.getId();
            pendingSubtopicSelection = false;
            views.layoutTopic.setError(null);
            resetSubtopicSelection(true);
            if (selectedSubjectId != null && selectedTopicId != null) {
                viewModel.listSubtopics(selectedSubjectId, selectedTopicId);
            }
        });
        if (pendingTopicSelection) {
            views.dropdownTopic.setText(labelForTopic(selectedTopicId), false);
            pendingTopicSelection = false;
            if (selectedSubjectId != null && selectedTopicId != null) {
                viewModel.listSubtopics(selectedSubjectId, selectedTopicId);
            }
        }
    }

    private void populateSubtopics(@Nullable List<SubtopicResponse> data) {
        subtopics.clear();
        if (data != null) {
            subtopics.addAll(data);
        }
        List<DropdownItem<SubtopicResponse>> items = new ArrayList<>();
        for (SubtopicResponse subtopic : subtopics) {
            items.add(new DropdownItem<>(displayName(subtopic.getName(), subtopic.getCode()), subtopic));
        }
        views.dropdownSubtopic.setAdapter(labelAdapter(items));
        views.dropdownSubtopic.setOnItemClickListener(
                (parent, view, position, id) -> selectedSubtopicId = items.get(position).value.getId()
        );
        if (pendingSubtopicSelection) {
            views.dropdownSubtopic.setText(labelForSubtopic(selectedSubtopicId), false);
            pendingSubtopicSelection = false;
        }
    }

    private void bindSubjectSelection() {
        views.dropdownSubject.setText(labelForSubject(selectedSubjectId), false);
    }

    private void resetTopicSelection(boolean clearSelected) {
        if (clearSelected) {
            selectedTopicId = null;
        }
        topics.clear();
        views.dropdownTopic.setText("", false);
        views.dropdownTopic.setAdapter(labelAdapter(new ArrayList<>()));
        views.layoutTopic.setError(null);
    }

    private void resetSubtopicSelection(boolean clearSelected) {
        if (clearSelected) {
            selectedSubtopicId = null;
        }
        subtopics.clear();
        views.dropdownSubtopic.setText("", false);
        views.dropdownSubtopic.setAdapter(labelAdapter(new ArrayList<>()));
    }

    private boolean isActivityAlive() {
        return !activity.isFinishing() && !activity.isDestroyed();
    }

    private String messageOrGeneric(@Nullable String message) {
        return !UiUtils.isBlank(message) ? message : activity.getString(genericErrorRes);
    }

    private <T> ArrayAdapter<String> labelAdapter(List<DropdownItem<T>> items) {
        List<String> labels = new ArrayList<>();
        for (DropdownItem<T> item : items) {
            labels.add(item.label);
        }
        return new ArrayAdapter<>(activity, android.R.layout.simple_dropdown_item_1line, labels);
    }

    private static <T> String labelFor(@Nullable List<DropdownItem<T>> items, @Nullable T value) {
        if (items == null || value == null) {
            return "";
        }
        for (DropdownItem<T> item : items) {
            if (item.value == value || item.value.equals(value)) {
                return item.label;
            }
        }
        return "";
    }

    private String labelForSubject(@Nullable Long id) {
        for (SubjectResponse subject : subjects) {
            if (id != null && id.equals(subject.getId())) {
                return displayName(subject.getName(), subject.getCode());
            }
        }
        return "";
    }

    private String labelForTopic(@Nullable Long id) {
        for (TopicResponse topic : topics) {
            if (id != null && id.equals(topic.getId())) {
                return displayName(topic.getName(), topic.getCode());
            }
        }
        return "";
    }

    private String labelForSubtopic(@Nullable Long id) {
        for (SubtopicResponse subtopic : subtopics) {
            if (id != null && id.equals(subtopic.getId())) {
                return displayName(subtopic.getName(), subtopic.getCode());
            }
        }
        return "";
    }

    private static String displayName(@Nullable String name, @Nullable String code) {
        return UiUtils.nonEmpty(name, code);
    }

    private static final class DropdownItem<T> {
        final String label;
        final T value;

        DropdownItem(String label, T value) {
            this.label = label;
            this.value = value;
        }
    }
}
