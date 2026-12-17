package com.example.v_sat_compass.ui.collaborator;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.ColorRes;
import androidx.annotation.NonNull;
import androidx.annotation.StringRes;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.example.v_sat_compass.R;
import com.example.v_sat_compass.data.model.enums.Difficulty;
import com.example.v_sat_compass.data.model.enums.QuestionStatus;
import com.example.v_sat_compass.data.model.enums.QuestionType;
import com.example.v_sat_compass.data.model.question.QuestionListItemResponse;
import com.example.v_sat_compass.util.IsoDateFormatter;
import com.example.v_sat_compass.util.QuestionEnumFormatter;

import java.util.ArrayList;
import java.util.List;

public class CollaboratorQuestionListAdapter
        extends RecyclerView.Adapter<CollaboratorQuestionListAdapter.QuestionViewHolder> {

    public interface OnItemClickListener {
        void onItemClick(QuestionListItemResponse question);
    }

    private final List<QuestionListItemResponse> items = new ArrayList<>();
    private OnItemClickListener listener;

    public void setOnItemClickListener(OnItemClickListener listener) {
        this.listener = listener;
    }

    public void setItems(List<QuestionListItemResponse> questions) {
        items.clear();
        if (questions != null) {
            items.addAll(questions);
        }
        notifyDataSetChangedSafely();
    }

    public void appendItems(List<QuestionListItemResponse> questions) {
        if (questions != null) {
            items.addAll(questions);
        }
        notifyDataSetChangedSafely();
    }

    public void clear() {
        items.clear();
        notifyDataSetChangedSafely();
    }

    public QuestionListItemResponse getItemAt(int position) {
        if (position >= 0 && position < items.size()) {
            return items.get(position);
        }
        return null;
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    @NonNull
    @Override
    public QuestionViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_collaborator_question_row, parent, false);
        return new QuestionViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull QuestionViewHolder holder, int position) {
        QuestionListItemResponse question = items.get(position);
        holder.bind(question);
        holder.itemView.setOnClickListener(v -> dispatchClick(question));
    }

    void dispatchClickForTest(int position) {
        QuestionListItemResponse question = getItemAt(position);
        if (question != null) {
            dispatchClick(question);
        }
    }

    private void dispatchClick(QuestionListItemResponse question) {
        if (listener != null) {
            listener.onItemClick(question);
        }
    }

    private void notifyDataSetChangedSafely() {
        try {
            notifyDataSetChanged();
        } catch (Exception ignored) {
            // RecyclerView is not attached in JVM unit tests.
        }
    }

    @StringRes
    static int difficultyLabelRes(Difficulty difficulty) {
        return QuestionEnumFormatter.difficultyLabelRes(difficulty);
    }

    @ColorRes
    static int difficultyColorRes(Difficulty difficulty) {
        return QuestionEnumFormatter.difficultyColorRes(difficulty);
    }

    @StringRes
    static int questionTypeLabelRes(QuestionType type) {
        return QuestionEnumFormatter.questionTypeLabelRes(type);
    }

    @StringRes
    static int statusLabelRes(QuestionStatus status) {
        return QuestionEnumFormatter.statusLabelRes(status);
    }

    @ColorRes
    static int statusColorRes(QuestionStatus status) {
        return QuestionEnumFormatter.statusColorRes(status);
    }

    static String formatUpdatedAt(String updatedAt) {
        return IsoDateFormatter.formatDateTimeMinute(updatedAt);
    }

    static class QuestionViewHolder extends RecyclerView.ViewHolder {
        private final TextView tvQuestionCode;
        private final TextView tvDifficulty;
        private final TextView tvQuestionType;
        private final TextView tvStatus;
        private final TextView tvUpdatedAt;

        QuestionViewHolder(@NonNull View itemView) {
            super(itemView);
            tvQuestionCode = itemView.findViewById(R.id.tvQuestionCode);
            tvDifficulty = itemView.findViewById(R.id.tvQuestionDifficulty);
            tvQuestionType = itemView.findViewById(R.id.tvQuestionType);
            tvStatus = itemView.findViewById(R.id.tvQuestionStatus);
            tvUpdatedAt = itemView.findViewById(R.id.tvQuestionUpdatedAt);
        }

        void bind(QuestionListItemResponse question) {
            tvQuestionCode.setText(question.getQuestionCode() != null
                    ? question.getQuestionCode()
                    : "");
            QuestionEnumFormatter.bindEnumLabel(
                    tvDifficulty, difficultyLabelRes(question.getDifficulty()),
                    question.getDifficulty());
            QuestionEnumFormatter.bindEnumLabel(
                    tvQuestionType, questionTypeLabelRes(question.getQuestionType()),
                    question.getQuestionType());
            QuestionEnumFormatter.bindEnumLabel(
                    tvStatus, statusLabelRes(question.getStatus()), question.getStatus());
            tvUpdatedAt.setText(formatUpdatedAt(question.getUpdatedAt()));

            tvDifficulty.setBackgroundColor(ContextCompat.getColor(
                    tvDifficulty.getContext(),
                    difficultyColorRes(question.getDifficulty())
            ));
            tvStatus.setBackgroundColor(ContextCompat.getColor(
                    tvStatus.getContext(),
                    statusColorRes(question.getStatus())
            ));
        }
    }
}
