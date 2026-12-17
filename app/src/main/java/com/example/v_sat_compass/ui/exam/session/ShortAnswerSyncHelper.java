package com.example.v_sat_compass.ui.exam.session;

import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Tracks SHORT_ANSWER / FILL_IN_BLANK text edits and dirty sync state so typed answers
 * are never silently lost on navigation, grid jumps, or exam submission.
 */
public class ShortAnswerSyncHelper {

    private final Map<Long, String> lastSyncedValues = new HashMap<>();
    private final Set<Long> dirtyQuestionIds = new LinkedHashSet<>();

    /**
     * Updates local answer maps and dirty tracking whenever a SHORT_ANSWER field changes.
     * Only marks {@code selectedAnswers} as answered when the trimmed value is non-empty.
     *
     * @return the normalized trimmed text (empty string when blank/cleared)
     */
    public String onTextChanged(
            long questionId,
            String rawText,
            Map<Long, String> shortAnswers,
            Map<Long, Long> selectedAnswers
    ) {
        String trimmed = rawText != null ? rawText.trim() : "";
        if (!trimmed.isEmpty()) {
            shortAnswers.put(questionId, trimmed);
            selectedAnswers.put(questionId, null);
        } else {
            shortAnswers.remove(questionId);
            selectedAnswers.remove(questionId);
        }

        String synced = lastSyncedValues.get(questionId);
        String normalizedSynced = synced != null ? synced : "";
        if (!Objects.equals(trimmed, normalizedSynced)) {
            dirtyQuestionIds.add(questionId);
        } else {
            dirtyQuestionIds.remove(questionId);
        }
        return trimmed;
    }

    /**
     * Ensures restored state only marks non-empty short answers as answered in {@code selectedAnswers}.
     */
    public void sanitizeRestoredState(
            Map<Long, String> shortAnswers,
            Map<Long, Long> selectedAnswers
    ) {
        if (shortAnswers == null || selectedAnswers == null) return;
        Set<Long> keys = new LinkedHashSet<>(shortAnswers.keySet());
        for (Long qId : keys) {
            if (qId == null) continue;
            String val = shortAnswers.get(qId);
            String trimmed = val != null ? val.trim() : "";
            if (trimmed.isEmpty()) {
                shortAnswers.remove(qId);
                if (selectedAnswers.containsKey(qId) && selectedAnswers.get(qId) == null) {
                    selectedAnswers.remove(qId);
                }
            } else {
                shortAnswers.put(qId, trimmed);
                selectedAnswers.put(qId, null);
                lastSyncedValues.put(qId, trimmed);
            }
        }
    }

    public boolean isDirty(long questionId) {
        return dirtyQuestionIds.contains(questionId);
    }

    public boolean hasDirtyAnswers() {
        return !dirtyQuestionIds.isEmpty();
    }

    /**
     * Collects all dirty question IDs and their current trimmed values (empty string if cleared).
     */
    public Map<Long, String> collectDirtyEntries(Map<Long, String> shortAnswers) {
        if (dirtyQuestionIds.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<Long, String> dirty = new LinkedHashMap<>();
        for (Long qId : dirtyQuestionIds) {
            String val = shortAnswers != null ? shortAnswers.get(qId) : null;
            dirty.put(qId, val != null ? val.trim() : "");
        }
        return dirty;
    }

    /**
     * Marks a question as synced for the given value; if the user has not edited it further,
     * clears its dirty flag.
     */
    public void markSynced(long questionId, String syncedValue, Map<Long, String> shortAnswers) {
        String normalizedSynced = syncedValue != null ? syncedValue.trim() : "";
        if (normalizedSynced.isEmpty()) {
            lastSyncedValues.remove(questionId);
        } else {
            lastSyncedValues.put(questionId, normalizedSynced);
        }
        String current = shortAnswers != null ? shortAnswers.get(questionId) : null;
        String normalizedCurrent = current != null ? current.trim() : "";
        if (Objects.equals(normalizedCurrent, normalizedSynced)) {
            dirtyQuestionIds.remove(questionId);
        }
    }

    /**
     * Marks a question dirty again (e.g. if a network save failed) so the next navigation or submit retries it.
     */
    public void markDirty(long questionId) {
        dirtyQuestionIds.add(questionId);
    }

    /**
     * Builds the backend {@code answerPayload} for a trimmed short answer, or {@code null} if cleared.
     */
    public static Map<String, Object> buildPayload(String trimmedText) {
        if (trimmedText == null || trimmedText.trim().isEmpty()) {
            return null;
        }
        Map<String, Object> payload = new HashMap<>();
        payload.put("value", trimmedText.trim());
        return payload;
    }
}
