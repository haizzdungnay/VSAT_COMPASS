package com.example.v_sat_compass.ui.progress;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;

import androidx.core.content.ContextCompat;

import com.example.v_sat_compass.R;
import com.example.v_sat_compass.data.model.ScoreConstants;
import com.example.v_sat_compass.util.UiUtils;

import java.util.ArrayList;
import java.util.List;

public class ProgressTrendChartView extends View {
    private static final int MAX_SCORE = ScoreConstants.VSAT_MAX_SCORE;

    private final Paint axisPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pointPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final List<Integer> scores = new ArrayList<>();

    public ProgressTrendChartView(Context context) {
        super(context);
        init();
    }

    public ProgressTrendChartView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public ProgressTrendChartView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    public void setScores(List<Integer> values) {
        scores.clear();
        if (values != null) scores.addAll(values);
        invalidate();
    }

    private void init() {
        axisPaint.setColor(ContextCompat.getColor(getContext(), R.color.text_secondary));
        axisPaint.setStrokeWidth(UiUtils.dpToPx(this, 1));
        gridPaint.setColor(ContextCompat.getColor(getContext(), R.color.divider));
        gridPaint.setStrokeWidth(UiUtils.dpToPx(this, 1));
        linePaint.setColor(ContextCompat.getColor(getContext(), R.color.primary));
        linePaint.setStrokeWidth(UiUtils.dpToPx(this, 3));
        linePaint.setStyle(Paint.Style.STROKE);
        pointPaint.setColor(ContextCompat.getColor(getContext(), R.color.success));
        pointPaint.setStyle(Paint.Style.FILL);
        textPaint.setColor(ContextCompat.getColor(getContext(), R.color.text_secondary));
        textPaint.setTextSize(UiUtils.dpToPx(this, 11));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int width = getWidth();
        int height = getHeight();
        float left = UiUtils.dpToPx(this, 36);
        float right = width - UiUtils.dpToPx(this, 12);
        float top = UiUtils.dpToPx(this, 12);
        float bottom = height - UiUtils.dpToPx(this, 28);

        drawGrid(canvas, left, right, top, bottom);
        if (scores.size() < 2) {
            canvas.drawText("Cần ít nhất 2 bài thi", left + UiUtils.dpToPx(this, 8),
                    (top + bottom) / 2f, textPaint);
            return;
        }

        float lastX = 0f;
        float lastY = 0f;
        float pointRadius = UiUtils.dpToPx(this, 4);
        for (int i = 0; i < scores.size(); i++) {
            float x = left + (right - left) * i / Math.max(1, scores.size() - 1);
            float y = bottom - (bottom - top) * clampScore(scores.get(i)) / MAX_SCORE;
            if (i > 0) {
                canvas.drawLine(lastX, lastY, x, y, linePaint);
            }
            canvas.drawCircle(x, y, pointRadius, pointPaint);
            lastX = x;
            lastY = y;
        }
    }

    private void drawGrid(Canvas canvas, float left, float right, float top, float bottom) {
        float pad2 = UiUtils.dpToPx(this, 2);
        float pad4 = UiUtils.dpToPx(this, 4);
        float pad20 = UiUtils.dpToPx(this, 20);
        float pad24 = UiUtils.dpToPx(this, 24);
        for (int i = 0; i <= 4; i++) {
            float y = top + (bottom - top) * i / 4f;
            int label = MAX_SCORE - (MAX_SCORE * i / 4);
            canvas.drawLine(left, y, right, y, i == 4 ? axisPaint : gridPaint);
            canvas.drawText(String.valueOf(label), pad2, y + pad4, textPaint);
        }
        canvas.drawLine(left, top, left, bottom, axisPaint);
        canvas.drawText("Cũ", left, bottom + pad20, textPaint);
        canvas.drawText("Mới", right - pad24, bottom + pad20, textPaint);
    }

    private int clampScore(int score) {
        return Math.max(0, Math.min(MAX_SCORE, score));
    }
}
