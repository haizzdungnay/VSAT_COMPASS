package com.example.v_sat_compass.ui.admin.questions;

import android.content.Context;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;

import com.example.v_sat_compass.R;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

/**
 * Material dialog prompting an admin reviewer for an optional or required review comment
 * with live character counter and {@link ReviewCommentValidator} validation.
 */
public final class ReviewCommentDialog {

    public interface OnCommentSubmittedListener {
        void onSubmit(@NonNull String comment);
    }

    private ReviewCommentDialog() {}

    public static void show(
            @NonNull Context context,
            @NonNull String title,
            @NonNull String hint,
            @NonNull String positiveText,
            boolean required,
            @NonNull OnCommentSubmittedListener listener
    ) {
        TextInputLayout inputLayout = new TextInputLayout(context);
        inputLayout.setHint(hint);
        inputLayout.setHelperText("0/" + ReviewCommentValidator.MAX_COMMENT_LENGTH);

        TextInputEditText input = new TextInputEditText(inputLayout.getContext());
        input.setMinLines(3);
        input.setMaxLines(6);
        input.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        inputLayout.addView(input);

        input.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
                // No-op: character counter updates in onTextChanged.
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                inputLayout.setHelperText(s.length() + "/" + ReviewCommentValidator.MAX_COMMENT_LENGTH);
                inputLayout.setError(null);
            }

            @Override
            public void afterTextChanged(Editable s) {
                // No-op: handled in onTextChanged.
            }
        });

        AlertDialog dialog = new MaterialAlertDialogBuilder(context)
                .setTitle(title)
                .setView(inputLayout)
                .setPositiveButton(positiveText, null)
                .setNegativeButton(R.string.cqd_confirm_cancel, null)
                .create();

        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(v -> {
                    String comment = input.getText() != null ? input.getText().toString() : "";
                    ReviewCommentValidator.ErrorCode error =
                            ReviewCommentValidator.validate(comment, required);
                    if (error != ReviewCommentValidator.ErrorCode.NONE) {
                        inputLayout.setError(ReviewCommentValidator.errorMessageVi(error));
                        return;
                    }
                    dialog.dismiss();
                    listener.onSubmit(ReviewCommentValidator.normalize(comment));
                }));
        dialog.show();
    }
}
