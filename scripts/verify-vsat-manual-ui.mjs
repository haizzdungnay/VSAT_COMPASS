#!/usr/bin/env node
/**
 * Automated Headless Browser Verification for the 5 Manual/Deferred V-SAT UI Cases:
 *   VF-D07: Import HTTP 500 displays error alert (no fake success)
 *   VF-E05: Delete in-use blueprint HTTP 409 displays error in modal and keeps blueprint
 *   VF-G01: ExamWizard Step3 with 0 questions disables Publish & explains why
 *   VF-G02: ExamWizard Step2 displays V-SAT part labels in order (Part I = TRUE_FALSE /9, Part II = SINGLE_CHOICE /6)
 *   VF-G03: ExamWizard Step1 scoring profile dropdown shows only real DB profiles (no nonexistent VSAT_2026_RAW_150)
 */
import http from 'node:http';
import { spawn, spawnSync } from 'node:child_process';
import { mkdtempSync, writeFileSync, rmSync } from 'node:fs';
import { join, resolve } from 'node:path';
import { tmpdir } from 'node:os';
import { launchBrowser } from '../acceptance-harness/suites/helpers/web-helpers.mjs';

const MOCK_API_PORT = 18181;
const VITE_PORT = 15174;
const REPO_ROOT = resolve(import.meta.dirname, '..');
const WEB_ADMIN_DIR = join(REPO_ROOT, 'web-admin');

