<?php
// MarkoKING TV - Web Hosting Configuration & Safe JSON Helpers
// Upload all files from infinityfree_web/ into your website htdocs/ folder.

define('SITE_URL', 'https://markoking.free.nf');
define('ADMIN_PASSWORD', getenv('MARKOKING_ADMIN_PASS') ?: 'na0314');
define('DEFAULT_TICKER_TEXT', 'Welcome to MarkoKING Live TV Web! Watch Live Sports, News, Dramas & Movies on Mobile & PC. Shortcuts: Space (Play/Pause) • F (Fullscreen) • M (Mute) • T (Theater) • R (Reload Stream) • Up/Down (Switch Channel)');

define('USERS_FILE', __DIR__ . '/users.json');
define('CHATS_FILE', __DIR__ . '/chats.json');
define('POPUPS_FILE', __DIR__ . '/popups.json');
define('SETTINGS_FILE', __DIR__ . '/settings.json');
define('CHANNELS_FILE', __DIR__ . '/channels.json');
define('BLOCKED_IPS_FILE', __DIR__ . '/blocked_ips.json');
define('WATCH_LOGS_FILE', __DIR__ . '/watch_logs.json');

function ensure_storage_files(): void {
    if (!file_exists(USERS_FILE)) file_put_contents(USERS_FILE, json_encode(['users' => [], 'total' => 0], JSON_PRETTY_PRINT));
    if (!file_exists(CHATS_FILE)) file_put_contents(CHATS_FILE, json_encode([], JSON_PRETTY_PRINT));
    if (!file_exists(POPUPS_FILE)) file_put_contents(POPUPS_FILE, json_encode([], JSON_PRETTY_PRINT));
    if (!file_exists(SETTINGS_FILE)) file_put_contents(SETTINGS_FILE, json_encode(['version' => '6.0', 'ticker_text' => DEFAULT_TICKER_TEXT], JSON_PRETTY_PRINT));
    if (!file_exists(CHANNELS_FILE)) file_put_contents(CHANNELS_FILE, json_encode([], JSON_PRETTY_PRINT));
    if (!file_exists(BLOCKED_IPS_FILE)) file_put_contents(BLOCKED_IPS_FILE, json_encode([], JSON_PRETTY_PRINT));
    if (!file_exists(WATCH_LOGS_FILE)) file_put_contents(WATCH_LOGS_FILE, json_encode([], JSON_PRETTY_PRINT));
}

function read_json_safe(string $file, $default) {
    if (!file_exists($file)) return $default;
    $fp = @fopen($file, 'r');
    if (!$fp) return $default;
    flock($fp, LOCK_SH);
    $raw = stream_get_contents($fp);
    flock($fp, LOCK_UN);
    fclose($fp);
    $decoded = json_decode($raw ?: '', true);
    return is_array($decoded) ? $decoded : $default;
}

function write_json_safe(string $file, $data): bool {
    $fp = @fopen($file, 'c+');
    if (!$fp) return false;
    if (!flock($fp, LOCK_EX)) {
        fclose($fp);
        return false;
    }
    ftruncate($fp, 0);
    rewind($fp);
    fwrite($fp, json_encode($data, JSON_PRETTY_PRINT | JSON_UNESCAPED_UNICODE));
    fflush($fp);
    flock($fp, LOCK_UN);
    fclose($fp);
    return true;
}

function normalize_ip(string $ip): string {
    $ip = trim($ip);
    if (stripos($ip, '::ffff:') === 0) {
        $v4 = substr($ip, 7);
        if (filter_var($v4, FILTER_VALIDATE_IP, FILTER_FLAG_IPV4)) {
            return $v4;
        }
    }
    return $ip;
}

function get_client_ip(): string {
    $candidates = [
        $_SERVER['HTTP_CF_CONNECTING_IP'] ?? '',
        $_SERVER['HTTP_TRUE_CLIENT_IP'] ?? '',
        $_SERVER['HTTP_X_REAL_IP'] ?? '',
        $_SERVER['HTTP_X_FORWARDED_FOR'] ?? '',
        $_SERVER['HTTP_CLIENT_IP'] ?? '',
        $_SERVER['REMOTE_ADDR'] ?? '0.0.0.0'
    ];
    $fallbackIp = '';
    foreach ($candidates as $raw) {
        if (empty($raw)) continue;
        $parts = explode(',', $raw);
        foreach ($parts as $p) {
            $ip = normalize_ip($p);
            if (filter_var($ip, FILTER_VALIDATE_IP, FILTER_FLAG_NO_PRIV_RANGE | FILTER_FLAG_NO_RES_RANGE)) {
                return $ip;
            }
            if ($fallbackIp === '' && filter_var($ip, FILTER_VALIDATE_IP)) {
                $fallbackIp = $ip;
            }
        }
    }
    return $fallbackIp !== '' ? $fallbackIp : '0.0.0.0';
}

function parse_device_label(string $ua = ''): string {
    $ua = $ua ?: ($_SERVER['HTTP_USER_AGENT'] ?? 'Unknown');
    if (stripos($ua, 'Android') !== false) return 'Android Mobile';
    if (stripos($ua, 'iPhone') !== false || stripos($ua, 'iPad') !== false) return 'iOS Mobile';
    if (stripos($ua, 'Windows') !== false) return 'Windows PC';
    if (stripos($ua, 'Macintosh') !== false) return 'Mac PC';
    if (stripos($ua, 'Linux') !== false) return 'Linux PC';
    return 'Web Browser';
}

function format_watch_duration(int $seconds): string {
    $s = max(0, $seconds);
    $h = intdiv($s, 3600);
    $m = intdiv($s % 3600, 60);
    $sec = $s % 60;
    if ($h > 0) return sprintf('%dh %02dm %02ds', $h, $m, $sec);
    if ($m > 0) return sprintf('%02dm %02ds', $m, $sec);
    return sprintf('%02ds', $sec);
}

function is_ip_blocked(string $ip, ?string &$reason = null): bool {
    $ip = normalize_ip($ip);
    if (empty($ip) || $ip === '0.0.0.0') return false;
    $blockedIps = read_json_safe(BLOCKED_IPS_FILE, []);
    foreach ($blockedIps as $entry) {
        if (normalize_ip($entry['ip'] ?? '') === $ip) {
            $reason = $entry['reason'] ?? 'Your access has been restricted by Admin.';
            return true;
        }
    }
    return false;
}

function find_user_by_ip(array $users, string $ip): ?array {
    $ip = normalize_ip($ip);
    if (empty($ip) || $ip === '0.0.0.0') return null;
    for ($i = count($users) - 1; $i >= 0; $i--) {
        $u = $users[$i];
        if (!empty($u['ip']) && normalize_ip($u['ip']) === $ip) {
            return $u;
        }
    }
    return null;
}

function verify_admin_pass(string $input): bool {
    return hash_equals(ADMIN_PASSWORD, trim($input));
}
