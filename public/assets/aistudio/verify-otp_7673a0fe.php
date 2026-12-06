<?php
/**
 * Verify OTP API — Verify the OTP code
 * 
 * POST /api/verify-otp.php
 * Body: { "email": "user@example.com", "otp": "123456", "purpose": "registration" }
 * 
 * Returns: { "success": true, "message": "Email verified",
 *            "token": "...", "verification_token": "...",
 *            "data": { "verification_token": "..." } }
 *
 * Both the flat and nested forms are returned because API consumers differ:
 * the Android app reads data.verification_token, the web flow reads the flat token.
 */

require_once __DIR__ . '/../includes/functions.php';
require_once __DIR__ . '/../config/database.php';

if ($_SERVER['REQUEST_METHOD'] !== 'POST') {
    error_response('Method not allowed. Use POST.', 405);
}

$body = get_json_body();
$email   = trim(strtolower($body['email'] ?? ''));
$otp     = trim($body['otp'] ?? '');
$purpose = trim($body['purpose'] ?? 'registration');

if (empty($email) || empty($otp)) {
    error_response('Email and OTP are required');
}

if (!preg_match('/^\d{6}$/', $otp)) {
    error_response('OTP must be a 6-digit code');
}

try {
    $db = Database::getConnection();

    // Find valid OTP
    $stmt = $db->prepare(
        'SELECT id, otp_code, expires_at, attempts
         FROM ai_keyboard_otp_codes
         WHERE email = :email AND purpose = :purpose AND is_used = 0
         ORDER BY created_at DESC
         LIMIT 1'
    );
    $stmt->execute([':email' => $email, ':purpose' => $purpose]);
    $record = $stmt->fetch();

    if (!$record) {
        error_response('No OTP found. Please request a new one.', 400);
    }

    // Check attempts
    if ((int) $record['attempts'] >= 3) {
        error_response('Too many failed attempts. Please request a new OTP.', 429);
    }

    // Check expiry
    if (strtotime($record['expires_at']) < time()) {
        error_response('OTP has expired. Please request a new one.', 400);
    }

    // Verify OTP
    if ($record['otp_code'] !== $otp) {
        // Increment attempts
        $db->prepare('UPDATE ai_keyboard_otp_codes SET attempts = attempts + 1 WHERE id = :id')
           ->execute([':id' => $record['id']]);
        error_response('Invalid OTP code. ' . (2 - (int) $record['attempts']) . ' attempts remaining.', 400);
    }

    // Mark OTP as used
    $db->prepare('UPDATE ai_keyboard_otp_codes SET is_used = 1 WHERE id = :id')
       ->execute([':id' => $record['id']]);

    // Generate a verification token (valid for 15 minutes)
    $verificationToken = generate_token(32);
    $tokenExpiry = date('Y-m-d H:i:s', time() + 900);

    // Store verification token in a simple way — we'll use a special OTP record
    // The token is: verified_{token}
    $stmt = $db->prepare(
        'INSERT INTO ai_keyboard_otp_codes (email, otp_code, purpose, expires_at)
         VALUES (:email, :token, :purpose, :expires)'
    );
    $stmt->execute([
        ':email'   => $email . '_verified',
        ':token'   => $verificationToken,
        ':purpose' => $purpose . '_verified',
        ':expires' => $tokenExpiry,
    ]);

    success_response([
        'message'            => 'OTP verified successfully',
        'token'              => $verificationToken,
        'verification_token' => $verificationToken,
        'expires_in'         => 900,
        'data'               => [
            'verification_token' => $verificationToken,
        ],
    ]);

} catch (PDOException $e) {
    error_log("[AI Keyboard] verify-otp PDOException: " . $e->getMessage());
    error_response('Verification failed. Database error.', 500);
}
