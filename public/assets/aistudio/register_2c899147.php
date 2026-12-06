<?php
/**
 * Register API — User self-registration with OTP verification
 * 
 * Step 1: POST /api/send-otp.php   { email, purpose: "registration" }
 * Step 2: POST /api/verify-otp.php  { email, otp, purpose: "registration" }
 * Step 3: POST /api/register.php    { username, password, email, verification_token, ... }
 */

require_once __DIR__ . '/../includes/functions.php';
require_once __DIR__ . '/../config/database.php';
require_once __DIR__ . '/../config/app.php';

check_maintenance();

if ($_SERVER['REQUEST_METHOD'] !== 'POST') {
    error_response('Method not allowed. Use POST.', 405);
}

if (get_setting('allow_registration', 'true') !== 'true') {
    error_response('Registration is currently disabled', 403);
}

$body = get_json_body();
$username          = trim($body['username'] ?? '');
$password          = $body['password'] ?? '';
$email             = trim(strtolower($body['email'] ?? ''));
$phone             = trim($body['phone'] ?? '');
$displayName       = trim($body['display_name'] ?? $username);
$verificationToken = trim($body['verification_token'] ?? '');

// Validation
if (empty($username) || empty($password)) {
    error_response('Username and password are required');
}

if (empty($email)) {
    error_response('Email is required');
}

if (get_setting('require_email_verification', 'true') === 'true') {
    if (empty($verificationToken)) {
        error_response('Verification token is required. Verify OTP first.');
    }
}

if (strlen($username) < 3 || strlen($username) > 30) {
    error_response('Username must be 3-30 characters');
}

if (!preg_match('/^[a-zA-Z0-9_]+$/', $username)) {
    error_response('Username can only contain letters, numbers, and underscores');
}

if (strlen($password) < 6) {
    error_response('Password must be at least 6 characters');
}

if (!filter_var($email, FILTER_VALIDATE_EMAIL)) {
    error_response('Invalid email address');
}

// The id of the "registration_verified" row that proves the address, spent only
// once the account is actually created (see the note where it is marked used).
$verificationRecordId = null;

