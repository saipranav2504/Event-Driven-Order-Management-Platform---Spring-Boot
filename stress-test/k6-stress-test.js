import http from 'k6/http';
import { check, sleep, group } from 'k6';
import { Counter, Rate, Trend } from 'k6/metrics';
import { textSummary } from 'https://jslib.k6.io/k6-summary/0.1.0/index.js';

// ─── Custom Metrics ──────────────────────────────────────────────────────────
const orderCreated       = new Counter('orders_created');
const orderCreateErrors  = new Rate('order_creation_error_rate');
const orderCreateLatency = new Trend('order_create_latency_ms', true);
const inventoryReadTime  = new Trend('inventory_read_time_ms', true);
const paymentReadTime    = new Trend('payment_read_time_ms', true);
const notifReadTime      = new Trend('notification_read_time_ms', true);
const ordersListTime     = new Trend('orders_list_time_ms', true);

// ─── Configuration ───────────────────────────────────────────────────────────
const BASE_URL_ORDER        = __ENV.ORDER_URL        || 'http://localhost:8081';
const BASE_URL_INVENTORY    = __ENV.INVENTORY_URL    || 'http://localhost:8082';
const BASE_URL_PAYMENT      = __ENV.PAYMENT_URL      || 'http://localhost:8083';
const BASE_URL_NOTIFICATION = __ENV.NOTIFICATION_URL || 'http://localhost:8084';

// ─── Test Scenario (selected via SCENARIO env var) ───────────────────────────
const scenario = __ENV.SCENARIO || 'load';

const scenarioConfigs = {
  smoke: {
    stages: [
      { duration: '10s', target: 3 },
      { duration: '20s', target: 5 },
      { duration: '10s', target: 0 },
    ],
  },
  load: {
    stages: [
      { duration: '15s', target: 25 },
      { duration: '30s', target: 50 },
      { duration: '1m',  target: 50 },
      { duration: '15s', target: 0 },
    ],
  },
  stress: {
    stages: [
      { duration: '20s', target: 50 },
      { duration: '30s', target: 100 },
      { duration: '30s', target: 150 },
      { duration: '1m',  target: 200 },
      { duration: '20s', target: 0 },
    ],
  },
  spike: {
    stages: [
      { duration: '10s', target: 10 },
      { duration: '5s',  target: 300 },
      { duration: '30s', target: 300 },
      { duration: '5s',  target: 10 },
      { duration: '20s', target: 0 },
    ],
  },
  endurance: {
    stages: [
      { duration: '20s', target: 50 },
      { duration: '4m',  target: 50 },
      { duration: '20s', target: 0 },
    ],
  },
};

const activeConfig = scenarioConfigs[scenario] || scenarioConfigs.load;

export const options = {
  stages: activeConfig.stages,
  thresholds: {
    order_creation_error_rate: ['rate<0.10'],
    order_create_latency_ms: ['p(95)<5000'],
    inventory_read_time_ms: ['p(95)<5000'],
  },
  noConnectionReuse: false,
  userAgent: 'k6-stress-test/1.0',
};

// ─── Product catalog for realistic order generation ──────────────────────────
const PRODUCTS = [
  { sku: 'LAPTOP-14',      unitPricePaise: 7500000, maxQty: 2 },
  { sku: 'KEYBOARD-MECH',  unitPricePaise: 850000,  maxQty: 5 },
  { sku: 'MOUSE-WL',       unitPricePaise: 250000,  maxQty: 5 },
];

function randomInt(min, max) {
  return Math.floor(Math.random() * (max - min + 1)) + min;
}

function generateOrder() {
  const shuffled = PRODUCTS.slice().sort(() => 0.5 - Math.random());
  const numItems = randomInt(1, 3);
  const items = shuffled.slice(0, numItems).map(p => ({
    sku: p.sku,
    quantity: randomInt(1, p.maxQty),
    unitPricePaise: p.unitPricePaise,
  }));

  return {
    customerId: `stress-${__VU}-${__ITER}`,
    items: items,
  };
}

