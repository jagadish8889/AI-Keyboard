<?php
/**
 * Verify API — Check if a token is still valid
 * 
 * GET /api/verify.php
 * Headers: Authorization: Bearer <token>
 * 
 * Returns: { "success": true, "data": { "user": { ... } } }
 */

require_once __DIR__ . '/../includes/functions.php';
require_once __DIR__ . '/../includes/auth.php';

check_maintenance();

if ($_SERVER['REQUEST_METHOD'] !== 'GET') {
    error_response('Method not allowed. Use GET.', 405);
}

$user = authenticate_request();

// Get effective daily limit from subscription plan (not stale user value)
$effectiveLimit = $user['effective_limit'] ?? (int) $user['daily_limit'];

// The app's dashboard shows the user's plan, expiry and bonus balance — those
// were never sent, so a purchased plan/add-on was invisible there.
$subscription = get_user_subscription((int) $user['id']);
$planName     = $subscription ? $subscription['plan_name'] : 'Free';

$userData = [
        'id'                        => (int) $user['id'],
        'username'                  => $user['username'],
        'display_name'              => $user['display_name'] ?: $user['username'],
        'role'                      => $user['role'],
        'requests_today'            => (int) $user['requests_today'],
        'daily_limit'               => $effectiveLimit,
        'email'                     => $user['email'] ?? '',
        'plan_id'                   => $subscription ? (int) $subscription['plan_id'] : null,
        'plan_name'                 => $planName,
        'bonus_requests_remaining'  => (int) ($user['bonus_requests_remaining'] ?? 0),
        'subscription_status'       => $subscription ? $subscription['status'] : 'none',
        'subscription_end_date'     => $subscription ? $subscription['end_date'] : null,
        // Theme creator entitlement. The app caches this so the Settings and
        // Themes screens know whether to open the editor or show the paywall
        // without a round trip of their own.
        'theme_editor'              => get_theme_editor_status($user, $subscription),
];

success_response([
    'data' => [
        'user' => $userData,
    ],
    // Keep compatibility with older API consumers.
    'user' => $userData,
]);
