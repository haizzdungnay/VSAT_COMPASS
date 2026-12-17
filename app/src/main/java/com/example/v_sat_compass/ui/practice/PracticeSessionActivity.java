package com.example.v_sat_compass.ui.practice;

import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.example.v_sat_compass.R;
import com.example.v_sat_compass.data.model.PracticeGradeResponse;
import com.example.v_sat_compass.data.model.enums.Difficulty;
import com.example.v_sat_compass.data.model.session.QuestionOptionContentResponse;
import com.example.v_sat_compass.data.model.session.SessionQuestionContentResponse;
import com.example.v_sat_compass.data.repository.GamificationRepository;
import com.example.v_sat_compass.data.repository.PracticeRepository;
import com.example.v_sat_compass.databinding.ActivityPracticeSessionBinding;
import com.example.v_sat_compass.ui.exam.session.ExamFormatUiHelper;
import com.example.v_sat_compass.util.KaTeXHelper;
import com.example.v_sat_compass.util.NetworkUtils;
import com.example.v_sat_compass.util.QuestionEnumFormatter;
import com.example.v_sat_compass.util.UiInsetsHelper;
import com.example.v_sat_compass.util.UiUtils;
import com.google.android.material.card.MaterialCardView;

import java.util.ArrayList;
import java.util.List;

public class PracticeSessionActivity extends AppCompatActivity {

    public static final String EXTRA_TOPIC_ID = "practice_topic_id";
    public static final String EXTRA_TOPIC_NAME = "practice_topic_name";

    private ActivityPracticeSessionBinding binding;
    private final AdaptiveDifficultyEngine difficultyEngine = new AdaptiveDifficultyEngine();
    private final PracticeRepository repository = new PracticeRepository();
    private Long topicId;
    private SessionQuestionContentResponse currentQuestion;
    private Long selectedOptionId;
    private boolean graded;
    private int total;
    private int correct;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityPracticeSessionBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        UiInsetsHelper.applyEdgeToEdge(this, binding.getRoot());

        topicId = getIntent().hasExtra(EXTRA_TOPIC_ID)
                ? getIntent().getLongExtra(EXTRA_TOPIC_ID, 0L)
                : null;
        if (topicId != null && topicId == 0L) {
            topicId = null;
        }
        String topicName = getIntent().getStringExtra(EXTRA_TOPIC_NAME);

        binding.tvTitle.setText(UiUtils.nonEmpty(topicName, "Luyện thông minh"));
        binding.btnBack.setOnClickListener(v -> finish());
        binding.btnEnd.setOnClickListener(v -> finish());
        binding.btnPrimary.setOnClickListener(v -> {
            if (graded) {
                loadNextQuestion();
            } else {
                submitCurrentAnswer();
            }
        });

