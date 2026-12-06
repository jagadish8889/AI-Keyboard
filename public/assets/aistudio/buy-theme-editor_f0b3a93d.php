<?php
/**
 * Buy Theme Editor API — initiate the one-time purchase that unlocks the
 * theme creator for good.
 *
 * POST /api/buy-theme-editor.php
 * Headers: Authorization: Bearer <token>
 * Body: {} (no parameters — there is only one product)
 *
 * Returns Razorpay order details for the app to complete payment. When the
 * admin has priced the unlock at 0 the entitlement is granted straight away and
 * `requires_payment` comes back false, the same shape buy-addon.php uses.
 */

require_once __DIR__ . '/../includes/functions.php';
require_once __DIR__ . '/../includes/auth.php';
require_once __DIR__ . '/../config/database.php';
require_once __DIR__ . '/../config/app.php';

check_maintenance();

if ($_SERVER['REQUEST_METHOD'] !== 'POST') {
    error_response('Method not allowed. Use POST.', 405);
}

$user = authenticate_request();

if (!is_theme_editor_enabled()) {
    error_response('The theme editor is not available right now.', 503);
}

$status = get_theme_editor_status($user);

// Already entitled — answer with the same success shape so a double tap in the
// app is harmless rather than creating a second Razorpay order.
if ($status['can_use'] && !$status['in_trial']) {
    success_response([
        'message' => $status['message'],
        'data' => [
            'message'          => $status['message'],
            'requires_payment' => false,
            'already_unlocked' => true,
            'theme_editor'     => $status,
        ],
    ]);
}

$price = (float) $status['price'];

try {
    $db = Database::getConnection();

    // ---- Free unlock (admin set the price to 0) -------------------------
    if ($price <= 0) {
        unlock_theme_editor((int) $user['id']);

        // Re-read the row: $user predates the UPDATE above, so its
        // theme_editor_unlocked is still 0 and the status below would have
        // reported the feature as locked right after unlocking it.
        $stmt = $db->prepare('SELECT * FROM ai_keyboard_users WHERE id = :id');
        $stmt->execute([':id' => $user['id']]);
        $user = $stmt->fetch() ?: $user;

        success_response([
            'message' => 'Theme editor unlocked!',
            'data' => [
                'message'          => 'Theme editor unlocked!',
                'requires_payment' => false,
                'theme_editor'     => get_theme_editor_status($user),
            ],
        ]);
    }

    // ---- Paid unlock -----------------------------------------------------
    $razorpayKeyId     = get_setting('razorpay_key_id', RAZORPAY_KEY_ID);
    $razorpayKeySecret = get_setting('razorpay_key_secret', RAZORPAY_KEY_SECRET);

    if (empty($razorpayKeyId) || empty($razorpayKeySecret)) {
        error_response(
            'Online payment is not configured. Add Razorpay Key ID and Key Secret on the server.',
            503
        );
    }

    $receipt = 'theme_' . $user['id'] . '_' . time();
    $order   = create_razorpay_order($price, $receipt);

    if (!$order || empty($order['id'])) {
        error_response('Payment gateway error. Please try again.', 500);
    }

    $orderId = $order['id'];

    // plan_id stays NULL: this is not a subscription. addon-webhook.php does the
    // same, which is why that column was made nullable.
    $stmt = $db->prepare(
        'INSERT INTO ai_keyboard_payments
         (user_id, plan_id, amount, currency, status, gateway, gateway_order_id, notes)
         VALUES (:uid, NULL, :amt, :cur, "pending", "razorpay", :oid, :notes)'
    );
    $stmt->execute([
        ':uid'   => $user['id'],
        ':amt'   => $price,
        ':cur'   => CURRENCY,
        ':oid'   => $orderId,
        ':notes' => json_encode([
            'type'     => 'theme_editor',
            'username' => $user['username'],
        ]),
    ]);

    success_response([
        'message' => 'Payment initiated. Complete payment in app.',
        'data' => [
            'message'          => 'Payment initiated. Complete payment in app.',
            'razorpay_order_id'=> $orderId,
            'razorpay_key_id'  => $razorpayKeyId,
            'amount'           => (int) round($price * 100),
            'currency'         => CURRENCY,
            'requires_payment' => true,
            'plan_name'        => 'Theme Editor',
            'theme_editor'     => $status,
        ],
    ]);

} catch (PDOException $e) {
    error_response('Failed to start the purchase', 500);
}
