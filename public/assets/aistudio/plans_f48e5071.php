<?php
/**
 * Plans API — List available subscription plans
 * 
 * GET /api/plans.php
 * No auth required (public — for app to show pricing)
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
        'SELECT id, name, description, price, currency, duration_days,
                daily_limit, features, is_popular, sort_order
         FROM ai_keyboard_plans
         WHERE is_active = 1
         ORDER BY sort_order ASC, price ASC'
    );
    $plans = $stmt->fetchAll();

    foreach ($plans as &$plan) {
        $plan['price'] = (float) $plan['price'];
        $plan['daily_limit'] = (int) $plan['daily_limit'];
        $plan['is_popular'] = (bool) $plan['is_popular'];
        $plan['features'] = json_decode($plan['features'] ?? '[]');
    }
    unset($plan);

    // Also fetch add-on packs (bonus request top-ups)
    $stmt = $db->query(
        'SELECT id, name, description, price, bonus_requests, is_popular, sort_order
         FROM ai_keyboard_addon_packs
         WHERE is_active = 1
         ORDER BY sort_order ASC, price ASC'
    );
    $addonPacks = $stmt->fetchAll();

    foreach ($addonPacks as &$pack) {
        $pack['price'] = (float) $pack['price'];
        $pack['bonus_requests'] = (int) $pack['bonus_requests'];
        $pack['is_popular'] = (bool) $pack['is_popular'];
        $pack['type'] = 'addon';
    }
    unset($pack);

    success_response([
        'data'           => $plans,
        'plans'          => $plans,
        'addon_packs'    => $addonPacks,
        'currency'       => CURRENCY,
        'currency_symbol' => '₹',
        'razorpay_key_id' => RAZORPAY_KEY_ID,
    ]);

} catch (PDOException $e) {
    error_response('Failed to fetch plans', 500);
}
