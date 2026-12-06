<?php
/**
 * Theme Editor API — entitlement status for the theme creator.
 *
 * GET /api/theme-editor.php
 * Headers: Authorization: Bearer <token>
 *
 * The app calls this before opening the creator (Settings → Premium & photo),
 * and again after a purchase, to decide between opening the editor and showing
 * the paywall.
 *
 * Returns: {
 *   success: true,
 *   data: {
 *     enabled, unlocked, via_plan, in_trial, can_use,
 *     price, currency, currency_symbol, needs_payment,
 *     trial_days, trial_ends_at, days_left, unlocked_at,
 *     razorpay_key_id, message
 *   },
 *   ...the same keys flat, for consumers that read top-level fields.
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
$status = get_theme_editor_status($user);

success_response(['data' => $status] + $status);
