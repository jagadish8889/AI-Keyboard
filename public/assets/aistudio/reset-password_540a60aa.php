<?php
/**
 * Reset Password API — Set new password after OTP verification
 * 
 * POST /api/reset-password.php
 * Body: { "email": "user@example.com", "verification_token": "...", "new_password": "newpass123" }
 */

require_once __DIR__ . '/../includes/functions.php';
require_once __DIR__ . '/../config/database.php';

if ($_SERVER['REQUEST_METHOD'] !== 'POST') {
    error_response('Method not allowed. Use POST.', 405);
}

$body = get_json_body();
$email = trim(strtolower($body['email'] ?? ''));

// Accept the token under either name: the web page and the Android app send
// `verification_token` (what verify-otp.php returns); `token` is accepted too
// so callers that echo the response field verbatim still work.
$verificationToken = trim($body['verification_token'] ?? $body['token'] ?? '');

$newPassword    = $body['new_password'] ?? '';
$confirmPassword = $body['confirm_password'] ?? '';

if (empty($email) || empty($verificationToken) || empty($newPassword)) {
    error_response('Email, verification token, and new password are required');
}

if (!filter_var($email, FILTER_VALIDATE_EMAIL)) {
    error_response('A valid email is required');
}

if (strlen($newPassword) < 6) {
    error_response('Password must be at least 6 characters');
}

// Only enforced when the client actually sends the confirmation field.
if ($confirmPassword !== '' && !hash_equals($newPassword, $confirmPassword)) {
    error_response('The two passwords do not match');
}

try {
    $db = Database::getConnection();

    // Verify the verification token
    $stmt = $db->prepare(
        'SELECT id, expires_at
         FROM ai_keyboard_otp_codes
         WHERE email = :email AND otp_code = :token
         AND purpose = "password_reset_verified" AND is_used = 0
         ORDER BY created_at DESC
         LIMIT 1'
    );
    $stmt->execute([
        ':email' => $email . '_verified',
        ':token' => $verificationToken,
    ]);
    $record = $stmt->fetch();

    if (!$record) {
        error_response('Invalid or expired verification token. Please verify OTP again.', 400);
    }

    if (strtotime($record['expires_at']) < time()) {
        error_response('Verification token expired. Please verify OTP again.', 400);
    }

    // Make sure the account exists before we touch anything.
    $check = $db->prepare('SELECT id FROM ai_keyboard_users WHERE email = :email');
    $check->execute([':email' => $email]);
    $accountId = $check->fetchColumn();

    if ($accountId === false) {
        error_response('No account found with this email', 404);
    }

    // Update password. api_token is rotated to NULL so any session that was
    // holding a stolen token is signed out (a password reset is the normal
    // response to a compromise).
    $hash = password_hash($newPassword, PASSWORD_BCRYPT, ['cost' => 12]);
    $stmt = $db->prepare(
        'UPDATE ai_keyboard_users
         SET password_hash = :hash, api_token = NULL, email_verified = 1
         WHERE email = :email'
    );
    $stmt->execute([':hash' => $hash, ':email' => $email]);

    // Consume this token and any other outstanding reset artifacts for the
    // address, so a copied link/OTP cannot be replayed.
    $db->prepare(
        'UPDATE ai_keyboard_otp_codes SET is_used = 1
         WHERE id = :id OR (email = :verified_email AND is_used = 0)'
    )->execute([
        ':id'             => $record['id'],
        ':verified_email' => $email . '_verified',
    ]);

    $db->prepare(
        'UPDATE ai_keyboard_otp_codes SET is_used = 1
         WHERE email = :email AND purpose = "password_reset" AND is_used = 0'
    )->execute([':email' => $email]);

    success_response([
        'message' => 'Password reset successfully! You can now login with your new password.',
    ]);

} catch (PDOException $e) {
    error_response('Password reset failed', 500);
}
