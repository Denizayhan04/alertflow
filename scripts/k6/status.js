// PERF-6: durum sayfası 200 eşzamanlı ziyaretçide isteklerin %99'u hatasız, %95'i 2 sn içinde.
//   BASE_URL=http://localhost:8090 k6 run scripts/k6/status.js
import http from 'k6/http'
import { check, sleep } from 'k6'

const BASE_URL = __ENV.BASE_URL || 'http://localhost:8090'

export const options = {
  vus: 200,
  duration: '60s',
  thresholds: {
    http_req_failed: ['rate<0.01'],
    http_req_duration: ['p(95)<2000'],
  },
}

export default function () {
  const res = http.get(`${BASE_URL}/api/v1/public/status`)
  check(res, { '200': (r) => r.status === 200 })
  sleep(1)
}
