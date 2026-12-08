// PERF-4: saniyede 10 webhook isteği 60 sn boyunca (600 istek); hepsi kabul edilir, %95'i 500 ms içinde yanıtlanır.
// Servis başına dakikada 60 istek sınırı (FR-4.13.7) aşılmasın diye istekler 50 servisin anahtarına dağıtılır.
//   BASE_URL=http://localhost:8090 PERF_KEY_PREFIX=... k6 run scripts/k6/webhook.js
// Anahtarlar seed-history.sql'deki gibi <PERF_KEY_PREFIX>-1 ... -50. info alarmı olay açar ama bildirim göndermez.
import http from 'k6/http'
import { check } from 'k6'

const BASE_URL = __ENV.BASE_URL || 'http://localhost:8090'
const PREFIX = __ENV.PERF_KEY_PREFIX
const SERVICES = Number(__ENV.PERF_SERVICES || 50)

export const options = {
  scenarios: {
    webhook: { executor: 'constant-arrival-rate', rate: 10, timeUnit: '1s', duration: '60s', preAllocatedVUs: 20, maxVUs: 50 },
  },
  thresholds: {
    http_req_failed: ['rate==0'],
    http_req_duration: ['p(95)<500'],
    checks: ['rate==1'],
  },
}

export function setup() {
  if (!PREFIX) throw new Error('PERF_KEY_PREFIX ortam değişkeni gerekli')
}

export default function () {
  const n = (__ITER % SERVICES) + 1
  const body = JSON.stringify({
    dedupKey: `k6-${__VU}-${__ITER}`,
    title: 'k6 yük testi',
    severity: 'info',
    status: 'firing',
  })
  const res = http.post(`${BASE_URL}/api/v1/webhooks/generic`, body, {
    headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${PREFIX}-${n}` },
  })
  check(res, { 'kabul edildi (202)': (r) => r.status === 202 })
}
