import http from 'k6/http';
import { check, sleep } from 'k6';

const json = { headers: { 'Content-Type': 'application/json' } };
const ORDERS = 10;

export const options = {
  vus: 1,
  iterations: 1,
  thresholds: { checks: ['rate==1'] },
};

export default function () {
  const product = http.post('http://localhost:8081/api/v1/products', JSON.stringify({
    name: 'Circuit demo', price: 500.00,
    saleStartsAt: '2026-01-01T00:00:00Z', saleEndsAt: '2030-01-01T00:00:00Z',
  }), json).json();
  http.put(`http://localhost:8082/api/v1/inventory/${product.id}`, JSON.stringify({ quantity: ORDERS }), json);

  const user = JSON.stringify({ username: `k6-${Date.now()}`, password: 'load-test-password' });
  http.post('http://localhost:8083/api/v1/auth/register', user, json);
  const token = http.post('http://localhost:8083/api/v1/auth/login', user, json).json('token');
  const auth = { Authorization: `Bearer ${token}` };

  http.put('http://localhost:8083/simulator/mode?value=DOWN');
  try {
    const ids = [];
    for (let i = 0; i < ORDERS; i++) {
      ids.push(http.post('http://localhost:8083/api/v1/orders',
        JSON.stringify({ productId: product.id, quantity: 1 }),
        { headers: { ...auth, 'Content-Type': 'application/json', 'Idempotency-Key': `demo-${Date.now()}-${i}` } }).json('id'));
    }

    let sawOpen = false;
    let statuses = [];
    for (let i = 0; i < 120; i++) {
      sleep(0.5);
      if (http.get('http://localhost:8083/api/v1/payments/circuit').json('state') === 'OPEN') sawOpen = true;
      statuses = ids.map((id) => http.get(`http://localhost:8083/api/v1/orders/${id}`, { headers: auth }).json('status'));
      if (statuses.every((s) => s === 'PAYMENT_FAILED')) break;
    }
    const stock = http.get(`http://localhost:8082/api/v1/inventory/${product.id}`).json();

    check(null, {
      'circuit breaker opened': () => sawOpen,
      'all orders are PAYMENT_FAILED': () => statuses.every((s) => s === 'PAYMENT_FAILED'),
      'all stock was returned': () => stock.available === ORDERS && stock.reserved === 0,
    });
  } finally {
    http.put('http://localhost:8083/simulator/mode?value=NORMAL');
  }
}