        if (!NetworkUtils.isOnline(this)) {
            showState("Cần có kết nối mạng để luyện thông minh");
            binding.btnPrimary.setEnabled(false);
            return;
        }
        loadNextQuestion();
    }

    private void loadNextQuestion() {
        graded = false;
        selectedOptionId = null;
        currentQuestion = null;
        binding.cardResult.setVisibility(View.GONE);
        binding.btnPrimary.setEnabled(false);
        binding.btnPrimary.setText("Đang tải…");
        showState("Đang tải câu hỏi…");
        ExamFormatUiHelper.clearOptionContainer(binding.llOptions);
        KaTeXHelper.renderOrText(binding.wvQuestionMath, binding.tvQuestion, "");
        KaTeXHelper.renderOrText(binding.wvExplanationMath, binding.tvExplanation, "");
        updateMeta();

        Difficulty difficulty = difficultyEngine.current();
        repository.loadQuestions(null, topicId, difficulty.name(), 1, new PracticeRepository.QuestionsCallback() {
            @Override
            public void onSuccess(List<SessionQuestionContentResponse> questions) {
                if (isFinishing() || isDestroyed() || binding == null) {
                    return;
                }
                if (questions == null || questions.isEmpty()) {
                    showState("Chưa có câu hỏi phù hợp với mức "
                            + UiUtils.nonEmpty(QuestionEnumFormatter.difficultyLabel(difficulty), "Trung bình"));
                    binding.btnPrimary.setText("Thử lại");
                    binding.btnPrimary.setEnabled(true);
                    graded = true;
                    return;
                }
                showQuestion(questions.get(0));
            }

            @Override
            public void onError(String message) {
                if (isFinishing() || isDestroyed() || binding == null) {
                    return;
                }
                showState(message);
                binding.btnPrimary.setText("Thử lại");
                binding.btnPrimary.setEnabled(true);
                graded = true;
            }
        });
    }

    private void showQuestion(@NonNull SessionQuestionContentResponse question) {
        currentQuestion = question;
        hideState();
        ExamFormatUiHelper.bindPassageWidget(
                this,
                binding.cardPassage,
                binding.tvPassageTitle,
                binding.tvPassageText,
                binding.wvPassageMath,
                null,
                question.getQuestionGroup()
        );
        KaTeXHelper.renderOrText(binding.wvQuestionMath, binding.tvQuestion, question.getContent());
        binding.btnPrimary.setText("Chấm câu này");
        binding.btnPrimary.setEnabled(false);
        renderOptions(new ArrayList<>(), null);
        updateMeta();
    }

    private void submitCurrentAnswer() {
        if (currentQuestion == null || selectedOptionId == null) {
            Toast.makeText(this, "Vui lòng chọn một đáp án trước", Toast.LENGTH_SHORT).show();
            return;
        }
        binding.btnPrimary.setEnabled(false);
        binding.btnPrimary.setText("Đang chấm…");
        repository.grade(currentQuestion.getId(), selectedOptionId, new PracticeRepository.GradeCallback() {
            @Override
            public void onSuccess(PracticeGradeResponse result) {
                if (isFinishing() || isDestroyed() || binding == null || result == null) {
                    return;
                }
                graded = true;
                total++;
                if (result.isCorrect()) {
                    correct++;
                }
                difficultyEngine.recordAnswer(result.isCorrect());
                GamificationRepository.getInstance().recordPracticeAnswer(
                        PracticeSessionActivity.this, result.isCorrect());
                renderOptions(result.getCorrectOptionIds(), result.getSelectedOptionId());
                binding.cardResult.setVisibility(View.VISIBLE);
                binding.tvResult.setText(result.isCorrect() ? "Chính xác!" : "Chưa đúng");
                binding.tvResult.setTextColor(ContextCompat.getColor(
                        PracticeSessionActivity.this,
                        result.isCorrect() ? R.color.success : R.color.error));
                String expText = UiUtils.nonEmpty(
                        result.getExplanation(), "Chưa có lời giải cho câu hỏi này.");
                KaTeXHelper.renderOrText(binding.wvExplanationMath, binding.tvExplanation, expText);
                binding.btnPrimary.setText("Câu tiếp theo");
                binding.btnPrimary.setEnabled(true);
                updateMeta();
            }

            @Override
            public void onError(String message) {
                if (isFinishing() || isDestroyed() || binding == null) {
                    return;
                }
                binding.btnPrimary.setText("Chấm câu này");
                binding.btnPrimary.setEnabled(true);
                Toast.makeText(PracticeSessionActivity.this, message, Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void renderOptions(
            @Nullable List<Long> correctOptionIds,
            @Nullable Long gradedSelectedOptionId
    ) {
        ExamFormatUiHelper.clearOptionContainer(binding.llOptions);
        if (currentQuestion == null) {
            return;
        }
        List<QuestionOptionContentResponse> options = currentQuestion.getOptions();
        for (int i = 0; i < options.size(); i++) {
            QuestionOptionContentResponse option = options.get(i);
            MaterialCardView card = new MaterialCardView(this);
            card.setRadius(UiUtils.dpToPx(this, 10));
            card.setCardElevation(UiUtils.dpToPx(this, 1));
            LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            cardLp.bottomMargin = UiUtils.dpToPx(this, 10);
            card.setLayoutParams(cardLp);

            Long activeSelection = gradedSelectedOptionId != null
                    ? gradedSelectedOptionId
                    : selectedOptionId;
            boolean selected = activeSelection != null && activeSelection.equals(option.getId());
            boolean correctAnswer = correctOptionIds != null
                    && correctOptionIds.contains(option.getId());
            if (graded && correctAnswer) {
                ExamFormatUiHelper.applyOptionCardBorder(card, R.color.answer_correct, R.color.success, 2);
            } else if (graded && selected && !correctAnswer) {
                ExamFormatUiHelper.applyOptionCardBorder(card, R.color.answer_wrong, R.color.error, 2);
            } else if (selected) {
                ExamFormatUiHelper.applyOptionCardBorder(card, R.color.answer_selected, R.color.primary, 2);
            } else {
                ExamFormatUiHelper.applyOptionCardBorder(card, R.color.card_background, R.color.stroke_default, 1);
            }

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            int padH = UiUtils.dpToPx(this, 14);
            int padV = UiUtils.dpToPx(this, 12);
            row.setPadding(padH, padV, padH, padV);

            TextView tvLabel = new TextView(this);
            tvLabel.setText(String.valueOf((char) ('A' + i)) + ".");
            tvLabel.setTextSize(14);
            tvLabel.setTypeface(null, Typeface.BOLD);
            tvLabel.setTextColor(ContextCompat.getColor(
                    this, selected ? R.color.primary : R.color.text_secondary));
            LinearLayout.LayoutParams labelLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            labelLp.rightMargin = UiUtils.dpToPx(this, 8);
            tvLabel.setLayoutParams(labelLp);

            View contentView = KaTeXHelper.createOptionContentView(
                    this,
                    option.getContent(),
                    14,
                    ContextCompat.getColor(this, R.color.text_primary),
                    graded ? null : card
            );

            row.addView(tvLabel);
            row.addView(contentView);
            card.addView(row);

            card.setEnabled(!graded);
            card.setOnClickListener(v -> {
                if (graded) {
                    return;
                }
                selectedOptionId = option.getId();
                binding.btnPrimary.setEnabled(true);
                renderOptions(new ArrayList<>(), null);
            });
            binding.llOptions.addView(card);
        }
    }

    private void updateMeta() {
        String diff = UiUtils.nonEmpty(
                QuestionEnumFormatter.difficultyLabel(difficultyEngine.current()), "Trung bình");
        binding.tvMeta.setText("Độ khó: " + diff);
        binding.tvScore.setText(correct + "/" + total);
    }

    private void showState(String text) {
        binding.tvState.setText(text);
        binding.tvState.setVisibility(View.VISIBLE);
    }

    private void hideState() {
        binding.tvState.setVisibility(View.GONE);
    }

    @Override
    protected void onDestroy() {
        if (binding != null) {
            ExamFormatUiHelper.clearOptionContainer(binding.llOptions);
            KaTeXHelper.destroyWebView(binding.wvQuestionMath);
            KaTeXHelper.destroyWebView(binding.wvExplanationMath);
            KaTeXHelper.destroyWebView(binding.wvPassageMath);
            binding = null;
        }
        super.onDestroy();
    }
}
