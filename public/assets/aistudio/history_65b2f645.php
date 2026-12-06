<?php
/**
 * History API — Get usage history
 * 
 * GET /api/history.php?limit=50&offset=0&user_id=1
 * Headers: Authorization: Bearer <token> (admin only)
 * 
 * Returns: { "success": true, "history": [...], "total": 100 }
 */

require_once __DIR__ . '/../includes/functions.php';
require_once __DIR__ . '/../includes/auth.php';
require_once __DIR__ . '/../config/database.php';

check_maintenance();

if ($_SERVER['REQUEST_METHOD'] !== 'GET') {
    error_response('Method not allowed. Use GET.', 405);
}

$user = require_admin();  // Only admins can view all history

$limit  = min((int) ($_GET['limit'] ?? 50), 200);
$offset = max((int) ($_GET['offset'] ?? 0), 0);
$userId = isset($_GET['user_id']) ? (int) $_GET['user_id'] : null;

try {
    $db = Database::getConnection();
    // The count query has no LIMIT placeholders, so keep those values separate —
    // executing it with extra bound parameters throws HY093 in PDO.
    $params = [];

    $where = '';
    if ($userId) {
        $where = 'WHERE l.user_id = :user_id';
        $params[':user_id'] = $userId;
    }

    // Get total count
    $countStmt = $db->prepare(
        "SELECT COUNT(*) as total FROM ai_keyboard_usage_logs l {$where}"
    );
    $countStmt->execute($params);
    $total = (int) $countStmt->fetch()['total'];

    // Get records
    $stmt = $db->prepare(
        "SELECT l.id, l.user_id, u.username, u.display_name,
                l.feature, l.input_text, l.output_text, l.tone,
                l.ai_latency_ms, l.ip_address, l.created_at
         FROM ai_keyboard_usage_logs l
         JOIN ai_keyboard_users u ON l.user_id = u.id
         {$where}
         ORDER BY l.created_at DESC
         LIMIT :limit OFFSET :offset"
    );
    foreach ($params as $key => $value) {
        $stmt->bindValue($key, $value);
    }
    $stmt->bindValue(':limit', $limit, PDO::PARAM_INT);
    $stmt->bindValue(':offset', $offset, PDO::PARAM_INT);
    $stmt->execute();
    $rows = $stmt->fetchAll();

    // Truncate long text for list view
    foreach ($rows as &$row) {
        $row['id'] = (int) $row['id'];
        $row['user_id'] = (int) $row['user_id'];
        $row['ai_latency_ms'] = (int) $row['ai_latency_ms'];
        if (strlen($row['input_text'] ?? '') > 100) {
            $row['input_text'] = mb_substr($row['input_text'], 0, 100) . '...';
        }
        if (strlen($row['output_text'] ?? '') > 100) {
            $row['output_text'] = mb_substr($row['output_text'], 0, 100) . '...';
        }
    }

    success_response([
        'history' => $rows,
        'total'   => $total,
        'limit'   => $limit,
        'offset'  => $offset,
    ]);

} catch (PDOException $e) {
    error_response('Failed to fetch history', 500);
}
