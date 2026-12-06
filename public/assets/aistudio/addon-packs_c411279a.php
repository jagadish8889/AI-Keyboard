<?php
/**
 * Add-on Packs API — List available bonus request packs
 * 
 * GET /api/addon-packs.php
 * No auth required (public — for app to show pricing)
 * 
 * Returns: { "success": true, "data": [...], "razorpay_key_id": "..." }
 */

require_once __DIR__ . '/../includes/functions.php';
require_once __DIR__ . '/../config/database.php';
require_once __DIR__ . '/../config/app.php';

check_maintenance();

if ($_SERVER['REQUEST_METHOD'] !== 'GET') {
    error_response('Method not allowed. Use GET.', 405);
}

try {
    $db = Database::getConnection();
    $stmt = $db->query(
        'SELECT id, name, description, price, bonus_requests, is_popular, sort_order
         FROM ai_keyboard_addon_packs
         WHERE is_active = 1
         ORDER BY sort_order ASC, price ASC'
    );
    $packs = $stmt->fetchAll();

    foreach ($packs as &$pack) {
        $pack['price'] = (float) $pack['price'];
        $pack['bonus_requests'] = (int) $pack['bonus_requests'];
        $pack['is_popular'] = (bool) $pack['is_popular'];
    }
    unset($pack);

    success_response([
        'data'            => $packs,
        'packs'           => $packs,
        'currency'        => CURRENCY,
        'currency_symbol' => '₹',
        'razorpay_key_id' => RAZORPAY_KEY_ID,
    ]);

} catch (PDOException $e) {
    error_response('Failed to fetch add-on packs', 500);
}