function startMockApiServer() {
  const server = http.createServer((req, res) => {
    res.setHeader('Access-Control-Allow-Origin', '*');
    res.setHeader('Access-Control-Allow-Methods', 'GET, POST, PUT, PATCH, DELETE, OPTIONS');
    res.setHeader('Access-Control-Allow-Headers', 'Content-Type, Authorization, Accept');
    res.setHeader('Content-Type', 'application/json; charset=utf-8');

    if (req.method === 'OPTIONS') {
      res.writeHead(204);
      res.end();
      return;
    }

    const url = new URL(req.url, `http://127.0.0.1:${MOCK_API_PORT}`);
    const path = url.pathname;

    if (path === '/api/v1/auth/me' && req.method === 'GET') {
      res.writeHead(200);
      res.end(JSON.stringify({
        success: true,
        data: {
          id: 1,
          email: 'admin@vsat.vn',
          fullName: 'Super Admin',
          role: 'SUPER_ADMIN',
          emailVerified: true
        }
      }));
      return;
    }

    if (path === '/api/v1/actuator/health' && req.method === 'GET') {
      res.writeHead(200);
      res.end(JSON.stringify({ status: 'UP' }));
      return;
    }

    if (path.match(/^\/api\/v1\/subjects\/\d+\/topics$/) && req.method === 'GET') {
      res.writeHead(200);
      res.end(JSON.stringify({ success: true, data: [] }));
      return;
    }

    if (path === '/api/v1/subjects' && req.method === 'GET') {
      res.writeHead(200);
      res.end(JSON.stringify({
        success: true,
        data: [
          { id: 1, code: 'MATH', name: 'Toán học' },
          { id: 2, code: 'ENG', name: 'Tiếng Anh' },
          { id: 3, code: 'PHY', name: 'Vật lí' },
          { id: 4, code: 'CHEM', name: 'Hóa học' },
          { id: 5, code: 'BIO', name: 'Sinh học' },
          { id: 6, code: 'HIS', name: 'Lịch sử' },
          { id: 7, code: 'GEO', name: 'Địa lí' },
          { id: 8, code: 'LIT', name: 'Ngữ văn' }
        ]
      }));
      return;
    }

    if (path === '/api/v1/admin/scoring-profiles' && req.method === 'GET') {
      res.writeHead(200);
      res.end(JSON.stringify({
        success: true,
        data: [
          {
            id: 1,
            code: 'VSAT_2026_DRAFT_SPEC_150',
            name: 'Quy chuẩn khảo sát V-SAT 2026 (Đặc tả nháp)',
            maxRawScore: 150,
            version: 1,
            isActive: true
          }
        ]
      }));
      return;
    }

    if (path === '/api/v1/admin/blueprints' && req.method === 'GET') {
      res.writeHead(200);
      res.end(JSON.stringify({
        success: true,
        data: [
          {
            id: 1,
            code: 'VSAT_2026_BP_MATH',
            name: 'Ma trận V-SAT Toán học chuẩn 2026',
            subjectId: 1,
            subjectCode: 'MATH',
            subjectName: 'Toán học',
            totalQuestions: 25,
            maxRawScore: 150,
            version: 1,
            cells: [
              { id: 1, topicId: 1, topicName: 'Phần I: Đúng / Sai', questionType: 'TRUE_FALSE', cognitiveLevel: 'UNDERSTANDING', difficulty: 'MEDIUM', questionCount: 9 },
              { id: 2, topicId: 2, topicName: 'Phần II: MCQ 4 lựa chọn', questionType: 'SINGLE_CHOICE', cognitiveLevel: 'RECOGNITION', difficulty: 'EASY', questionCount: 6 },
              { id: 3, topicId: 3, topicName: 'Phần III: Ghép hợp', questionType: 'MATCHING', cognitiveLevel: 'APPLICATION', difficulty: 'HARD', questionCount: 5 },
              { id: 4, topicId: 4, topicName: 'Phần IV: Trả lời ngắn', questionType: 'SHORT_ANSWER', cognitiveLevel: 'HIGH_APPLICATION', difficulty: 'VERY_HARD', questionCount: 5 }
            ]
          }
        ]
      }));
      return;
    }

    if (path === '/api/v1/admin/blueprints/1' && req.method === 'DELETE') {
      res.writeHead(409);
      res.end(JSON.stringify({
        success: false,
        error: {
          code: 'CONFLICT',
          message: 'Không thể xóa ma trận đang được sử dụng bởi đề thi'
        }
      }));
      return;
    }

    if (path === '/api/v1/admin/questions/import' && req.method === 'POST') {
      res.writeHead(500);
      res.end(JSON.stringify({
        success: false,
        error: {
          code: 'INTERNAL_ERROR',
          message: 'Lỗi máy chủ giả lập 500 khi phân tích file'
        }
      }));
      return;
    }

    if (path === '/api/v1/admin/exams' && req.method === 'GET') {
      res.writeHead(200);
      res.end(JSON.stringify({ success: true, data: { content: [], totalElements: 0 } }));
      return;
    }

    if (path === '/api/v1/admin/exams' && req.method === 'POST') {
      res.writeHead(201);
      res.end(JSON.stringify({
        success: true,
        data: {
          id: 99,
          examCode: 'VSAT_TEST_EMPTY_01',
          title: 'Đề kiểm tra 0 câu',
          subjectId: 1,
          questionCount: 0,
          durationMinutes: 90,
          status: 'DRAFT',
          scoringProfileCode: 'VSAT_2026_DRAFT_SPEC_150'
        }
      }));
      return;
    }

    if (path.match(/^\/api\/v1\/admin\/exams\/\d+\/questions$/) && req.method === 'GET') {
      res.writeHead(200);
      res.end(JSON.stringify({ success: true, data: [] }));
      return;
    }

    if (path === '/api/v1/admin/questions/picker' && req.method === 'GET') {
      res.writeHead(200);
      res.end(JSON.stringify({ success: true, data: { content: [] } }));
      return;
    }

    res.writeHead(200);
    res.end(JSON.stringify({ success: true, data: [] }));
  });

  return new Promise((resolvePromise) => {
    server.listen(MOCK_API_PORT, '127.0.0.1', () => resolvePromise(server));
  });
}

