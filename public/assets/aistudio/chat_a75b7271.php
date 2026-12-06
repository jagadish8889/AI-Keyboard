<?php
/**
 * Chat API — Chat with local AI assistant
 * 
 * POST /api/chat.php
 * Headers: Authorization: Bearer <token>
 * Body: {
 *   "message": "How do I reset a user password in AD?",
 *   "assistant_type": "active_directory_expert",
 *   "system_prompt": "You are an AD expert...",
 *   "history": [{"role": "user", "content": "..."}, {"role": "assistant", "content": "..."}]
 * }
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
$message       = trim($body['message'] ?? '');
$assistantType = trim($body['assistant_type'] ?? '');
$systemPrompt  = trim($body['system_prompt'] ?? '');
$history       = $body['history'] ?? [];

if (empty($message)) {
    error_response('Message is required');
}

$maxLen = get_max_text_length();
if (strlen($message) > $maxLen) {
    error_response('Message must be under ' . $maxLen . ' characters');
}

// Content moderation, matching every other AI endpoint.
$moderation = moderate_content($message);
if (!$moderation['approved']) {
    error_response('Content blocked: ' . $moderation['reason'], 403);
}

// Chat was completely un-metered: this used to be an if-block with an empty
// body, so a user could make unlimited AI calls without ever consuming their
// daily allowance (or their purchased bonus requests). It is now a normal,
// counted feature like generate/rewrite/tone/reply.
check_daily_limit(
    (int) $user['requests_today'],
    (int) $user['daily_limit'],
    (int) ($user['bonus_requests_remaining'] ?? 0)
);

try {
    $ai = new AIClient();
    $response = $ai->chat($message, $systemPrompt, $assistantType, $history);
    $latency = $ai->getLastLatency();

    log_ai_usage($user['id'], 'chat', $message, $response, null, $latency, 'en');
    increment_request_count($user['id']);

    success_response([
        'data' => [
            'message'  => $response,
            'latency_ms' => $latency,
        ],
    ]);

} catch (RuntimeException $e) {
    error_response('AI service error: ' . $e->getMessage(), 503);
}
