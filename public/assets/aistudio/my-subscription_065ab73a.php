<?php
/**
 * My Subscription API — the user's own plan, purchases and bonus balance.
 *
 * GET /api/my-subscription.php
 * Headers: Authorization: Bearer <token>
 *
 * This is the single source of truth for the app's "My plan / My purchases"
 * screens. Before it existed the app only got a daily limit from verify.php, so
 * a purchased plan or add-on pack never showed up anywhere in the UI.
 *
 * Returns: {
 *   success: true,
 *   data: {
 *     user:              { requests_today, daily_limit, bonus_requests_remaining },
 *     current_plan:      { id, name, price, daily_limit, duration_days, features,
 *                          status, start_date, end_date, days_left, is_free } | null,
 *     subscriptions:     [ ...purchase history, newest first ],
 *     addons:            [ ...add-on purchases, newest first ],
 *     bonus:             { remaining, purchased, consumed, active_packs },
 *     free_plan:         { plan_id, cooldown_hours, can_claim, claimed_at,
 *                          hours_left, message },
 *     currency_symbol:   "₹"
 *   },
 *   // Flat copies for consumers that read top-level fields.
 *   data: { ... },
 *   plan: {...}, addons: [...], subscriptions: [...]
 * }
 */

require_once __DIR__ . '/../includes/functions.php';
require_once __DIR__ . '/../includes/auth.php';
require_once __DIR__ . '/../config/database.php';

check_maintenance();

if ($_SERVER['REQUEST_METHOD'] !== 'GET') {
    error_response('Method not allowed. Use GET.', 405);
}

$user   = authenticate_request();
$userId = (int) $user['id'];

$subscription = get_user_subscription($userId);
$history      = get_user_subscription_history($userId);
$addons       = get_user_addon_purchases($userId);

// ---- Bonus request balance ----------------------------------------------
$bonusRemaining = (int) ($user['bonus_requests_remaining'] ?? 0);

$bonusPurchased = 0;
$bonusConsumed  = 0;
$activePacks    = 0;
foreach ($addons as $addon) {
    $bonusPurchased += $addon['bonus_requests'];
    // A pack that still has requests left is "active"; anything else is spent.
    if ($addon['status'] === 'active' && $addon['requests_remaining'] > 0) {
        $activePacks++;
        $bonusConsumed += $addon['bonus_requests'] - $addon['requests_remaining'];
    } else {
        $bonusConsumed += $addon['bonus_requests'];
    }
}

// ---- Current plan --------------------------------------------------------
$currentPlan = null;
if ($subscription) {
    $features = json_decode($subscription['features'] ?? '[]', true);
    if (!is_array($features)) {
        $features = [];
    }

    $daysLeft = (int) floor(
        (strtotime($subscription['end_date']) - strtotime(date('Y-m-d'))) / 86400
    );

    $currentPlan = [
        'id'            => (int) $subscription['plan_id'],
        'name'          => $subscription['plan_name'],
        'price'         => (float) ($subscription['plan_price'] ?? 0),
        'daily_limit'   => (int) $subscription['plan_limit'],
        'features'      => $features,
        'status'        => $subscription['status'],
        'start_date'    => $subscription['start_date'],
        'end_date'      => $subscription['end_date'],
        'days_left'     => max(0, $daysLeft),
        'is_free'       => (float) ($subscription['plan_price'] ?? 0) <= 0,
        'payment_id'    => $subscription['payment_id'] ?? null,
    ];
}

// ---- Free plan availability ---------------------------------------------
$freePlanId = null;
try {
    $db = Database::getConnection();
    // `, id ASC` keeps this deterministic: several plans can be priced at 0,
    // and with a shared sort_order the row that wins would otherwise be decided
    // by storage order — pointing the app's "claim free plan" button at
    // whichever free plan happened to come first.
    $freePlanId = $db->query(
        'SELECT id FROM ai_keyboard_plans WHERE price <= 0 AND is_active = 1
         ORDER BY sort_order ASC, id ASC LIMIT 1'
    )->fetchColumn();
    $freePlanId = $freePlanId !== false ? (int) $freePlanId : null;
} catch (PDOException $e) {
    $freePlanId = null;
}

$availability = check_free_plan_availability($userId);

$freePlan = [
    'plan_id'        => $freePlanId,
    'cooldown_hours' => get_free_plan_cooldown_hours(),
    'can_claim'      => $availability['allowed'],
    'claimed_at'     => $availability['claimed_at'],
    'hours_left'     => $availability['hours_left'],
    'message'        => $availability['message'],
];

$userBlock = [
    'id'                        => $userId,
    'username'                  => $user['username'],
    'display_name'              => $user['display_name'] ?: $user['username'],
    'email'                     => $user['email'] ?? '',
    'requests_today'            => (int) $user['requests_today'],
    'daily_limit'               => (int) ($user['effective_limit'] ?? $user['daily_limit']),
    'bonus_requests_remaining'  => $bonusRemaining,
    'plan_name'                 => $currentPlan['name'] ?? 'Free',
];

$payload = [
    'user'            => $userBlock,
    'current_plan'    => $currentPlan,
    'plan'            => $currentPlan,
    'subscriptions'   => $history,
    'addons'          => $addons,
    'addon_packs'     => $addons,
    'bonus'           => [
        'remaining'    => $bonusRemaining,
        'purchased'    => $bonusPurchased,
        'consumed'     => $bonusConsumed,
        'active_packs' => $activePacks,
    ],
    'free_plan'       => $freePlan,
    // The theme creator is a one-time purchase rather than a plan, but it is
    // part of what the user owns, so it belongs on this screen too.
    'theme_editor'    => get_theme_editor_status($user, $subscription),
    'currency_symbol' => '₹',
];

success_response(['data' => $payload] + $payload);
