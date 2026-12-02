<?php
header('Content-Type: application/json; charset=utf-8');
header('Access-Control-Allow-Origin: *');
header('Access-Control-Allow-Methods: GET, POST, OPTIONS');
header('Access-Control-Allow-Headers: Content-Type');
header('Cache-Control: no-store, no-cache, must-revalidate, max-age=0');
header('Pragma: no-cache');
header('Expires: 0');

if ($_SERVER['REQUEST_METHOD'] === 'OPTIONS') {
    http_response_code(200);
    exit;
}

require_once __DIR__ . '/config.php';
ensure_storage_files();

$action = $_REQUEST['action'] ?? '';
$clientIp = get_client_ip();
$detectedDevice = parse_device_label($_REQUEST['device'] ?? '');

// 1. Server-side IP & Existing Account Check (IP is NEVER returned to user client)
if ($action === 'get_ip' || $action === 'check_ip_status') {
    $banReason = '';
    $ipBlocked = is_ip_blocked($clientIp, $banReason);
    $usersData = read_json_safe(USERS_FILE, ['users' => [], 'total' => 0]);
    $existing = find_user_by_ip($usersData['users'] ?? [], $clientIp);
    $settings = read_json_safe(SETTINGS_FILE, ['version' => '6.0', 'ticker_text' => DEFAULT_TICKER_TEXT]);

    $existingPayload = null;
    $userBlocked = $ipBlocked;
    $latestAdminChatId = 0;

    if ($existing !== null) {
        if (!empty($existing['blocked'])) {
            $userBlocked = true;
            $banReason = $existing['block_reason'] ?? ($banReason ?: 'Your account has been restricted by Admin.');
        }
        $uidStr = (string) ($existing['id'] ?? '');
        $chats = read_json_safe(CHATS_FILE, []);
        foreach ($chats as $c) {
            if (!empty($c['from_admin']) && ((string)($c['userid'] ?? '') === $uidStr || ($c['target'] ?? '') === 'all')) {
                $cid = (int) ($c['id'] ?? 0);
                if ($cid > $latestAdminChatId) $latestAdminChatId = $cid;
            }
        }
        $existingPayload = [
            'id' => $uidStr,
            'name' => $existing['name'] ?? 'Guest',
            'network' => $existing['network'] ?? 'jazz_tv',
            'blocked' => (bool) ($existing['blocked'] ?? $ipBlocked),
            'block_reason' => $existing['block_reason'] ?? $banReason,
            'warning_msg' => $existing['warning_msg'] ?? '',
            'warning_acked' => (bool) ($existing['warning_acked'] ?? true),
            'watch_seconds' => (int) ($existing['watch_seconds'] ?? 0),
            'channel_history' => is_array($existing['channel_history'] ?? null) ? $existing['channel_history'] : [],
            'favorites' => is_array($existing['favorites'] ?? null) ? $existing['favorites'] : [],
            'last_channel_id' => $existing['current_channel_id'] ?? '',
            'latest_admin_chat_id' => $latestAdminChatId
        ];
    }

    echo json_encode([
        'ip_detected' => ($clientIp !== '0.0.0.0'),
        'has_account' => ($existingPayload !== null),
        'existing_user' => $existingPayload,
        'device' => $detectedDevice,
        'blocked' => $userBlocked,
        'block_reason' => $banReason,
        'version' => $settings['version'] ?? '6.0',
        'ticker_text' => $settings['ticker_text'] ?? DEFAULT_TICKER_TEXT,
        'android_version' => $settings['android_version'] ?? '1.0',
        'android_version_code' => (int)($settings['android_version_code'] ?? 1),
        'android_force_update' => !empty($settings['android_force_update']),
        'android_apk_url' => $settings['android_apk_url'] ?? SITE_URL,
        'android_update_msg' => $settings['android_update_msg'] ?? 'A new update is required to continue using MarkoKING TV.'
    ]);
    exit;
}

// 2. Channels Endpoint (filters out admin-hidden channels)
if ($action === 'get_channels') {
    $channels = read_json_safe(CHANNELS_FILE, []);
    $visible = array_values(array_filter($channels, function ($c) {
        return empty($c['hidden']);
    }));
    echo json_encode($visible);
    exit;
}