try {
    $db = Database::getConnection();

    // Verify OTP verification token if email verification is required
    if (get_setting('require_email_verification', 'true') === 'true') {
        $stmt = $db->prepare(
            'SELECT id, expires_at
             FROM ai_keyboard_otp_codes
             WHERE email = :email AND otp_code = :token
             AND purpose = "registration_verified" AND is_used = 0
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

        // Deliberately NOT marked used yet. The app lets a refused registration
        // be corrected (a username already taken, say) and resubmitted with the
        // same confirmation, so spending the token before the checks below would
        // force a needless second e-mail. It is spent just before the INSERT.
        $verificationRecordId = (int) $record['id'];
    }

    // Check if username exists
    $stmt = $db->prepare('SELECT id FROM ai_keyboard_users WHERE username = :u');
    $stmt->execute([':u' => $username]);
    if ($stmt->fetch()) {
        error_response('Username already taken');
    }

    // Check if email exists
    $stmt = $db->prepare('SELECT id FROM ai_keyboard_users WHERE email = :e');
    $stmt->execute([':e' => $email]);
    if ($stmt->fetch()) {
        error_response('Email already registered');
    }

    // Everything above can still refuse the request, so the confirmation is
    // spent here — at the last moment before the account exists.
    if ($verificationRecordId !== null) {
        $db->prepare('UPDATE ai_keyboard_otp_codes SET is_used = 1 WHERE id = :id')
           ->execute([':id' => $verificationRecordId]);
    }

    // Create user
    $trialDays     = (int) get_setting('free_trial_days', '7');
    $dailyLimit    = (int) get_setting('daily_limit_default', '100');
    $bonusRequests = (int) get_setting('welcome_bonus_requests', '20');
    $token         = generate_token();
    $hash          = password_hash($password, PASSWORD_BCRYPT, ['cost' => 12]);

    // last_active_date is written from PHP because authenticate_request()
    // compares it against PHP's date('Y-m-d'). Using MySQL CURDATE() here meant
    // the two clocks disagreed (IST vs UTC) and every request looked like a new
    // day for the first 5h30m of each day.
    // The welcome bonus used to be written into requests_today (the *used*
    // counter), so a brand new account looked like it had already spent its
    // whole allowance and the promised bonus requests never existed. It now
    // lands in bonus_requests_remaining, which is what check_daily_limit() and
    // increment_request_count() actually read.
    // base_daily_limit is the member's own everyday allowance, and no plan ever
    // overwrites it — that is what an "add" plan (plans.add_to_daily_limit) piles
    // its requests onto. Both start at the same figure; the trial subscription
    // below may lower `daily_limit` (replace mode) but leaves the base alone.
    $stmt = $db->prepare(
        'INSERT INTO ai_keyboard_users
         (username, password_hash, display_name, email, phone, api_token,
          daily_limit, base_daily_limit, requests_today, bonus_requests_remaining,
          email_verified, is_active, last_active_date)
         VALUES (:u, :h, :d, :e, :p, :t, :limit, :base, 0, :bonus, 1, 1, :today)'
    );
    $stmt->execute([
        ':u'     => $username,
        ':h'     => $hash,
        ':d'     => $displayName,
        ':e'     => $email,
        ':p'     => $phone,
        ':t'     => $token,
        ':limit' => $dailyLimit,
        ':base'  => $dailyLimit,
        ':bonus' => $bonusRequests,
        ':today' => date('Y-m-d'),
    ]);

    $userId = (int) $db->lastInsertId();

    // Give free trial subscription
    if ($trialDays > 0) {
        $startDate = date('Y-m-d');

        // Find the free trial plan (price = 0, first active plan by sort_order).
        //
        // `, id ASC` is the tie-breaker, not decoration: every plan priced at 0
        // matches, and admins routinely give them the same sort_order. Without
        // it the winner is decided by storage order, so adding a second free
        // plan (e.g. a theme-editor plan) could silently hand every new signup
        // that plan instead of the Free one — including its daily_limit.
        $freePlan = $db->query(
            'SELECT id, duration_days, daily_limit FROM ai_keyboard_plans WHERE price = 0 AND is_active = 1 ORDER BY sort_order ASC, id ASC LIMIT 1'
        )->fetch();

        if ($freePlan) {
            $planId = (int) $freePlan['id'];
            $freeEnd = date('Y-m-d', strtotime("+{$freePlan['duration_days']} days"));

            $stmt = $db->prepare(
                'INSERT INTO ai_keyboard_subscriptions
                 (user_id, plan_id, status, start_date, end_date)
                 VALUES (:uid, :pid, "trial", :start, :end)'
            );
            $stmt->execute([
                ':uid'   => $userId,
                ':pid'   => $planId,
                ':start' => $startDate,
                ':end'   => $freeEnd,
            ]);

            $db->prepare('UPDATE ai_keyboard_users SET plan_id = :pid, daily_limit = :limit WHERE id = :id')
               ->execute([':pid' => $planId, ':limit' => $freePlan['daily_limit'], ':id' => $userId]);
        }
    }

    // Send welcome email
    require_once __DIR__ . '/../includes/email.php';
    $mailer = new EmailSender();
    if ($mailer->isConfigured()) {
        $appName = get_setting('app_name', 'AI Keyboard');
        $mailer->sendTemplate(
            $email,
            "Welcome to {$appName}!",
            "🎉 Welcome, {$displayName}!",
            "
            <p>Your account has been created successfully!</p>
            <p>Here's what you get:</p>
            <ul>
                <li><strong>Welcome Bonus:</strong> {$bonusRequests} requests to start</li>
                <li><strong>Free Trial:</strong> {$trialDays} days of free access</li>
                <li><strong>Features:</strong> Text generation, rewriting, tone change, replies</li>
            </ul>
            <p>Start using the AI Keyboard app now and type smarter!</p>
            ",
            'Get Started',
            'https://ai.vjpinfotech.in'
        );
    }

    $userData = [
        'id'                       => $userId,
        'username'                 => $username,
        'display_name'             => $displayName,
        'role'                     => 'user',
        'email'                    => $email,
        'requests_today'           => 0,
        'daily_limit'              => $dailyLimit,
        'bonus_requests_remaining' => $bonusRequests,
    ];

    success_response([
        'message' => "Registration successful! Welcome bonus: {$bonusRequests} requests.",
        'data'    => [
            'token' => $token,
            'user'  => $userData,
        ],
        // Flat copy — the documented contract is { success, token, user }.
        'token'   => $token,
        'user'    => $userData,
    ]);

} catch (PDOException $e) {
    if ($e->getCode() == 23000) {
        error_response('Username or email already exists');
    }
    error_response('Registration failed. Please try again.', 500);
}
