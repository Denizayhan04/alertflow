// PERF-5: panel API'si 20 eşzamanlı kullanıcıda isteklerin %95'ine 1 sn içinde yanıt verir.
// Kurulumda bir kez giriş yapılır (giriş istek sınırına takılmamak için); oturum çerezi tüm sanal kullanıcılarca kullanılır.
//   BASE_URL=http://localhost:8090 PERF_EMAIL=perf-sup@example.test PERF_PASSWORD=... k6 run scripts/k6/panel.js
import http from 'k6/http'
import { check, sleep } from 'k6'

const BASE_URL = __ENV.BASE_URL || 'http://localhost:8090'

export const options = {
  vus: 20,
  duration: '60s',
  thresholds: {
    http_req_failed: ['rate<0.01'],
    http_req_duration: ['p(95)<1000'],
    checks: ['rate==1'],
  },
}

export function setup() {
  if (!__ENV.PERF_EMAIL || !__ENV.PERF_PASSWORD) throw new Error('PERF_EMAIL ve PERF_PASSWORD gerekli')
  const jar = http.cookieJar()
  http.get(`${BASE_URL}/api/v1/auth/me`) // XSRF-TOKEN çerezi
  const xsrf = jar.cookiesForURL(BASE_URL)['XSRF-TOKEN'][0]
  const res = http.post(
    `${BASE_URL}/api/v1/auth/login`,
    JSON.stringify({ email: __ENV.PERF_EMAIL, password: __ENV.PERF_PASSWORD }),
    { headers: { 'Content-Type': 'application/json', 'X-XSRF-TOKEN': xsrf } },
  )
  if (res.status !== 200) throw new Error(`Giriş başarısız: ${res.status}`)
  return { cookies: jar.cookiesForURL(BASE_URL) }
}

export default function (data) {
  const jar = http.cookieJar()
  for (const [name, values] of Object.entries(data.cookies)) jar.set(BASE_URL, name, values[0])
  const responses = http.batch([
    ['GET', `${BASE_URL}/api/v1/incidents?filter=all&page=0&size=25`],
    ['GET', `${BASE_URL}/api/v1/history/incidents`],
    ['GET', `${BASE_URL}/api/v1/history/summary`],
  ])
  for (const r of responses) check(r, { '200': (x) => x.status === 200 })
  sleep(1)
}