// 3. Version & Live Ticker Check
if ($action === 'check_version') {
    $settings = read_json_safe(SETTINGS_FILE, ['version' => '6.0', 'ticker_text' => DEFAULT_TICKER_TEXT]);
    echo json_encode([
        'version' => $settings['version'] ?? '6.0',
        'ticker_text' => $settings['ticker_text'] ?? DEFAULT_TICKER_TEXT,
        'android_version' => $settings['android_version'] ?? '1.0',
        'android_version_code' => (int)($settings['android_version_code'] ?? 1),
        'android_force_update' => !empty($settings['android_force_update']),
        'android_apk_url' => $settings['android_apk_url'] ?? SITE_URL,
        'android_update_msg' => $settings['android_update_msg'] ?? 'A new update is required to continue using MarkoKING TV.'
    ]);
    exit;
}

// 4. Register / Restore Account with Strict IP Verification (never creates duplicate on same IP, never leaks IP)
if ($action === 'register_user' || ($_SERVER['REQUEST_METHOD'] === 'POST' && isset($_POST['username']) && empty($action))) {
    $username = trim(strip_tags($_POST['username'] ?? ''));
    $userid = trim(strip_tags($_POST['userid'] ?? ''));
    $wa = trim(strip_tags($_POST['wa'] ?? ''));
    $finalIp = $clientIp;
    $device = trim(strip_tags($_POST['device'] ?? $detectedDevice));
    $network = trim(strip_tags($_POST['network'] ?? 'jazz_tv'));

    $data = read_json_safe(USERS_FILE, ['users' => [], 'total' => 0]);
    $banReason = '';
    $ipBanned = is_ip_blocked($finalIp, $banReason);

    $matchedUser = null;
    $found = false;

    // ALWAYS check IP first so a second account cannot be created from the same IP
    if ($finalIp !== '0.0.0.0') {
        for ($i = count($data['users']) - 1; $i >= 0; $i--) {
            if (normalize_ip($data['users'][$i]['ip'] ?? '') === $finalIp) {
                $data['users'][$i]['ip'] = $finalIp;
                $data['users'][$i]['device'] = $device;
                $data['users'][$i]['network'] = $network;
                $data['users'][$i]['last_seen'] = date('Y-m-d H:i:s');
                $data['users'][$i]['last_seen_ts'] = time();
                if ($ipBanned) {
                    $data['users'][$i]['blocked'] = true;
                    $data['users'][$i]['block_reason'] = $banReason;
                }
                $matchedUser = $data['users'][$i];
                $found = true;
                break;
            }
        }
    }

    if (!$found && !empty($username)) {
        if (empty($userid)) {
            $userid = (string) random_int(100000, 999999);
        }
        foreach ($data['users'] as &$u) {
            if (($u['id'] ?? '') === $userid) {
                $u['name'] = $username;
                if (!empty($wa)) $u['wa'] = $wa;
                if ($finalIp !== '0.0.0.0') $u['ip'] = $finalIp;
                $u['device'] = $device;
                $u['network'] = $network;
                $u['last_seen'] = date('Y-m-d H:i:s');
                $u['last_seen_ts'] = time();
                if ($ipBanned) {
                    $u['blocked'] = true;
                    $u['block_reason'] = $banReason;
                }
                $matchedUser = $u;
                $found = true;
                break;
            }
        }
        unset($u);

        if (!$found) {
            $matchedUser = [
                'id' => $userid,
                'name' => $username,
                'wa' => $wa,
                'ip' => $finalIp,
                'local_ip' => '',
                'device' => $device,
                'network' => $network,
                'date' => date('Y-m-d H:i:s'),
                'last_seen' => date('Y-m-d H:i:s'),
                'last_seen_ts' => time(),
                'current_channel_id' => '',
                'current_channel' => 'Idle',
                'watch_seconds' => 0,
                'channel_history' => [],
                'favorites' => [],
                'blocked' => $ipBanned,
                'block_reason' => $banReason,
                'warning_msg' => '',
                'warning_acked' => true
            ];
            $data['users'][] = $matchedUser;
        }
    }

    if ($found || $matchedUser !== null) {
        $data['total'] = count($data['users']);
        write_json_safe(USERS_FILE, $data);
    }

    echo json_encode([
        'userid' => $matchedUser['id'] ?? $userid,
        'username' => $matchedUser['name'] ?? $username,
        'network' => $matchedUser['network'] ?? $network,
        'existing_account' => $found,
        'device' => $device,
        'total_users' => $data['total'] ?? count($data['users']),
        'blocked' => (bool) ($matchedUser['blocked'] ?? $ipBanned),
        'block_reason' => $matchedUser['block_reason'] ?? $banReason,
        'warning_msg' => $matchedUser['warning_msg'] ?? '',
        'warning_acked' => (bool) ($matchedUser['warning_acked'] ?? true),
        'watch_seconds' => (int) ($matchedUser['watch_seconds'] ?? 0),
        'favorites' => is_array($matchedUser['favorites'] ?? null) ? $matchedUser['favorites'] : []
    ]);
    exit;
}

