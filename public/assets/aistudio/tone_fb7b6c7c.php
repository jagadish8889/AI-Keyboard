<?php
/**
 * Tone API — Change the tone of text
 * 
 * POST /api/tone.php
 * Headers: Authorization: Bearer <token>
 * Body: { "text": "I'm going to the store.", "tone": "formal", "language": "en" }
 * 
 * Available tones: formal, casual, friendly, professional, sarcastic, optimistic, serious
 * 
 * Returns: { "success": true, "data": { "original": "...", "tone": "...", "generated": "..." } }
 */

require_once __DIR__ . '/../includes/functions.php';
require_once __DIR__ . '/../includes/auth.php';
require_once __DIR__ . '/../includes/ai_client.php';

check_maintenance();

if ($_SERVER['REQUEST_METHOD'] !== 'POST') {
    error_response('Method not allowed. Use POST.', 405);
}

$user = authenticate_request();

if (!check_feature_access($user['id'], 'tone')) {
    error_response('Your plan does not include "Tone Change" feature. Upgrade to access it.', 403);
}

$body = get_json_body();
$text     = trim($body['text'] ?? '');
$tone     = trim($body['tone'] ?? 'friendly');
$language = trim($body['language'] ?? 'en');

if (empty($text)) {
    error_response('Text is required');
}

$maxLen = get_max_text_length();
if (strlen($text) > $maxLen) {
    error_response('Text must be under ' . $maxLen . ' characters');
}

// Accept any tone description — the AI can handle any tone the user specifies
if (strlen($tone) > 100) {
    error_response('Tone description too long (max 100 characters)');
}

$moderation = moderate_content($text);
if (!$moderation['approved']) {
    error_response('Content blocked: ' . $moderation['reason'], 403);
}

check_daily_limit($user['requests_today'], $user['daily_limit'], (int)($user['bonus_requests_remaining'] ?? 0));

try {
    $ai = new AIClient();
    $generated = $ai->changeTone($text, $tone, $language);
    $latency = $ai->getLastLatency();

    log_ai_usage($user['id'], 'tone', $text, $generated, $tone, $latency, $language);
    increment_request_count($user['id']);

    if (empty(trim($generated))) {
        error_response(
            'AI returned an empty result. The model may not support this tone. Try a different tone or check your AI backend.',
            503
        );
    }

    success_response([
        'data' => [
            'original'  => $text,
            'tone'      => $tone,
            'generated' => $generated,
            'language'  => $language,
        ],
    ]);

} catch (RuntimeException $e) {
    error_response('AI service error: ' . $e->getMessage(), 503);
}