// ─── Main Test Function ──────────────────────────────────────────────────────
export default function () {

  // ── 1. Create Order (Primary metric) ───────────────────────────────────────
  group('Create Order', function () {
    const payload = JSON.stringify(generateOrder());
    const params = {
      headers: { 'Content-Type': 'application/json' },
      tags: { name: 'POST_create_order' },
    };

    const res = http.post(`${BASE_URL_ORDER}/api/orders`, payload, params);

    const success = check(res, {
      'order created (202)': (r) => r.status === 202,
      'has order id': (r) => {
        try { return JSON.parse(r.body).id != null; }
        catch (e) { return false; }
      },
      'status is PENDING': (r) => {
        try { return JSON.parse(r.body).status === 'PENDING'; }
        catch (e) { return false; }
      },
    });

    orderCreateLatency.add(res.timings.duration);

    if (success) {
      orderCreated.add(1);
      orderCreateErrors.add(0);
    } else {
      orderCreateErrors.add(1);
    }
  });

  // ── 2. List Orders (tests MongoDB read under load) ─────────────────────────
  group('List Orders', function () {
    const res = http.get(`${BASE_URL_ORDER}/api/orders`, {
      tags: { name: 'GET_list_orders' },
    });

    check(res, {
      'orders list (200)': (r) => r.status === 200,
    });

    ordersListTime.add(res.timings.duration);
  });

  // ── 3. Read Inventory ──────────────────────────────────────────────────────
  group('Read Inventory', function () {
    const res = http.get(`${BASE_URL_INVENTORY}/api/stock`, {
      tags: { name: 'GET_stock' },
    });

    check(res, {
      'inventory read (200)': (r) => r.status === 200,
      'has stock items': (r) => {
        try { return JSON.parse(r.body).length > 0; }
        catch (e) { return false; }
      },
    });

    inventoryReadTime.add(res.timings.duration);
  });

  // ── 4. List Payments ───────────────────────────────────────────────────────
  group('List Payments', function () {
    const res = http.get(`${BASE_URL_PAYMENT}/api/payments`, {
      tags: { name: 'GET_payments' },
    });

    check(res, {
      'payments read (200)': (r) => r.status === 200,
    });

    paymentReadTime.add(res.timings.duration);
  });

  // ── 5. List Notifications ──────────────────────────────────────────────────
  group('List Notifications', function () {
    const res = http.get(`${BASE_URL_NOTIFICATION}/api/notifications`, {
      tags: { name: 'GET_notifications' },
    });

    check(res, {
      'notifications read (200)': (r) => r.status === 200,
    });

    notifReadTime.add(res.timings.duration);
  });

  // Brief pause between iterations to simulate realistic user think time
  sleep(randomInt(2, 5) / 10);
}

// ─── Saga Verification (runs once at end of test) ────────────────────────────
export function teardown(data) {
  // Give the saga 10 seconds to process remaining orders
  sleep(10);

  // Check how many orders reached terminal states
  const res = http.get(`${BASE_URL_ORDER}/api/orders`);
  if (res.status === 200) {
    try {
      const orders = JSON.parse(res.body);
      // Filter orders created by this stress test
      const stressOrders = orders.filter(o => o.customerId && o.customerId.startsWith('stress-'));
      const confirmed = stressOrders.filter(o => o.status === 'CONFIRMED').length;
      const cancelled = stressOrders.filter(o => o.status === 'CANCELLED').length;
      const pending   = stressOrders.filter(o => o.status === 'PENDING').length;
      const reserved  = stressOrders.filter(o => o.status === 'INVENTORY_RESERVED').length;
      const total     = stressOrders.length;

      console.log(`\n════════════════════════════════════════════════════════`);
      console.log(`  SAGA COMPLETION REPORT (post-test verification)`);
      console.log(`════════════════════════════════════════════════════════`);
      console.log(`  Total stress-test orders:  ${total}`);
      console.log(`  ✅ CONFIRMED:              ${confirmed}  (${total > 0 ? ((confirmed/total)*100).toFixed(1) : 0}%)`);
      console.log(`  ❌ CANCELLED:              ${cancelled}  (${total > 0 ? ((cancelled/total)*100).toFixed(1) : 0}%)`);
      console.log(`  ⏳ PENDING:                ${pending}    (${total > 0 ? ((pending/total)*100).toFixed(1) : 0}%)`);
      console.log(`  📦 INVENTORY_RESERVED:     ${reserved}   (${total > 0 ? ((reserved/total)*100).toFixed(1) : 0}%)`);
      console.log(`  Saga completion rate:      ${total > 0 ? (((confirmed + cancelled)/total)*100).toFixed(1) : 0}%`);
      console.log(`════════════════════════════════════════════════════════\n`);
    } catch (e) {
      console.log(`Failed to parse saga report: ${e}`);
    }
  }
}

// ─── Summary Handler ─────────────────────────────────────────────────────────
export function handleSummary(data) {
  const jsonPath = `results-${scenario}.json`;
  return {
    [jsonPath]: JSON.stringify(data, null, 2),
    stdout: textSummary(data, { indent: ' ', enableColors: true }),
  };
}