async function startViteServer() {
  const isWindows = process.platform === 'win32';
  const npxCmd = isWindows ? 'npx.cmd' : 'npx';
  const proc = spawn(
    npxCmd,
    ['vite', '--host', '127.0.0.1', '--port', String(VITE_PORT), '--strictPort'],
    {
      cwd: WEB_ADMIN_DIR,
      env: {
        ...process.env,
        VITE_API_URL: `http://127.0.0.1:${MOCK_API_PORT}/api/v1`,
        VITE_API_BASE_URL: `http://127.0.0.1:${MOCK_API_PORT}/api/v1`
      },
      stdio: 'pipe',
      shell: isWindows
    }
  );

  const probeUrl = `http://127.0.0.1:${VITE_PORT}/`;
  const startMs = Date.now();
  while (Date.now() - startMs < 25000) {
    try {
      const res = await fetch(probeUrl, { signal: AbortSignal.timeout(1000) });
      if (res.ok || res.status === 304) {
        return {
          url: probeUrl,
          stop: () => {
            try {
              if (isWindows && proc.pid) {
                spawnSync('taskkill', ['/PID', String(proc.pid), '/T', '/F'], { stdio: 'ignore' });
              } else {
                proc.kill('SIGTERM');
              }
            } catch {}
          }
        };
      }
    } catch {
      await new Promise(r => setTimeout(r, 400));
    }
  }
  try { proc.kill('SIGKILL'); } catch {}
  throw new Error('Vite server failed to start');
}

function assert(cond, msg) {
  if (!cond) throw new Error(msg);
}

async function waitForCondition(pageInstance, expression, timeoutMs = 8000, label = 'condition') {
  const start = Date.now();
  while (Date.now() - start < timeoutMs) {
    try {
      const ok = await pageInstance.evaluate(expression);
      if (ok) return true;
    } catch {}
    await new Promise(r => setTimeout(r, 200));
  }
  throw new Error(`Timeout waiting for ${label}`);
}

const results = [];
let server = null;
let vite = null;
let page = null;
const tempDir = mkdtempSync(join(tmpdir(), 'vsat-ui-verify-'));

