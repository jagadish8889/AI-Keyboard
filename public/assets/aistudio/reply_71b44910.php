<?php
/**
 * Reply API — Generate a suggested reply to a message
 * 
 * POST /api/reply.php
 * Headers: Authorization: Bearer <token>
 * Body: { "message": "Are you coming?", "language": "en" }
 * 
 * Returns: { "success": true, "data": { "original": "...", "reply": "..." } }
 */

require_once __DIR__ . '/../includes/functions.php';
require_once __DIR__ . '/../includes/auth.php';
require_once __DIR__ . '/../includes/ai_client.php';

check_maintenance();

if ($_SERVER['REQUEST_METHOD'] !== 'POST') {
    error_response('Method not allowed. Use POST.', 405);
}

$user = authenticate_request();

if (!check_feature_access($user['id'], 'reply')) {
    error_response('Your plan does not include "Reply" feature. Upgrade to access it.', 403);
}

$body = get_json_body();
$message  = trim($body['message'] ?? '');
$language = trim($body['language'] ?? 'en');

if (empty($message)) {
    error_response('Message is required');
}

$maxLen = get_max_text_length();
if (strlen($message) > $maxLen) {
    error_response('Message must be under ' . $maxLen . ' characters');
}

$moderation = moderate_content($message);
if (!$moderation['approved']) {
    error_response('Content blocked: ' . $moderation['reason'], 403);
}

check_daily_limit($user['requests_today'], $user['daily_limit'], (int)($user['bonus_requests_remaining'] ?? 0));

try {
    $ai = new AIClient();
    $reply = $ai->reply($message, $language);
    $latency = $ai->getLastLatency();

    log_ai_usage($user['id'], 'reply', $message, $reply, null, $latency, $language);
    increment_request_count($user['id']);

    success_response([
        'data' => [
            'original' => $message,
            'reply'    => $reply,
            'language' => $language,
        ],
    ]);

} catch (RuntimeException $e) {
    error_response('AI service error: ' . $e->getMessage(), 503);
}
