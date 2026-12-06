<?php
/**
 * Send OTP API — Sends verification code to email
 * 
 * POST /api/send-otp.php
 * Body: { "email": "user@example.com", "purpose": "registration" }
 * 
 * Purposes: registration, password_reset
 * 
 * Returns: { "success": true, "message": "OTP sent to your email", "expires_in": 300 }
 */

require_once __DIR__ . '/../includes/functions.php';
require_once __DIR__ . '/../config/database.php';
require_once __DIR__ . '/../config/app.php';

if ($_SERVER['REQUEST_METHOD'] !== 'POST') {
    error_response('Method not allowed. Use POST.', 405);
}

$body = get_json_body();
$email   = trim(strtolower($body['email'] ?? ''));
$purpose = trim($body['purpose'] ?? 'registration');

if (empty($email) || !filter_var($email, FILTER_VALIDATE_EMAIL)) {
    error_response('Valid email is required');
}

if (!in_array($purpose, ['registration', 'password_reset'])) {
    error_response('Invalid purpose. Use: registration, password_reset');
}

try {
    $db = Database::getConnection();

    // Check if email already registered (for registration purpose)
    if ($purpose === 'registration') {
        $stmt = $db->prepare('SELECT id FROM ai_keyboard_users WHERE email = :email');
        $stmt->execute([':email' => $email]);
        if ($stmt->fetch()) {
            error_response('Email already registered. Please login or use password reset.');
        }
    }

    // Check if email exists (for password reset)
    if ($purpose === 'password_reset') {
        $stmt = $db->prepare('SELECT id FROM ai_keyboard_users WHERE email = :email');
        $stmt->execute([':email' => $email]);
        if (!$stmt->fetch()) {
            error_response('No account found with this email');
        }
    }

    // Rate limit: max 3 OTPs per email per hour
    $stmt = $db->prepare(
        "SELECT COUNT(*) as cnt FROM ai_keyboard_otp_codes
         WHERE email = :email AND created_at >= DATE_SUB(NOW(), INTERVAL 1 HOUR)"
    );
    $stmt->execute([':email' => $email]);
    if ((int) $stmt->fetch()['cnt'] >= 3) {
        error_response('Too many OTP requests. Please try again later.', 429);
    }

    // Generate random 6-digit OTP
    $otp = str_pad((string) random_int(0, 999999), 6, '0', STR_PAD_LEFT);
    $expiresAt = date('Y-m-d H:i:s', time() + 300); // 5 minutes

    // Store OTP
    $stmt = $db->prepare(
        'INSERT INTO ai_keyboard_otp_codes (email, otp_code, purpose, expires_at)
         VALUES (:email, :otp, :purpose, :expires)'
    );
    $stmt->execute([
        ':email'   => $email,
        ':otp'     => $otp,
        ':purpose' => $purpose,
        ':expires' => $expiresAt,
    ]);

    // Send email with OTP
    require_once __DIR__ . '/../includes/email.php';
    $mailer = new EmailSender();

    if ($mailer->isConfigured()) {
        $appName = get_setting('app_name', 'AI Keyboard');

        if ($purpose === 'registration') {
            $subject = "Verify your email - {$appName}";
            $title = "📧 Verify Your Email";
            $content = "
                <p>Thanks for signing up!</p>
                <p>Your verification code is:</p>
                <div style='background:#f1f5f9;padding:16px;border-radius:8px;
                            text-align:center;font-size:32px;font-weight:700;
                            letter-spacing:8px;color:#6366f1;margin:20px 0;'>
                    {$otp}
                </div>
                <p>This code expires in <strong>5 minutes</strong>.</p>
                <p>If you didn't request this, please ignore this email.</p>";
        } else {
            $subject = "Password Reset - {$appName}";
            $title = "🔑 Reset Your Password";
            $content = "
                <p>We received a request to reset your password.</p>
                <p>Your OTP code is:</p>
                <div style='background:#f1f5f9;padding:16px;border-radius:8px;
                            text-align:center;font-size:32px;font-weight:700;
                            letter-spacing:8px;color:#6366f1;margin:20px 0;'>
                    {$otp}
                </div>
                <p>This code expires in <strong>5 minutes</strong>.</p>
                <p>If you didn't request this, please ignore this email.</p>";
        }

        $result = $mailer->sendTemplate($email, $subject, $title, $content);

        if (!$result['success']) {
            // Email failed — fallback: return OTP directly so user can proceed
            success_response([
                'message'    => 'OTP generated (email delivery failed, use code below)',
                'expires_in' => 300,
                'otp'        => $otp,
                'warning'    => 'SMTP error: ' . $result['message'] . '. Configure email in Admin → Settings.',
            ]);
            exit;
        }
    } else {
        // SMTP not configured — return OTP for development
        success_response([
            'message'    => 'OTP sent to your email',
            'expires_in' => 300,
            'otp'        => $otp,
            'warning'    => 'SMTP not configured. Configure email settings in admin panel.',
        ]);
        exit;
    }

    success_response([
        'message'    => 'OTP sent to your email',
        'expires_in' => 300,
    ]);

} catch (PDOException $e) {
    $errorMsg = $e->getMessage();
    error_log("[AI Keyboard] send-otp PDOException: " . $errorMsg);
    // Check for common database issues
    if (str_contains($errorMsg, 'Connection refused') || str_contains($errorMsg, 'could not find driver')) {
        error_response('Database connection failed. Please ensure MySQL is running on the server.', 500);
    } elseif (str_contains($errorMsg, 'Unknown database')) {
        error_response('Database "ai_keyboard" not found. Please run install.sql to set up the database.', 500);
    } elseif (str_contains($errorMsg, 'Base table or view not found')) {
        error_response('Database tables missing. Please run install.sql to create the required tables.', 500);
    } elseif (str_contains($errorMsg, 'Access denied')) {
        error_response('Database access denied. Check DB_USER/DB_PASS in config/app.php.', 500);
    } else {
        error_response('Failed to send OTP. Server database error. Check server error logs.', 500);
    }
}
