<?php
session_start();
require_once __DIR__ . '/config.php';
ensure_storage_files();

$error = '';
$success_msg = '';

if (isset($_POST['login'])) {
    if (verify_admin_pass($_POST['password'] ?? '')) {
        $_SESSION['admin_logged_in'] = true;
    } else {
        $error = "Galat Admin Password!";
    }
}

if (isset($_GET['logout'])) {
    session_destroy();
    header("Location: admin.php");
    exit;
}

// 1-CLICK JSON BACKUP EXPORTS (Admin Session Required)
if (isset($_SESSION['admin_logged_in']) && isset($_GET['export'])) {
    $exportType = $_GET['export'];
    $exportMap = [
        'users' => ['file' => USERS_FILE, 'name' => 'markoking_users_' . date('Ymd_His') . '.json'],
        'channels' => ['file' => CHANNELS_FILE, 'name' => 'markoking_channels_' . date('Ymd_His') . '.json'],
        'chats' => ['file' => CHATS_FILE, 'name' => 'markoking_chats_' . date('Ymd_His') . '.json']
    ];
    if (isset($exportMap[$exportType]) && file_exists($exportMap[$exportType]['file'])) {
        header('Content-Type: application/json; charset=utf-8');
        header('Content-Disposition: attachment; filename="' . $exportMap[$exportType]['name'] . '"');
        header('Cache-Control: no-store');
        readfile($exportMap[$exportType]['file']);
        exit;
    }
}

// AJAX UPLOAD SYSTEM FOR POPUP WITH MEDIA (whitelisted extensions only)
if (isset($_POST['send_popup_ajax']) && isset($_SESSION['admin_logged_in'])) {
    $target = trim($_POST['target'] ?? 'all');
    if ($target === '') $target = 'all';
    $msg = trim(strip_tags($_POST['msg'] ?? ''));
    $link_url = trim($_POST['link_url'] ?? '');
    $media_url = '';
    $media_type = 'none';

    if (isset($_FILES['media_file']) && $_FILES['media_file']['error'] === 0) {
        $ext = strtolower(pathinfo($_FILES['media_file']['name'], PATHINFO_EXTENSION));
        $allowedImg = ['jpg', 'jpeg', 'png', 'gif', 'webp'];
        $allowedVid = ['mp4', 'webm', 'ogg'];
        if (in_array($ext, array_merge($allowedImg, $allowedVid), true)) {
            $dir = __DIR__ . '/uploads/';
            if (!is_dir($dir)) mkdir($dir, 0755, true);
            $safeName = time() . '_' . bin2hex(random_bytes(4)) . '.' . $ext;
            if (move_uploaded_file($_FILES['media_file']['tmp_name'], $dir . $safeName)) {
                $media_url = 'uploads/' . $safeName;
                $media_type = in_array($ext, $allowedVid, true) ? 'video' : 'image';
            }
        }
    }

    $popups = read_json_safe(POPUPS_FILE, []);
    $popups[] = [
        'id' => time(),
        'target' => $target,
        'msg' => $msg,
        'media_url' => $media_url,
        'media_type' => $media_type,
        'link' => $link_url,
        'read_by' => []
    ];
    write_json_safe(POPUPS_FILE, $popups);
    header('Content-Type: application/json');
    echo json_encode(['status' => 'success']);
    exit;
}

