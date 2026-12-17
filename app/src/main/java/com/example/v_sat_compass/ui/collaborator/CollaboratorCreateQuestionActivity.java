package com.example.v_sat_compass.ui.collaborator;

import android.os.Bundle;
import android.view.View;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;

import com.example.v_sat_compass.R;
import com.example.v_sat_compass.data.model.enums.Difficulty;
import com.example.v_sat_compass.data.model.enums.QuestionType;
import com.example.v_sat_compass.data.model.question.CreateQuestionRequest;
import com.example.v_sat_compass.data.model.question.QuestionResponse;
import com.example.v_sat_compass.data.repository.Resource;
import com.example.v_sat_compass.data.repository.SubjectRepository;
import com.example.v_sat_compass.data.validation.QuestionFormValidator;
import com.example.v_sat_compass.databinding.ActivityCollaboratorCreateQuestionBinding;
import com.example.v_sat_compass.util.UiInsetsHelper;
import com.example.v_sat_compass.util.UiUtils;

public class CollaboratorCreateQuestionActivity extends AppCompatActivity {

    private ActivityCollaboratorCreateQuestionBinding binding;
    private CollaboratorQuestionViewModel viewModel;
    private final QuestionFormValidator validator = new QuestionFormValidator();

    private QuestionOptionEditorController optionController;
    private QuestionTaxonomyDropdownController taxonomyController;
    private QuestionFormErrorMapper.FieldLayouts formLayouts;

    private boolean submitAfterCreate = false;
    private boolean inFlight = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityCollaboratorCreateQuestionBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        UiInsetsHelper.applyEdgeToEdge(this, binding.getRoot());

