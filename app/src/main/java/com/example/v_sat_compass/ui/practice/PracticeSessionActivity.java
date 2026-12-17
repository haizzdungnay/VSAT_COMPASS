package com.example.v_sat_compass.ui.practice;

import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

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
import com.example.v_sat_compass.util.KaTeXHelper;
import com.example.v_sat_compass.util.NetworkUtils;
import com.example.v_sat_compass.util.UiInsetsHelper;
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
    private String topicName;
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
        if (topicId != null && topicId == 0L) topicId = null;
        topicName = getIntent().getStringExtra(EXTRA_TOPIC_NAME);

        binding.tvTitle.setText(topicName != null && !topicName.isEmpty() ? topicName : "Luyện thông minh");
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
        binding.llOptions.removeAllViews();
        KaTeXHelper.renderOrText(binding.wvQuestionMath, binding.tvQuestion, "");
        KaTeXHelper.renderOrText(binding.wvExplanationMath, binding.tvExplanation, "");
        updateMeta();

        Difficulty difficulty = difficultyEngine.current();
        repository.loadQuestions(null, topicId, difficulty.name(), 1, new PracticeRepository.QuestionsCallback() {
            @Override
            public void onSuccess(List<SessionQuestionContentResponse> questions) {
                if (questions.isEmpty()) {
                    showState("Chưa có câu hỏi phù hợp với mức " + difficultyLabel(difficulty));
                    binding.btnPrimary.setText("Thử lại");
                    binding.btnPrimary.setEnabled(true);
                    graded = true;
                    return;
                }
                showQuestion(questions.get(0));
            }

            @Override
            public void onError(String message) {
                showState(message);
                binding.btnPrimary.setText("Thử lại");
                binding.btnPrimary.setEnabled(true);
                graded = true;
            }
        });
    }

    private void bindPassageWidget(com.example.v_sat_compass.data.model.QuestionGroup group) {
        if (group != null && (group.getTitle() != null || group.getPassageText() != null)) {
            binding.cardPassage.setVisibility(View.VISIBLE);
            String title = group.getTitle() != null && !group.getTitle().trim().isEmpty()
                    ? group.getTitle()
                    : "NGỮ LIỆU CHUNG / ĐỌC HIỂU";
            binding.tvPassageTitle.setText(title);
            String text = group.getPassageText() != null ? group.getPassageText() : "";
            KaTeXHelper.renderOrText(binding.wvPassageMath, binding.tvPassageText, text);
        } else {
            binding.cardPassage.setVisibility(View.GONE);
        }
    }

    private void showQuestion(SessionQuestionContentResponse question) {
        currentQuestion = question;
        hideState();
        bindPassageWidget(question != null ? question.getQuestionGroup() : null);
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
                graded = true;
                total++;
                if (result.isCorrect()) correct++;
                difficultyEngine.recordAnswer(result.isCorrect());
                GamificationRepository.getInstance().recordPracticeAnswer(PracticeSessionActivity.this, result.isCorrect());
                renderOptions(result.getCorrectOptionIds(), result.getSelectedOptionId());
                binding.cardResult.setVisibility(View.VISIBLE);
                binding.tvResult.setText(result.isCorrect() ? "Chính xác!" : "Chưa đúng");
                binding.tvResult.setTextColor(ContextCompat.getColor(
                        PracticeSessionActivity.this,
                        result.isCorrect() ? R.color.success : R.color.error));
                String explanation = result.getExplanation();
                String expText = explanation != null && !explanation.trim().isEmpty()
                        ? explanation
                        : "Chưa có lời giải cho câu hỏi này.";
                KaTeXHelper.renderOrText(binding.wvExplanationMath, binding.tvExplanation, expText);
                binding.btnPrimary.setText("Câu tiếp theo");
                binding.btnPrimary.setEnabled(true);
                updateMeta();
            }

            @Override
            public void onError(String message) {
                binding.btnPrimary.setText("Chấm câu này");
                binding.btnPrimary.setEnabled(true);
                Toast.makeText(PracticeSessionActivity.this, message, Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void renderOptions(List<Long> correctOptionIds, Long gradedSelectedOptionId) {
        binding.llOptions.removeAllViews();
        if (currentQuestion == null) return;
        List<QuestionOptionContentResponse> options = currentQuestion.getOptions();
        for (int i = 0; i < options.size(); i++) {
            QuestionOptionContentResponse option = options.get(i);
            MaterialCardView card = new MaterialCardView(this);
            card.setRadius(dpToPx(10));
            card.setCardElevation(dpToPx(1));
            LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            cardLp.bottomMargin = dpToPx(10);
            card.setLayoutParams(cardLp);

            Long activeSelection = gradedSelectedOptionId != null ? gradedSelectedOptionId : selectedOptionId;
            boolean selected = activeSelection != null && activeSelection.equals(option.getId());
            boolean correctAnswer = correctOptionIds != null && correctOptionIds.contains(option.getId());
            if (graded && correctAnswer) {
                card.setCardBackgroundColor(ContextCompat.getColor(this, R.color.answer_correct));
                card.setStrokeColor(ContextCompat.getColor(this, R.color.success));
                card.setStrokeWidth(dpToPx(2));
            } else if (graded && selected && !correctAnswer) {
                card.setCardBackgroundColor(ContextCompat.getColor(this, R.color.answer_wrong));
                card.setStrokeColor(ContextCompat.getColor(this, R.color.error));
                card.setStrokeWidth(dpToPx(2));
            } else if (selected) {
                card.setCardBackgroundColor(ContextCompat.getColor(this, R.color.answer_selected));
                card.setStrokeColor(ContextCompat.getColor(this, R.color.primary));
                card.setStrokeWidth(dpToPx(2));
            } else {
                card.setCardBackgroundColor(ContextCompat.getColor(this, R.color.card_background));
                card.setStrokeColor(ContextCompat.getColor(this, R.color.stroke_default));
                card.setStrokeWidth(dpToPx(1));
            }

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dpToPx(14), dpToPx(12), dpToPx(14), dpToPx(12));

            TextView tvLabel = new TextView(this);
            tvLabel.setText(String.valueOf((char) ('A' + i)) + ".");
            tvLabel.setTextSize(14);
            tvLabel.setTypeface(null, android.graphics.Typeface.BOLD);
            tvLabel.setTextColor(selected
                    ? ContextCompat.getColor(this, R.color.primary)
                    : ContextCompat.getColor(this, R.color.text_secondary));
            LinearLayout.LayoutParams labelLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            labelLp.rightMargin = dpToPx(8);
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
                if (graded) return;
                selectedOptionId = option.getId();
                binding.btnPrimary.setEnabled(true);
                renderOptions(new ArrayList<>(), null);
            });
            binding.llOptions.addView(card);
        }
    }

    private String difficultyLabel(Difficulty d) {
        if (d == null) return "Trung bình";
        switch (d) {
            case EASY: return "Dễ";
            case MEDIUM: return "Trung bình";
            case HARD: return "Khó";
            case VERY_HARD: return "Rất khó";
            default: return d.name();
        }
    }

    private void updateMeta() {
        binding.tvMeta.setText("Độ khó: " + difficultyLabel(difficultyEngine.current()));
        binding.tvScore.setText(correct + "/" + total);
    }

    private void showState(String text) {
        binding.tvState.setText(text);
        binding.tvState.setVisibility(View.VISIBLE);
    }

    private void hideState() {
        binding.tvState.setVisibility(View.GONE);
    }

    private int dpToPx(int dp) {
        return (int) (dp * getResources().getDisplayMetrics().density);
    }
}
