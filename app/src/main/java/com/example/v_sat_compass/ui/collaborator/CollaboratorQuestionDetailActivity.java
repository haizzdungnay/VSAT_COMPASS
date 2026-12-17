package com.example.v_sat_compass.ui.collaborator;

import android.os.Bundle;
import android.view.View;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;

import com.example.v_sat_compass.R;
import com.example.v_sat_compass.data.model.enums.QuestionStatus;
import com.example.v_sat_compass.data.model.enums.QuestionType;
import com.example.v_sat_compass.data.model.question.QuestionResponse;
import com.example.v_sat_compass.data.model.question.UpdateQuestionRequest;
import com.example.v_sat_compass.data.repository.Resource;
import com.example.v_sat_compass.data.repository.SubjectRepository;
import com.example.v_sat_compass.data.validation.QuestionFormValidator;
import com.example.v_sat_compass.databinding.ActivityCollaboratorQuestionDetailBinding;
import com.example.v_sat_compass.ui.common.QuestionDetailReadOnlyBinder;
import com.example.v_sat_compass.ui.common.ReviewHistoryViewBinder;
import com.example.v_sat_compass.util.UiInsetsHelper;
import com.example.v_sat_compass.util.UiUtils;

public class CollaboratorQuestionDetailActivity extends AppCompatActivity {

    public static final String EXTRA_QUESTION_ID = "questionId";

    private ActivityCollaboratorQuestionDetailBinding binding;
    private CollaboratorQuestionViewModel viewModel;
    private final QuestionFormValidator validator = new QuestionFormValidator();

    private QuestionOptionEditorController optionController;
    private QuestionTaxonomyDropdownController taxonomyController;
    private QuestionFormErrorMapper.FieldLayouts formLayouts;
    private QuestionDetailReadOnlyBinder.Views readOnlyViews;
    private ReviewHistoryViewBinder reviewHistoryBinder;

    private Long questionId;
    private QuestionResponse currentQuestion;
    private boolean inFlight;

    static boolean isEditableStatus(QuestionStatus status) {
        return status == QuestionStatus.DRAFT || status == QuestionStatus.NEEDS_REVISION;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityCollaboratorQuestionDetailBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        UiInsetsHelper.applyEdgeToEdge(this, binding.getRoot());

        long extraId = getIntent().getLongExtra(EXTRA_QUESTION_ID, -1L);
        if (extraId <= 0L) {
            Toast.makeText(this, R.string.cqd_error_missing_id, Toast.LENGTH_SHORT).show();
            finish();
            return;
        }
        questionId = extraId;

        viewModel = new ViewModelProvider(this).get(CollaboratorQuestionViewModel.class);
        initControllers();
        setupActions();
        observeViewModel();
        taxonomyController.loadSubjects();
        viewModel.getQuestion(questionId);
    }

    private void initControllers() {
        optionController = new QuestionOptionEditorController(
                getLayoutInflater(), binding.containerOptions, binding.btnAddOption,
                QuestionType.SINGLE_CHOICE);
        formLayouts = new QuestionFormErrorMapper.FieldLayouts(
                binding.layoutSubject, binding.layoutTopic, binding.layoutDifficulty,
                binding.layoutQuestionType, binding.layoutQuestionText, binding.layoutExplanation,
                binding.layoutSource, binding.layoutTags, binding.layoutImageUrl);
        readOnlyViews = new QuestionDetailReadOnlyBinder.Views(
                binding.textQuestionCode, binding.badgeStatus, binding.badgeDifficulty,
                binding.badgeQuestionType, binding.textSubject, binding.textTopic,
                binding.textSubtopic, binding.textQuestionText, binding.containerOptionViews,
                binding.sectionExplanation, binding.textExplanation, binding.textSource,
                binding.textTags, binding.textImageUrl, null, null,
                binding.textCreatedAt, binding.textUpdatedAt, binding.textVersion);
        reviewHistoryBinder = new ReviewHistoryViewBinder(
                binding.cardReviewHistory, binding.reviewHistoryBody, binding.containerReviewHistory);
        taxonomyController = new QuestionTaxonomyDropdownController(
                this, viewModel, new SubjectRepository(),
                new QuestionTaxonomyDropdownController.Views(
                        binding.dropdownSubject, binding.layoutSubject, binding.dropdownTopic,
                        binding.layoutTopic, binding.dropdownSubtopic, binding.dropdownDifficulty,
                        binding.layoutDifficulty, binding.dropdownQuestionType, binding.layoutQuestionType),
                new QuestionTaxonomyDropdownController.Listener() {
                    @Override
                    public void onQuestionTypeChanged(QuestionType nextType) {
                        optionController.onQuestionTypeChanged(nextType);
                    }

                    @Override
                    public void onCascadeStateChanged(boolean hasError, @Nullable String errorMessage) {
                        updateActionEnabled();
                        if (hasError && !UiUtils.isBlank(errorMessage)) {
                            Toast.makeText(CollaboratorQuestionDetailActivity.this,
                                    errorMessage, Toast.LENGTH_SHORT).show();
                        }
                    }
                },
                R.string.cqd_error_generic);
        taxonomyController.initStaticDropdowns(null, null);
    }

