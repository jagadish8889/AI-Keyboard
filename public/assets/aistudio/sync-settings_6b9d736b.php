<?php
/**
 * Sync Settings API — Returns server-side settings for the app to sync.
 * 
 * GET /api/sync-settings.php
 * Headers: Authorization: Bearer <token>
 * 
 * Returns the user's current daily limit, requests today, plan info,
 * and global app settings so the Android app can stay in sync.
 */

require_once __DIR__ . '/../includes/functions.php';
require_once __DIR__ . '/../includes/auth.php';
require_once __DIR__ . '/../config/database.php';

check_maintenance();

if ($_SERVER['REQUEST_METHOD'] !== 'GET') {
    error_response('Method not allowed. Use GET.', 405);
}

$user = authenticate_request();
$userId = (int) $user['id'];

// Get user's active subscription for plan info
$sub = get_user_subscription($userId);
$planName = $sub ? $sub['plan_name'] : 'Free';

// Daily allowance for the active plan. Must use the shared helper: a plan can be
// in "add" mode, where the figure is the member's base limit plus the plan's.
$dailyLimit = effective_daily_limit($user, $sub);

// Allowed AI features based on plan
$features = ['generate', 'rewrite'];
if ($sub) {
    $subFeatures = json_decode($sub['features'] ?? '[]', true);
    if (is_array($subFeatures)) {
        $features = $subFeatures;
    }
}

// Sync the user's daily_limit in the users table so all endpoints return the correct limit
$db = Database::getConnection();
if ($sub) {
    $db->prepare('UPDATE ai_keyboard_users SET daily_limit = :limit WHERE id = :id')
       ->execute([':limit' => $dailyLimit, ':id' => $userId]);
}

// Get subscription details (status, dates)
$subscriptionStatus = $sub ? $sub['status'] : 'none';
$subscriptionStartDate = $sub ? $sub['start_date'] : null;
$subscriptionEndDate = $sub ? $sub['end_date'] : null;

// Get bonus requests remaining
$bonusRemaining = (int) ($user['bonus_requests_remaining'] ?? 0);

// Get addon pack purchase history
$addonStmt = $db->prepare(
    'SELECT a.id, a.name, a.description, ua.bonus_requests, ua.requests_remaining, ua.status as purchase_status, ua.purchased_at
     FROM ai_keyboard_user_addons ua
     JOIN ai_keyboard_addon_packs a ON ua.addon_pack_id = a.id
     WHERE ua.user_id = :uid
     ORDER BY ua.purchased_at DESC
     LIMIT 50'
);
$addonStmt->execute([':uid' => $userId]);
$addonPurchases = $addonStmt->fetchAll();

foreach ($addonPurchases as &$ap) {
    $ap['bonus_requests'] = (int) $ap['bonus_requests'];
    $ap['requests_remaining'] = (int) $ap['requests_remaining'];
}
unset($ap);

success_response([
    'data' => [
        'user' => [
            'id'                      => $userId,
            'username'                => $user['username'],
            'display_name'            => $user['display_name'] ?: $user['username'],
            'email'                   => $user['email'] ?? '',
            'role'                    => $user['role'],
            'requests_today'          => (int) $user['requests_today'],
            'daily_limit'             => $dailyLimit,
            'plan_name'               => $planName,
            'features'                => $features,
            'subscription_status'     => $subscriptionStatus,
            'subscription_start_date' => $subscriptionStartDate,
            'subscription_end_date'   => $subscriptionEndDate,
            'bonus_requests_remaining'=> $bonusRemaining,
            'addon_packs'             => $addonPurchases,
            'theme_editor'            => get_theme_editor_status($user, $sub),
        ],
        'app' => [
            'app_name'        => get_setting('app_name', 'AI Keyboard'),
            'supported_languages' => get_setting('supported_languages', 'en,hi,te'),
            'currency_symbol' => '₹',
            'maintenance'     => get_setting('maintenance_mode', 'false') === 'true',
        ],
    ],
]);
