<?php
/**
 * Notification Read API — mark a message read (or dismissed), or clear the lot.
 *
 * POST /api/notification-read.php
 * Headers: Authorization: Bearer <token>
 * Body:    { "notification_id": 12 }                  mark one read
 *          { "notification_id": 12, "dismiss": true }  mark one read + hide it
 *          { "all": true }                             mark everything read
 *
 * Returns: { success: true, data: { marked: <int>, unread: <int> }, unread: <int> }
 *
 * A message can only be marked by a user who can actually see it — the
 * visibility check is what stops one account touching (and thereby probing for)
 * a message addressed to another.
 */

require_once __DIR__ . '/../includes/functions.php';
require_once __DIR__ . '/../includes/auth.php';
require_once __DIR__ . '/../includes/notifications.php';
require_once __DIR__ . '/../config/database.php';

check_maintenance();

if ($_SERVER['REQUEST_METHOD'] !== 'POST') {
    error_response('Method not allowed. Use POST.', 405);
}

$user   = authenticate_request();
$userId = (int) $user['id'];

$body = get_json_body();

$subscription = get_user_subscription($userId);
$planId       = $subscription ? (int) $subscription['plan_id'] : null;

$marked = 0;
$error  = '';

if (!empty($body['all'])) {
    $marked = mark_all_notifications_read($userId, $planId);
} else {
    $notificationId = (int) ($body['notification_id'] ?? 0);
    if ($notificationId <= 0) {
        error_response('notification_id is required (or pass "all": true).');
    }

    if (!notification_is_visible_to_user($notificationId, $userId, $planId)) {
        // Deliberately the same answer whether the id does not exist or belongs
        // to somebody else: the caller learns nothing about other accounts.
        error_response('Notification not found.', 404);
    }

    if (!mark_notification_read($userId, $notificationId, !empty($body['dismiss']))) {
        error_response('Could not update the notification. Please try again.', 500);
    }
    $marked = 1;
}

$payload = [
    'marked' => $marked,
    'unread' => count_unread_notifications($userId, $planId),
];

success_response(['data' => $payload] + $payload);
