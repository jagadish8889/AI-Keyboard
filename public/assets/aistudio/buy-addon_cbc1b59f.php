<?php
/**
 * Buy Add-on API — Initiate add-on pack purchase
 * 
 * POST /api/buy-addon.php
 * Headers: Authorization: Bearer <token>
 * Body: { "addon_pack_id": 2 }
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
$addonPackId = (int) ($body['addon_pack_id'] ?? 0);

if ($addonPackId <= 0) {
    error_response('Add-on pack ID is required');
}

try {
    $db = Database::getConnection();

    // Get add-on pack
    $stmt = $db->prepare('SELECT * FROM ai_keyboard_addon_packs WHERE id = :id AND is_active = 1');
    $stmt->execute([':id' => $addonPackId]);
    $pack = $stmt->fetch();

    if (!$pack) {
        error_response('Invalid add-on pack');
    }

    $price = (float) $pack['price'];

    // Free add-on? (shouldn't happen, but handle it)
    if ($price <= 0) {
        // A free pack credits bonus requests instantly, so without a cap it can
        // be claimed in a loop for unlimited requests (the live 'test' pack was
        // hit twice in two seconds). Same once-per-window rule as the free plan.
        $availability = check_free_addon_availability($user['id'], $addonPackId);
        if (!$availability['allowed']) {
            error_response($availability['message'], 429);
        }

        // Credit bonus requests immediately
        $bonus = (int) $pack['bonus_requests'];
        $db->prepare(
            'INSERT INTO ai_keyboard_user_addons
             (user_id, addon_pack_id, bonus_requests, requests_remaining, status)
             VALUES (:uid, :pid, :bonus, :remaining, "active")'
        )->execute([
            ':uid'       => $user['id'],
            ':pid'       => $addonPackId,
            ':bonus'     => $bonus,
            ':remaining' => $bonus,
        ]);

        // Update user's total bonus requests
        $db->prepare(
            'UPDATE ai_keyboard_users SET bonus_requests_remaining = bonus_requests_remaining + :bonus WHERE id = :uid'
        )->execute([':bonus' => $bonus, ':uid' => $user['id']]);

        success_response([
            'message' => 'Bonus requests added!',
            'data' => [
                'message'          => "{$bonus} bonus requests added to your account!",
                'bonus_requests'   => $bonus,
                'requires_payment' => false,
                'plan_name'        => $pack['name'],
                'total_bonus'      => get_user_bonus_remaining($user['id']),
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

    // Create Razorpay order
    $receipt = 'addon_' . $user['id'] . '_' . time();
    $order = create_razorpay_order($price, $receipt);

    if (!$order) {
        error_response(
            'Payment gateway error. Please try again.',
            500
        );
    }

    $orderId = $order['id'];

    // Save pending payment record (use NULL for plan_id since this is an add-on, not a plan)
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
            'type'          => 'addon',
            'addon_pack_id' => $addonPackId,
            'username'      => $user['username'],
        ]),
    ]);

    success_response([
        'message' => 'Payment initiated. Complete payment in app.',
        'data' => [
            'message'            => 'Payment initiated. Complete payment in app.',
            'razorpay_order_id'  => $orderId,
            'razorpay_key_id'    => $razorpayKeyId,
            'amount'             => (int) round($price * 100),
            'currency'           => CURRENCY,
            'requires_payment'   => true,
            'plan_name'          => $pack['name'],
            'bonus_requests'     => (int) $pack['bonus_requests'],
        ],
    ]);

} catch (PDOException $e) {
    error_response('Failed to process add-on purchase', 500);
}
