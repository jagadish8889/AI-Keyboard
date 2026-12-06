<?php
/**
 * Login API
 * 
 * POST /api/login.php
 * Body: { "username": "...", "password": "..." }
 *
 * `username` accepts either the account username OR the account email.
 *
 * Returns: { "success": true, "token": "...", "user": { ... },
 *            "data": { "token": "...", "user": { ... } } }
 */

require_once __DIR__ . '/../includes/functions.php';
require_once __DIR__ . '/../config/database.php';

check_maintenance();

if ($_SERVER['REQUEST_METHOD'] !== 'POST') {
    error_response('Method not allowed. Use POST.', 405);
}

$body = get_json_body();
$identifier = trim($body['username'] ?? $body['email'] ?? '');
$password = $body['password'] ?? '';

if (empty($identifier) || empty($password)) {
    error_response('Username/email and password are required');
}

try {
    $db = Database::getConnection();

    // Accept either the account username or the account email.
    $stmt = $db->prepare(
        'SELECT id, username, password_hash, display_name, role, is_active,
                requests_today, daily_limit, email
         FROM ai_keyboard_users
         WHERE username = :identifier OR email = :email
         LIMIT 1'
    );
    $stmt->execute([
        ':identifier' => $identifier,
        ':email'      => strtolower($identifier),
    ]);
    $user = $stmt->fetch();

    if (!$user) {
        error_response('Invalid username/email or password', 401);
    }

    if (!$user['is_active']) {
        error_response('Account is disabled', 403);
    }

    if (!password_verify($password, $user['password_hash'])) {
        error_response('Invalid username/email or password', 401);
    }

    // Generate new token
    require_once __DIR__ . '/../includes/functions.php';
    $token = generate_token();

    $stmt = $db->prepare(
        'UPDATE ai_keyboard_users
         SET api_token = :token, last_login_at = NOW()
         WHERE id = :id'
    );
    $stmt->execute([
        ':token' => $token,
        ':id'    => $user['id'],
    ]);

    $userData = [
        'id'             => (int) $user['id'],
        'username'       => $user['username'],
        'display_name'   => $user['display_name'] ?: $user['username'],
        'role'           => $user['role'],
        'requests_today' => (int) $user['requests_today'],
        'daily_limit'    => (int) $user['daily_limit'],
        'email'          => $user['email'] ?? '',
    ];

    success_response([
        'data' => [
            'token' => $token,
            'user'  => $userData,
        ],
        // Flat copy — the documented contract is { success, token, user }.
        // (verify.php already returns both shapes for the same reason.)
        'token' => $token,
        'user'  => $userData,
    ]);

} catch (PDOException $e) {
    error_response('Login failed. Please try again.', 500);
}