// 5. Watch-Time, Favorites, Current Channel & Chat Alert Heartbeat
if ($action === 'heartbeat') {
    $userid = trim(strip_tags($_POST['userid'] ?? $_GET['userid'] ?? ''));
    $channelId = trim(strip_tags($_POST['channel_id'] ?? ''));
    $channelName = trim(strip_tags($_POST['channel_name'] ?? ''));
    $watchDelta = max(0, min(120, (int) ($_POST['watch_seconds'] ?? 0)));
    $network = trim(strip_tags($_POST['network'] ?? 'jazz_tv'));
    $device = trim(strip_tags($_POST['device'] ?? $detectedDevice));
    $favoritesRaw = $_POST['favorites'] ?? null;
    $finalIp = $clientIp;

    $data = read_json_safe(USERS_FILE, ['users' => [], 'total' => 0]);
    $settings = read_json_safe(SETTINGS_FILE, ['version' => '6.0', 'ticker_text' => DEFAULT_TICKER_TEXT]);
    $banReason = '';
    $ipBanned = is_ip_blocked($finalIp, $banReason);

    $latestAdminChatId = 0;
    if (!empty($userid)) {
        $chats = read_json_safe(CHATS_FILE, []);
        foreach ($chats as $c) {
            if (!empty($c['from_admin']) && ((string)($c['userid'] ?? '') === $userid || ($c['target'] ?? '') === 'all')) {
                $cid = (int) ($c['id'] ?? 0);
                if ($cid > $latestAdminChatId) $latestAdminChatId = $cid;
            }
        }
    }

    $userState = [
        'blocked' => $ipBanned,
        'block_reason' => $banReason,
        'warning_msg' => '',
        'warning_acked' => true,
        'version' => $settings['version'] ?? '6.0',
        'ticker_text' => $settings['ticker_text'] ?? DEFAULT_TICKER_TEXT,
        'android_version' => $settings['android_version'] ?? '1.0',
        'android_version_code' => (int)($settings['android_version_code'] ?? 1),
        'android_force_update' => !empty($settings['android_force_update']),
        'android_apk_url' => $settings['android_apk_url'] ?? SITE_URL,
        'android_update_msg' => $settings['android_update_msg'] ?? 'A new update is required to continue using MarkoKING TV.',
        'watch_seconds' => 0,
        'latest_admin_chat_id' => $latestAdminChatId
    ];

    if (!empty($userid)) {
        foreach ($data['users'] as &$u) {
            if (($u['id'] ?? '') === $userid) {
                if ($finalIp !== '0.0.0.0') $u['ip'] = $finalIp;
                $u['device'] = $device;
                $u['network'] = $network;
                $u['last_seen'] = date('Y-m-d H:i:s');
                $u['last_seen_ts'] = time();
                if (!empty($channelName)) {
                    $u['current_channel_id'] = $channelId;
                    $u['current_channel'] = $channelName;
                }
                if ($favoritesRaw !== null) {
                    $favArr = json_decode($favoritesRaw, true);
                    if (is_array($favArr)) {
                        $u['favorites'] = array_values(array_map('strval', array_slice($favArr, 0, 100)));
                    }
                }
                if ($watchDelta > 0 && empty($u['blocked']) && !$ipBanned) {
                    $u['watch_seconds'] = (int) ($u['watch_seconds'] ?? 0) + $watchDelta;
                    if (!isset($u['channel_history']) || !is_array($u['channel_history'])) {
                        $u['channel_history'] = [];
                    }
                    if (!empty($channelName) && $channelName !== 'Idle') {
                        $u['channel_history'][$channelName] = (int) ($u['channel_history'][$channelName] ?? 0) + $watchDelta;
                    }
                }
                if ($ipBanned) {
                    $u['blocked'] = true;
                    $u['block_reason'] = $banReason;
                }
                $userState['blocked'] = (bool) ($u['blocked'] ?? false);
                $userState['block_reason'] = $u['block_reason'] ?? '';
                $userState['warning_msg'] = $u['warning_msg'] ?? '';
                $userState['warning_acked'] = (bool) ($u['warning_acked'] ?? true);
                $userState['watch_seconds'] = (int) ($u['watch_seconds'] ?? 0);
                break;
            }
        }
        unset($u);
        write_json_safe(USERS_FILE, $data);

        if ($watchDelta > 0 && !empty($channelName) && $channelName !== 'Idle') {
            $logs = read_json_safe(WATCH_LOGS_FILE, []);
            $logs[] = [
                'userid' => $userid,
                'ip' => $finalIp,
                'channel_id' => $channelId,
                'channel_name' => $channelName,
                'watch_seconds' => $watchDelta,
                'date' => date('Y-m-d H:i:s')
            ];
            if (count($logs) > 400) {
                $logs = array_slice($logs, -400);
            }
            write_json_safe(WATCH_LOGS_FILE, $logs);
        }
    }

    echo json_encode($userState);
    exit;
}

