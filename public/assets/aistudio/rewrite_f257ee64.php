<?php
/**
 * Rewrite API — Rewrite a sentence differently
 * 
 * POST /api/rewrite.php
 * Headers: Authorization: Bearer <token>
 * Body: { "text": "Hello, how are you?", "language": "en" }
 * 
 * Returns: { "success": true, "data": { "original": "...", "rewritten": "..." } }
 */

require_once __DIR__ . '/../includes/functions.php';
require_once __DIR__ . '/../includes/auth.php';
require_once __DIR__ . '/../includes/ai_client.php';

check_maintenance();

if ($_SERVER['REQUEST_METHOD'] !== 'POST') {
    error_response('Method not allowed. Use POST.', 405);
}

$user = authenticate_request();

if (!check_feature_access($user['id'], 'rewrite')) {
    error_response('Your plan does not include "Rewrite" feature. Upgrade to access it.', 403);
}

$body = get_json_body();
$text     = trim($body['text'] ?? '');
$language = trim($body['language'] ?? 'en');

if (empty($text)) {
    error_response('Text is required');
}

$maxLen = get_max_text_length();
if (strlen($text) > $maxLen) {
    error_response('Text must be under ' . $maxLen . ' characters');
}

$moderation = moderate_content($text);
if (!$moderation['approved']) {
    error_response('Content blocked: ' . $moderation['reason'], 403);
}

check_daily_limit($user['requests_today'], $user['daily_limit'], (int)($user['bonus_requests_remaining'] ?? 0));

try {
    $ai = new AIClient();
    $rewritten = $ai->rewrite($text, $language);
    $latency = $ai->getLastLatency();

    log_ai_usage($user['id'], 'rewrite', $text, $rewritten, null, $latency, $language);
    increment_request_count($user['id']);

    success_response([
        'data' => [
            'original'  => $text,
            'rewritten' => $rewritten,
        ],
    ]);

} catch (RuntimeException $e) {
    error_response('AI service error: ' . $e->getMessage(), 503);
}
