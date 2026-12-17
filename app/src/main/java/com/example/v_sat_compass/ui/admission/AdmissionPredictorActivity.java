package com.example.v_sat_compass.ui.admission;

import android.os.Bundle;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.example.v_sat_compass.data.api.AdmissionApi;
import com.example.v_sat_compass.data.api.ApiClient;
import com.example.v_sat_compass.data.engine.AdmissionPredictorEngine;
import com.example.v_sat_compass.data.model.ApiResponse;
import com.example.v_sat_compass.data.model.admission.AdmissionBenchmarkItem;
import com.example.v_sat_compass.data.model.admission.AdmissionPredictionResponse;
import com.example.v_sat_compass.data.model.admission.AdmissionPredictionResult;
import com.example.v_sat_compass.data.model.admission.AdmissionPredictionResult.Tier;
import com.example.v_sat_compass.data.model.admission.UniversityResponse;
import com.example.v_sat_compass.databinding.ActivityAdmissionPredictorBinding;
import com.example.v_sat_compass.util.NetworkUtils;
import com.example.v_sat_compass.util.UiInsetsHelper;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Activity for predicting university admission matching based on V-SAT scores.
 * Queries backend AdmissionApi first when online, with graceful fallback to
 * AdmissionPredictorEngine.getDefaultBenchmarks() when offline or unavailable.
 */
public class AdmissionPredictorActivity extends AppCompatActivity {

    public static final String EXTRA_INITIAL_SCORE = "vsat_score";

    private ActivityAdmissionPredictorBinding binding;
    private AdmissionApi admissionApi;
    private AdmissionPredictionAdapter adapter;
    private List<AdmissionBenchmarkItem> fallbackBenchmarks;
    private List<AdmissionPredictionResult> allPredictions = new ArrayList<>();
    private Tier currentTierFilter = null; // null = all

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityAdmissionPredictorBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        UiInsetsHelper.applyEdgeToEdge(this, binding.getRoot());

        admissionApi = ApiClient.getClient().create(AdmissionApi.class);
        fallbackBenchmarks = buildFallbackBenchmarks450();

