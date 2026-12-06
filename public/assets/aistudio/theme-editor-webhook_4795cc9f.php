<?php
/**
 * Theme Editor Payment Webhook — verify payment & unlock the creator.
 *
 * POST /api/theme-editor-webhook.php
 * Body: { "razorpay_order_id": "...", "razorpay_payment_id": "...", "razorpay_signature": "..." }
 *
 * Called from the Android app after Razorpay completes the one-time theme
 * editor purchase. Deliberately separate from the other two webhooks — the app
 * sends the order to exactly one of them, and a wrong endpoint answering
 * "success" would silently hand out nothing.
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

// Step 2: Verify the payment was actually CAPTURED, not merely authorized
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
        // Duplicate callback: the app retried, or Razorpay called twice.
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
                'data'    => ['message' => 'The theme editor was already unlocked.'],
            ]);
        }

        error_response('Payment record not found', 404);
    }

    // Make sure this order really is a theme editor purchase
    $notes = json_decode($payment['notes'] ?? '{}', true);
    if (($notes['type'] ?? '') !== 'theme_editor') {
        error_response(
            'This is not a theme editor payment. Use payment-webhook.php or addon-webhook.php instead.',
            400
        );
    }

    $userId = (int) $payment['user_id'];

    // Update the payment record
    $stmt = $db->prepare(
        'UPDATE ai_keyboard_payments
         SET status = "success", gateway_payment_id = :pid, gateway_signature = :sig
         WHERE id = :id'
    );
    $stmt->execute([':pid' => $paymentId, ':sig' => $signature, ':id' => $payment['id']]);

    // Grant the entitlement. Idempotent, so a retried callback cannot fail.
    unlock_theme_editor($userId);

    // ---- Confirmation email -------------------------------------------
    require_once __DIR__ . '/../includes/email.php';
    $mailer = new EmailSender();
    if ($mailer->isConfigured() && !empty($payment['email'])) {
        $displayName = $payment['display_name'] ?? $payment['username'] ?? 'User';
        $amount      = number_format((float) $payment['amount'], 2);

        $mailer->sendTemplate(
            $payment['email'],
            'Theme Editor Unlocked',
            '🎨 Theme editor unlocked!',
            "
            <p>Hi {$displayName},</p>
            <p>Your payment of <strong>₹{$amount}</strong> was successful!</p>
            <p>The theme creator is now yours permanently — build your own keyboard
               look with colours, gradients, a background photo, key shapes and effects.</p>
            <p>Open the app → <strong>Settings → Premium &amp; photo → Create a theme</strong>.</p>
            <p>Thank you! 🚀</p>
            ",
            'Create a theme',
            'https://ai.vjpinfotech.in'
        );
    }

    // Read the user back: the entitlement was written after $payment was
    // fetched, and $payment's `id` is the payment's, not the user's.
    $userStmt = $db->prepare('SELECT * FROM ai_keyboard_users WHERE id = :id');
    $userStmt->execute([':id' => $userId]);
    $freshUser = $userStmt->fetch() ?: [];

    success_response([
        'message' => 'Payment successful! Theme editor unlocked.',
        'data' => [
            'message'      => 'Theme editor unlocked!',
            'unlocked'     => true,
            'theme_editor' => get_theme_editor_status($freshUser),
        ],
    ]);

} catch (PDOException $e) {
    error_response('Payment processing failed', 500);
}