if (isset($_SESSION['admin_logged_in'])) {
    if (isset($_POST['update_version'])) {
        $new_version = trim(strip_tags($_POST['new_version'] ?? '6.0'));
        $ticker_text = trim(strip_tags($_POST['ticker_text'] ?? ''));
        if ($ticker_text === '') {
            $ticker_text = DEFAULT_TICKER_TEXT;
        }
        $settings = read_json_safe(SETTINGS_FILE, ['version' => '6.0', 'ticker_text' => DEFAULT_TICKER_TEXT]);
        $settings['version'] = $new_version;
        $settings['ticker_text'] = $ticker_text;
        write_json_safe(SETTINGS_FILE, $settings);
        $success_msg = "App Version ($new_version) & Live Ticker Updated!";
    }

    if (isset($_POST['reset_default_ticker'])) {
        $settings = read_json_safe(SETTINGS_FILE, ['version' => '6.0', 'ticker_text' => DEFAULT_TICKER_TEXT]);
        $settings['ticker_text'] = DEFAULT_TICKER_TEXT;
        write_json_safe(SETTINGS_FILE, $settings);
        $success_msg = "Live Ticker reset to default!";
    }

    if (isset($_POST['update_android_app'])) {
        $settings = read_json_safe(SETTINGS_FILE, ['version' => '6.0', 'ticker_text' => DEFAULT_TICKER_TEXT]);
        $settings['android_version'] = trim(strip_tags($_POST['android_version'] ?? '1.0'));
        $settings['android_version_code'] = max(1, (int)($_POST['android_version_code'] ?? 1));
        $settings['android_force_update'] = !empty($_POST['android_force_update']);
        $settings['android_apk_url'] = trim($_POST['android_apk_url'] ?? SITE_URL);
        $settings['android_update_msg'] = trim(strip_tags($_POST['android_update_msg'] ?? ''));
        write_json_safe(SETTINGS_FILE, $settings);
        $forceState = $settings['android_force_update'] ? 'FORCE UPDATE ON' : 'Force Update OFF';
        $success_msg = "Android App Update Saved (v{$settings['android_version']} / Code {$settings['android_version_code']} - $forceState)!";
    }

    if (isset($_POST['edit_user'])) {
        $uid = trim($_POST['uid'] ?? '');
        $newName = trim(strip_tags($_POST['edit_name'] ?? ''));
        $newWa = trim(strip_tags($_POST['edit_wa'] ?? ''));
        $newNet = trim(strip_tags($_POST['edit_network'] ?? 'jazz_tv'));
        $usersData = read_json_safe(USERS_FILE, ['users' => [], 'total' => 0]);
        foreach ($usersData['users'] as &$u) {
            if (($u['id'] ?? '') === $uid) {
                if ($newName !== '') $u['name'] = $newName;
                $u['wa'] = $newWa;
                $u['network'] = in_array($newNet, ['jazz_tv', 'zong_tv'], true) ? $newNet : ($u['network'] ?? 'jazz_tv');
                break;
            }
        }
        unset($u);
        write_json_safe(USERS_FILE, $usersData);
        $success_msg = "User #$uid details updated!";
    }

    if (isset($_POST['toggle_block_user'])) {
        $uid = trim($_POST['uid'] ?? '');
        $actionType = $_POST['block_action'] ?? 'block';
        $reason = trim(strip_tags($_POST['block_reason'] ?? 'Restricted by Admin'));
        $usersData = read_json_safe(USERS_FILE, ['users' => [], 'total' => 0]);
        foreach ($usersData['users'] as &$u) {
            if (($u['id'] ?? '') === $uid) {
                $u['blocked'] = ($actionType === 'block');
                $u['block_reason'] = ($actionType === 'block') ? $reason : '';
                break;
            }
        }
        unset($u);
        write_json_safe(USERS_FILE, $usersData);
        $success_msg = ($actionType === 'block') ? "User #$uid Blocked!" : "User #$uid Unblocked!";
    }

    if (isset($_POST['delete_user'])) {
        $uid = trim($_POST['uid'] ?? '');
        $usersData = read_json_safe(USERS_FILE, ['users' => [], 'total' => 0]);
        $usersData['users'] = array_values(array_filter($usersData['users'], function ($u) use ($uid) {
            return ($u['id'] ?? '') !== $uid;
        }));
        $usersData['total'] = count($usersData['users']);
        write_json_safe(USERS_FILE, $usersData);
        $success_msg = "User #$uid deleted!";
    }

    if (isset($_POST['reset_watch_time'])) {
        $uid = trim($_POST['uid'] ?? '');
        $usersData = read_json_safe(USERS_FILE, ['users' => [], 'total' => 0]);
        foreach ($usersData['users'] as &$u) {
            if (($u['id'] ?? '') === $uid) {
                $u['watch_seconds'] = 0;
                $u['channel_history'] = [];
                break;
            }
        }
        unset($u);
        write_json_safe(USERS_FILE, $usersData);
        $success_msg = "Watch time reset for User #$uid!";
    }

    if (isset($_POST['toggle_block_ip'])) {
        $ip = normalize_ip($_POST['ip_addr'] ?? '');
        $ipAction = $_POST['ip_action'] ?? 'ban';
        $reason = trim(strip_tags($_POST['ip_reason'] ?? 'IP banned by Admin'));
        $blockedIps = read_json_safe(BLOCKED_IPS_FILE, []);
        $blockedIps = array_values(array_filter($blockedIps, function ($e) use ($ip) {
            return normalize_ip($e['ip'] ?? '') !== $ip;
        }));
        if ($ipAction === 'ban' && filter_var($ip, FILTER_VALIDATE_IP)) {
            $blockedIps[] = ['ip' => $ip, 'reason' => $reason, 'date' => date('Y-m-d H:i:s')];
            $success_msg = "IP $ip Banned!";
        } elseif ($ipAction === 'unban') {
            $success_msg = "IP $ip Unbanned!";
        } else {
            $error = "Invalid IP address!";
        }
        write_json_safe(BLOCKED_IPS_FILE, $blockedIps);
    }

    if (isset($_POST['send_warning'])) {
        $uid = trim($_POST['warn_uid'] ?? '');
        $warnMsg = trim(strip_tags($_POST['warn_msg'] ?? ''));
        $usersData = read_json_safe(USERS_FILE, ['users' => [], 'total' => 0]);
        foreach ($usersData['users'] as &$u) {
            if (($u['id'] ?? '') === $uid) {
                $u['warning_msg'] = $warnMsg;
                $u['warning_acked'] = false;
                break;
            }
        }
        unset($u);
        write_json_safe(USERS_FILE, $usersData);
        $success_msg = "Warning sent to User #$uid!";
    }

    if (isset($_POST['clear_warning'])) {
        $uid = trim($_POST['warn_uid'] ?? '');
        $usersData = read_json_safe(USERS_FILE, ['users' => [], 'total' => 0]);
        foreach ($usersData['users'] as &$u) {
            if (($u['id'] ?? '') === $uid) {
                $u['warning_msg'] = '';
                $u['warning_acked'] = true;
                break;
            }
        }
        unset($u);
        write_json_safe(USERS_FILE, $usersData);
        $success_msg = "Warning cleared for User #$uid!";
    }

    if (isset($_POST['clear_watch_logs'])) {
        write_json_safe(WATCH_LOGS_FILE, []);
        $success_msg = "Watch telemetry logs cleared!";
    }

    if (isset($_POST['delete_popup'])) {
        $pid = (string) ($_POST['popup_id'] ?? '');
        $popups = read_json_safe(POPUPS_FILE, []);
        $popups = array_values(array_filter($popups, function ($p) use ($pid) {
            return (string) ($p['id'] ?? '') !== $pid;
        }));
        write_json_safe(POPUPS_FILE, $popups);
        $success_msg = "Broadcast popup removed!";
    }

    if (isset($_POST['clear_all_popups'])) {
        write_json_safe(POPUPS_FILE, []);
        $success_msg = "All broadcast popups cleared!";
    }

    if (isset($_POST['save_channel'])) {
        $channels = read_json_safe(CHANNELS_FILE, []);
        $ch_id = !empty($_POST['ch_id']) ? trim($_POST['ch_id']) : ('ch_' . uniqid());
        $new_channel = [
            'id' => $ch_id,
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
            if (($c['id'] ?? '') === $ch_id) { $c = $new_channel; $updated = true; break; }
        }
        unset($c);
        if (!$updated) $channels[] = $new_channel;
        write_json_safe(CHANNELS_FILE, $channels);
        $success_msg = "Channel saved!";
    }

    if (isset($_POST['toggle_channel_visibility'])) {
        $ch_id = trim($_POST['ch_id'] ?? '');
        $channels = read_json_safe(CHANNELS_FILE, []);
        foreach ($channels as &$c) {
            if (($c['id'] ?? '') === $ch_id) {
                $c['hidden'] = empty($c['hidden']);
                $success_msg = ($c['hidden']) ? "Channel hidden from users!" : "Channel is now visible to users!";
                break;
            }
        }
        unset($c);
        write_json_safe(CHANNELS_FILE, $channels);
    }

    if (isset($_POST['delete_channel'])) {
        $ch_id = $_POST['delete_id'] ?? '';
        $channels = read_json_safe(CHANNELS_FILE, []);
        $channels = array_values(array_filter($channels, function ($c) use ($ch_id) { return ($c['id'] ?? '') !== $ch_id; }));
        write_json_safe(CHANNELS_FILE, $channels);
        $success_msg = "Channel deleted!";
    }

    if (isset($_POST['direct_reply'])) {
        $target_id = trim($_POST['target_id'] ?? '');
        $msg = trim(strip_tags($_POST['reply_msg'] ?? ''));
        $chats = read_json_safe(CHATS_FILE, []);
        $chats[] = ['id' => time(), 'userid' => $target_id, 'user' => 'Admin', 'wa' => '', 'msg' => $msg, 'from_admin' => true, 'read_by_admin' => true, 'date' => date('Y-m-d H:i:s')];
        foreach ($chats as &$c) { if (($c['userid'] ?? '') === $target_id) $c['read_by_admin'] = true; }
        unset($c);
        write_json_safe(CHATS_FILE, $chats);

        $popups = read_json_safe(POPUPS_FILE, []);
        $popups[] = ['id' => time(), 'target' => $target_id, 'msg' => 'Admin: ' . $msg, 'media_url' => '', 'media_type' => 'none', 'link' => '', 'read_by' => []];
        write_json_safe(POPUPS_FILE, $popups);
        $success_msg = "Reply sent to User #$target_id!";
    }

    if (isset($_POST['delete_chat_thread'])) {
        $target_id = trim($_POST['target_id'] ?? '');
        $chats = read_json_safe(CHATS_FILE, []);
        $chats = array_values(array_filter($chats, function ($c) use ($target_id) {
            return (string)($c['userid'] ?? '') !== $target_id;
        }));
        write_json_safe(CHATS_FILE, $chats);
        $success_msg = "Chat thread for #$target_id deleted!";
    }

    if (isset($_POST['mark_all_chats_read'])) {
        $chats = read_json_safe(CHATS_FILE, []);
        foreach ($chats as &$c) { $c['read_by_admin'] = true; }
        unset($c);
        write_json_safe(CHATS_FILE, $chats);
        $success_msg = "All support messages marked as read!";
    }
}

$usersData = read_json_safe(USERS_FILE, ['users' => [], 'total' => 0]);
$allUsers = $usersData['users'] ?? [];
$blockedIps = read_json_safe(BLOCKED_IPS_FILE, []);
$bannedIpSet = array_map('normalize_ip', array_column($blockedIps, 'ip'));
$channelsList = read_json_safe(CHANNELS_FILE, []);
$chatsData = read_json_safe(CHATS_FILE, []);
$watchLogs = read_json_safe(WATCH_LOGS_FILE, []);
$popupsList = read_json_safe(POPUPS_FILE, []);
$settings = read_json_safe(SETTINGS_FILE, ['version' => '6.0', 'ticker_text' => DEFAULT_TICKER_TEXT]);
$currentTicker = $settings['ticker_text'] ?? DEFAULT_TICKER_TEXT;

$now = time();
$onlineCount = 0;
$blockedCount = 0;
$warnedCount = 0;
$totalWatchSec = 0;
$ipCounts = [];
$networkUserCounts = ['jazz_tv' => 0, 'zong_tv' => 0];
$deviceCounts = [];
$channelAgg = [];

foreach ($allUsers as $u) {
    if (!empty($u['blocked'])) $blockedCount++;
    elseif (($now - (int)($u['last_seen_ts'] ?? 0)) <= 90) $onlineCount++;
    if (!empty($u['warning_msg'])) $warnedCount++;

    $uWatch = (int)($u['watch_seconds'] ?? 0);
    $totalWatchSec += $uWatch;

    $normIp = normalize_ip($u['ip'] ?? '0.0.0.0');
    if ($normIp !== '' && $normIp !== '0.0.0.0') {
        $ipCounts[$normIp] = ($ipCounts[$normIp] ?? 0) + 1;
    }

    $netKey = (($u['network'] ?? 'jazz_tv') === 'zong_tv') ? 'zong_tv' : 'jazz_tv';
    $networkUserCounts[$netKey] = ($networkUserCounts[$netKey] ?? 0) + 1;

    $devLabel = trim($u['device'] ?? 'Web Browser');
    if ($devLabel === '') $devLabel = 'Web Browser';
    $deviceCounts[$devLabel] = ($deviceCounts[$devLabel] ?? 0) + 1;

    if (!empty($u['channel_history']) && is_array($u['channel_history'])) {
        foreach ($u['channel_history'] as $chName => $chSec) {
            if ($chName !== '' && $chName !== 'Idle') {
                $channelAgg[$chName] = ($channelAgg[$chName] ?? 0) + (int)$chSec;
            }
        }
    }
}

foreach ($watchLogs as $wl) {
    $wlCh = trim($wl['channel_name'] ?? '');
    if ($wlCh !== '' && $wlCh !== 'Idle' && !isset($channelAgg[$wlCh])) {
        $channelAgg[$wlCh] = ($channelAgg[$wlCh] ?? 0) + (int)($wl['watch_seconds'] ?? 0);
    }
}

arsort($channelAgg);
$topWatchedChannels = array_slice($channelAgg, 0, 6, true);
$maxTopWatchSec = !empty($topWatchedChannels) ? max(1, (int)reset($topWatchedChannels)) : 1;

arsort($deviceCounts);
$topDevices = array_slice($deviceCounts, 0, 5, true);

