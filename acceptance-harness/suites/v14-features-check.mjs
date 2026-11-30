#!/usr/bin/env node
/**
 * v1.4.0 Features Verification (Exam Variants, ResultReleasePolicy, Admin Sessions & Export)
 *
 * NOTE: Like phase2-features-check.mjs, this script does NOT write into
 * acceptance-harness/results/*.json to preserve the exact 170 Feature IDs
 * validated by verdict-gate.mjs.
 */

import { apiCall, getAuthToken } from '../lib/test-harness.mjs';

function fail(message) {
  throw new Error(message);
}

function pass(name, detail = '') {
  console.log(`  [PASS] ${name}${detail ? ` - ${detail}` : ''}`);
}

function getBaseUrl() {
  return (process.env.API_BASE_URL || 'http://127.0.0.1:18080')
    .replace(/\/api\/v1\/?$/, '')
    .replace(/\/+$/, '');
}

async function fetchRawExport(format, examId, role = 'CONTENT_ADMIN') {
  const token = await getAuthToken(role);
  const url = `${getBaseUrl()}/api/v1/admin/sessions/export?format=${encodeURIComponent(format)}&examId=${examId}`;
  const resp = await fetch(url, {
    method: 'GET',
    headers: {
      Authorization: `Bearer ${token}`,
      'X-Forwarded-For': `127.0.0.${Math.floor(Math.random() * 200) + 10}`
    },
    signal: AbortSignal.timeout(20000)
  });
  const bytes = new Uint8Array(await resp.arrayBuffer());
  return {
    status: resp.status,
    contentType: resp.headers.get('content-type') || '',
    contentDisposition: resp.headers.get('content-disposition') || '',
    bytes
  };
}

