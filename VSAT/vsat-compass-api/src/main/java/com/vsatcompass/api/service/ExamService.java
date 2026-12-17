package com.vsatcompass.api.service;

import com.vsatcompass.api.dto.response.ExamDetailResponse;
import com.vsatcompass.api.dto.response.ExamDownloadBundleResponse;
import com.vsatcompass.api.dto.response.ExamSummaryResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface ExamService {

    Page<ExamSummaryResponse> listPublishedFreeExams(Pageable pageable);

    ExamDetailResponse getPublicExam(Long id);

    ExamDownloadBundleResponse getDownloadBundle(Long id);

    Page<ExamSummaryResponse> listPublishedExamsForUser(Pageable pageable, Long userId);

    ExamDetailResponse getPublicExamForUser(Long id, Long userId);

    ExamDownloadBundleResponse getDownloadBundleForUser(Long id, Long userId);

    default Page<ExamSummaryResponse> listPublishedCatalogBase(Pageable pageable) {
        return listPublishedFreeExams(pageable);
    }

    default ExamDetailResponse getPublishedDetailBase(Long id) {
        return getPublicExam(id);
    }

    default ExamDownloadBundleResponse getCachedDownloadBundleBase(Long id) {
        return getDownloadBundle(id);
    }
}
