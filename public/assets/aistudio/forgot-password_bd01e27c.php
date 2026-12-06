<?php
/**
 * Forgot Password API — Initiates password reset
 * 
 * POST /api/forgot-password.php
 * Body: { "email": "user@example.com" }
 * 
 * Step 1: Send OTP → /api/send-otp.php with purpose=password_reset
 * Step 2: Verify OTP → /api/verify-otp.php with purpose=password_reset
 * Step 3: Reset password → /api/reset-password.php with verification_token
 * 
 * This endpoint just redirects to send-otp. The app should call:
 *   1. POST /api/send-otp.php  { email, purpose: "password_reset" }
 *   2. POST /api/verify-otp.php { email, otp, purpose: "password_reset" }
 *   3. POST /api/reset-password.php { email, verification_token, new_password }
 */

require_once __DIR__ . '/../includes/functions.php';

if ($_SERVER['REQUEST_METHOD'] !== 'POST') {
    error_response('Method not allowed. Use POST.', 405);
}

$body = get_json_body();
$email = trim(strtolower($body['email'] ?? ''));

if (empty($email) || !filter_var($email, FILTER_VALIDATE_EMAIL)) {
    error_response('Valid email is required');
}

success_response([
    'message'  => 'To reset your password, follow these steps:',
    'steps'    => [
        '1' => 'POST /api/send-otp.php  { email, purpose: "password_reset" }',
        '2' => 'POST /api/verify-otp.php { email, otp, purpose: "password_reset" }',
        '3' => 'POST /api/reset-password.php { email, verification_token, new_password }',
    ],
]);
