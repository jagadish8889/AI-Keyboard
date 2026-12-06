<?php
/**
 * Generate API — Fix grammar, make simple English sentences
 * 
 * POST /api/generate.php
 * Headers: Authorization: Bearer <token>
 * Body: { "text": "im go store", "language": "en" }
 * 
 * Returns: { "success": true, "data": { "original": "...", "generated": "..." } }
 */

require_once __DIR__ . '/../includes/functions.php';
require_once __DIR__ . '/../includes/auth.php';
require_once __DIR__ . '/../includes/ai_client.php';

check_maintenance();

if ($_SERVER['REQUEST_METHOD'] !== 'POST') {
    error_response('Method not allowed. Use POST.', 405);
}

$user = authenticate_request();

// Check feature access
if (!check_feature_access($user['id'], 'generate')) {
    error_response('Your plan does not include "Generate" feature. Upgrade to access it.', 403);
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

// Content moderation
$moderation = moderate_content($text);
if (!$moderation['approved']) {
    error_response('Content blocked: ' . $moderation['reason'], 403);
}

check_daily_limit($user['requests_today'], $user['daily_limit'], (int)($user['bonus_requests_remaining'] ?? 0));

try {
    $ai = new AIClient();
    $generated = $ai->generate($text, $language);
    $latency = $ai->getLastLatency();

    log_ai_usage($user['id'], 'generate', $text, $generated, null, $latency, $language);
    increment_request_count($user['id']);

    success_response([
        'data' => [
            'original'  => $text,
            'generated' => $generated,
            'language'  => $language,
        ],
    ]);

} catch (RuntimeException $e) {
    error_response('AI service error: ' . $e->getMessage(), 503);
}