$jazzChannelCount = 0;
$zongChannelCount = 0;
$hiddenChannelCount = 0;
foreach ($channelsList as $chItem) {
    if (!empty($chItem['hidden'])) $hiddenChannelCount++;
    if (($chItem['network'] ?? 'jazz_tv') === 'zong_tv') $zongChannelCount++;
    else $jazzChannelCount++;
}

$unread_count = 0;
foreach ($chatsData as $c) {
    if (empty($c['from_admin']) && empty($c['read_by_admin'])) $unread_count++;
}
?>
<!DOCTYPE html>
<html lang="en">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <title>MarkoKING TV - Admin Control Center</title>
    <link href='https://unpkg.com/boxicons@2.1.4/css/boxicons.min.css' rel='stylesheet'>
    <style>
        * { box-sizing: border-box; }
        body { background: #040814; color: #F8FAFC; font-family: 'Segoe UI', Tahoma, sans-serif; margin: 0; padding: 16px; }
        .wrap { max-width: 1280px; margin: 0 auto; }
        .top-bar { display: flex; flex-wrap: wrap; justify-content: space-between; align-items: center; gap: 12px; background: #0D1528; border: 1px solid #24324E; border-radius: 16px; padding: 16px 20px; margin-bottom: 18px; }
        .top-bar h1 { margin: 0; font-size: 20px; color: #00F0FF; display: flex; align-items: center; gap: 8px; }
        .kpi-grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(150px, 1fr)); gap: 12px; margin-bottom: 20px; }
        .kpi-card { background: #0D1528; border: 1px solid #24324E; border-radius: 14px; padding: 14px 16px; }
        .kpi-val { font-size: 23px; font-weight: 800; color: #00F0FF; }
        .kpi-lbl { font-size: 12px; color: #94A3B8; margin-top: 4px; }
        .card { background: #0D1528; border: 1px solid #24324E; border-radius: 16px; padding: 18px; margin-bottom: 18px; }
        .grid-2 { display: grid; grid-template-columns: repeat(auto-fit, minmax(310px, 1fr)); gap: 16px; }
        input, select, textarea { width: 100%; padding: 10px 12px; margin: 6px 0 12px 0; border-radius: 10px; border: 1px solid #24324E; background: #050A17; color: #fff; }
        button { background: #00F0FF; color: #000; padding: 8px 13px; border: none; font-weight: 700; border-radius: 10px; cursor: pointer; font-size: 12px; }
        .btn-red { background: #FF2A55; color: #fff; }
        .btn-green { background: #10B981; color: #000; }
        .btn-amber { background: #FFAA00; color: #000; }
        .btn-slate { background: #334155; color: #fff; }
        .btn-purple { background: #7C3AED; color: #fff; }
        .chip-row { display: flex; flex-wrap: wrap; gap: 8px; margin-bottom: 12px; align-items: center; }
        .filter-chip { background: #162038; color: #CBD5E1; border: 1px solid #24324E; padding: 6px 12px; border-radius: 20px; font-size: 12px; font-weight: 700; cursor: pointer; }
        .filter-chip.active { background: #00F0FF; color: #000; border-color: #00F0FF; }
        .table-wrap { overflow-x: auto; }
        table { width: 100%; border-collapse: collapse; font-size: 13px; }
        th, td { padding: 10px 8px; border-bottom: 1px solid #1E293B; text-align: left; vertical-align: middle; }
        th { background: #17233B; color: #00F0FF; white-space: nowrap; }
        .badge { padding: 3px 8px; border-radius: 20px; font-size: 11px; font-weight: 700; display: inline-block; }
        .badge-online { background: rgba(16,185,129,0.2); color: #10B981; }
        .badge-blocked { background: rgba(255,42,85,0.2); color: #FF2A55; }
        .badge-idle { background: rgba(148,163,184,0.2); color: #94A3B8; }
        .badge-warn { background: rgba(255,170,0,0.2); color: #FFAA00; }
        .badge-purple { background: rgba(124,58,237,0.24); color: #C4B5FD; }
        .alert { background: rgba(16,185,129,0.18); border: 1px solid #10B981; color: #10B981; padding: 10px 14px; border-radius: 10px; margin-bottom: 14px; }
        .alert-err { background: rgba(255,42,85,0.18); border: 1px solid #FF2A55; color: #FF2A55; padding: 10px 14px; border-radius: 10px; margin-bottom: 14px; }
        .modal { display: none; position: fixed; inset: 0; background: rgba(0,0,0,0.85); z-index: 1000; overflow-y: auto; padding: 20px; }
        .modal-box { max-width: 720px; margin: 24px auto; background: #0D1528; border: 1px solid #00F0FF; border-radius: 16px; padding: 20px; }
        .bar-track { width: 100%; height: 8px; background: #162038; border-radius: 999px; overflow: hidden; margin-top: 5px; }
        .bar-fill { height: 100%; border-radius: 999px; background: linear-gradient(90deg, #00F0FF, #7C3AED); }
        .stat-row { margin-bottom: 12px; font-size: 13px; }
        .checkbox-label { display: inline-flex; align-items: center; gap: 8px; color: #CBD5E1; font-size: 13px; margin: 6px 0 12px 0; cursor: pointer; }
        .checkbox-label input[type="checkbox"] { width: auto; margin: 0; }
    </style>
</head>
<body>
<div class="wrap">
<?php if (!isset($_SESSION['admin_logged_in'])): ?>
    <div class="card" style="max-width:400px; margin:60px auto; text-align:center;">
        <h2 style="color:#00F0FF;">MarkoKING TV Admin</h2>
        <?php if ($error): ?><p style="color:#FF2A55;"><?php echo htmlspecialchars($error, ENT_QUOTES, 'UTF-8'); ?></p><?php endif; ?>
        <form method="POST">
            <input type="password" name="password" placeholder="Enter Admin Password" required>
            <button type="submit" name="login" style="width:100%; padding:11px;">Unlock Control Center</button>
        </form>
    </div>
<?php else: ?>
    <div class="top-bar">
        <div>
            <h1><i class='bx bx-crown'></i> MarkoKING TV — Admin Control Center</h1>
            <small style="color:#94A3B8;">Website: <a href="<?php echo htmlspecialchars(SITE_URL, ENT_QUOTES, 'UTF-8'); ?>" target="_blank" style="color:#00F0FF; text-decoration:none;"><?php echo htmlspecialchars(SITE_URL, ENT_QUOTES, 'UTF-8'); ?></a> &bull; IP addresses &amp; telemetry visible to Admin only</small>
        </div>
        <div style="display:flex; gap:8px; align-items:center; flex-wrap:wrap;">
            <a href="?export=users"><button type="button" class="btn-slate"><i class='bx bx-download'></i> Users JSON</button></a>
            <a href="?export=channels"><button type="button" class="btn-slate"><i class='bx bx-download'></i> Channels JSON</button></a>
            <button type="button" id="autoRefreshBtn" class="btn-slate" onclick="toggleAutoRefresh()"><i class='bx bx-refresh'></i> Auto-Refresh: OFF</button>
            <button type="button" class="btn-amber" onclick="document.getElementById('chatsModal').style.display='block'">
                <i class='bx bxs-bell-ring'></i> Chats (<?php echo $unread_count; ?> unread)
            </button>
            <a href="index.html" target="_blank"><button type="button">Open TV Website</button></a>
            <a href="?logout=true"><button type="button" class="btn-red">Logout</button></a>
        </div>
    </div>

    <?php if ($success_msg): ?><div class="alert"><?php echo htmlspecialchars($success_msg, ENT_QUOTES, 'UTF-8'); ?></div><?php endif; ?>
    <?php if ($error): ?><div class="alert-err"><?php echo htmlspecialchars($error, ENT_QUOTES, 'UTF-8'); ?></div><?php endif; ?>

    <div class="kpi-grid">
        <div class="kpi-card"><div class="kpi-val"><?php echo count($allUsers); ?></div><div class="kpi-lbl">Total Registered Users</div></div>
        <div class="kpi-card"><div class="kpi-val" style="color:#10B981;"><?php echo $onlineCount; ?></div><div class="kpi-lbl">Online Streaming Now</div></div>
        <div class="kpi-card"><div class="kpi-val" style="color:#FF2A55;"><?php echo $blockedCount; ?></div><div class="kpi-lbl">Blocked Users</div></div>
        <div class="kpi-card"><div class="kpi-val" style="color:#FF2A55;"><?php echo count($blockedIps); ?></div><div class="kpi-lbl">Banned IPs</div></div>
        <div class="kpi-card"><div class="kpi-val" style="color:#FFAA00;"><?php echo format_watch_duration($totalWatchSec); ?></div><div class="kpi-lbl">Total Watch Time</div></div>
        <div class="kpi-card"><div class="kpi-val"><?php echo count($channelsList); ?></div><div class="kpi-lbl">Channels (<?php echo $hiddenChannelCount; ?> hidden)</div></div>
        <div class="kpi-card"><div class="kpi-val" style="color:<?php echo $unread_count > 0 ? '#FFAA00' : '#00F0FF'; ?>;"><?php echo $unread_count; ?></div><div class="kpi-lbl">Unread Chats</div></div>
    </div>

    <!-- SMART ANALYTICS & INSIGHTS -->
    <div class="grid-2">
        <div class="card">
            <h3 style="color:#00F0FF; margin-top:0;"><i class='bx bx-bar-chart-alt-2'></i> Top Watched Channels</h3>
            <?php if (empty($topWatchedChannels)): ?>
                <p style="color:#94A3B8; font-size:13px;">No watch telemetry recorded yet.</p>
            <?php else: foreach ($topWatchedChannels as $chName => $chSecs):
                $pct = min(100, max(5, (int)round(((int)$chSecs / $maxTopWatchSec) * 100)));
            ?>
                <div class="stat-row">
                    <div style="display:flex; justify-content:space-between;">
                        <b><?php echo htmlspecialchars($chName, ENT_QUOTES, 'UTF-8'); ?></b>
                        <span style="color:#FFAA00; font-family:monospace;"><?php echo format_watch_duration((int)$chSecs); ?></span>
                    </div>
                    <div class="bar-track"><div class="bar-fill" style="width:<?php echo $pct; ?>%;"></div></div>
                </div>
            <?php endforeach; endif; ?>
        </div>

        <div class="card">
            <h3 style="color:#C4B5FD; margin-top:0;"><i class='bx bx-devices'></i> Network &amp; Device Breakdown</h3>
            <div style="display:flex; gap:10px; flex-wrap:wrap; margin-bottom:14px;">
                <span class="badge badge-online">Jazz TV: <?php echo (int)$networkUserCounts['jazz_tv']; ?> users / <?php echo $jazzChannelCount; ?> ch</span>
                <span class="badge badge-purple">Zong TV: <?php echo (int)$networkUserCounts['zong_tv']; ?> users / <?php echo $zongChannelCount; ?> ch</span>
            </div>
            <?php $totalUsersSafe = max(1, count($allUsers));
            foreach ($topDevices as $devName => $devCnt):
                $devPct = min(100, max(5, (int)round(((int)$devCnt / $totalUsersSafe) * 100)));
            ?>
                <div class="stat-row">
                    <div style="display:flex; justify-content:space-between;">
                        <span><?php echo htmlspecialchars($devName, ENT_QUOTES, 'UTF-8'); ?></span>
                        <b style="color:#00F0FF;"><?php echo (int)$devCnt; ?> (<?php echo $devPct; ?>%)</b>
                    </div>
                    <div class="bar-track"><div class="bar-fill" style="width:<?php echo $devPct; ?>%;"></div></div>
                </div>
            <?php endforeach; ?>
        </div>
    </div>

    <!-- USERS CONTROL TABLE -->
    <div class="card">
        <div style="display:flex; flex-wrap:wrap; justify-content:space-between; align-items:center; gap:10px; margin-bottom:12px;">
            <h2 style="margin:0; color:#00F0FF;"><i class='bx bx-group'></i> Users, IP Addresses &amp; Watch Time Control</h2>
            <input type="text" id="searchUserInput" onkeyup="filterUsers()" placeholder="Search Name, ID, IP, Device or Channel..." style="max-width:300px; margin:0;">
        </div>
        <div class="chip-row">
            <button type="button" class="filter-chip active" onclick="setUserStatusFilter('all', this)">All (<?php echo count($allUsers); ?>)</button>
            <button type="button" class="filter-chip" onclick="setUserStatusFilter('live', this)">Live Now (<?php echo $onlineCount; ?>)</button>
            <button type="button" class="filter-chip" onclick="setUserStatusFilter('blocked', this)">Blocked (<?php echo $blockedCount; ?>)</button>
            <button type="button" class="filter-chip" onclick="setUserStatusFilter('warned', this)">Warned (<?php echo $warnedCount; ?>)</button>
            <button type="button" class="filter-chip" onclick="setUserStatusFilter('top_watchers', this)"><i class='bx bx-trophy'></i> Top Watchers</button>
        </div>
        <div class="table-wrap" style="max-height:480px; overflow-y:auto;">
            <table id="usersTable">
                <thead>
                    <tr>
                        <th>User</th>
                        <th>IP &amp; Device (Admin Only)</th>
                        <th>Current Channel &amp; History</th>
                        <th>Watch Time</th>
                        <th>Status</th>
                        <th>Controls</th>
                    </tr>
                </thead>
                <tbody>
                <?php
                $rowIndex = 0;
                foreach (array_reverse($allUsers) as $u):
                    $rowIndex++;
                    $uid = (string)($u['id'] ?? 'N/A');
                    $uname = (string)($u['name'] ?? 'Guest');
                    $uwa = (string)($u['wa'] ?? '');
                    $uip = normalize_ip((string)($u['ip'] ?? '0.0.0.0'));
                    if ($uip === '') $uip = '0.0.0.0';
                    $udev = (string)($u['device'] ?? 'Web/Mobile');
                    $unet = (string)($u['network'] ?? 'jazz_tv');
                    $uch = (string)($u['current_channel'] ?? 'Idle');
                    $uwatchSec = (int)($u['watch_seconds'] ?? 0);
                    $uwatch = format_watch_duration($uwatchSec);
                    $isBlocked = !empty($u['blocked']);
                    $isOnline = !$isBlocked && (($now - (int)($u['last_seen_ts'] ?? 0)) <= 90);
                    $isWarned = !empty($u['warning_msg']);
                    $isIpBanned = ($uip !== '0.0.0.0') && in_array($uip, $bannedIpSet, true);
                    $ipDupCount = ($uip !== '0.0.0.0') ? (int)($ipCounts[$uip] ?? 1) : 1;
                    $statusTag = $isBlocked ? 'blocked' : ($isOnline ? 'live' : 'offline');
                    $favCount = is_array($u['favorites'] ?? null) ? count($u['favorites']) : 0;
                    $histMap = is_array($u['channel_history'] ?? null) ? $u['channel_history'] : [];
                    arsort($histMap);
                    $inspectPayload = htmlspecialchars(json_encode([
                        'id' => $uid,
                        'name' => $uname,
                        'wa' => $uwa,
                        'network' => $unet,
                        'ip' => $uip,
                        'device' => $udev,
                        'watch' => $uwatch,
                        'favorites_count' => $favCount,
                        'history' => $histMap
                    ], JSON_UNESCAPED_SLASHES), ENT_QUOTES, 'UTF-8');
                ?>
                    <tr data-order="<?php echo $rowIndex; ?>" data-watch="<?php echo $uwatchSec; ?>" data-status="<?php echo $statusTag; ?>" data-warned="<?php echo $isWarned ? '1' : '0'; ?>">
                        <td>
                            <b style="color:#FFAA00;"><?php echo htmlspecialchars($uname, ENT_QUOTES, 'UTF-8'); ?></b><br>
                            <span style="color:#00F0FF; font-family:monospace;">#<?php echo htmlspecialchars($uid, ENT_QUOTES, 'UTF-8'); ?></span>
                            <?php if (!empty($uwa)): ?><br><small style="color:#22C55E;">WA: <?php echo htmlspecialchars($uwa, ENT_QUOTES, 'UTF-8'); ?></small><?php endif; ?>
                            <br><small style="color:#94A3B8;">Joined: <?php echo htmlspecialchars($u['date'] ?? '', ENT_QUOTES, 'UTF-8'); ?> &bull; Favs: <?php echo $favCount; ?></small>
                        </td>
                        <td>
                            <span style="font-family:monospace; color:#00F0FF; font-weight:700;"><?php echo htmlspecialchars($uip, ENT_QUOTES, 'UTF-8'); ?></span>
                            <?php if ($isIpBanned): ?><span class="badge badge-blocked" style="margin-left:4px;">IP BANNED</span><?php endif; ?>
                            <?php if ($ipDupCount > 1): ?><span class="badge badge-warn" style="margin-left:4px;">Multi-Account IP (<?php echo $ipDupCount; ?>x)</span><?php endif; ?>
                            <br>
                            <small style="color:#94A3B8;"><?php echo htmlspecialchars($udev, ENT_QUOTES, 'UTF-8'); ?> &bull; <?php echo htmlspecialchars($unet, ENT_QUOTES, 'UTF-8'); ?></small>
                        </td>
                        <td>
                            <b><?php echo htmlspecialchars($uch, ENT_QUOTES, 'UTF-8'); ?></b>
                            <?php if (!empty($histMap)):
                                $topHist = array_slice($histMap, 0, 4, true);
                            ?>
                                <br><small style="color:#94A3B8;">
                                <?php foreach ($topHist as $hCh => $hSec): ?>
                                    <?php echo htmlspecialchars($hCh, ENT_QUOTES, 'UTF-8'); ?> (<?php echo format_watch_duration((int)$hSec); ?>) &bull;
                                <?php endforeach; ?>
                                </small>
                            <?php endif; ?>
                        </td>
                        <td style="font-family:monospace; color:#FFAA00;">
                            <b><?php echo $uwatch; ?></b>
                            <form method="POST" style="margin-top:4px;">
                                <input type="hidden" name="uid" value="<?php echo htmlspecialchars($uid, ENT_QUOTES, 'UTF-8'); ?>">
                                <button type="submit" name="reset_watch_time" class="btn-slate" style="padding:2px 7px; font-size:10px;">Reset</button>
                            </form>
                        </td>
                        <td>
                            <?php if ($isBlocked): ?>
                                <span class="badge badge-blocked">BLOCKED</span>
                            <?php elseif ($isOnline): ?>
                                <span class="badge badge-online">LIVE NOW</span>
                            <?php else: ?>
                                <span class="badge badge-idle">OFFLINE</span>
                            <?php endif; ?>
                            <?php if ($isWarned): ?>
                                <br><small style="color:#FFAA00;">Warn: <?php echo htmlspecialchars($u['warning_msg'], ENT_QUOTES, 'UTF-8'); ?></small>
                                <form method="POST" style="display:inline;">
                                    <input type="hidden" name="warn_uid" value="<?php echo htmlspecialchars($uid, ENT_QUOTES, 'UTF-8'); ?>">
                                    <button type="submit" name="clear_warning" class="btn-slate" style="padding:2px 6px; font-size:10px;">Clear</button>
                                </form>
                            <?php endif; ?>
                        </td>
                        <td style="white-space:nowrap;">
                            <div style="display:flex; gap:5px; flex-wrap:wrap; max-width:280px;">
                                <button type="button" class="btn-purple" onclick='openInspectModal(<?php echo $inspectPayload; ?>)'>Inspect</button>
                                <?php if ($isBlocked): ?>
                                    <form method="POST" style="display:inline;">
                                        <input type="hidden" name="uid" value="<?php echo htmlspecialchars($uid, ENT_QUOTES, 'UTF-8'); ?>">
                                        <input type="hidden" name="block_action" value="unblock">
                                        <button type="submit" name="toggle_block_user" class="btn-green">Unblock</button>
                                    </form>
                                <?php else: ?>
                                    <button type="button" class="btn-red" onclick="openBlockModal('<?php echo htmlspecialchars($uid, ENT_QUOTES, 'UTF-8'); ?>', '<?php echo htmlspecialchars($uname, ENT_QUOTES, 'UTF-8'); ?>')">Block</button>
                                <?php endif; ?>
                                <button type="button" class="btn-amber" onclick="openWarnModal('<?php echo htmlspecialchars($uid, ENT_QUOTES, 'UTF-8'); ?>', '<?php echo htmlspecialchars($uname, ENT_QUOTES, 'UTF-8'); ?>')">Warn</button>
                                <button type="button" onclick="openMsgModal('<?php echo htmlspecialchars($uid, ENT_QUOTES, 'UTF-8'); ?>', '<?php echo htmlspecialchars($uname, ENT_QUOTES, 'UTF-8'); ?>')">Msg</button>
                                <?php if ($uip !== '0.0.0.0'): ?>
                                <form method="POST" style="display:inline;">
                                    <input type="hidden" name="ip_addr" value="<?php echo htmlspecialchars($uip, ENT_QUOTES, 'UTF-8'); ?>">
                                    <input type="hidden" name="ip_action" value="<?php echo $isIpBanned ? 'unban' : 'ban'; ?>">
                                    <button type="submit" name="toggle_block_ip" class="<?php echo $isIpBanned ? 'btn-green' : 'btn-red'; ?>">
                                        <?php echo $isIpBanned ? 'Unban IP' : 'Ban IP'; ?>
                                    </button>
                                </form>
                                <?php endif; ?>
                                <form method="POST" style="display:inline;" onsubmit="return confirm('Delete user #<?php echo htmlspecialchars($uid, ENT_QUOTES, 'UTF-8'); ?>?');">
                                    <input type="hidden" name="uid" value="<?php echo htmlspecialchars($uid, ENT_QUOTES, 'UTF-8'); ?>">
                                    <button type="submit" name="delete_user" class="btn-slate">Delete</button>
                                </form>
                            </div>
                        </td>
                    </tr>
                <?php endforeach; ?>
                </tbody>
            </table>
        </div>
    </div>

    <!-- BANNED IPS MANAGER & RECENT WATCH LOGS -->
    <div class="grid-2">
        <div class="card">
            <h3 style="color:#FF2A55; margin-top:0;"><i class='bx bx-shield-x'></i> IP Ban Manager (<?php echo count($blockedIps); ?>)</h3>
            <form method="POST" style="display:flex; flex-direction:column; gap:4px;">
                <input type="hidden" name="ip_action" value="ban">
                <input type="text" name="ip_addr" placeholder="Enter IP address to ban (e.g. 223.123.115.229)" required>
                <input type="text" name="ip_reason" placeholder="Ban reason (optional)" value="IP banned by Admin">
                <button type="submit" name="toggle_block_ip" class="btn-red">Ban IP Address</button>
            </form>
            <div class="table-wrap" style="max-height:200px; overflow-y:auto; margin-top:12px;">
                <table>
                    <thead><tr><th>IP</th><th>Reason</th><th>Action</th></tr></thead>
                    <tbody>
                    <?php if (empty($blockedIps)): ?>
                        <tr><td colspan="3" style="color:#94A3B8;">No banned IPs yet.</td></tr>
                    <?php else: foreach ($blockedIps as $bip): ?>
                        <tr>
                            <td style="font-family:monospace; color:#FF2A55;"><?php echo htmlspecialchars($bip['ip'] ?? '', ENT_QUOTES, 'UTF-8'); ?></td>
                            <td><small><?php echo htmlspecialchars($bip['reason'] ?? '', ENT_QUOTES, 'UTF-8'); ?></small></td>
                            <td>
                                <form method="POST" style="display:inline;">
                                    <input type="hidden" name="ip_addr" value="<?php echo htmlspecialchars($bip['ip'] ?? '', ENT_QUOTES, 'UTF-8'); ?>">
                                    <input type="hidden" name="ip_action" value="unban">
                                    <button type="submit" name="toggle_block_ip" class="btn-green">Unban</button>
                                </form>
                            </td>
                        </tr>
                    <?php endforeach; endif; ?>
                    </tbody>
                </table>
            </div>
        </div>

        <div class="card">
            <div style="display:flex; flex-wrap:wrap; justify-content:space-between; align-items:center; gap:8px; margin-bottom:10px;">
                <h3 style="color:#00F0FF; margin:0;"><i class='bx bx-history'></i> Watch Telemetry Logs</h3>
                <div style="display:flex; gap:6px; align-items:center;">
                    <input type="text" id="searchWatchLogInput" onkeyup="filterWatchLogs()" placeholder="Search ID, IP, Channel..." style="max-width:170px; margin:0; padding:7px 10px;">
                    <form method="POST" style="display:inline;" onsubmit="return confirm('Clear all watch logs?');">
                        <button type="submit" name="clear_watch_logs" class="btn-red">Clear</button>
                    </form>
                </div>
            </div>
            <div class="table-wrap" style="max-height:270px; overflow-y:auto;">
                <table id="watchLogsTable">
                    <thead>
                        <tr><th>User ID</th><th>IP</th><th>Channel</th><th>Watched</th><th>Time</th></tr>
                    </thead>
                    <tbody>
                    <?php foreach (array_slice(array_reverse($watchLogs), 0, 60) as $wl): ?>
                        <tr>
                            <td style="font-family:monospace; color:#00F0FF;">#<?php echo htmlspecialchars($wl['userid'] ?? '', ENT_QUOTES, 'UTF-8'); ?></td>
                            <td style="font-family:monospace;"><?php echo htmlspecialchars($wl['ip'] ?? '', ENT_QUOTES, 'UTF-8'); ?></td>
                            <td><b><?php echo htmlspecialchars($wl['channel_name'] ?? '', ENT_QUOTES, 'UTF-8'); ?></b></td>
                            <td style="color:#FFAA00;"><?php echo format_watch_duration((int)($wl['watch_seconds'] ?? 0)); ?></td>
                            <td style="color:#94A3B8;"><?php echo htmlspecialchars($wl['date'] ?? '', ENT_QUOTES, 'UTF-8'); ?></td>
                        </tr>
                    <?php endforeach; ?>
                    </tbody>
                </table>
            </div>
        </div>
    </div>

    <!-- BROADCAST POPUPS & LIVE TICKER / VERSION -->
    <div class="grid-2">
        <div class="card">
            <div style="display:flex; justify-content:space-between; align-items:center; gap:8px; margin-bottom:10px;">
                <h3 style="color:#00F0FF; margin:0;"><i class='bx bx-broadcast'></i> Send Global / Targeted Popup</h3>
                <?php if (!empty($popupsList)): ?>
                <form method="POST" style="display:inline;" onsubmit="return confirm('Clear all broadcast popups?');">
                    <button type="submit" name="clear_all_popups" class="btn-red">Clear All (<?php echo count($popupsList); ?>)</button>
                </form>
                <?php endif; ?>
            </div>
            <form id="globalPopupForm" enctype="multipart/form-data">
                <input type="text" name="target" value="all" placeholder="Target ('all' or User ID like 726104)">
                <textarea name="msg" placeholder="Popup message..." required></textarea>
                <input type="file" name="media_file" accept="image/*,video/*">
                <input type="text" name="link_url" placeholder="Optional website URL">
                <button type="submit" id="globalPopupBtn" style="width:100%;">Send Broadcast</button>
            </form>
            <div style="max-height:150px; overflow-y:auto; margin-top:12px;">
                <?php foreach (array_slice(array_reverse($popupsList), 0, 8) as $pop): ?>
                    <div style="display:flex; justify-content:space-between; align-items:center; gap:8px; padding:6px 0; border-bottom:1px solid #1E293B; font-size:12px;">
                        <span><b style="color:#00F0FF;">[<?php echo htmlspecialchars($pop['target'] ?? 'all', ENT_QUOTES, 'UTF-8'); ?>]</b> <?php echo htmlspecialchars($pop['msg'] ?? '', ENT_QUOTES, 'UTF-8'); ?></span>
                        <form method="POST" style="display:inline;">
                            <input type="hidden" name="popup_id" value="<?php echo htmlspecialchars((string)($pop['id'] ?? ''), ENT_QUOTES, 'UTF-8'); ?>">
                            <button type="submit" name="delete_popup" class="btn-red" style="padding:3px 8px; font-size:10px;">Del</button>
                        </form>
                    </div>
                <?php endforeach; ?>
            </div>
        </div>

        <div class="card">
            <h3 style="color:#FFAA00; margin-top:0;"><i class='bx bx-cloud-upload'></i> Live Ticker &amp; Web App Version</h3>
            <form method="POST">
                <label>Current Version: <b><?php echo htmlspecialchars($settings['version'] ?? '6.0', ENT_QUOTES, 'UTF-8'); ?></b></label>
                <input type="text" name="new_version" value="<?php echo htmlspecialchars($settings['version'] ?? '6.0', ENT_QUOTES, 'UTF-8'); ?>" required>
                <label>TV App Live Announcement Ticker Text:</label>
                <textarea name="ticker_text" rows="3" placeholder="Live marquee banner text shown on TV app..." required><?php echo htmlspecialchars($currentTicker, ENT_QUOTES, 'UTF-8'); ?></textarea>
                <div style="display:flex; gap:8px; flex-wrap:wrap;">
                    <button type="submit" name="update_version" class="btn-amber" style="flex:1;">Save Ticker &amp; Push Version</button>
                    <button type="submit" name="reset_default_ticker" class="btn-slate">Reset Default Ticker</button>
                </div>
            </form>
        </div>
    </div>

    <!-- ANDROID APP FORCE UPDATE CONTROL -->
    <div class="card" style="border-color: <?php echo !empty($settings['android_force_update']) ? '#FF2A55' : '#24324E'; ?>;">
        <div style="display:flex; justify-content:space-between; align-items:center; flex-wrap:wrap; gap:8px; margin-bottom:10px;">
            <h3 style="color:#00F0FF; margin:0;"><i class='bx bxl-android'></i> Android App Force Update Control</h3>
            <?php if (!empty($settings['android_force_update'])): ?>
                <span class="badge badge-blocked">FORCE UPDATE ACTIVE (App Locked Until Updated)</span>
            <?php else: ?>
                <span class="badge badge-online">Normal Mode (No Lock)</span>
            <?php endif; ?>
        </div>
        <form method="POST">
            <div class="grid-2">
                <div>
                    <label>Target Android Version Name (e.g. 1.1):</label>
                    <input type="text" name="android_version" value="<?php echo htmlspecialchars($settings['android_version'] ?? '1.0', ENT_QUOTES, 'UTF-8'); ?>" required>
                </div>
                <div>
                    <label>Target Android Version Code (e.g. 2):</label>
                    <input type="number" min="1" name="android_version_code" value="<?php echo (int)($settings['android_version_code'] ?? 1); ?>" required>
                </div>
            </div>
            <label>APK Download / Update Page URL:</label>
            <input type="text" name="android_apk_url" value="<?php echo htmlspecialchars($settings['android_apk_url'] ?? SITE_URL, ENT_QUOTES, 'UTF-8'); ?>" placeholder="https://markoking.free.nf/MarkoKING.apk" required>
            <label>Update Message Shown on Locked Android Screen:</label>
            <textarea name="android_update_msg" rows="2" placeholder="Describe new update features..."><?php echo htmlspecialchars($settings['android_update_msg'] ?? 'Naya MarkoKING TV Android update aa gaya hai! Continue dekhne ke liye naya update install karein.', ENT_QUOTES, 'UTF-8'); ?></textarea>
            <label class="checkbox-label" style="color:#FFAA00; font-weight:700;">
                <input type="checkbox" name="android_force_update" value="1" <?php echo !empty($settings['android_force_update']) ? 'checked' : ''; ?>>
                <span>Force Update ON — Jab tak user naya update install na kare, Android app screen par sirf Update page show ho</span>
            </label>
            <button type="submit" name="update_android_app" class="btn-green" style="width:100%; padding:11px;">Save Android Update Settings</button>
        </form>
    </div>

    <!-- CHANNEL MANAGER -->
    <div class="card">
        <h3 style="color:#00F0FF; margin-top:0;"><i class='bx bx-tv'></i> Channel Manager (<?php echo count($channelsList); ?>)</h3>
        <form method="POST" id="channelForm">
            <input type="hidden" name="ch_id" id="ch_id">
            <div class="grid-2">
                <input type="text" name="ch_name" id="ch_name" placeholder="Channel Name" required>
                <select name="ch_network" id="ch_network">
                    <option value="jazz_tv">Jazz TV</option>
                    <option value="zong_tv">Zong TV</option>
                </select>
                <select name="ch_category" id="ch_category">
                    <option value="sports">Sports</option>
                    <option value="news">News</option>
                    <option value="drama">Drama</option>
                    <option value="entertainment">Entertainment</option>
                    <option value="islamic">Islamic</option>
                    <option value="movies">Movies</option>
                    <option value="music">Music</option>
                    <option value="others">Others</option>
                </select>
                <input type="text" name="ch_logo" id="ch_logo" placeholder="Logo URL" required>
                <input type="text" name="ch_fast" id="ch_fast" placeholder="Primary Stream URL (.m3u8 / .mp4)">
                <input type="text" name="ch_base" id="ch_base" placeholder="Backup Stream URL (Optional)">
            </div>
            <label class="checkbox-label">
                <input type="checkbox" name="ch_hidden" id="ch_hidden" value="1">
                <span>Hide channel from TV users (Maintenance / Offline mode)</span>
            </label>
            <div style="display:flex; gap:8px; flex-wrap:wrap;">
                <button type="submit" name="save_channel" class="btn-green">Save Channel</button>
                <button type="button" onclick="resetChannelForm()" class="btn-slate">Reset Form</button>
            </div>
        </form>
        <div style="margin-top:16px; display:flex; flex-wrap:wrap; justify-content:space-between; align-items:center; gap:10px;">
            <b style="color:#94A3B8;">Existing Channels</b>
            <div style="display:flex; gap:8px; flex-wrap:wrap;">
                <select id="filterChannelNetwork" onchange="filterChannelsTable()" style="width:140px; margin:0; padding:7px;">
                    <option value="">All Networks</option>
                    <option value="jazz_tv">Jazz TV</option>
                    <option value="zong_tv">Zong TV</option>
                </select>
                <select id="filterChannelCategory" onchange="filterChannelsTable()" style="width:150px; margin:0; padding:7px;">
                    <option value="">All Categories</option>
                    <option value="sports">Sports</option>
                    <option value="news">News</option>
                    <option value="drama">Drama</option>
                    <option value="entertainment">Entertainment</option>
                    <option value="islamic">Islamic</option>
                    <option value="movies">Movies</option>
                    <option value="music">Music</option>
                    <option value="others">Others</option>
                </select>
                <input type="text" id="searchChannelInput" onkeyup="filterChannelsTable()" placeholder="Search channels..." style="max-width:220px; margin:0; padding:7px 10px;">
            </div>
        </div>
        <div class="table-wrap" style="max-height:400px; overflow-y:auto; margin-top:10px;">
            <table id="channelsTable">
                <thead>
                    <tr><th>Channel</th><th>Network</th><th>Category</th><th>Visibility</th><th>Actions</th></tr>
                </thead>
                <tbody>
                <?php foreach ($channelsList as $ch):
                    $chJson = htmlspecialchars(json_encode($ch, JSON_UNESCAPED_SLASHES), ENT_QUOTES, 'UTF-8');
                    $isHidden = !empty($ch['hidden']);
                ?>
                    <tr data-net="<?php echo htmlspecialchars($ch['network'] ?? '', ENT_QUOTES, 'UTF-8'); ?>" data-cat="<?php echo htmlspecialchars($ch['main_category'] ?? 'others', ENT_QUOTES, 'UTF-8'); ?>">
                        <td>
                            <div style="display:flex; align-items:center; gap:8px;">
                                <img src="<?php echo htmlspecialchars($ch['logo'] ?? '', ENT_QUOTES, 'UTF-8'); ?>" style="width:32px; height:32px; border-radius:6px; object-fit:cover; background:#000;">
                                <b><?php echo htmlspecialchars($ch['name'] ?? '', ENT_QUOTES, 'UTF-8'); ?></b>
                            </div>
                        </td>
                        <td><?php echo htmlspecialchars($ch['network'] ?? '', ENT_QUOTES, 'UTF-8'); ?></td>
                        <td><?php echo htmlspecialchars($ch['main_category'] ?? '', ENT_QUOTES, 'UTF-8'); ?></td>
                        <td>
                            <?php if ($isHidden): ?>
                                <span class="badge badge-blocked">HIDDEN</span>
                            <?php else: ?>
                                <span class="badge badge-online">VISIBLE</span>
                            <?php endif; ?>
                        </td>
                        <td style="white-space:nowrap;">
                            <button type="button" onclick='editChannel(<?php echo $chJson; ?>)'>Edit</button>
                            <form method="POST" style="display:inline;">
                                <input type="hidden" name="ch_id" value="<?php echo htmlspecialchars($ch['id'] ?? '', ENT_QUOTES, 'UTF-8'); ?>">
                                <button type="submit" name="toggle_channel_visibility" class="<?php echo $isHidden ? 'btn-green' : 'btn-amber'; ?>">
                                    <?php echo $isHidden ? 'Show' : 'Hide'; ?>
                                </button>
                            </form>
                            <form method="POST" style="display:inline;" onsubmit="return confirm('Delete this channel?');">
                                <input type="hidden" name="delete_id" value="<?php echo htmlspecialchars($ch['id'] ?? '', ENT_QUOTES, 'UTF-8'); ?>">
                                <button type="submit" name="delete_channel" class="btn-red">Delete</button>
                            </form>
                        </td>
                    </tr>
                <?php endforeach; ?>
                </tbody>
            </table>
        </div>
    </div>

    <!-- MODALS -->
    <div id="inspectUserModal" class="modal">
        <div class="modal-box">
            <div style="display:flex; justify-content:space-between; align-items:center; margin-bottom:10px;">
                <h3 style="color:#00F0FF; margin:0;">Inspect &amp; Edit User <span id="inspectUserTitle"></span></h3>
                <button type="button" class="btn-red" onclick="document.getElementById('inspectUserModal').style.display='none'">Close</button>
            </div>
            <div id="inspectUserMeta" style="background:#070E1F; border:1px solid #24324E; border-radius:12px; padding:12px; margin-bottom:12px; font-size:13px;"></div>
            <form method="POST">
                <input type="hidden" name="uid" id="editUidInput">
                <label>Display Name:</label>
                <input type="text" name="edit_name" id="editNameInput" required>
                <label>WhatsApp Number:</label>
                <input type="text" name="edit_wa" id="editWaInput" placeholder="Optional WhatsApp">
                <label>Preferred Network:</label>
                <select name="edit_network" id="editNetworkInput">
                    <option value="jazz_tv">Jazz TV</option>
                    <option value="zong_tv">Zong TV</option>
                </select>
                <button type="submit" name="edit_user" class="btn-green">Save User Profile</button>
            </form>
            <h4 style="color:#FFAA00; margin:16px 0 8px 0;">Full Per-Channel Watch History</h4>
            <div id="inspectHistoryList" style="max-height:190px; overflow-y:auto; background:#070E1F; border:1px solid #24324E; border-radius:12px; padding:10px; font-size:13px;"></div>
        </div>
    </div>

    <div id="blockModal" class="modal">
        <div class="modal-box">
            <h3 style="color:#FF2A55;">Block User <span id="blockUserLabel"></span></h3>
            <form method="POST">
                <input type="hidden" name="uid" id="blockUidInput">
                <input type="hidden" name="block_action" value="block">
                <input type="text" name="block_reason" value="Restricted by Admin" placeholder="Enter block reason..." required>
                <button type="submit" name="toggle_block_user" class="btn-red">Confirm Block</button>
                <button type="button" class="btn-slate" onclick="document.getElementById('blockModal').style.display='none'">Cancel</button>
            </form>
        </div>
    </div>

    <div id="warnModal" class="modal">
        <div class="modal-box">
            <h3 style="color:#FFAA00;">Send Warning to <span id="warnUserLabel"></span></h3>
            <form method="POST">
                <input type="hidden" name="warn_uid" id="warnUidInput">
                <textarea name="warn_msg" placeholder="Type warning message..." required></textarea>
                <button type="submit" name="send_warning" class="btn-amber">Send Warning</button>
                <button type="button" class="btn-slate" onclick="document.getElementById('warnModal').style.display='none'">Cancel</button>
            </form>
        </div>
    </div>

    <div id="msgModal" class="modal">
        <div class="modal-box">
            <h3 style="color:#00F0FF;">Direct Message to <span id="msgUserLabel"></span></h3>
            <form method="POST">
                <input type="hidden" name="target_id" id="msgUidInput">
                <textarea name="reply_msg" placeholder="Type message..." required></textarea>
                <button type="submit" name="direct_reply">Send Message</button>
                <button type="button" class="btn-slate" onclick="document.getElementById('msgModal').style.display='none'">Cancel</button>
            </form>
        </div>
    </div>

    <div id="chatsModal" class="modal">
        <div class="modal-box">
            <div style="display:flex; flex-wrap:wrap; justify-content:space-between; align-items:center; gap:8px; margin-bottom:12px;">
                <h3 style="color:#00F0FF; margin:0;">Support Chats</h3>
                <div style="display:flex; gap:8px; align-items:center;">
                    <input type="text" id="searchChatInput" onkeyup="filterChats()" placeholder="Search chats..." style="width:170px; margin:0; padding:6px 10px;">
                    <form method="POST" style="display:inline;"><button type="submit" name="mark_all_chats_read" class="btn-green">Mark All Read</button></form>
                    <button type="button" class="btn-red" onclick="document.getElementById('chatsModal').style.display='none'">Close</button>
                </div>
            </div>
            <?php
            $grouped = [];
            foreach ($chatsData as $c) {
                $uid = (string)($c['userid'] ?? 'Unknown');
                $grouped[$uid][] = $c;
            }
            if (empty($grouped)): ?>
                <p style="color:#94A3B8; text-align:center;">No support messages yet.</p>
            <?php endif;
            foreach (array_reverse($grouped, true) as $uid => $msgs):
                $uname = $msgs[0]['user'] ?? 'User';
                $waNum = '';
                $chatIp = '';
                $hasUnread = false;
                foreach ($msgs as $m) {
                    if (!empty($m['wa'])) $waNum = $m['wa'];
                    if (!empty($m['ip'])) $chatIp = $m['ip'];
                    if (empty($m['from_admin']) && empty($m['read_by_admin'])) $hasUnread = true;
                }
            ?>
                <div class="chat-thread-card" style="border:1px solid <?php echo $hasUnread ? '#FFAA00' : '#24324E'; ?>; border-radius:12px; padding:12px; margin-bottom:12px; background:#070E1F;">
                    <div style="display:flex; justify-content:space-between; align-items:center; flex-wrap:wrap; gap:6px;">
                        <b style="color:#FFAA00;"><?php echo htmlspecialchars($uname, ENT_QUOTES, 'UTF-8'); ?> (#<?php echo htmlspecialchars($uid, ENT_QUOTES, 'UTF-8'); ?>)</b>
                        <div style="display:flex; align-items:center; gap:8px; flex-wrap:wrap;">
                            <small style="color:#94A3B8;">
                                <?php if ($chatIp): ?>IP: <span style="color:#00F0FF; font-family:monospace;"><?php echo htmlspecialchars($chatIp, ENT_QUOTES, 'UTF-8'); ?></span> &bull; <?php endif; ?>
                                <?php if ($waNum): ?>WA: <?php echo htmlspecialchars($waNum, ENT_QUOTES, 'UTF-8'); ?><?php endif; ?>
                            </small>
                            <form method="POST" style="display:inline;" onsubmit="return confirm('Delete entire chat thread for #<?php echo htmlspecialchars($uid, ENT_QUOTES, 'UTF-8'); ?>?');">
                                <input type="hidden" name="target_id" value="<?php echo htmlspecialchars($uid, ENT_QUOTES, 'UTF-8'); ?>">
                                <button type="submit" name="delete_chat_thread" class="btn-red" style="padding:3px 8px; font-size:10px;">Delete Thread</button>
                            </form>
                        </div>
                    </div>
                    <div style="max-height:150px; overflow-y:auto; margin:8px 0; font-size:13px;">
                        <?php foreach ($msgs as $m): ?>
                            <div style="color:<?php echo !empty($m['from_admin']) ? '#00F0FF' : '#fff'; ?>; margin-bottom:4px;">
                                <b><?php echo !empty($m['from_admin']) ? 'Admin:' : 'User:'; ?></b>
                                <?php echo htmlspecialchars($m['msg'] ?? '', ENT_QUOTES, 'UTF-8'); ?>
                                <small style="color:#64748B;">(<?php echo htmlspecialchars($m['date'] ?? '', ENT_QUOTES, 'UTF-8'); ?>)</small>
                            </div>
                        <?php endforeach; ?>
                    </div>
                    <form method="POST" style="display:flex; gap:8px;">
                        <input type="hidden" name="target_id" value="<?php echo htmlspecialchars($uid, ENT_QUOTES, 'UTF-8'); ?>">
                        <input type="text" name="reply_msg" placeholder="Reply..." required style="margin:0;">
                        <button type="submit" name="direct_reply">Send</button>
                    </form>
                </div>
            <?php endforeach; ?>
        </div>
    </div>

    <script>
    let currentStatusFilter = 'all';
    let autoRefreshTimer = null;

    function toggleAutoRefresh() {
        const btn = document.getElementById('autoRefreshBtn');
        if (autoRefreshTimer) {
            clearInterval(autoRefreshTimer);
            autoRefreshTimer = null;
            localStorage.removeItem('markoking_admin_autorefresh');
            btn.innerHTML = "<i class='bx bx-refresh'></i> Auto-Refresh: OFF";
            btn.className = 'btn-slate';
        } else {
            localStorage.setItem('markoking_admin_autorefresh', '1');
            btn.innerHTML = "<i class='bx bx-refresh bx-spin'></i> Auto-Refresh: ON";
            btn.className = 'btn-green';
            autoRefreshTimer = setInterval(() => location.reload(), 15000);
        }
    }
    if (localStorage.getItem('markoking_admin_autorefresh') === '1') {
        toggleAutoRefresh();
    }

    function setUserStatusFilter(status, btn) {
        currentStatusFilter = status;
        document.querySelectorAll('.filter-chip').forEach(c => c.classList.remove('active'));
        if (btn) btn.classList.add('active');
        const tbody = document.querySelector('#usersTable tbody');
        const rows = Array.from(tbody.querySelectorAll('tr'));
        if (status === 'top_watchers') {
            rows.sort((a, b) => Number(b.dataset.watch || 0) - Number(a.dataset.watch || 0));
        } else {
            rows.sort((a, b) => Number(a.dataset.order || 0) - Number(b.dataset.order || 0));
        }
        rows.forEach(r => tbody.appendChild(r));
        filterUsers();
    }

    function filterUsers() {
        const q = document.getElementById('searchUserInput').value.toLowerCase();
        document.querySelectorAll('#usersTable tbody tr').forEach(r => {
            const matchText = r.innerText.toLowerCase().includes(q);
            let matchStatus = true;
            if (currentStatusFilter === 'live') matchStatus = r.dataset.status === 'live';
            else if (currentStatusFilter === 'blocked') matchStatus = r.dataset.status === 'blocked';
            else if (currentStatusFilter === 'warned') matchStatus = r.dataset.warned === '1';
            else if (currentStatusFilter === 'top_watchers') matchStatus = Number(r.dataset.watch || 0) > 0;
            r.style.display = (matchText && matchStatus) ? '' : 'none';
        });
    }

    function filterWatchLogs() {
        const q = document.getElementById('searchWatchLogInput').value.toLowerCase();
        document.querySelectorAll('#watchLogsTable tbody tr').forEach(r => {
            r.style.display = r.innerText.toLowerCase().includes(q) ? '' : 'none';
        });
    }

    function filterChats() {
        const q = document.getElementById('searchChatInput').value.toLowerCase();
        document.querySelectorAll('.chat-thread-card').forEach(c => {
            c.style.display = c.innerText.toLowerCase().includes(q) ? '' : 'none';
        });
    }

    function formatSecs(sec) {
        const s = Math.max(0, Number(sec || 0));
        const h = Math.floor(s / 3600);
        const m = Math.floor((s % 3600) / 60);
        const r = s % 60;
        if (h > 0) return `${h}h ${String(m).padStart(2, '0')}m ${String(r).padStart(2, '0')}s`;
        if (m > 0) return `${String(m).padStart(2, '0')}m ${String(r).padStart(2, '0')}s`;
        return `${String(r).padStart(2, '0')}s`;
    }

    function escapeHtml(str) {
        return String(str ?? '').replace(/[&<>"']/g, m => ({ '&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;' }[m]));
    }

    function openInspectModal(u) {
        document.getElementById('inspectUserTitle').textContent = u.name + ' (#' + u.id + ')';
        document.getElementById('editUidInput').value = u.id || '';
        document.getElementById('editNameInput').value = u.name || '';
        document.getElementById('editWaInput').value = u.wa || '';
        document.getElementById('editNetworkInput').value = u.network === 'zong_tv' ? 'zong_tv' : 'jazz_tv';
        document.getElementById('inspectUserMeta').innerHTML =
            `<div><b>IP Address:</b> <span style="color:#00F0FF; font-family:monospace;">${escapeHtml(u.ip)}</span> &bull; <b>Device:</b> ${escapeHtml(u.device)}</div>` +
            `<div style="margin-top:4px;"><b>Total Watch Time:</b> <span style="color:#FFAA00;">${escapeHtml(u.watch)}</span> &bull; <b>Favorites Saved:</b> ${Number(u.favorites_count || 0)}</div>`;
        const histEntries = Object.entries(u.history || {});
        const histEl = document.getElementById('inspectHistoryList');
        if (histEntries.length === 0) {
            histEl.innerHTML = '<span style="color:#94A3B8;">No channel watch history recorded yet.</span>';
        } else {
            histEl.innerHTML = histEntries.map(([ch, sec]) =>
                `<div style="display:flex; justify-content:space-between; padding:5px 0; border-bottom:1px solid #1E293B;"><span>${escapeHtml(ch)}</span><b style="color:#FFAA00; font-family:monospace;">${formatSecs(sec)}</b></div>`
            ).join('');
        }
        document.getElementById('inspectUserModal').style.display = 'block';
    }

    function openBlockModal(uid, name) {
        document.getElementById('blockUidInput').value = uid;
        document.getElementById('blockUserLabel').textContent = name + ' (#' + uid + ')';
        document.getElementById('blockModal').style.display = 'block';
    }
    function openWarnModal(uid, name) {
        document.getElementById('warnUidInput').value = uid;
        document.getElementById('warnUserLabel').textContent = name + ' (#' + uid + ')';
        document.getElementById('warnModal').style.display = 'block';
    }
    function openMsgModal(uid, name) {
        document.getElementById('msgUidInput').value = uid;
        document.getElementById('msgUserLabel').textContent = name + ' (#' + uid + ')';
        document.getElementById('msgModal').style.display = 'block';
    }
    function filterChannelsTable() {
        const q = document.getElementById('searchChannelInput').value.toLowerCase();
        const net = document.getElementById('filterChannelNetwork').value;
        const cat = document.getElementById('filterChannelCategory').value;
        document.querySelectorAll('#channelsTable tbody tr').forEach(r => {
            const okText = r.innerText.toLowerCase().includes(q);
            const okNet = !net || r.dataset.net === net;
            const okCat = !cat || r.dataset.cat === cat;
            r.style.display = (okText && okNet && okCat) ? '' : 'none';
        });
    }
    function editChannel(ch) {
        document.getElementById('ch_id').value = ch.id || '';
        document.getElementById('ch_name').value = ch.name || '';
        document.getElementById('ch_network').value = ch.network || 'jazz_tv';
        document.getElementById('ch_category').value = ch.main_category || 'others';
        document.getElementById('ch_logo').value = ch.logo || '';
        document.getElementById('ch_fast').value = ch.fast_link || '';
        document.getElementById('ch_base').value = ch.base_link || '';
        document.getElementById('ch_hidden').checked = !!ch.hidden;
        document.getElementById('channelForm').scrollIntoView({ behavior: 'smooth' });
    }
    function resetChannelForm() {
        document.getElementById('channelForm').reset();
        document.getElementById('ch_id').value = '';
        document.getElementById('ch_hidden').checked = false;
    }
    document.getElementById('globalPopupForm').addEventListener('submit', function(e) {
        e.preventDefault();
        const fd = new FormData(this);
        fd.append('send_popup_ajax', '1');
        fetch('admin.php', { method: 'POST', body: fd }).then(() => location.reload());
    });
    </script>
<?php endif; ?>
</div>
</body>
</html>
