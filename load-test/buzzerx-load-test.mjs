/**
 * BuzzerX Load Test Script (Node 22+)
 * Simulates 500 concurrent participants registering, being approved, and pressing the buzzer simultaneously.
 *
 * Usage:
 *   BASE_URL=http://localhost:8080 ADMIN_EMAIL=admin@buzzerx.local ADMIN_PASSWORD=Admin@12345! node load-test/buzzerx-load-test.mjs
 */
const BASE_URL = process.env.BASE_URL || 'http://localhost:8080';
const ADMIN_EMAIL = process.env.ADMIN_EMAIL || 'admin@buzzerx.local';
const ADMIN_PASSWORD = process.env.ADMIN_PASSWORD || 'Admin@12345!';
const PARTICIPANT_COUNT = Number(process.env.PARTICIPANTS || 500);

async function req(path, opts = {}) {
  const res = await fetch(`${BASE_URL}${path}`, {
    ...opts,
    headers: { 'Content-Type': 'application/json', ...(opts.headers || {}) },
  });
  const text = await res.text();
  let json = null;
  try { json = text ? JSON.parse(text) : null; } catch {}
  if (!res.ok) throw new Error(`${opts.method || 'GET'} ${path} -> ${res.status}: ${text}`);
  return json;
}

async function run() {
  console.log(`==> BuzzerX Load Test: ${PARTICIPANT_COUNT} simulated participants against ${BASE_URL}`);
  const adminAuth = await req('/api/auth/login', {
    method: 'POST',
    body: JSON.stringify({ email: ADMIN_EMAIL, password: ADMIN_PASSWORD }),
  });
  const adminHdr = { Authorization: `Bearer ${adminAuth.token}` };

  const stamp = Date.now();
  const comp = await req('/api/admin/competitions', {
    method: 'POST',
    headers: adminHdr,
    body: JSON.stringify({
      name: `Load Test ${stamp}`,
      code: `LT${String(stamp).slice(-6)}`,
      defaultBuzzerMode: 'MANUAL_CONTROL',
      defaultMaxWinners: PARTICIPANT_COUNT,
    }),
  });
  const round = await req(`/api/admin/competitions/${comp.id}/rounds`, {
    method: 'POST',
    headers: adminHdr,
    body: JSON.stringify({
      name: 'Concurrency Stress Round',
      buzzerMode: 'MANUAL_CONTROL',
      maxAcceptedPresses: PARTICIPANT_COUNT,
    }),
  });

  console.log(`==> Created competition #${comp.id} & round #${round.id}. Registering participants...`);
  const users = [];
  for (let i = 0; i < PARTICIPANT_COUNT; i += 25) {
    const batch = [];
    for (let j = i; j < Math.min(i + 25, PARTICIPANT_COUNT); j++) {
      batch.push((async () => {
        const reg = await req('/api/auth/register', {
          method: 'POST',
          body: JSON.stringify({
            fullName: `Load User ${j}`,
            email: `load_${stamp}_${j}@buzzerx.test`,
            password: 'Password@123',
            studentId: `LT${stamp}-${j}`,
            department: ['CSE', 'ECE', 'MECH', 'EEE'][j % 4],
          }),
        });
        await req(`/api/admin/participants/${reg.user.id}/approve`, { method: 'POST', headers: adminHdr });
        users.push(reg);
      })());
    }
    await Promise.all(batch);
  }

  console.log(`==> Enabling all buzzers for round #${round.id}...`);
  await req(`/api/admin/rounds/${round.id}/buzzer/enable-all`, { method: 'POST', headers: adminHdr });

  console.log(`==> Firing ${users.length} simultaneous buzzer presses...`);
  const t0 = performance.now();
  const results = await Promise.allSettled(
    users.map((u, idx) =>
      req('/api/buzzer/press', {
        method: 'POST',
        headers: { Authorization: `Bearer ${u.token}` },
        body: JSON.stringify({
          roundId: round.id,
          idempotencyKey: `lt-${stamp}-${idx}`,
          clientEventTimeMs: Date.now(),
        }),
      })
    )
  );
  const elapsed = (performance.now() - t0).toFixed(1);

  const fulfilled = results.filter((r) => r.status === 'fulfilled').map((r) => r.value);
  const accepted = fulfilled.filter((r) => r.accepted);
  const rejected = fulfilled.filter((r) => !r.accepted);
  const failed = results.filter((r) => r.status === 'rejected');
  const seqSet = new Set(accepted.map((a) => a.roundPressSequence));

  console.log(`==> Finished in ${elapsed} ms`);
  console.log(`    Accepted: ${accepted.length}`);
  console.log(`    Rejected: ${rejected.length}`);
  console.log(`    Errors:   ${failed.length}`);
  console.log(`    Unique Round Press Sequences: ${seqSet.size} (expected ${accepted.length})`);
}

run().catch((err) => {
  console.error('Load test failed:', err);
  process.exit(1);
});
