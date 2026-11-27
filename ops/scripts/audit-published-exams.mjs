#!/usr/bin/env node
/**
 * Read-only audit script for PUBLISHED exams against V-SAT 2026 rules.
 * Usage:
 *   DATABASE_URL="postgres://..." node ops/scripts/audit-published-exams.mjs [--strict]
 *   node ops/scripts/audit-published-exams.mjs --docker <container> <user> <db> [--strict]
 */
import { spawnSync } from 'node:child_process';
import { readFileSync } from 'node:fs';
import { resolve } from 'node:path';

const args = process.argv.slice(2);
const strict = args.includes('--strict');
const dockerIdx = args.indexOf('--docker');
const sqlPath = resolve(import.meta.dirname, 'audit-published-exams.sql');
const sql = readFileSync(sqlPath, 'utf8');

let proc;
if (dockerIdx !== -1) {
  const container = args[dockerIdx + 1] || 'vsat-clean-pg';
  const dbUser = args[dockerIdx + 2] || 'vsat_clean';
  const dbName = args[dockerIdx + 3] || 'vsat_compass_acceptance';
  proc = spawnSync(
    'docker',
    ['exec', '-i', container, 'psql', '-U', dbUser, '-d', dbName, '-v', 'ON_ERROR_STOP=1', '-t', '-A', '-F', '|'],
    { input: sql, encoding: 'utf8' }
  );
} else if (process.env.DATABASE_URL) {
  proc = spawnSync(
    'psql',
    [process.env.DATABASE_URL, '-v', 'ON_ERROR_STOP=1', '-t', '-A', '-F', '|'],
    { input: sql, encoding: 'utf8' }
  );
} else {
  console.error('Missing connection target. Provide DATABASE_URL or --docker <container> <user> <db>.');
  process.exit(2);
}

if (proc.status !== 0) {
  console.error('Audit query failed:', proc.stderr || proc.stdout);
  process.exit(proc.status || 1);
}

const lines = (proc.stdout || '')
  .split(/\r?\n/)
  .map(l => l.trim())
  .filter(Boolean);

let nonCompliant = 0;
console.log(`Audited PUBLISHED exams: ${lines.length}`);
for (const line of lines) {
  const [id, code, subj, count, mix, totalScore, duration, profile, sections, violationsRaw] = line.split('|');
  const violations = violationsRaw ? violationsRaw.replace(/^\{|\}$/g, '').split(',').filter(Boolean) : [];
  const status = violations.length === 0 ? 'COMPLIANT' : `NON_COMPLIANT (${violations.join(', ')})`;
  if (violations.length > 0) nonCompliant++;
  console.log(`- [${id}] ${code} (${subj}) | Q=${count} (${mix}) | Raw=${totalScore} | ${duration}m | Profile=${profile || 'NULL'} | Sections=${sections} -> ${status}`);
}

console.log(`Summary: ${lines.length - nonCompliant}/${lines.length} compliant, ${nonCompliant} non-compliant.`);
if (strict && nonCompliant > 0) {
  process.exit(1);
}