async function runCheck() {
  console.log('\n============================================================');
  console.log('[V14-E2E] Running v1.4.0 Verification Checks');
  console.log('============================================================');

  let tempDraftExamId = null;
  let tempWindowId = null;

  try {
    // ------------------------------------------------------------------------
    // 1. Persisted Exam Variants (Cluster 2)
    // ------------------------------------------------------------------------
    console.log('\n--- [1/3] Checking Persisted Exam Variants ---');

    let candidates = [];
    for (const statusFilter of ['PUBLISHED', 'APPROVED']) {
      const qRes = await apiCall(`/admin/questions?status=${statusFilter}&size=30`, {}, 'CONTENT_ADMIN');
      if (qRes.status === 200 && Array.isArray(qRes.json?.data?.content)) {
        candidates = candidates.concat(qRes.json.data.content);
      }
    }

    const bySubject = new Map();
    for (const q of candidates) {
      const subjId = q.subjectId ?? q.subject?.id;
      if (!subjId) continue;
      if (!bySubject.has(subjId)) bySubject.set(subjId, []);
      if (!bySubject.get(subjId).some(existing => existing.id === q.id)) {
        bySubject.get(subjId).push(q);
      }
    }

    let chosenSubjectId = null;
    let chosenQuestions = [];
    for (const [subjId, list] of bySubject.entries()) {
      if (list.length >= 2) {
        chosenSubjectId = subjId;
        chosenQuestions = list.slice(0, 2);
        break;
      }
    }

    if (!chosenSubjectId || chosenQuestions.length < 2) {
      fail('Could not find >= 2 APPROVED/PUBLISHED questions sharing a subjectId for variant test');
    }

    const subjRes = await apiCall('/subjects');
    const subjectCodeById = new Map();
    if (subjRes.status === 200 && Array.isArray(subjRes.json?.data)) {
      for (const s of subjRes.json.data) {
        if (s?.id && s?.code) subjectCodeById.set(Number(s.id), String(s.code).toUpperCase());
      }
    }

    const subjCode = subjectCodeById.get(Number(chosenSubjectId)) || 'MATH';
    const durationMinutes = ['MATH', 'LIT'].includes(subjCode) ? 90 : 60;

    const suffix = Date.now().toString().slice(-6);
    const createExamRes = await apiCall('/admin/exams', {
      method: 'POST',
      body: {
        examCode: `V14_VAR_${suffix}`,
        title: `V14 Variant E2E ${suffix}`,
        subjectId: chosenSubjectId,
        durationMinutes,
        difficulty: 'MEDIUM',
        pricingType: 'FREE',
        price: 0
      }
    }, 'CONTENT_ADMIN');

    if (createExamRes.status !== 201 || !createExamRes.json?.data?.id) {
      fail(`POST /admin/exams failed (${createExamRes.status}): ${JSON.stringify(createExamRes.json)}`);
    }
    tempDraftExamId = createExamRes.json.data.id;

    for (const q of chosenQuestions) {
      const addRes = await apiCall(`/admin/exams/${tempDraftExamId}/questions`, {
        method: 'POST',
        body: { questionId: q.id }
      }, 'CONTENT_ADMIN');
      if (addRes.status !== 200) {
        fail(`POST /admin/exams/${tempDraftExamId}/questions failed (${addRes.status}): ${JSON.stringify(addRes.json)}`);
      }
    }

    const genRes = await apiCall(`/admin/exams/${tempDraftExamId}/variants/generate`, {
      method: 'POST',
      body: { variantCount: 4, shuffleQuestions: true }
    }, 'CONTENT_ADMIN');
    if (genRes.status !== 200 || !Array.isArray(genRes.json?.data) || genRes.json.data.length !== 4) {
      fail(`POST variants/generate expected 4 variants, got status=${genRes.status} body=${JSON.stringify(genRes.json)}`);
    }

    const listVarRes = await apiCall(`/admin/exams/${tempDraftExamId}/variants`, {}, 'CONTENT_ADMIN');
    if (listVarRes.status !== 200 || !Array.isArray(listVarRes.json?.data) || listVarRes.json.data.length !== 4) {
      fail(`GET variants expected 4 persisted variants, got status=${listVarRes.status} body=${JSON.stringify(listVarRes.json)}`);
    }

    for (const variant of listVarRes.json.data) {
      if (variant.questionCount !== 2) {
        fail(`Expected variant ${variant.variantCode} questionCount=2, got ${variant.questionCount}`);
      }
      if (!variant.contentHash || String(variant.contentHash).length !== 16) {
        fail(`Expected variant ${variant.variantCode} 16-char contentHash, got "${variant.contentHash}"`);
      }
    }
    pass('POST/GET /admin/exams/{id}/variants', `Persisted 4 variants with questionCount=2 & 16-char contentHash`);

    // ------------------------------------------------------------------------
    // 2. ResultReleasePolicy.MANUAL Enforcement (Cluster 1)
    // ------------------------------------------------------------------------
    console.log('\n--- [2/3] Checking ResultReleasePolicy.MANUAL Enforcement ---');

    const examsRes = await apiCall('/exams?page=0&size=20');
    const publishedList = examsRes.json?.data?.content || [];
    const publishedExam = publishedList[0];
    if (examsRes.status !== 200 || !publishedExam?.id) {
      fail(`GET /exams failed to return a published exam (${examsRes.status})`);
    }
    const targetExamId = publishedExam.id;

    const now = Date.now();
    const startAt = new Date(now - 5 * 60 * 1000).toISOString();
    const endAt = new Date(now + 60 * 60 * 1000).toISOString();

    const winRes = await apiCall('/admin/exam-windows', {
      method: 'POST',
      body: {
        examId: targetExamId,
        windowCode: `V14WIN_${suffix}`,
        title: `V14 Manual Release Window ${suffix}`,
        mode: 'SCHEDULED_MOCK',
        startAt,
        endAt,
        gracePeriodMinutes: 5,
        maxAttempts: 10,
        resultPolicy: 'MANUAL',
        hardStopAtEnd: false,
        allowOffline: false
      }
    }, 'CONTENT_ADMIN');

    if (winRes.status !== 201 || !winRes.json?.data?.id) {
      fail(`POST /admin/exam-windows failed (${winRes.status}): ${JSON.stringify(winRes.json)}`);
    }
    tempWindowId = winRes.json.data.id;

    const statusRes = await apiCall(`/admin/exam-windows/${tempWindowId}/status?status=RUNNING`, {
      method: 'PATCH'
    }, 'CONTENT_ADMIN');
    if (statusRes.status !== 200 || statusRes.json?.data?.status !== 'RUNNING') {
      fail(`PATCH window status=RUNNING failed (${statusRes.status}): ${JSON.stringify(statusRes.json)}`);
    }

    const startSessRes = await apiCall('/sessions/start', {
      method: 'POST',
      body: {
        examId: targetExamId,
        mode: 'MOCK_EXAM',
        examWindowId: tempWindowId
      }
    }, 'STUDENT');
    if (startSessRes.status !== 201 || !startSessRes.json?.data?.id) {
      fail(`POST /sessions/start failed (${startSessRes.status}): ${JSON.stringify(startSessRes.json)}`);
    }
    const sessionId = startSessRes.json.data.id;

    const submitRes = await apiCall(`/sessions/${sessionId}/submit`, {
      method: 'POST'
    }, 'STUDENT');
    if (submitRes.status !== 200 || !submitRes.json?.data) {
      fail(`POST /sessions/${sessionId}/submit failed (${submitRes.status}): ${JSON.stringify(submitRes.json)}`);
    }

    const lockedInfo = submitRes.json.data;
    if (lockedInfo.scoreReleased !== false) {
      fail(`Expected scoreReleased=false under MANUAL policy, got ${lockedInfo.scoreReleased}`);
    }
    if (lockedInfo.answersReleased !== false) {
      fail(`Expected answersReleased=false under MANUAL policy, got ${lockedInfo.answersReleased}`);
    }
    if (lockedInfo.score != null) {
      fail(`Expected redacted score null/undefined before release, got ${lockedInfo.score}`);
    }

    const lockedKeysRes = await apiCall(`/sessions/${sessionId}/answer-keys`, {}, 'STUDENT');
    if (lockedKeysRes.status !== 403 || lockedKeysRes.json?.error?.code !== 'RESULT_NOT_RELEASED') {
      fail(`Expected 403 RESULT_NOT_RELEASED on locked answer-keys, got status=${lockedKeysRes.status} code=${lockedKeysRes.json?.error?.code}`);
    }
    pass('MANUAL Submit + Lock', `sessionId=${sessionId} redacted score & blocked answer-keys with 403 RESULT_NOT_RELEASED`);

    const releaseRes = await apiCall(`/admin/exam-windows/${tempWindowId}/release-results?released=true`, {
      method: 'PATCH'
    }, 'CONTENT_ADMIN');
    if (releaseRes.status !== 200 || releaseRes.json?.data?.resultsReleased !== true) {
      fail(`PATCH release-results=true failed (${releaseRes.status}): ${JSON.stringify(releaseRes.json)}`);
    }

    const unlockedSessRes = await apiCall(`/sessions/${sessionId}`, {}, 'STUDENT');
    if (unlockedSessRes.status !== 200 || !unlockedSessRes.json?.data) {
      fail(`GET /sessions/${sessionId} failed (${unlockedSessRes.status}): ${JSON.stringify(unlockedSessRes.json)}`);
    }
    const unlockedInfo = unlockedSessRes.json.data;
    if (unlockedInfo.scoreReleased !== true || unlockedInfo.answersReleased !== true || unlockedInfo.score == null) {
      fail(`Expected unlocked session score/answers, got scoreReleased=${unlockedInfo.scoreReleased} answersReleased=${unlockedInfo.answersReleased} score=${unlockedInfo.score}`);
    }

    const unlockedKeysRes = await apiCall(`/sessions/${sessionId}/answer-keys`, {}, 'STUDENT');
    if (unlockedKeysRes.status !== 200 || !unlockedKeysRes.json?.data) {
      fail(`Expected 200 on answer-keys after release, got ${unlockedKeysRes.status}`);
    }
    pass('MANUAL Release + Student Unlock', `GET /sessions/${sessionId} & /answer-keys unlocked cleanly`);

    // ------------------------------------------------------------------------
    // 3. Admin Sessions Monitoring & Export (Cluster 3)
    // ------------------------------------------------------------------------
    console.log('\n--- [3/3] Checking Admin Sessions Monitoring & Export ---');

    const adminListRes = await apiCall(`/admin/sessions?examId=${targetExamId}&size=20`, {}, 'CONTENT_ADMIN');
    if (adminListRes.status !== 200 || !Array.isArray(adminListRes.json?.data?.content)) {
      fail(`GET /admin/sessions failed (${adminListRes.status}): ${JSON.stringify(adminListRes.json)}`);
    }
    const foundRow = adminListRes.json.data.content.find(r => r.id === sessionId);
    if (!foundRow) {
      fail(`Submitted sessionId=${sessionId} missing from GET /admin/sessions?examId=${targetExamId}`);
    }

    const adminDetailRes = await apiCall(`/admin/sessions/${sessionId}`, {}, 'CONTENT_ADMIN');
    if (adminDetailRes.status !== 200 || !adminDetailRes.json?.data) {
      fail(`GET /admin/sessions/${sessionId} failed (${adminDetailRes.status})`);
    }
    const detail = adminDetailRes.json.data;
    if (detail.id !== sessionId || !Array.isArray(detail.proctoringLogs) || typeof detail.answeredCount !== 'number') {
      fail(`Admin session detail missing expected fields (id=${detail.id}, proctoringLogs=${typeof detail.proctoringLogs}, answeredCount=${detail.answeredCount})`);
    }

    const csvExport = await fetchRawExport('csv', targetExamId, 'CONTENT_ADMIN');
    if (csvExport.status !== 200 || !csvExport.contentType.includes('text/csv')) {
      fail(`CSV export failed status=${csvExport.status} contentType=${csvExport.contentType}`);
    }
    const hasUtf8Bom = csvExport.bytes.length >= 3
      && csvExport.bytes[0] === 0xef
      && csvExport.bytes[1] === 0xbb
      && csvExport.bytes[2] === 0xbf;
    if (!hasUtf8Bom) {
      fail(`CSV export missing UTF-8 BOM (EF BB BF)`);
    }

    const xlsxExport = await fetchRawExport('xlsx', targetExamId, 'CONTENT_ADMIN');
    if (xlsxExport.status !== 200 || !xlsxExport.contentType.includes('spreadsheetml.sheet')) {
      fail(`XLSX export failed status=${xlsxExport.status} contentType=${xlsxExport.contentType}`);
    }
    const isZipHeader = xlsxExport.bytes.length >= 2
      && xlsxExport.bytes[0] === 0x50
      && xlsxExport.bytes[1] === 0x4b;
    if (!isZipHeader) {
      fail(`XLSX export does not start with ZIP/PK signature`);
    }
    pass('Admin Sessions Monitor & Export', `Found sessionId=${sessionId}; verified CSV (BOM, ${csvExport.bytes.length}B) & XLSX (PK, ${xlsxExport.bytes.length}B)`);

    console.log('\n============================================================');
    console.log('[V14-E2E] All v1.4.0 E2E assertions passed!');
    console.log('============================================================\n');
  } finally {
    if (tempWindowId) {
      try {
        const delWin = await apiCall(`/admin/exam-windows/${tempWindowId}`, { method: 'DELETE' }, 'CONTENT_ADMIN');
        if (delWin.status !== 200) {
          await apiCall(`/admin/exam-windows/${tempWindowId}/status?status=CLOSED`, { method: 'PATCH' }, 'CONTENT_ADMIN');
        }
      } catch {
        // best effort cleanup
      }
    }
    if (tempDraftExamId) {
      const delExamRes = await apiCall(`/admin/exams/${tempDraftExamId}`, { method: 'DELETE' }, 'CONTENT_ADMIN');
      if (delExamRes.status !== 200) {
        fail(`DELETE /admin/exams/${tempDraftExamId} (draft with variants) failed: status=${delExamRes.status} body=${JSON.stringify(delExamRes.json)}`);
      }
    }
  }
}

runCheck().catch(err => {
  console.error(`\n[V14-E2E FAILED] ${err.message}`);
  process.exitCode = 1;
});
