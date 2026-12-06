<?php
/**
 * Translate API — Translate text between languages
 * 
 * POST /api/translate.php
 * Headers: Authorization: Bearer <token>
 * Body: { "text": "Hello", "source_lang": "en", "target_lang": "hi" }
 * 
 * Supported: en, hi, te + any language the model knows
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
$text       = trim($body['text'] ?? '');
$sourceLang = trim($body['source_lang'] ?? 'en');
$targetLang = trim($body['target_lang'] ?? 'hi');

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
    $translated = $ai->translate($text, $sourceLang, $targetLang);
    $latency = $ai->getLastLatency();

    log_ai_usage($user['id'], 'translate', $text, $translated, null, $latency, $targetLang);
    increment_request_count($user['id']);

    success_response([
        'data' => [
            'original'    => $text,
            'translated'  => $translated,
            'source_lang' => $sourceLang,
            'target_lang' => $targetLang,
        ],
    ]);

} catch (RuntimeException $e) {
    error_response('AI service error: ' . $e->getMessage(), 503);
}
