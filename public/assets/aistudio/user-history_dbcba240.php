<?php
/**
 * User History API — User's own usage history
 * 
 * GET /api/user-history.php?limit=20&offset=0&feature=generate
 * Headers: Authorization: Bearer <token>
 */

require_once __DIR__ . '/../includes/functions.php';
require_once __DIR__ . '/../includes/auth.php';
require_once __DIR__ . '/../config/database.php';

check_maintenance();

if ($_SERVER['REQUEST_METHOD'] !== 'GET') {
    error_response('Method not allowed. Use GET.', 405);
}

$user = authenticate_request();

$limit   = min((int) ($_GET['limit'] ?? 20), 100);
$offset  = max((int) ($_GET['offset'] ?? 0), 0);
$feature = $_GET['feature'] ?? '';

try {
    $db = Database::getConnection();

    // NOTE: keep the row-query LIMIT/OFFSET out of this array. The count query
    // below has no LIMIT placeholders, and passing extra bound values makes PDO
    // throw HY093 ("Invalid parameter number") — the whole endpoint then fell
    // into the catch and answered 500, which is why the app's History screen
    // always failed.
    $params = [':uid' => $user['id']];

    $where = 'WHERE user_id = :uid';
    if (!empty($feature) && in_array($feature, ['generate', 'rewrite', 'tone', 'reply'])) {
        $where .= ' AND feature = :feature';
        $params[':feature'] = $feature;
    }

    // Total count
    $stmt = $db->prepare("SELECT COUNT(*) as total FROM ai_keyboard_usage_logs {$where}");
    $stmt->execute($params);
    $total = (int) $stmt->fetch()['total'];

    // Records — keep the documented input_text/output_text keys (the Android
    // 'HistoryData' model reads those) and repeat them as input/output for
    // older consumers. Previously only input/output were returned, so the app
    // rendered empty rows.
    $stmt = $db->prepare(
        "SELECT id, feature,
                input_text, input_text AS input,
                output_text, output_text AS output,
                tone, language,
                ai_latency_ms, created_at
         FROM ai_keyboard_usage_logs
         {$where}
         ORDER BY created_at DESC
         LIMIT :limit OFFSET :offset"
    );
    foreach ($params as $key => $value) {
        $stmt->bindValue($key, $value);
    }
    $stmt->bindValue(':limit', $limit, PDO::PARAM_INT);
    $stmt->bindValue(':offset', $offset, PDO::PARAM_INT);
    $stmt->execute();
    $rows = $stmt->fetchAll();

    // Ensure all rows have non-null strings for Android
    foreach ($rows as &$row) {
        $row['input_text'] = $row['input_text'] ?? '';
        $row['output_text'] = $row['output_text'] ?? '';
        $row['input'] = $row['input_text'];
        $row['output'] = $row['output_text'];
    }
    unset($row);

    // Get today's usage stats
    $stmt = $db->prepare(
        "SELECT feature, COUNT(*) as count
         FROM ai_keyboard_usage_logs
         WHERE user_id = :uid AND DATE(created_at) = CURDATE()
         GROUP BY feature"
    );
    $stmt->execute([':uid' => $user['id']]);
    $todayStats = $stmt->fetchAll();

    success_response([
        'data'        => $rows,
        'total'       => $total,
        'limit'       => $limit,
        'offset'      => $offset,
        'today_usage' => $todayStats,
        'user'        => [
            'requests_today'           => (int) $user['requests_today'],
            'daily_limit'              => (int) $user['daily_limit'],
            'bonus_requests_remaining' => (int) ($user['bonus_requests_remaining'] ?? 0),
        ],
    ]);

} catch (PDOException $e) {
    error_response('Failed to fetch history', 500);
}