// 6. Acknowledge Warning
if ($action === 'ack_warning') {
    $userid = trim(strip_tags($_POST['userid'] ?? $_GET['userid'] ?? ''));
    $data = read_json_safe(USERS_FILE, ['users' => [], 'total' => 0]);
    foreach ($data['users'] as &$u) {
        if (($u['id'] ?? '') === $userid) {
            $u['warning_acked'] = true;
            break;
        }
    }
    unset($u);
    write_json_safe(USERS_FILE, $data);
    echo json_encode(['success' => true]);
    exit;
}

// 7. Support Chat (IP stored internally for Admin only, stripped before user read)
if ($action === 'send_chat') {
    $user = trim(strip_tags($_POST['username'] ?? 'Guest'));
    $userid = trim(strip_tags($_POST['userid'] ?? '000000'));
    $wa = trim(strip_tags($_POST['wa'] ?? ''));
    $msg = trim(strip_tags($_POST['msg'] ?? ''));
    if (!empty($msg)) {
        $chats = read_json_safe(CHATS_FILE, []);
        $chats[] = [
            'id' => time(),
            'userid' => $userid,
            'user' => $user,
            'wa' => $wa,
            'ip' => $clientIp,
            'msg' => $msg,
            'from_admin' => false,
            'read_by_admin' => false,
            'date' => date('Y-m-d H:i:s')
        ];
        write_json_safe(CHATS_FILE, $chats);
    }
    echo json_encode(['success' => true]);
    exit;
}

if ($action === 'get_chat') {
    $userid = $_GET['userid'] ?? '';
    $chats = read_json_safe(CHATS_FILE, []);
    $userChats = [];
    foreach ($chats as $c) {
        if ((isset($c['userid']) && $c['userid'] === $userid) || (isset($c['target']) && $c['target'] === 'all')) {
            unset($c['ip']); // Never expose IP in user API response
            $userChats[] = $c;
        }
    }
    echo json_encode(['chats' => $userChats]);
    exit;
}

// 8. Popups
if ($action === 'check_popups') {
    $userid = $_GET['userid'] ?? '';
    $popups = read_json_safe(POPUPS_FILE, []);
    $userPopups = [];
    foreach ($popups as $p) {
        $readBy = $p['read_by'] ?? [];
        if ((($p['target'] ?? '') === 'all' || ($p['target'] ?? '') === $userid) && !in_array($userid, $readBy)) {
            $userPopups[] = $p;
        }
    }
    echo json_encode(['popups' => $userPopups]);
    exit;
}

if ($action === 'mark_read') {
    $userid = $_GET['userid'] ?? '';
    $id = $_GET['id'] ?? '';
    $popups = read_json_safe(POPUPS_FILE, []);
    foreach ($popups as &$p) {
        if ((string) ($p['id'] ?? '') === (string) $id) {
            if (!isset($p['read_by']) || !is_array($p['read_by'])) $p['read_by'] = [];
            if (!in_array($userid, $p['read_by'])) $p['read_by'][] = $userid;
        }
    }
    unset($p);
    write_json_safe(POPUPS_FILE, $popups);
    echo json_encode(['success' => true]);
    exit;
}

