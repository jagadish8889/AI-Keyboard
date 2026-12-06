<?php
/**
 * Explain API — Explain difficult text in simple terms
 * 
 * POST /api/explain.php
 * Headers: Authorization: Bearer <token>
 * Body: { "text": "DNS resolves domain names to IP addresses..." }
 */

require_once __DIR__ . '/../includes/functions.php';
require_once __DIR__ . '/../includes/auth.php';
require_once __DIR__ . '/../includes/ai_client.php';

check_maintenance();

if ($_SERVER['REQUEST_METHOD'] !== 'POST') {
    error_response('Method not allowed. Use POST.', 405);
}

$user = authenticate_request();

$body = get_json_body();
$text = trim($body['text'] ?? '');

if (empty($text)) {
    error_response('Text is required');
}

$maxLen = get_max_text_length();
if (strlen($text) > $maxLen) {
    error_response('Text must be under ' . $maxLen . ' characters');
}

check_daily_limit($user['requests_today'], $user['daily_limit'], (int)($user['bonus_requests_remaining'] ?? 0));

try {
    $ai = new AIClient();
    $explained = $ai->explain($text);
    $latency = $ai->getLastLatency();

    log_ai_usage($user['id'], 'explain', $text, $explained, null, $latency);
    increment_request_count($user['id']);

    success_response([
        'data' => [
            'original'  => $text,
            'explained' => $explained,
        ],
    ]);

} catch (RuntimeException $e) {
    error_response('AI service error: ' . $e->getMessage(), 503);
}
