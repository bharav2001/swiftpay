import http from 'k6/http';
import { check, sleep } from 'k6';
import { uuidv4 } from 'https://jslib.k6.io/k6-utils/1.4.0/index.js';

// k6 load test configuration simulating high volume
export const options = {
    stages: [
        { duration: '10s', target: 100 }, // ramp up to 100 virtual users
        { duration: '40s', target: 100 }, // stay at 100 virtual users
        { duration: '10s', target: 0 },   // ramp down to 0
    ],
    thresholds: {
        http_req_duration: ['p(95)<150'], // 95% of requests must complete below 150ms
        http_req_failed: ['rate<0.01'],   // error rate should be less than 1%
    },
};

export default function () {
    const url = 'http://localhost:8081/v1/payments';
    
    // Unique transaction UUID to avoid idempotency blocking
    const transactionId = uuidv4();
    
    // Choose random sender/receiver from a pool of 20 seeded test accounts
    const senderId = `user_${Math.floor(Math.random() * 10) + 1}`;     // user_1 to user_10
    const receiverId = `user_${Math.floor(Math.random() * 10) + 11}`;  // user_11 to user_20

    const payload = JSON.stringify({
        transaction_id: transactionId,
        sender_id: senderId,
        receiver_id: receiverId,
        amount: 10.00,
        currency: 'USD'
    });

    const params = {
        headers: {
            'Content-Type': 'application/json',
        },
    };

    const res = http.post(url, payload, params);

    check(res, {
        'status is 202': (r) => r.status === 202,
        'response contains transaction ID': (r) => {
            const body = JSON.parse(r.body);
            return body.transaction_id === transactionId;
        }
    });

    // Pacing delay to control transaction rate
    sleep(0.01); // 10ms delay between iterations per VU
}