// 9. Authenticated Admin API Endpoints
if (strpos($action, 'admin_') === 0) {
    $pass = $_POST['admin_pass'] ?? $_GET['admin_pass'] ?? '';
    if (!verify_admin_pass($pass)) {
        http_response_code(401);
        echo json_encode(['status' => 'unauthorized']);
        exit;
    }

    if ($action === 'admin_dashboard') {
        $usersData = read_json_safe(USERS_FILE, ['users' => [], 'total' => 0]);
        $now = time();
        $usersOut = [];
        foreach ($usersData['users'] as $u) {
            $lastTs = (int) ($u['last_seen_ts'] ?? 0);
            $u['is_online'] = ($now - $lastTs) <= 90 && empty($u['blocked']);
            $usersOut[] = $u;
        }
        $settings = read_json_safe(SETTINGS_FILE, ['version' => '6.0', 'ticker_text' => DEFAULT_TICKER_TEXT]);
        echo json_encode([
            'status' => 'ok',
            'version' => $settings['version'] ?? '6.0',
            'ticker_text' => $settings['ticker_text'] ?? DEFAULT_TICKER_TEXT,
            'users' => $usersOut,
            'blocked_ips' => read_json_safe(BLOCKED_IPS_FILE, []),
            'chats' => read_json_safe(CHATS_FILE, []),
            'channels' => read_json_safe(CHANNELS_FILE, []),
            'watch_logs' => read_json_safe(WATCH_LOGS_FILE, []),
            'popups' => read_json_safe(POPUPS_FILE, [])
        ]);
        exit;
    }

    if ($action === 'admin_block_user') {
        $userid = trim($_POST['userid'] ?? '');
        $blocked = ($_POST['blocked'] ?? '1') === '1';
        $reason = trim(strip_tags($_POST['reason'] ?? 'Blocked by Admin'));
        $data = read_json_safe(USERS_FILE, ['users' => [], 'total' => 0]);
        foreach ($data['users'] as &$u) {
            if (($u['id'] ?? '') === $userid) {
                $u['blocked'] = $blocked;
                $u['block_reason'] = $blocked ? $reason : '';
                break;
            }
        }
        unset($u);
        write_json_safe(USERS_FILE, $data);
        echo json_encode(['status' => 'ok']);
        exit;
    }

    if ($action === 'admin_block_ip') {
        $ip = normalize_ip($_POST['ip'] ?? '');
        $blocked = ($_POST['blocked'] ?? '1') === '1';
        $reason = trim(strip_tags($_POST['reason'] ?? 'IP banned by Admin'));
        $list = read_json_safe(BLOCKED_IPS_FILE, []);
        $list = array_values(array_filter($list, function ($e) use ($ip) { return normalize_ip($e['ip'] ?? '') !== $ip; }));
        if ($blocked && filter_var($ip, FILTER_VALIDATE_IP)) {
            $list[] = ['ip' => $ip, 'reason' => $reason, 'date' => date('Y-m-d H:i:s')];
        }
        write_json_safe(BLOCKED_IPS_FILE, $list);
        echo json_encode(['status' => 'ok']);
        exit;
    }

    if ($action === 'admin_warn_user') {
        $userid = trim($_POST['userid'] ?? '');
        $warning = trim(strip_tags($_POST['warning'] ?? ''));
        $data = read_json_safe(USERS_FILE, ['users' => [], 'total' => 0]);
        foreach ($data['users'] as &$u) {
            if (($u['id'] ?? '') === $userid) {
                $u['warning_msg'] = $warning;
                $u['warning_acked'] = false;
                break;
            }
        }
        unset($u);
        write_json_safe(USERS_FILE, $data);
        echo json_encode(['status' => 'ok']);
        exit;
    }

    if ($action === 'admin_reply_chat') {
        $userid = trim($_POST['userid'] ?? '');
        $msg = trim(strip_tags($_POST['msg'] ?? ''));
        $chats = read_json_safe(CHATS_FILE, []);
        $chats[] = [
            'id' => time(),
            'userid' => $userid,
            'user' => 'Admin',
            'wa' => '',
            'msg' => $msg,
            'from_admin' => true,
            'read_by_admin' => true,
            'date' => date('Y-m-d H:i:s')
        ];
        foreach ($chats as &$c) {
            if (($c['userid'] ?? '') === $userid) $c['read_by_admin'] = true;
        }
        unset($c);
        write_json_safe(CHATS_FILE, $chats);

        $popups = read_json_safe(POPUPS_FILE, []);
        $popups[] = ['id' => time(), 'target' => $userid, 'msg' => "Admin: $msg", 'media_url' => '', 'media_type' => 'none', 'link' => '', 'read_by' => []];
        write_json_safe(POPUPS_FILE, $popups);
        echo json_encode(['status' => 'ok']);
        exit;
    }

    if ($action === 'admin_send_popup') {
        $popups = read_json_safe(POPUPS_FILE, []);
        $popups[] = [
            'id' => time(),
            'target' => trim($_POST['target'] ?? 'all'),
            'msg' => trim(strip_tags($_POST['msg'] ?? '')),
            'media_url' => trim($_POST['media_url'] ?? ''),
            'media_type' => !empty($_POST['media_url']) ? 'image' : 'none',
            'link' => trim($_POST['link'] ?? ''),
            'read_by' => []
        ];
        write_json_safe(POPUPS_FILE, $popups);
        echo json_encode(['status' => 'ok']);
        exit;
    }

    if ($action === 'admin_save_channel') {
        $channels = read_json_safe(CHANNELS_FILE, []);
        $chId = !empty($_POST['ch_id']) ? trim($_POST['ch_id']) : ('ch_' . uniqid());
        $newCh = [
            'id' => $chId,
            'name' => trim(strip_tags($_POST['ch_name'] ?? '')),
            'network' => trim(strip_tags($_POST['ch_network'] ?? 'jazz_tv')),
            'main_category' => trim(strip_tags($_POST['ch_category'] ?? 'others')),
            'logo' => trim($_POST['ch_logo'] ?? ''),
            'base_link' => trim($_POST['ch_base'] ?? ''),
            'fast_link' => trim($_POST['ch_fast'] ?? ''),
            'hidden' => !empty($_POST['ch_hidden'])
        ];
        $updated = false;
        foreach ($channels as &$c) {
            if (($c['id'] ?? '') === $chId) {
                $c = $newCh;
                $updated = true;
                break;
            }
        }
        unset($c);
        if (!$updated) $channels[] = $newCh;
        write_json_safe(CHANNELS_FILE, $channels);
        echo json_encode(['status' => 'ok']);
        exit;
    }

    if ($action === 'admin_delete_channel') {
        $chId = trim($_POST['ch_id'] ?? '');
        $channels = read_json_safe(CHANNELS_FILE, []);
        $channels = array_values(array_filter($channels, function ($c) use ($chId) { return ($c['id'] ?? '') !== $chId; }));
        write_json_safe(CHANNELS_FILE, $channels);
        echo json_encode(['status' => 'ok']);
        exit;
    }

    if ($action === 'admin_update_version') {
        $version = trim(strip_tags($_POST['version'] ?? '6.0'));
        $settings = read_json_safe(SETTINGS_FILE, ['version' => '6.0', 'ticker_text' => DEFAULT_TICKER_TEXT]);
        $settings['version'] = $version;
        if (isset($_POST['ticker_text'])) {
            $settings['ticker_text'] = trim(strip_tags($_POST['ticker_text']));
        }
        write_json_safe(SETTINGS_FILE, $settings);
        echo json_encode(['status' => 'ok']);
        exit;
    }

    if ($action === 'admin_update_android') {
        $settings = read_json_safe(SETTINGS_FILE, ['version' => '6.0', 'ticker_text' => DEFAULT_TICKER_TEXT]);
        $settings['android_version'] = trim(strip_tags($_POST['android_version'] ?? ($settings['android_version'] ?? '1.0')));
        $settings['android_version_code'] = max(1, (int)($_POST['android_version_code'] ?? ($settings['android_version_code'] ?? 1)));
        $settings['android_force_update'] = !empty($_POST['android_force_update']) && $_POST['android_force_update'] !== '0';
        $settings['android_apk_url'] = trim($_POST['android_apk_url'] ?? ($settings['android_apk_url'] ?? SITE_URL));
        $settings['android_update_msg'] = trim(strip_tags($_POST['android_update_msg'] ?? ($settings['android_update_msg'] ?? '')));
        write_json_safe(SETTINGS_FILE, $settings);
        echo json_encode(['status' => 'ok']);
        exit;
    }
}

// Default fallback: return total users count
$data = read_json_safe(USERS_FILE, ['users' => [], 'total' => 0]);
echo json_encode(['total_users' => $data['total'] ?? count($data['users'])]);
