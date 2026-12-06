<?php
/**
 * Add-on Payment Webhook — Verify payment & credit bonus requests
 * 
 * POST /api/addon-webhook.php
 * Body: { "razorpay_order_id": "...", "razorpay_payment_id": "...", "razorpay_signature": "..." }
 * 
 * Called from the Android app after Razorpay payment completes for an add-on pack.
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

// Step 2: Verify the payment was actually CAPTURED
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
        // Check if already processed
        $stmt = $db->prepare(
            'SELECT p.* FROM ai_keyboard_payments p
             WHERE p.gateway_order_id = :oid AND p.status = "success"
             LIMIT 1'
        );
        $stmt->execute([':oid' => $orderId]);
        $alreadyProcessed = $stmt->fetch();

        if ($alreadyProcessed) {
            success_response([
                'message' => 'Payment already processed.',
                'data'    => ['message' => 'Bonus requests were already added.'],
            ]);
        }

        error_response('Payment record not found', 404);
    }

    // Parse notes to check if this is an add-on payment
    $notes = json_decode($payment['notes'] ?? '{}', true);
    $addonPackId = (int) ($notes['addon_pack_id'] ?? 0);

    if (empty($addonPackId)) {
        error_response('This is not an add-on payment. Use payment-webhook.php instead.', 400);
    }

    // Get the add-on pack
    $stmt = $db->prepare('SELECT * FROM ai_keyboard_addon_packs WHERE id = :id');
    $stmt->execute([':id' => $addonPackId]);
    $pack = $stmt->fetch();

    if (!$pack) {
        error_response('Add-on pack not found', 404);
    }

    $userId = (int) $payment['user_id'];
    $bonus = (int) $pack['bonus_requests'];

    // Update payment record
    $stmt = $db->prepare(
        'UPDATE ai_keyboard_payments
         SET status = "success", gateway_payment_id = :pid, gateway_signature = :sig
         WHERE id = :id'
    );
    $stmt->execute([':pid' => $paymentId, ':sig' => $signature, ':id' => $payment['id']]);

    // Record the add-on purchase
    $stmt = $db->prepare(
        'INSERT INTO ai_keyboard_user_addons
         (user_id, addon_pack_id, bonus_requests, requests_remaining, status, payment_id)
         VALUES (:uid, :pid, :bonus, :remaining, "active", :payid)'
    );
    $stmt->execute([
        ':uid'       => $userId,
        ':pid'       => $addonPackId,
        ':bonus'     => $bonus,
        ':remaining' => $bonus,
        ':payid'     => $paymentId,
    ]);

    // Update user's total bonus requests remaining
    $db->prepare(
        'UPDATE ai_keyboard_users SET bonus_requests_remaining = bonus_requests_remaining + :bonus WHERE id = :uid'
    )->execute([':bonus' => $bonus, ':uid' => $userId]);

    // Send confirmation email
    require_once __DIR__ . '/../includes/email.php';
    $mailer = new EmailSender();
    if ($mailer->isConfigured() && !empty($payment['email'])) {
        $displayName = $payment['display_name'] ?? $payment['username'] ?? 'User';
        $appName     = get_setting('app_name', 'AI Keyboard');
        $packName    = $pack['name'];
        $amount      = number_format((float) $pack['price'], 2);

        $mailer->sendTemplate(
            $payment['email'],
            "Bonus Requests Added - {$packName}",
            "🎉 Bonus Requests Added!",
            "
            <p>Hi {$displayName},</p>
            <p>Your payment of <strong>₹{$amount}</strong> was successful!</p>
            <p>You've received <strong>{$bonus} bonus requests</strong> ({$packName}).</p>
            <p>These bonus requests are available <strong>in addition to</strong> your daily plan limit and can be used whenever you need extra capacity.</p>
            <p>Thank you! 🚀</p>
            ",
            'Start Using',
            'https://ai.vjpinfotech.in'
        );
    }

    success_response([
        'message' => 'Payment successful! Bonus requests added.',
        'data' => [
            'message'         => "{$bonus} bonus requests added to your account!",
            'bonus_requests'  => $bonus,
            'total_bonus'     => get_user_bonus_remaining($userId),
        ],
    ]);

} catch (PDOException $e) {
    error_response('Payment processing failed', 500);
}