try {
  server = await startMockApiServer();
  vite = await startViteServer();
  page = await launchBrowser();

  await page.navigate(vite.url);
  await page.evaluate(`(() => {
    localStorage.setItem('vsat_access_token', 'mock_admin_jwt');
    localStorage.setItem('vsat_refresh_token', 'mock_admin_refresh');
    localStorage.setItem('vsat_auth_user', JSON.stringify({
      id: 1,
      email: 'admin@vsat.vn',
      fullName: 'Super Admin',
      role: 'SUPER_ADMIN',
      emailVerified: true
    }));
  })()`);
  await page.navigate(vite.url);
  await page.waitForSelector('aside nav button', 12000);

  // 1. VF-G03: Step1 Scoring Profile dropdown only shows real DB profiles
  await page.switchTab('create-exam');
  await page.waitForSelector('select[aria-label="Quy chuẩn chấm điểm"]', 10000);
  await new Promise(r => setTimeout(r, 500));
  const profileOptions = await page.evaluate(`(() => {
    const sel = document.querySelector('select[aria-label="Quy chuẩn chấm điểm"]');
    return sel ? Array.from(sel.options).map(o => ({ value: o.value, text: o.text })) : [];
  })()`);
  assert(profileOptions.length === 1, `VF-G03: expected 1 scoring profile, got ${profileOptions.length}`);
  assert(profileOptions[0].value === 'VSAT_2026_DRAFT_SPEC_150', `VF-G03: expected VSAT_2026_DRAFT_SPEC_150, got ${profileOptions[0].value}`);
  assert(!profileOptions.some(o => o.value === 'VSAT_2026_RAW_150'), 'VF-G03: must NOT contain nonexistent VSAT_2026_RAW_150');
  results.push({ id: 'VF-G03', status: 'PASS', detail: profileOptions[0].value });

  // 2. VF-G02: Step2 part labels in exact V-SAT 2026 order (Part I = TRUE_FALSE /9, Part II = SINGLE_CHOICE /6)
  await page.evaluate(`(() => {
    const btns = Array.from(document.querySelectorAll('button'));
    const nextBtn = btns.find(b => b.innerText.includes('Tiếp tục'));
    if (nextBtn) nextBtn.click();
  })()`);
  await waitForCondition(
    page,
    `document.body.innerText.includes('Phần I: Đúng / Sai (TRUE_FALSE)')`,
    8000,
    'ExamWizard Step 2 part labels'
  );
  const step2Text = await page.evaluate(`document.body.innerText`);
  const idxPart1 = step2Text.indexOf('Phần I: Đúng / Sai (TRUE_FALSE)');
  const idxPart2 = step2Text.indexOf('Phần II: Trắc nghiệm 4 lựa chọn (SINGLE_CHOICE)');
  const idxPart3 = step2Text.indexOf('Phần III: Ghép hợp (MATCHING)');
  const idxPart4 = step2Text.indexOf('Phần IV: Điền số / Trả lời ngắn (SHORT_ANSWER)');
  assert(idxPart1 >= 0 && idxPart2 > idxPart1 && idxPart3 > idxPart2 && idxPart4 > idxPart3,
    'VF-G02: Part labels must appear in exact order TF -> MCQ -> MATCHING -> SHORT_ANSWER');
  assert(step2Text.includes('0/9 câu') && step2Text.includes('0/6 câu') && step2Text.includes('0/5 câu'),
    'VF-G02: Target counts 9/6/5/5 must be shown');
  results.push({ id: 'VF-G02', status: 'PASS', detail: 'Parts I-IV ordered TF(9) -> SC(6) -> MATCH(5) -> SA(5)' });

  // 3. VF-G01: Step3 with 0 questions disables Publish & shows warning reason
  await page.evaluate(`(() => {
    const btns = Array.from(document.querySelectorAll('button'));
    const nextBtn = btns.find(b => b.innerText.includes('Tiếp tục'));
    if (nextBtn) nextBtn.click();
  })()`);
  await page.waitForSelector('#step3-publish-reason', 8000);
  const step3Check = await page.evaluate(`(() => {
    const reason = document.querySelector('#step3-publish-reason');
    const pubBtn = Array.from(document.querySelectorAll('button')).find(b => b.innerText.includes('XUẤT BẢN ĐỀ THI V-SAT'));
    const text = document.body.innerText;
    return {
      hasReason: Boolean(reason),
      disabled: Boolean(pubBtn && pubBtn.disabled),
      hasZeroBadge: text.includes('0 / 25 câu'),
      noFakeFullBadge: !text.includes('Đầy đủ 25 câu · 150 điểm')
    };
  })()`);
  assert(step3Check.hasReason && step3Check.disabled && step3Check.hasZeroBadge && step3Check.noFakeFullBadge,
    `VF-G01: Step3 0-question guard failed: ${JSON.stringify(step3Check)}`);
  results.push({ id: 'VF-G01', status: 'PASS', detail: 'Publish disabled, 0/25 badge and reason shown' });

  // 4. VF-D07: Import HTTP 500 displays error alert, no fake success
  await page.switchTab('import-questions');
  await page.waitForSelector('input[type="file"]', 8000);
  const sampleFile = join(tempDir, 'vf_d07_sample.json');
  writeFileSync(sampleFile, JSON.stringify([{ questionText: 'Test' }]), 'utf8');
  const doc = await page.send('DOM.getDocument', { depth: -1 });
  const fileNode = await page.send('DOM.querySelector', {
    nodeId: doc.root.nodeId,
    selector: 'input[type="file"]'
  });
  await page.send('DOM.setFileInputFiles', {
    nodeId: fileNode.nodeId,
    files: [sampleFile]
  });
  await new Promise(r => setTimeout(r, 400));
  await page.evaluate(`(() => {
    const btns = Array.from(document.querySelectorAll('button'));
    const previewBtn = btns.find(b => b.innerText.includes('Kiểm tra trước dữ liệu'));
    if (previewBtn) previewBtn.click();
  })()`);
  await waitForCondition(
    page,
    `document.body.innerText.includes('Đã xảy ra lỗi')`,
    8000,
    'Import HTTP 500 error alert'
  );
  const importText = await page.evaluate(`document.body.innerText`);
  assert(importText.includes('Đã xảy ra lỗi') && importText.includes('Lỗi máy chủ giả lập 500'),
    'VF-D07: Import HTTP 500 error message must be rendered');
  assert(!importText.includes('Import câu hỏi thành công'),
    'VF-D07: Must NOT fake success when backend returns 500');
  results.push({ id: 'VF-D07', status: 'PASS', detail: 'HTTP 500 error rendered without fake success' });

  // 5. VF-E05: Delete in-use blueprint HTTP 409 displays error & keeps blueprint
  await page.switchTab('blueprints');
  await waitForCondition(
    page,
    `(() => {
      const btn = Array.from(document.querySelectorAll('button')).find(b => b.innerText.includes('Chỉnh sửa ma trận'));
      return Boolean(btn && !btn.disabled && document.body.innerText.includes('VSAT_2026_BP_MATH'));
    })()`,
    10000,
    'Blueprints page loaded with edit button enabled'
  );
  const clickedEdit = await page.evaluate(`(() => {
    const btns = Array.from(document.querySelectorAll('button'));
    const editBtn = btns.find(b => b.innerText.includes('Chỉnh sửa ma trận'));
    if (!editBtn) return false;
    editBtn.click();
    return true;
  })()`);
  assert(clickedEdit, 'VF-E05: Could not find "Chỉnh sửa ma trận" button');

  await waitForCondition(
    page,
    `Array.from(document.querySelectorAll('button')).some(b => b.innerText.includes('Xóa ma trận này'))`,
    8000,
    'Blueprint edit modal with delete button'
  );
  const clickedDelete = await page.evaluate(`(() => {
    const btns = Array.from(document.querySelectorAll('button'));
    const delBtn = btns.find(b => b.innerText.includes('Xóa ma trận này'));
    if (!delBtn) return false;
    delBtn.click();
    return true;
  })()`);
  assert(clickedDelete, 'VF-E05: Could not find "Xóa ma trận này" button');

  // Wait for custom React confirmation dialog ([role="dialog"]) and click "Xóa ma trận"
  await waitForCondition(
    page,
    `Array.from(document.querySelectorAll('[role="dialog"]')).some(dialog =>
      Array.from(dialog.querySelectorAll('button')).some(b => b.innerText.trim() === 'Xóa ma trận')
    )`,
    8000,
    'Custom confirmation dialog for blueprint deletion'
  );
  const clickedConfirm = await page.evaluate(`(() => {
    const dialogs = Array.from(document.querySelectorAll('[role="dialog"]'));
    for (const dialog of dialogs) {
      const confirmBtn = Array.from(dialog.querySelectorAll('button')).find(
        b => b.innerText.trim() === 'Xóa ma trận'
      );
      if (confirmBtn) {
        confirmBtn.click();
        return true;
      }
    }
    return false;
  })()`);
  assert(clickedConfirm, 'VF-E05: Could not click "Xóa ma trận" inside confirmation dialog');

  await waitForCondition(
    page,
    `document.body.innerText.includes('Không thể xóa ma trận đang được sử dụng bởi đề thi')`,
    8000,
    'HTTP 409 conflict message after confirming blueprint deletion'
  );
  const bpText = await page.evaluate(`document.body.innerText`);
  assert(bpText.includes('Không thể xóa ma trận đang được sử dụng bởi đề thi'),
    'VF-E05: 409 Conflict message must appear in modal');
  assert(bpText.includes('VSAT_2026_BP_MATH'),
    'VF-E05: In-use blueprint must remain in page list');
  results.push({ id: 'VF-E05', status: 'PASS', detail: '409 Conflict error shown and blueprint preserved' });

  console.log('=== V-SAT MANUAL UI VERIFICATION (5/5 PASS) ===');
  for (const r of results) {
    console.log(`PASS ${r.id}: ${r.detail}`);
  }
} finally {
  if (page) await page.close();
  if (vite) vite.stop();
  if (server) {
    if (typeof server.closeAllConnections === 'function') server.closeAllConnections();
    server.close();
  }
  try { rmSync(tempDir, { recursive: true, force: true }); } catch {}
}
process.exit(0);
