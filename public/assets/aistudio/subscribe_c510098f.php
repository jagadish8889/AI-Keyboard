<?php
/**
 * Subscribe API — Initiate subscription purchase
 * 
 * POST /api/subscribe.php
 * Headers: Authorization: Bearer <token>
 * Body: { "plan_id": 2 }
 * 
 * Returns Razorpay order details for the app to complete payment.
 */

require_once __DIR__ . '/../includes/functions.php';
require_once __DIR__ . '/../includes/auth.php';
require_once __DIR__ . '/../config/database.php';

check_maintenance();

if ($_SERVER['REQUEST_METHOD'] !== 'POST') {
    error_response('Method not allowed. Use POST.', 405);
}

$user = authenticate_request();
$body = get_json_body();
$planId = (int) ($body['plan_id'] ?? 0);

if ($planId <= 0) {
    error_response('Plan ID is required');
}

try {
    $db = Database::getConnection();

    // Get plan
    $stmt = $db->prepare('SELECT * FROM ai_keyboard_plans WHERE id = :id AND is_active = 1');
    $stmt->execute([':id' => $planId]);
    $plan = $stmt->fetch();

    if (!$plan) {
        error_response('Invalid plan');
    }

    // Check if plan is free
    if (is_free_plan($plan)) {
        // ---- Free plan can only be claimed once per cooldown window ----------
        // (Admin → Settings → Free Trial & Limits). Without this the same user
        // could tap Free repeatedly and stack subscriptions on one day.
        $availability = check_free_plan_availability($user['id']);
        if (!$availability['allowed']) {
            error_response($availability['message'], 429);
        }

        // ---- Never let a free claim destroy a still-valid paid plan ---------
        $current = get_user_subscription($user['id']);
        if ($current && (float) ($current['plan_price'] ?? 0) > 0
            && (int) $current['plan_id'] !== $planId) {
            error_response(
                'You already have an active paid plan (' . $current['plan_name']
                . ') until ' . date('d M Y', strtotime($current['end_date']))
                . '. The free plan becomes available after it expires.',
                409
            );
        }

        // Free plan — deactivate any old active subscriptions first
        $db->prepare(
            'UPDATE ai_keyboard_subscriptions SET status = "expired" WHERE user_id = :uid AND status IN ("active", "trial")'
        )->execute([':uid' => $user['id']]);

        // Free plan — activate immediately using plan's duration_days
        $startDate = date('Y-m-d');
        $endDate = date('Y-m-d', strtotime("+{$plan['duration_days']} days"));

        $stmt = $db->prepare(
            'INSERT INTO ai_keyboard_subscriptions
             (user_id, plan_id, status, start_date, end_date)
             VALUES (:uid, :pid, "active", :start, :end)'
        );
        $stmt->execute([
            ':uid'   => $user['id'],
            ':pid'   => $planId,
            ':start' => $startDate,
            ':end'   => $endDate,
        ]);

        $subId = (int) $db->lastInsertId();

        // Update user's plan and daily limit
        $db->prepare('UPDATE ai_keyboard_users SET plan_id = :pid, daily_limit = :limit WHERE id = :uid')
           ->execute([':pid' => $planId, ':limit' => $plan['daily_limit'], ':uid' => $user['id']]);

        // Start the cooldown clock — this is what blocks a second claim.
        mark_free_plan_claimed($user['id']);

        success_response([
            'message' => 'Free plan activated!',
            'data' => [
                'message'          => 'Free plan activated!',
                'subscription_id'  => $subId,
                'requires_payment' => false,
                'plan_name'        => $plan['name'],
                'end_date'         => $endDate,
                'daily_limit'      => (int) $plan['daily_limit'],
            ],
        ]);
    }

    $razorpayKeyId = get_setting('razorpay_key_id', RAZORPAY_KEY_ID);
    $razorpayKeySecret = get_setting('razorpay_key_secret', RAZORPAY_KEY_SECRET);

    if (empty($razorpayKeyId) || empty($razorpayKeySecret)) {
        error_response(
            'Online payment is not configured. Add Razorpay Key ID and Key Secret on the server.',
            503
        );
    }

    // Cancel any old pending payments for this user first (avoid stale orders)
    // Use 'failed' since the DB ENUM only allows: pending, success, failed, refunded
    $db->prepare(
        'UPDATE ai_keyboard_payments SET status = "failed" WHERE user_id = :uid AND status = "pending"'
    )->execute([':uid' => $user['id']]);

    // Paid plan — create Razorpay order
    $receipt = 'sub_' . $user['id'] . '_' . time();
    $order = create_razorpay_order((float) $plan['price'], $receipt);

    if (!$order) {
        error_response(
            'Payment gateway error. Please try again. (If this persists, check your Razorpay settings in Admin.)',
            500
        );
    }

    $orderId = $order['id'];

    // Save pending payment record
    $stmt = $db->prepare(
        'INSERT INTO ai_keyboard_payments
         (user_id, plan_id, amount, currency, status, gateway, gateway_order_id, notes)
         VALUES (:uid, :pid, :amt, :cur, "pending", "razorpay", :oid, :notes)'
    );
    $stmt->execute([
        ':uid'   => $user['id'],
        ':pid'   => $planId,
        ':amt'   => $plan['price'],
        ':cur'   => CURRENCY,
        ':oid'   => $orderId,
        ':notes' => json_encode(['username' => $user['username']]),
    ]);

    success_response([
        'message' => 'Payment initiated. Complete payment in app.',
        'data' => [
            'message'            => 'Payment initiated. Complete payment in app.',
            'razorpay_order_id'  => $orderId,
            'razorpay_key_id'    => $razorpayKeyId,
            'amount'             => (int) round(((float) $plan['price']) * 100),
            'currency'           => CURRENCY,
            'requires_payment'   => true,
            'plan_name'          => $plan['name'],
        ],
    ]);

} catch (PDOException $e) {
    error_response('Subscription failed. Please try again.', 500);
}