    private void setupActions() {
        binding.btnBack.setOnClickListener(v -> finish());
        binding.btnRetry.setOnClickListener(v -> viewModel.getQuestion(questionId));
        binding.btnEdit.setOnClickListener(v -> enterEditMode());
        binding.btnSubmitReview.setOnClickListener(v -> confirmSubmitForReview());
        binding.btnAddOption.setOnClickListener(v -> optionController.addBlankOptionRow());
        binding.btnSave.setOnClickListener(v -> saveChanges());
        binding.btnCancel.setOnClickListener(v -> exitEditMode());
    }

    private void observeViewModel() {
        taxonomyController.observeTaxonomyStreams();

        viewModel.getQuestionState().observe(this, resource -> {
            if (resource == null) return;
            if (resource.getStatus() == Resource.Status.LOADING) {
                setPanelState(true, false, false, false);
            } else if (resource.getStatus() == Resource.Status.SUCCESS) {
                currentQuestion = resource.getData();
                setInFlight(false);
                renderViewMode();
            } else if (resource.getStatus() == Resource.Status.ERROR) {
                setInFlight(false);
                showError(resource.getMessage());
            }
        });

        viewModel.getUpdateQuestionState().observe(this, resource -> {
            if (resource == null) return;
            if (resource.getStatus() == Resource.Status.LOADING) {
                setInFlight(true);
            } else if (resource.getStatus() == Resource.Status.SUCCESS) {
                setInFlight(false);
                currentQuestion = resource.getData();
                setResult(RESULT_OK);
                Toast.makeText(this, R.string.cqd_success_update, Toast.LENGTH_SHORT).show();
                renderViewMode();
            } else if (resource.getStatus() == Resource.Status.ERROR) {
                setInFlight(false);
                Toast.makeText(this, messageOrGeneric(resource.getMessage()), Toast.LENGTH_SHORT).show();
            }
        });

        viewModel.getSubmitForReviewState().observe(this, resource -> {
            if (resource == null) return;
            if (resource.getStatus() == Resource.Status.LOADING) {
                setInFlight(true);
            } else if (resource.getStatus() == Resource.Status.SUCCESS) {
                setResult(RESULT_OK);
                Toast.makeText(this, R.string.cqd_success_submit, Toast.LENGTH_SHORT).show();
                viewModel.getQuestion(questionId);
            } else if (resource.getStatus() == Resource.Status.ERROR) {
                setInFlight(false);
                Toast.makeText(this, messageOrGeneric(resource.getMessage()), Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void setPanelState(boolean loading, boolean error, boolean view, boolean edit) {
        binding.progressLoading.setVisibility(loading ? View.VISIBLE : View.GONE);
        binding.errorContainer.setVisibility(error ? View.VISIBLE : View.GONE);
        binding.viewContainer.setVisibility(view ? View.VISIBLE : View.GONE);
        binding.editContainer.setVisibility(edit ? View.VISIBLE : View.GONE);
    }

    private void showError(@Nullable String message) {
        setPanelState(false, true, false, false);
        binding.textErrorMessage.setText(UiUtils.nonEmpty(message, getString(R.string.cqd_error_load)));
    }

    private void renderViewMode() {
        setPanelState(false, false, true, false);
        if (currentQuestion == null) {
            showError(getString(R.string.cqd_error_load));
            return;
        }
        QuestionDetailReadOnlyBinder.bind(this, readOnlyViews, currentQuestion, null);
        reviewHistoryBinder.bind(this, currentQuestion.getReviewHistory(), true, true);
        renderActions(currentQuestion.getStatus());
    }

    private void renderActions(@Nullable QuestionStatus status) {
        boolean editable = isEditableStatus(status);
        binding.actionContainer.setVisibility(editable ? View.VISIBLE : View.GONE);
        binding.textReadOnlyBanner.setVisibility(editable ? View.GONE : View.VISIBLE);
        if (!editable) {
            int bannerRes = statusBannerRes(status);
            binding.textReadOnlyBanner.setText(bannerRes != 0 ? getString(bannerRes) : "");
        }
    }

    private void enterEditMode() {
        if (currentQuestion == null || !isEditableStatus(currentQuestion.getStatus())) return;
        setPanelState(false, false, false, true);
        populateEditForm(currentQuestion);
        updateActionEnabled();
    }

    private void exitEditMode() {
        QuestionFormErrorMapper.clearErrors(formLayouts, optionController);
        renderViewMode();
    }

    private void populateEditForm(QuestionResponse question) {
        QuestionType questionType = question.getQuestionType() != null
                ? question.getQuestionType()
                : QuestionType.SINGLE_CHOICE;
        taxonomyController.bindExistingSelection(
                question.getSubjectId(), question.getTopicId(), question.getSubtopicId(),
                question.getDifficulty(), questionType);
        binding.inputQuestionText.setText(UiUtils.nonEmpty(question.getQuestionText()));
        binding.inputExplanation.setText(UiUtils.nonEmpty(question.getExplanation()));
        binding.inputSource.setText(UiUtils.nonEmpty(question.getSource()));
        binding.inputTags.setText(UiUtils.nonEmpty(question.getTags()));
        binding.inputImageUrl.setText(UiUtils.nonEmpty(question.getImageUrl()));
        optionController.renderFromResponses(question.getOptions(), questionType);
    }

    private void saveChanges() {
        if (inFlight) return;
        QuestionFormErrorMapper.clearErrors(formLayouts, optionController);
        UpdateQuestionRequest request = collectUpdateRequest();
        QuestionFormValidator.ValidationResult result = validator.validateUpdate(request);
        if (!result.isValid()) {
            QuestionFormErrorMapper.applyErrors(
                    this, formLayouts, optionController, result, R.string.cqd_error_generic, false);
            return;
        }
        viewModel.updateQuestion(questionId, request);
    }

    private UpdateQuestionRequest collectUpdateRequest() {
        return new UpdateQuestionRequest(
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

    private void confirmSubmitForReview() {
        if (currentQuestion == null || !isEditableStatus(currentQuestion.getStatus())) return;
        new AlertDialog.Builder(this)
                .setTitle(R.string.cqd_confirm_submit_title)
                .setMessage(R.string.cqd_confirm_submit_message)
                .setPositiveButton(R.string.cqd_confirm_ok,
                        (dialog, which) -> viewModel.submitForReview(questionId))
                .setNegativeButton(R.string.cqd_confirm_cancel, null)
                .show();
    }

    private void setInFlight(boolean loading) {
        inFlight = loading;
        binding.progressLoading.setVisibility(loading ? View.VISIBLE : View.GONE);
        updateActionEnabled();
    }

    private void updateActionEnabled() {
        boolean canSave = !inFlight && !taxonomyController.hasCascadeError();
        binding.btnEdit.setEnabled(!inFlight);
        binding.btnSubmitReview.setEnabled(!inFlight);
        binding.btnSave.setEnabled(canSave);
        binding.btnCancel.setEnabled(!inFlight);
    }

    private String messageOrGeneric(@Nullable String message) {
        return UiUtils.nonEmpty(message, getString(R.string.cqd_error_generic));
    }

    @StringRes
    private static int statusBannerRes(@Nullable QuestionStatus status) {
        if (status == null) return 0;
        switch (status) {
            case PENDING_REVIEW: return R.string.cqd_status_banner_pending;
            case APPROVED:       return R.string.cqd_status_banner_approved;
            case PUBLISHED:      return R.string.cqd_status_banner_published;
            case HIDDEN:         return R.string.cqd_status_banner_hidden;
            case ARCHIVED:       return R.string.cqd_status_banner_archived;
            default:             return 0;
        }
    }

    @Nullable
    private static String emptyToNull(@Nullable String value) {
        return UiUtils.isBlank(value) ? null : value;
    }
}
