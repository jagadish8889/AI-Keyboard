<?php
/**
 * API Keys Management
 * 
 * GET  /api/keys.php          — List user's API keys
 * POST /api/keys.php          — Create new API key
 *      Body: { "name": "My App" }
 * DELETE /api/keys.php?id=5   — Revoke an API key
 * 
 * Headers: Authorization: Bearer <token>
 */

require_once __DIR__ . '/../includes/functions.php';
require_once __DIR__ . '/../includes/auth.php';
require_once __DIR__ . '/../config/database.php';

check_maintenance();

$user = authenticate_request();
$method = $_SERVER['REQUEST_METHOD'];

try {
    $db = Database::getConnection();

    switch ($method) {
        case 'GET':
            // List user's keys
            $stmt = $db->prepare(
                'SELECT id, key_name, api_key, is_active, last_used_at, created_at
                 FROM ai_keyboard_api_keys
                 WHERE user_id = :uid
                 ORDER BY created_at DESC'
            );
            $stmt->execute([':uid' => $user['id']]);
            $keys = $stmt->fetchAll();

            // Mask keys for security
            foreach ($keys as &$key) {
                $key['api_key_masked'] = substr($key['api_key'], 0, 8) . '...' . substr($key['api_key'], -4);
            }

            success_response(['keys' => $keys]);
            break;

        case 'POST':
            // Create new API key
            $body = get_json_body();
            $keyName = trim($body['name'] ?? 'Default');

            // Check max keys limit
            $stmt = $db->prepare('SELECT COUNT(*) as cnt FROM ai_keyboard_api_keys WHERE user_id = :uid');
            $stmt->execute([':uid' => $user['id']]);
            if ((int) $stmt->fetch()['cnt'] >= 10) {
                error_response('Maximum 10 API keys allowed');
            }

            $apiKey = 'ak_' . generate_token(32);

            $stmt = $db->prepare(
                'INSERT INTO ai_keyboard_api_keys (user_id, key_name, api_key)
                 VALUES (:uid, :name, :key)'
            );
            $stmt->execute([
                ':uid'  => $user['id'],
                ':name' => $keyName,
                ':key'  => $apiKey,
            ]);

            success_response([
                'message' => 'API key created successfully',
                'api_key' => $apiKey,
                'id'      => (int) $db->lastInsertId(),
                'warning' => 'Save this key now — it won\'t be shown again!',
            ]);
            break;

        case 'DELETE':
            // Revoke API key
            $keyId = (int) ($_GET['id'] ?? 0);
            if ($keyId <= 0) {
                error_response('Key ID is required');
            }

            $stmt = $db->prepare(
                'UPDATE ai_keyboard_api_keys SET is_active = 0 WHERE id = :id AND user_id = :uid'
            );
            $stmt->execute([':id' => $keyId, ':uid' => $user['id']]);

            if ($stmt->rowCount() === 0) {
                error_response('Key not found');
            }

            success_response(['message' => 'API key revoked']);
            break;

        default:
            error_response('Method not allowed', 405);
    }

} catch (PDOException $e) {
    error_response('Failed to manage API keys', 500);
}