        viewModel = new ViewModelProvider(this).get(CollaboratorQuestionViewModel.class);
        initControllers();
        setupActions();
        observeViewModel();
        optionController.renderDefaultOptions();
        taxonomyController.loadSubjects();
    }

    private void initControllers() {
        optionController = new QuestionOptionEditorController(
                getLayoutInflater(),
                binding.containerOptions,
                binding.btnAddOption,
                QuestionType.SINGLE_CHOICE
        );
        formLayouts = new QuestionFormErrorMapper.FieldLayouts(
                binding.layoutSubject,
                binding.layoutTopic,
                binding.layoutDifficulty,
                binding.layoutQuestionType,
                binding.layoutQuestionText,
                binding.layoutExplanation,
                binding.layoutSource,
                binding.layoutTags,
                binding.layoutImageUrl
        );
        taxonomyController = new QuestionTaxonomyDropdownController(
                this,
                viewModel,
                new SubjectRepository(),
                new QuestionTaxonomyDropdownController.Views(
                        binding.dropdownSubject,
                        binding.layoutSubject,
                        binding.dropdownTopic,
                        binding.layoutTopic,
                        binding.dropdownSubtopic,
                        binding.dropdownDifficulty,
                        binding.layoutDifficulty,
                        binding.dropdownQuestionType,
                        binding.layoutQuestionType
                ),
                new QuestionTaxonomyDropdownController.Listener() {
                    @Override
                    public void onQuestionTypeChanged(QuestionType nextType) {
                        optionController.onQuestionTypeChanged(nextType);
                    }

                    @Override
                    public void onCascadeStateChanged(boolean hasError, @Nullable String errorMessage) {
                        if (hasError && !UiUtils.isBlank(errorMessage)) {
                            Toast.makeText(
                                    CollaboratorCreateQuestionActivity.this,
                                    errorMessage,
                                    Toast.LENGTH_SHORT
                            ).show();
                        }
                    }
                },
                R.string.ccq_error_generic
        );
        taxonomyController.initStaticDropdowns(Difficulty.MEDIUM, QuestionType.SINGLE_CHOICE);
    }

    private void setupActions() {
        binding.btnBack.setOnClickListener(v -> finish());
        binding.btnAddOption.setOnClickListener(v -> optionController.addBlankOptionRow());
        binding.btnSaveDraft.setOnClickListener(v -> save(false));
        binding.btnSubmitReview.setOnClickListener(v -> save(true));
    }

    private void observeViewModel() {
        taxonomyController.observeTaxonomyStreams();

        viewModel.getCreateQuestionState().observe(this, resource -> {
            if (resource == null) {
                return;
            }
            if (resource.getStatus() == Resource.Status.LOADING) {
                setInFlight(true);
            } else if (resource.getStatus() == Resource.Status.SUCCESS) {
                handleCreateSuccess(resource.getData());
            } else if (resource.getStatus() == Resource.Status.ERROR) {
                submitAfterCreate = false;
                setInFlight(false);
                Toast.makeText(this, messageOrGeneric(resource.getMessage()), Toast.LENGTH_SHORT).show();
            }
        });

        viewModel.getSubmitForReviewState().observe(this, resource -> {
            if (resource == null) {
                return;
            }
            if (resource.getStatus() == Resource.Status.LOADING) {
                setInFlight(true);
            } else if (resource.getStatus() == Resource.Status.SUCCESS) {
                Toast.makeText(this, R.string.ccq_success_submit, Toast.LENGTH_SHORT).show();
                finish();
            } else if (resource.getStatus() == Resource.Status.ERROR) {
                setInFlight(false);
                Toast.makeText(this, messageOrGeneric(resource.getMessage()), Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void save(boolean submit) {
        if (inFlight) {
            return;
        }
        QuestionFormErrorMapper.clearErrors(formLayouts, optionController);
        CreateQuestionRequest request = collectRequest();
        QuestionFormValidator.ValidationResult result = validator.validateCreate(request);
        if (!result.isValid()) {
            QuestionFormErrorMapper.applyErrors(
                    this, formLayouts, optionController, result, R.string.ccq_error_generic, true);
            return;
        }
        submitAfterCreate = submit;
        viewModel.createQuestion(request);
    }

    private CreateQuestionRequest collectRequest() {
        return new CreateQuestionRequest(
                taxonomyController.getSelectedSubjectId(),
                taxonomyController.getSelectedTopicId(),
                taxonomyController.getSelectedSubtopicId(),
                taxonomyController.getSelectedDifficulty(),
                taxonomyController.getSelectedQuestionType(),
                UiUtils.safeText(binding.inputQuestionText),
                null,
                emptyToNull(UiUtils.safeText(binding.inputImageUrl)),
                emptyToNull(UiUtils.safeText(binding.inputExplanation)),
                null,
                emptyToNull(UiUtils.safeText(binding.inputSource)),
                emptyToNull(UiUtils.safeText(binding.inputTags)),
                optionController.collectOptions()
        );
    }

    private void handleCreateSuccess(@Nullable QuestionResponse response) {
        if (!submitAfterCreate) {
            Toast.makeText(this, R.string.ccq_success_draft, Toast.LENGTH_SHORT).show();
            finish();
            return;
        }
        if (response == null || response.getId() == null) {
            submitAfterCreate = false;
            setInFlight(false);
            Toast.makeText(this, R.string.ccq_error_generic, Toast.LENGTH_SHORT).show();
            return;
        }
        submitAfterCreate = false;
        viewModel.submitForReview(response.getId());
    }

    private void setInFlight(boolean loading) {
        inFlight = loading;
        binding.progressLoading.setVisibility(loading ? View.VISIBLE : View.GONE);
        binding.btnSaveDraft.setEnabled(!loading);
        binding.btnSubmitReview.setEnabled(!loading);
    }

    private String messageOrGeneric(@Nullable String message) {
        return !UiUtils.isBlank(message) ? message : getString(R.string.ccq_error_generic);
    }

    @Nullable
    private static String emptyToNull(@Nullable String value) {
        return UiUtils.isBlank(value) ? null : value;
    }
}
