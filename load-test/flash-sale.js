import http from 'k6/http';
import { check, sleep } from 'k6';
import exec from 'k6/execution';
import { Counter } from 'k6/metrics';

const STOCK = 100;
const reserved = new Counter('orders_confirmed');
const rejected = new Counter('orders_rejected');
const unexpected = new Counter('orders_unexpected');
const stockCorrect = new Counter('stock_correct');

// 409 is an expected answer once stock runs out
http.setResponseCallback(http.expectedStatuses({ min: 200, max: 299 }, 409));

export const options = {
  scenarios: {
    rush: { executor: 'shared-iterations', vus: 200, iterations: 1000, maxDuration: '2m' },
  },
  thresholds: {
    orders_confirmed: [`count==${STOCK}`],
    orders_unexpected: ['count==0'],
    stock_correct: ['count==1'],
  },
};

const json = { headers: { 'Content-Type': 'application/json' } };

export function setup() {
  const product = http.post('http://localhost:8081/api/v1/products', JSON.stringify({
    name: 'Load test phone', price: 999.00,
    saleStartsAt: '2026-01-01T00:00:00Z', saleEndsAt: '2030-01-01T00:00:00Z',
  }), json);
  if (product.status !== 201) exec.test.abort(`Product creation failed: ${product.status}`);
  const id = product.json('id');
  const stock = http.put(`http://localhost:8082/api/v1/inventory/${id}`,
    JSON.stringify({ quantity: STOCK }), json);
  if (stock.status !== 200) exec.test.abort(`Stock setup failed: ${stock.status}`);
  const user = JSON.stringify({ username: `k6-${Date.now()}`, password: 'load-test-password' });
  http.post('http://localhost:8083/api/v1/auth/register', user, json);
  const token = http.post('http://localhost:8083/api/v1/auth/login', user, json).json('token');
  return { id, token, run: Date.now() };
}

export default function (data) {
  const res = http.post('http://localhost:8083/api/v1/orders',
    JSON.stringify({ productId: data.id, quantity: 1 }),
    { headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${data.token}`,
      'Idempotency-Key': `${data.run}-${exec.scenario.iterationInTest}` } });
  let status = 'NOT_ACCEPTED';
  if (res.status === 202) {
    const url = `http://localhost:8083/api/v1/orders/${res.json('id')}`;
    status = 'PENDING';
    for (let i = 0; i < 120 && (status === 'PENDING' || status === 'RESERVED'); i++) {
      sleep(0.5);
      const poll = http.get(url, { headers: { Authorization: `Bearer ${data.token}` } });
      if (poll.status === 200) status = poll.json('status');
    }
  }
  if (status === 'CONFIRMED') reserved.add(1);
  else if (status === 'REJECTED') rejected.add(1);
  else {
    unexpected.add(1);
    if (exec.vu.iterationInScenario === 0) console.warn(`status=${res.status} order=${status} ${res.error || ''}`);
  }
}

export function teardown(data) {
  const res = http.get(`http://localhost:8082/api/v1/inventory/${data.id}`);
  const ok = check(res, {
    'available is 0': (r) => r.json('available') === 0,
    'reserved equals stock': (r) => r.json('reserved') === STOCK,
  });
  if (ok) stockCorrect.add(1);
}