        setupUI();
        initSpinners();
        fetchMetadataFromApi();
        performPrediction();
    }

    private List<AdmissionBenchmarkItem> buildFallbackBenchmarks450() {
        List<AdmissionBenchmarkItem> rawBenchmarks = AdmissionPredictorEngine.getDefaultBenchmarks();
        List<AdmissionBenchmarkItem> list = new ArrayList<>();
        for (AdmissionBenchmarkItem b : rawBenchmarks) {
            double cutoff = b.getCutoffScore() != null ? b.getCutoffScore() : 0.0;
            // Quy đổi sang chuẩn 3 môn (thang 450: 150đ x 3)
            if (cutoff <= 150.0) {
                cutoff = cutoff * 3.0;
            }
            list.add(new AdmissionBenchmarkItem(
                    b.getId(), b.getUniversityCode(), b.getUniversityName(),
                    b.getRegion(), b.getMajorCode(), b.getMajorName(),
                    b.getSubjectCombo(), b.getYear(), cutoff, b.getNotes()
            ));
        }
        return list;
    }

    private void setupUI() {
        binding.btnBack.setOnClickListener(v -> finish());

        adapter = new AdmissionPredictionAdapter();
        binding.rvPredictions.setLayoutManager(new LinearLayoutManager(this));
        binding.rvPredictions.setAdapter(adapter);

        double initialScore = 315.0;
        if (getIntent().hasExtra(EXTRA_INITIAL_SCORE)) {
            initialScore = getIntent().getDoubleExtra(EXTRA_INITIAL_SCORE, 315.0);
        } else if (getIntent().hasExtra("EXTRA_INITIAL_SCORE")) {
            initialScore = getIntent().getDoubleExtra("EXTRA_INITIAL_SCORE", 315.0);
        } else if (getIntent().hasExtra("initial_score")) {
            initialScore = getIntent().getDoubleExtra("initial_score", 315.0);
        }

        if (Double.isNaN(initialScore) || Double.isInfinite(initialScore) || initialScore < 0.0) {
            initialScore = 0.0;
        } else if (initialScore > AdmissionPredictorEngine.MAX_TOTAL_THREE_SUBJECTS_SCORE) {
            initialScore = AdmissionPredictorEngine.MAX_TOTAL_THREE_SUBJECTS_SCORE;
        }
        binding.rbScale450.setChecked(true);
        binding.etVsatScore.setText(String.format(Locale.US, "%.1f", initialScore));

        binding.rgScoreScale.setOnCheckedChangeListener((group, checkedId) -> {
            if (checkedId == binding.rbScale150.getId()) {
                binding.etVsatScore.setHint("Ví dụ: 105.0 (thang 0–150)");
            } else {
                binding.etVsatScore.setHint("Ví dụ: 315.0 (thang 0–450)");
            }
        });

        binding.btnPredict.setOnClickListener(v -> performPrediction());

        binding.cardFilterSafe.setOnClickListener(v -> toggleTierFilter(Tier.SAFE));
        binding.cardFilterFit.setOnClickListener(v -> toggleTierFilter(Tier.FIT));
        binding.cardFilterRisk.setOnClickListener(v -> toggleTierFilter(Tier.RISK));
    }

    private void initSpinners() {
        setComboSpinnerItems(Arrays.asList("Tất cả", "A00", "A01", "D01", "B00", "C00"));
        setUniversitySpinnerItems(Arrays.asList("Tất cả", "HUB", "UEL", "CTU", "UFM", "HCMUS", "SGU"));
    }

    private void setComboSpinnerItems(List<String> items) {
        ArrayAdapter<String> comboAdapter = new ArrayAdapter<>(
                this, android.R.layout.simple_spinner_dropdown_item, items);
        binding.spinnerSubjectCombo.setAdapter(comboAdapter);
    }

    private void setUniversitySpinnerItems(List<String> items) {
        ArrayAdapter<String> uniAdapter = new ArrayAdapter<>(
                this, android.R.layout.simple_spinner_dropdown_item, items);
        binding.spinnerUniversity.setAdapter(uniAdapter);
    }

    private void fetchMetadataFromApi() {
        if (!NetworkUtils.isOnline(this)) return;

        admissionApi.getSubjectCombos().enqueue(new Callback<ApiResponse<List<String>>>() {
            @Override
            public void onResponse(Call<ApiResponse<List<String>>> call,
                                   Response<ApiResponse<List<String>>> response) {
                if (binding == null || isFinishing() || isDestroyed()) return;
                if (response.isSuccessful() && response.body() != null
                        && response.body().isSuccess() && response.body().getData() != null
                        && !response.body().getData().isEmpty()) {
                    List<String> combos = new ArrayList<>();
                    combos.add("Tất cả");
                    for (String c : response.body().getData()) {
                        if (c != null && !c.trim().isEmpty() && !combos.contains(c.trim())) {
                            combos.add(c.trim());
                        }
                    }
                    setComboSpinnerItems(combos);
                }
            }

            @Override
            public void onFailure(Call<ApiResponse<List<String>>> call, Throwable t) {
                // Keep defaults
            }
        });

        admissionApi.getUniversities().enqueue(new Callback<ApiResponse<List<UniversityResponse>>>() {
            @Override
            public void onResponse(Call<ApiResponse<List<UniversityResponse>>> call,
                                   Response<ApiResponse<List<UniversityResponse>>> response) {
                if (binding == null || isFinishing() || isDestroyed()) return;
                if (response.isSuccessful() && response.body() != null
                        && response.body().isSuccess() && response.body().getData() != null
                        && !response.body().getData().isEmpty()) {
                    List<String> codes = new ArrayList<>();
                    codes.add("Tất cả");
                    for (UniversityResponse u : response.body().getData()) {
                        if (u != null && u.getCode() != null && !u.getCode().trim().isEmpty()
                                && !codes.contains(u.getCode().trim())) {
                            codes.add(u.getCode().trim());
                        }
                    }
                    setUniversitySpinnerItems(codes);
                }
            }

            @Override
            public void onFailure(Call<ApiResponse<List<UniversityResponse>>> call, Throwable t) {
                // Keep defaults
            }
        });
    }

    private void toggleTierFilter(Tier tier) {
        if (currentTierFilter == tier) {
            currentTierFilter = null;
        } else {
            currentTierFilter = tier;
        }
        applyCurrentFilter();
    }

    private AdmissionPredictorEngine.ScoreScale getSelectedScoreScale() {
        return binding.rbScale150.isChecked()
                ? AdmissionPredictorEngine.ScoreScale.SINGLE_SUBJECT_150
                : AdmissionPredictorEngine.ScoreScale.TOTAL_THREE_SUBJECTS_450;
    }

    private void performPrediction() {
        String scoreStr = binding.etVsatScore.getText() != null
                ? binding.etVsatScore.getText().toString().trim().replace(',', '.')
                : "";

        if (scoreStr.isEmpty()) {
            binding.etVsatScore.setError("Vui lòng nhập điểm số");
            Toast.makeText(this, "Vui lòng nhập điểm số hợp lệ", Toast.LENGTH_SHORT).show();
            return;
        }

        double rawScore;
        try {
            rawScore = Double.parseDouble(scoreStr);
        } catch (NumberFormatException e) {
            binding.etVsatScore.setError("Vui lòng nhập điểm số hợp lệ");
            Toast.makeText(this, "Vui lòng nhập điểm số hợp lệ", Toast.LENGTH_SHORT).show();
            return;
        }

        double score;
        try {
            score = AdmissionPredictorEngine.normalizeAndValidateScore(rawScore, getSelectedScoreScale());
            binding.etVsatScore.setError(null);
        } catch (IllegalArgumentException ex) {
            binding.etVsatScore.setError(ex.getMessage());
            Toast.makeText(this, ex.getMessage(), Toast.LENGTH_SHORT).show();
            return;
        }

        String combo = binding.spinnerSubjectCombo.getSelectedItem() != null
                ? binding.spinnerSubjectCombo.getSelectedItem().toString()
                : "Tất cả";
        String uni = binding.spinnerUniversity.getSelectedItem() != null
                ? binding.spinnerUniversity.getSelectedItem().toString()
                : "Tất cả";

        String comboFilter = "Tất cả".equalsIgnoreCase(combo) ? null : combo;
        String uniFilter = "Tất cả".equalsIgnoreCase(uni) ? null : uni;

        if (!NetworkUtils.isOnline(this)) {
            renderPredictions(AdmissionPredictorEngine.predict(score, comboFilter, uniFilter, fallbackBenchmarks));
            return;
        }

        final double normalizedScore = score;
        Map<String, Object> body = new HashMap<>();
        body.put("totalScore", normalizedScore);
        if (comboFilter != null) {
            body.put("subjectCombo", comboFilter);
        }

        binding.btnPredict.setEnabled(false);
        admissionApi.predict(body).enqueue(new Callback<ApiResponse<AdmissionPredictionResponse>>() {
            @Override
            public void onResponse(Call<ApiResponse<AdmissionPredictionResponse>> call,
                                   Response<ApiResponse<AdmissionPredictionResponse>> response) {
                if (binding == null || isFinishing() || isDestroyed()) return;
                binding.btnPredict.setEnabled(true);
                if (response.isSuccessful() && response.body() != null
                        && response.body().isSuccess() && response.body().getData() != null
                        && !response.body().getData().getPredictions().isEmpty()) {
                    List<AdmissionPredictionResult> mapped = mapServerPredictions(
                            response.body().getData().getPredictions(), normalizedScore, uniFilter);
                    renderPredictions(mapped);
                } else {
                    renderPredictions(AdmissionPredictorEngine.predict(
                            normalizedScore, comboFilter, uniFilter, fallbackBenchmarks));
                }
            }

            @Override
            public void onFailure(Call<ApiResponse<AdmissionPredictionResponse>> call, Throwable t) {
                if (binding == null || isFinishing() || isDestroyed()) return;
                binding.btnPredict.setEnabled(true);
                renderPredictions(AdmissionPredictorEngine.predict(
                        normalizedScore, comboFilter, uniFilter, fallbackBenchmarks));
            }
        });
    }

    private List<AdmissionPredictionResult> mapServerPredictions(
            List<AdmissionPredictionResponse.PredictionItem> items,
            double userScore,
            String uniFilter
    ) {
        List<AdmissionPredictionResult> results = new ArrayList<>();
        for (AdmissionPredictionResponse.PredictionItem p : items) {
            if (p == null) continue;
            if (uniFilter != null && !uniFilter.isEmpty()) {
                if (p.getUniversityCode() == null || !p.getUniversityCode().equalsIgnoreCase(uniFilter)) {
                    continue;
                }
            }
            double cutoff = p.getCutoffScore() != null ? p.getCutoffScore() : 0.0;
            // Normalize 150-scale server benchmark cutoffs if user score is 450-scale
            double adjustedCutoff = cutoff;
            double delta;
            Tier tier;
            if (cutoff > 0 && cutoff <= 150.0) {
                adjustedCutoff = cutoff * 3.0;
                delta = userScore - adjustedCutoff;
                tier = AdmissionPredictorEngine.classify(userScore, adjustedCutoff);
            } else {
                delta = p.getDelta() != null ? p.getDelta() : (userScore - adjustedCutoff);
                tier = parseTier(p.getClassification(), userScore, adjustedCutoff);
            }

            AdmissionBenchmarkItem benchmark = new AdmissionBenchmarkItem(
                    p.getBenchmarkId(),
                    p.getUniversityCode(),
                    p.getUniversityName(),
                    p.getRegion(),
                    p.getMajorCode(),
                    p.getMajorName(),
                    p.getSubjectCombo(),
                    p.getYear(),
                    adjustedCutoff,
                    p.getNotes()
            );
            results.add(new AdmissionPredictionResult(benchmark, userScore, delta, tier));
        }
        return results;
    }

    private Tier parseTier(String classification, double score, double cutoff) {
        if ("SAFE".equalsIgnoreCase(classification)) return Tier.SAFE;
        if ("FIT".equalsIgnoreCase(classification)) return Tier.FIT;
        if ("RISK".equalsIgnoreCase(classification)) return Tier.RISK;
        return AdmissionPredictorEngine.classify(score, cutoff);
    }

    private void renderPredictions(List<AdmissionPredictionResult> predictions) {
        allPredictions = predictions != null ? predictions : new ArrayList<>();

        int safeCount = 0;
        int fitCount = 0;
        int riskCount = 0;

        for (AdmissionPredictionResult res : allPredictions) {
            if (res.getTier() == Tier.SAFE) safeCount++;
            else if (res.getTier() == Tier.FIT) fitCount++;
            else if (res.getTier() == Tier.RISK) riskCount++;
        }

        binding.tvCountSafe.setText(String.valueOf(safeCount));
        binding.tvCountFit.setText(String.valueOf(fitCount));
        binding.tvCountRisk.setText(String.valueOf(riskCount));

        applyCurrentFilter();
    }

    private void applyCurrentFilter() {
        List<AdmissionPredictionResult> filtered = new ArrayList<>();
        for (AdmissionPredictionResult res : allPredictions) {
            if (currentTierFilter == null || res.getTier() == currentTierFilter) {
                filtered.add(res);
            }
        }

        adapter.submitList(filtered);
        binding.tvEmpty.setVisibility(filtered.isEmpty() ? View.VISIBLE : View.GONE);
    }
}
