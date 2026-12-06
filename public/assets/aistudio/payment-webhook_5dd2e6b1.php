<?php
/**
 * Payment Webhook + Email Notification
 */

require_once __DIR__ . '/../includes/functions.php';
require_once __DIR__ . '/../config/database.php';
require_once __DIR__ . '/../config/app.php';

if ($_SERVER['REQUEST_METHOD'] !== 'POST') {
    error_response('Method not allowed. Use POST.', 405);
}

$body = get_json_body();
$orderId   = trim($body['razorpay_order_id'] ?? '');
$paymentId = trim($body['razorpay_payment_id'] ?? '');
$signature = trim($body['razorpay_signature'] ?? '');

if (empty($orderId) || empty($paymentId) || empty($signature)) {
    error_response('Missing payment details');
}

// Step 1: Verify signature (confirms the data came from Razorpay)
if (!verify_razorpay_signature($orderId, $paymentId, $signature)) {
    error_response('Payment verification failed — invalid signature', 400);
}

// Step 2: Verify the payment was actually CAPTURED by Razorpay (not just authorized)
// This prevents ghost activations when the 3DS/banking app crashes mid-flow
$captureCheck = verify_razorpay_payment_captured($paymentId);
if (!$captureCheck['verified']) {
    error_response(
        'Payment was not captured: ' . ($captureCheck['error'] ?? 'Unknown error'),
        400
    );
}

try {
    $db = Database::getConnection();

    // Find the pending payment
    $stmt = $db->prepare(
        'SELECT p.*, u.email, u.display_name, u.username
         FROM ai_keyboard_payments p
         JOIN ai_keyboard_users u ON p.user_id = u.id
         WHERE p.gateway_order_id = :oid AND p.status = "pending"
         LIMIT 1'
    );
    $stmt->execute([':oid' => $orderId]);
    $payment = $stmt->fetch();

    if (!$payment) {
        // Check if this payment exists but was already processed (duplicate callback)
        $stmt = $db->prepare(
            'SELECT p.*, u.email, u.display_name, u.username
             FROM ai_keyboard_payments p
             JOIN ai_keyboard_users u ON p.user_id = u.id
             WHERE p.gateway_order_id = :oid AND p.status = "success"
             LIMIT 1'
        );
        $stmt->execute([':oid' => $orderId]);
        $alreadyProcessed = $stmt->fetch();

        if ($alreadyProcessed) {
            // Payment was already processed — this is a duplicate callback
            success_response([
                'message' => 'Payment already processed.',
                'data' => [
                    'message'         => 'Subscription was already activated.',
                    'subscription_id' => $alreadyProcessed['subscription_id'],
                ],
            ]);
        }

        error_response('Payment record not found', 404);
    }

    $stmt = $db->prepare('SELECT * FROM ai_keyboard_plans WHERE id = :id');
    $stmt->execute([':id' => $payment['plan_id']]);
    $plan = $stmt->fetch();

    if (!$plan) {
        error_response('Plan not found', 404);
    }

    $userId = (int) $payment['user_id'];

    // Update payment
    $stmt = $db->prepare(
        'UPDATE ai_keyboard_payments
         SET status = "success", gateway_payment_id = :pid, gateway_signature = :sig
         WHERE id = :id'
    );
    $stmt->execute([':pid' => $paymentId, ':sig' => $signature, ':id' => $payment['id']]);

    // Deactivate old subscriptions
    $db->prepare(
        'UPDATE ai_keyboard_subscriptions
         SET status = "expired"
         WHERE user_id = :uid AND status = "active"'
    )->execute([':uid' => $userId]);

    // Create new subscription
    $startDate = date('Y-m-d');
    $endDate   = date('Y-m-d', strtotime("+{$plan['duration_days']} days"));

    $stmt = $db->prepare(
        'INSERT INTO ai_keyboard_subscriptions
         (user_id, plan_id, status, start_date, end_date, payment_id)
         VALUES (:uid, :pid, "active", :start, :end, :payid)'
    );
    $stmt->execute([
        ':uid'   => $userId,
        ':pid'   => $plan['id'],
        ':start' => $startDate,
        ':end'   => $endDate,
        ':payid' => $paymentId,
    ]);

    $subId = (int) $db->lastInsertId();
    $db->prepare('UPDATE ai_keyboard_payments SET subscription_id = :sid WHERE id = :id')
       ->execute([':sid' => $subId, ':id' => $payment['id']]);

    $db->prepare(
        'UPDATE ai_keyboard_users SET plan_id = :pid, daily_limit = :limit WHERE id = :uid'
    )->execute([':pid' => $plan['id'], ':limit' => $plan['daily_limit'], ':uid' => $userId]);

    // ---- SEND CONFIRMATION EMAIL ----
    require_once __DIR__ . '/../includes/email.php';
    $mailer = new EmailSender();
    if ($mailer->isConfigured() && !empty($payment['email'])) {
        $displayName = $payment['display_name'] ?? $payment['username'] ?? 'User';
        $appName     = get_setting('app_name', 'AI Keyboard');
        $planName    = $plan['name'];
        $amount      = number_format((float) $plan['price'], 2);
        $endDateStr  = date('d M Y', strtotime($endDate));

        $mailer->sendTemplate(
            $payment['email'],
            "Subscription Activated - {$planName} Plan",
            "🎉 Welcome to {$planName} Plan!",
            "
            <p>Hi {$displayName},</p>
            <p>Your payment of <strong>₹{$amount}</strong> was successful!</p>
            <p><strong>Your Plan Details:</strong></p>
            <table style='width:100%;border-collapse:collapse;margin:16px 0;'>
                <tr>
                    <td style='padding:8px;border:1px solid #e2e8f0;font-weight:600;'>Plan</td>
                    <td style='padding:8px;border:1px solid #e2e8f0;'>{$planName}</td>
                </tr>
                <tr>
                    <td style='padding:8px;border:1px solid #e2e8f0;font-weight:600;'>Daily Limit</td>
                    <td style='padding:8px;border:1px solid #e2e8f0;'>" . number_format($plan['daily_limit']) . " requests</td>
                </tr>
                <tr>
                    <td style='padding:8px;border:1px solid #e2e8f0;font-weight:600;'>Valid Until</td>
                    <td style='padding:8px;border:1px solid #e2e8f0;'>{$endDateStr}</td>
                </tr>
            </table>
            <p>Thank you for subscribing! 🚀</p>
            ",
            'Start Using',
            'https://ai.vjpinfotech.in'
        );
    }

    success_response([
        'message' => 'Payment successful! Subscription activated.',
        'data' => [
            'message'         => 'Payment successful! Subscription activated.',
            'subscription_id' => $subId,
        ],
    ]);

} catch (PDOException $e) {
    error_response('Payment processing failed', 500);
}
