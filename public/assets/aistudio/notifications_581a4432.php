<?php
/**
 * Notifications API — the messages the admin panel has sent to this user.
 *
 * GET  /api/notifications.php?since_id=<id>&limit=<n>
 * Headers: Authorization: Bearer <token>
 *
 * The app calls this when it opens (and no more often than
 * `poll_minutes`), then raises an Android notification for anything it has not
 * shown before. Nothing is pushed from the server — the feed is pulled — so the
 * feature needs no Firebase project and works on any account.
 *
 * `since_id` is the app's cursor: pass the `latest_id` from the previous call
 * and only newer messages come back. Omit it for the full (recent) feed.
 *
 * Returns: {
 *   success: true,
 *   data: {
 *     notifications: [ { id, title, body, type, action_url, action_label,
 *                        send_push, is_pinned, is_read, sent_at, created_at } ],
 *     unread:       <int>,
 *     latest_id:    <int>,
 *     poll_minutes: <int>,
 *     enabled:      <bool>,
 *     app_update:   { latest_version, latest_version_code, message, url, notify }
 *   },
 *   // Flat copies, in the style of the other endpoints.
 *   notifications: [...], unread: <int>, latest_id: <int>
 * }
 */

require_once __DIR__ . '/../includes/functions.php';
require_once __DIR__ . '/../includes/auth.php';
require_once __DIR__ . '/../includes/notifications.php';
require_once __DIR__ . '/../config/database.php';

check_maintenance();

if ($_SERVER['REQUEST_METHOD'] !== 'GET') {
    error_response('Method not allowed. Use GET.', 405);
}

$user   = authenticate_request();
$userId = (int) $user['id'];

// Plan-targeted messages are addressed to whoever is on that plan *now*.
$subscription = get_user_subscription($userId);
$planId       = $subscription ? (int) $subscription['plan_id'] : null;

$sinceId = isset($_GET['since_id']) ? max(0, (int) $_GET['since_id']) : 0;
$limit   = isset($_GET['limit']) ? (int) $_GET['limit'] : 50;

$enabled = is_notifications_enabled();

// Always report the unread count and the app-update notice: a silenced feed
// should stop NEW messages arriving, not blank the screen.
$items = $enabled ? get_notifications_for_user($userId, $planId, $sinceId, $limit) : [];

$payload = [
    'notifications' => $items,
    'unread'        => $enabled ? count_unread_notifications($userId, $planId) : 0,
    'latest_id'     => $enabled ? get_latest_notification_id($userId, $planId) : 0,
    'poll_minutes'  => get_notification_poll_minutes(),
    'enabled'       => $enabled,
    'app_update'    => get_app_update_info(),
];

success_response(['data' => $payload] + $payload);
