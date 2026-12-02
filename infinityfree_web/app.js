const categories = {
    'all': "All Channels",
    'recent': "Recent",
    'favorites': "Favorites",
    'sports': "Sports",
    'news': "News",
    'drama': "Drama",
    'entertainment': "Entertainment",
    'movies': "Movies",
    'islamic': "Islamic",
    'music': "Music",
    'others': "Others"
};

let activeCategory = 'all';
let currentChannelId = null;
let player = null;
let hlsEngine = null;
let currentPlayingItem = null;
let selectedLevelIndex = -1; // -1 = Player's Native Auto Quality (ABR)
let availableQualityLevels = [];
let activeAdaptiveHeight = 0;
let usingBackupStream = false;
let hlsRecoveryAttempts = 0;

let allChannels = [];
let channelLists = {};
let detectedDevice = localStorage.getItem('markoking_device') || detectClientDevice();
let totalWatchSeconds = parseInt(localStorage.getItem('markoking_watch_seconds') || '0', 10);
let pendingWatchDelta = 0;
let localChannelHistory = {};
try { localChannelHistory = JSON.parse(localStorage.getItem('markoking_channel_history') || '{}'); } catch (e) {}
let recentChannelIds = [];
try { recentChannelIds = JSON.parse(localStorage.getItem('markoking_recent') || '[]'); } catch (e) {}
let customChannelOrder = [];
try { customChannelOrder = JSON.parse(localStorage.getItem('markoking_channel_order') || '[]'); } catch (e) {}
let reorderMode = false;
let sortableInstance = null;
let chatPollTimer = null;
let searchDebounceTimer = null;

let isUserBlocked = false;
let sleepSecondsLeft = 0;
let sleepInterval = null;
let favoriteIds = [];
try { favoriteIds = JSON.parse(localStorage.getItem('markoking_favorites') || '[]'); } catch (e) {}

let userNetwork = null;
try { userNetwork = localStorage.getItem('markoking_network'); } catch (e) {}

let currentUserId = localStorage.getItem('markoking_userid');
if (!currentUserId) {
    currentUserId = Math.floor(100000 + Math.random() * 900000).toString();
    localStorage.setItem('markoking_userid', currentUserId);
}

const isLocalFileMode = window.location.protocol === 'file:';

function detectClientDevice() {
    const ua = navigator.userAgent || '';
    if (/Android/i.test(ua)) return 'Android Mobile';
    if (/iPhone|iPad|iPod/i.test(ua)) return 'iOS Mobile';
    if (/Windows/i.test(ua)) return 'Windows PC';
    if (/Macintosh/i.test(ua)) return 'Mac PC';
    if (/Linux/i.test(ua)) return 'Linux PC';
    return 'Web Browser';
}

// Sync early-captured beforeinstallprompt event
let deferredPrompt = window.__deferredInstallPrompt || null;
window.addEventListener('beforeinstallprompt', (e) => {
    e.preventDefault();
    deferredPrompt = e;
    window.__deferredInstallPrompt = e;
    const card = document.getElementById('pwaInstallCard');
    if (card && !isStandalonePWA()) card.style.display = 'flex';
});
window.addEventListener('markoking:installready', () => {
    deferredPrompt = window.__deferredInstallPrompt || deferredPrompt;
    const card = document.getElementById('pwaInstallCard');
    if (card && !isStandalonePWA()) card.style.display = 'flex';
});
window.addEventListener('appinstalled', () => {
    deferredPrompt = null;
    window.__deferredInstallPrompt = null;
    const card = document.getElementById('pwaInstallCard');
    const menuRow = document.getElementById('menuInstallRow');
    if (card) card.style.display = 'none';
    if (menuRow) menuRow.style.display = 'none';
    showToast("MarkoKING TV installed to Home Screen!", "bx-check-circle");
});

function isStandalonePWA() {
    return window.matchMedia('(display-mode: standalone)').matches || window.navigator.standalone === true;
}

function escapeHtml(str) {
    return String(str || '').replace(/[&<>"']/g, function (m) {
        return ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' })[m];
    });
}

function formatDuration(sec) {
    const s = Math.max(0, sec | 0);
    const h = Math.floor(s / 3600);
    const m = Math.floor((s % 3600) / 60);
    const r = s % 60;
    if (h > 0) return `${h}h ${String(m).padStart(2, '0')}m ${String(r).padStart(2, '0')}s`;
    if (m > 0) return `${String(m).padStart(2, '0')}m ${String(r).padStart(2, '0')}s`;
    return `${String(r).padStart(2, '0')}s`;
}

// ==========================================
// SERVER-SIDE IP CHECK & ACCOUNT AUTO-LOGIN
// ==========================================
function applyLiveTicker(text) {
    const el = document.getElementById('liveTickerText');
    if (el && text && text.trim()) {
        el.textContent = text.trim();
    }
}

function updateChatUnreadBadge(latestAdminChatId) {
    const badge = document.getElementById('chatUnreadBadge');
    const dot = document.getElementById('menuUnreadDot');
    const seenId = parseInt(localStorage.getItem('markoking_last_seen_chat_id') || '0', 10);
    const hasUnread = Boolean(latestAdminChatId && latestAdminChatId > seenId);
    if (badge) badge.style.display = hasUnread ? 'inline-block' : 'none';
    if (dot) dot.style.display = hasUnread ? 'block' : 'none';
    if (latestAdminChatId) window.__latestAdminChatId = latestAdminChatId;
}

function updateConnBadge() {
    const el = document.getElementById('npConnBadge');
    if (!el) return;
    if (!navigator.onLine) {
        el.textContent = 'Offline';
        el.classList.add('offline');
        return;
    }
    el.classList.remove('offline');
    const conn = navigator.connection || navigator.mozConnection || navigator.webkitConnection;
    const eff = conn && conn.effectiveType ? conn.effectiveType.toUpperCase() : '';
    el.textContent = eff ? `Online • ${eff}` : 'Online';
}

async function checkServerAccountStatus() {
    if (isLocalFileMode) {
        updateTelemetryUI();
        updateConnBadge();
        return null;
    }
    try {
        const res = await fetch(`api.php?action=get_ip&_t=${Date.now()}`, { cache: 'no-store' });
        const data = await res.json();
        if (data && data.device) {
            detectedDevice = data.device;
            localStorage.setItem('markoking_device', detectedDevice);
        }
        if (data && data.ticker_text) applyLiveTicker(data.ticker_text);
        updateTelemetryUI();
        updateConnBadge();

        if (data && data.blocked) {
            enforceBlockOverlay(data.block_reason || 'Your access has been restricted by Admin.');
            return data;
        }

        if (data && data.has_account && data.existing_user && data.existing_user.id) {
            const ex = data.existing_user;
            currentUserId = String(ex.id);
            localStorage.setItem('markoking_userid', currentUserId);
            if (ex.name) localStorage.setItem('markoking_username', ex.name);
            if (typeof ex.watch_seconds === 'number' && ex.watch_seconds > totalWatchSeconds) {
                totalWatchSeconds = ex.watch_seconds;
                localStorage.setItem('markoking_watch_seconds', String(totalWatchSeconds));
            }
            if (ex.channel_history && typeof ex.channel_history === 'object') {
                localChannelHistory = Object.assign({}, localChannelHistory, ex.channel_history);
                localStorage.setItem('markoking_channel_history', JSON.stringify(localChannelHistory));
            }
            if (Array.isArray(ex.favorites) && ex.favorites.length > 0 && favoriteIds.length === 0) {
                favoriteIds = ex.favorites.slice();
                localStorage.setItem('markoking_favorites', JSON.stringify(favoriteIds));
            }
            if (ex.last_channel_id && !localStorage.getItem('markoking_last_channel')) {
                localStorage.setItem('markoking_last_channel', ex.last_channel_id);
            }
            if (ex.latest_admin_chat_id) {
                updateChatUnreadBadge(ex.latest_admin_chat_id);
            }
            if (ex.warning_msg && !ex.warning_acked) {
                showWarningBanner(ex.warning_msg);
            }
            const accOverlay = document.getElementById('accountOverlay');
            if (accOverlay) accOverlay.style.display = 'none';
            updateAboutInfo(ex.name || 'Member');
            updateTelemetryUI();
        }
        return data;
    } catch (e) {
        return null;
    }
}

function enforceBlockOverlay(reason) {
    isUserBlocked = true;
    ['accountOverlay', 'networkModalOverlay', 'welcomeOverlay'].forEach(id => {
        const el = document.getElementById(id);
        if (el) el.style.display = 'none';
    });
    const overlay = document.getElementById('blockedOverlay');
    const txt = document.getElementById('blockedReasonText');
    const lbl = document.getElementById('blockedAccountLabel');
    if (txt) txt.textContent = reason || 'Your account has been blocked by Admin.';
    if (lbl) lbl.textContent = `Account ID: #${currentUserId}`;
    if (overlay) overlay.style.display = 'flex';
    if (player && player.playing) player.pause();
}

function clearBlockOverlay() {
    isUserBlocked = false;
    const overlay = document.getElementById('blockedOverlay');
    if (overlay) overlay.style.display = 'none';
}

function showWarningBanner(msg) {
    const banner = document.getElementById('warningBanner');
    const txt = document.getElementById('warningBannerText');
    if (banner && txt && msg) {
        txt.textContent = msg;
        banner.style.display = 'flex';
    }
}

window.acknowledgeWarning = function () {
    const banner = document.getElementById('warningBanner');
    if (banner) banner.style.display = 'none';
    if (isLocalFileMode) return;
    const fd = new FormData();
    fd.append('action', 'ack_warning');
    fd.append('userid', currentUserId);
    fetch('api.php', { method: 'POST', body: fd }).catch(() => {});
};

function updateTelemetryUI() {
    const formatted = formatDuration(totalWatchSeconds);
    const menuPill = document.getElementById('menuWatchPill');
    if (menuPill) menuPill.textContent = formatted;
    const menuWatch = document.getElementById('menuAccWatch');
    if (menuWatch) menuWatch.textContent = `Watch Time: ${formatted} • ${detectedDevice}`;

    const el = document.getElementById('aboutTelemetry');
    if (el) {
        el.textContent = `Device: ${detectedDevice} | Total Watch Time: ${formatted}`;
    }

    const histBox = document.getElementById('aboutChannelHistory');
    const histList = document.getElementById('aboutHistoryList');
    if (histBox && histList) {
        const entries = Object.entries(localChannelHistory).sort((a, b) => b[1] - a[1]).slice(0, 6);
        if (entries.length > 0) {
            histBox.style.display = 'block';
            histList.innerHTML = entries.map(([ch, sec]) =>
                `<li><i class='bx bx-tv'></i> <span><b>${escapeHtml(ch)}</b> &mdash; ${escapeHtml(formatDuration(sec))}</span></li>`
            ).join('');
        } else {
            histBox.style.display = 'none';
        }
    }
}

// 1-second local watch timer
setInterval(() => {
    if (!isUserBlocked && player && !player.paused && currentPlayingItem) {
        totalWatchSeconds += 1;
        pendingWatchDelta += 1;
        const chName = currentPlayingItem.name;
        if (chName) {
            localChannelHistory[chName] = (localChannelHistory[chName] || 0) + 1;
        }
        const formatted = formatDuration(totalWatchSeconds);
        const menuPill = document.getElementById('menuWatchPill');
        if (menuPill) menuPill.textContent = formatted;
        const menuWatch = document.getElementById('menuAccWatch');
        if (menuWatch) menuWatch.textContent = `Watch Time: ${formatted} • ${detectedDevice}`;
        if (totalWatchSeconds % 5 === 0) {
            localStorage.setItem('markoking_watch_seconds', String(totalWatchSeconds));
            localStorage.setItem('markoking_channel_history', JSON.stringify(localChannelHistory));
            updateTelemetryUI();
        }
    }
}, 1000);

// 15-second server watch-time & channel telemetry heartbeat
async function sendHeartbeat() {
    if (isLocalFileMode || document.hidden || !localStorage.getItem('markoking_username')) return;
    const delta = pendingWatchDelta;
    pendingWatchDelta = 0;

    const fd = new FormData();
    fd.append('action', 'heartbeat');
    fd.append('userid', currentUserId);
    fd.append('channel_id', currentPlayingItem ? currentPlayingItem.id : '');
    fd.append('channel_name', currentPlayingItem ? currentPlayingItem.name : 'Idle');
    fd.append('watch_seconds', String(delta));
    fd.append('network', userNetwork || 'jazz_tv');
    fd.append('device', detectedDevice);
    fd.append('favorites', JSON.stringify(favoriteIds));

    try {
        const res = await fetch(`api.php?_t=${Date.now()}`, { method: 'POST', body: fd, cache: 'no-store' });
        const data = await res.json();
        if (data.blocked) {
            enforceBlockOverlay(data.block_reason || 'Blocked by Admin.');
        } else {
            clearBlockOverlay();
        }
        if (data.warning_msg && !data.warning_acked) {
            showWarningBanner(data.warning_msg);
        }
        if (data.ticker_text) applyLiveTicker(data.ticker_text);
        if (data.latest_admin_chat_id) updateChatUnreadBadge(data.latest_admin_chat_id);
    } catch (e) {
        pendingWatchDelta += delta;
    }
}
setInterval(sendHeartbeat, 15000);
document.addEventListener('visibilitychange', () => {
    if (!document.hidden) sendHeartbeat();
});

// ==========================================
// NOW PLAYING BAR, RELOAD, RECENT, REORDER, SLEEP, FAVORITES
// ==========================================
function updateNowPlayingBar() {
    const nameEl = document.getElementById('npChannelName');
    const logoEl = document.getElementById('npChannelLogo');
    const qualEl = document.getElementById('npQualityLabel');
    const favBtn = document.getElementById('npFavBtn');
    const mxName = document.getElementById('mxChannelName');
    const menuCh = document.getElementById('menuChannelName');

    if (currentPlayingItem) {
        if (nameEl) nameEl.textContent = currentPlayingItem.name;
        if (mxName) mxName.textContent = currentPlayingItem.name;
        if (menuCh) menuCh.textContent = `Channel: ${currentPlayingItem.name}`;
        if (logoEl) logoEl.src = currentPlayingItem.logo || 'icon-192.png';
        if (favBtn) {
            const isFav = favoriteIds.includes(currentPlayingItem.id);
            favBtn.classList.toggle('fav-active', isFav);
            favBtn.innerHTML = `<i class='bx ${isFav ? 'bxs-star' : 'bx-star'}'></i>`;
        }
    }
    if (qualEl) {
        if (selectedLevelIndex === -1) {
            qualEl.textContent = activeAdaptiveHeight > 0 ? `Auto (${activeAdaptiveHeight}p)` : 'Auto Quality';
        } else {
            const lvl = availableQualityLevels.find(l => l.index === selectedLevelIndex);
            qualEl.textContent = lvl ? `Manual (${lvl.label})` : 'Auto Quality';
        }
    }
}

window.reloadCurrentStream = function () {
    if (!currentPlayingItem) return;
    showToast("Reconnecting stream...", "bx-refresh");
    loadChannel(currentPlayingItem);
};

window.playNextChannel = function () {
    const list = channelLists[activeCategory] || channelLists['all'] || [];
    if (list.length === 0) return;
    const idx = list.findIndex(c => c.id === currentChannelId);
    loadChannel(list[(idx + 1) % list.length]);
};

window.playPrevChannel = function () {
    const list = channelLists[activeCategory] || channelLists['all'] || [];
    if (list.length === 0) return;
    const idx = list.findIndex(c => c.id === currentChannelId);
    loadChannel(list[(idx - 1 + list.length) % list.length]);
};

window.toggleCurrentFavorite = function () {
    if (!currentPlayingItem) return;
    toggleFavorite(currentPlayingItem.id);
};

window.toggleQuickPiP = function () {
    if (!player) return;
    try {
        player.pip = !player.pip;
    } catch (e) {
        showToast("Picture-in-Picture is not supported on this browser", "bx-info-circle");
    }
};

window.enterQuickFullscreen = function () {
    if (player && player.fullscreen) player.fullscreen.toggle();
};

window.startVoiceSearch = function () {
    const Rec = window.SpeechRecognition || window.webkitSpeechRecognition;
    if (!Rec) return showToast("Voice search not supported on this browser", "bx-info-circle");
    const btn = document.getElementById('voiceSearchBtn');
    const rec = new Rec();
    rec.lang = 'en-US';
    if (btn) btn.classList.add('active');
    showToast("Bol kar channel search karein...", "bx-microphone");
    rec.onresult = (ev) => {
        const spoken = ev.results && ev.results[0] && ev.results[0][0] ? ev.results[0][0].transcript : '';
        const input = document.getElementById('channelSearch');
        if (input && spoken) {
            input.value = spoken;
            searchChannels();
        }
    };
    rec.onend = () => { if (btn) btn.classList.remove('active'); };
    rec.onerror = () => { if (btn) btn.classList.remove('active'); };
    rec.start();
};

window.toggleReorderMode = function () {
    reorderMode = !reorderMode;
    const btn = document.getElementById('reorderToggleBtn');
    if (btn) btn.classList.toggle('active', reorderMode);
    if (sortableInstance) {
        sortableInstance.option('disabled', !reorderMode);
    }
    document.querySelectorAll('.channel-item').forEach(el => el.classList.toggle('reorder-ready', reorderMode));
    showToast(reorderMode ? "Drag & Drop Reorder Enabled" : "Channel Order Saved", "bx-sort");
};

function initSortableGrid() {
    const grid = document.getElementById('channelGrid');
    if (!grid || typeof Sortable === 'undefined') return;
    if (sortableInstance) sortableInstance.destroy();
    sortableInstance = Sortable.create(grid, {
        animation: 180,
        disabled: !reorderMode,
        onEnd: () => {
            const order = Array.from(grid.querySelectorAll('.channel-item')).map(el => el.dataset.id).filter(Boolean);
            customChannelOrder = order;
            localStorage.setItem('markoking_channel_order', JSON.stringify(order));
            processChannelsData();
        }
    });
}

window.openSleepModal = function (e) {
    if (e) e.preventDefault();
    closeDropdown();
    const ov = document.getElementById('sleepOverlay');
    if (ov) { ov.style.display = 'flex'; setTimeout(() => ov.classList.add('show'), 10); }
};

window.closeSleepModal = function () {
    const ov = document.getElementById('sleepOverlay');
    if (ov) { ov.classList.remove('show'); setTimeout(() => ov.style.display = 'none', 250); }
};

window.setSleepTimer = function (minutes) {
    if (sleepInterval) clearInterval(sleepInterval);
    sleepSecondsLeft = minutes * 60;
    const badge = document.getElementById('sleepBadge');
    closeSleepModal();
    if (minutes <= 0) {
        if (badge) badge.style.display = 'none';
        showToast("Sleep Timer Off", "bx-timer");
        return;
    }
    if (badge) badge.style.display = 'inline-block';
    showToast(`Sleep Timer set for ${minutes} min`, "bx-timer");
    sleepInterval = setInterval(() => {
        sleepSecondsLeft -= 1;
        if (badge) {
            const m = Math.floor(sleepSecondsLeft / 60);
            const s = sleepSecondsLeft % 60;
            badge.textContent = `${String(m).padStart(2, '0')}:${String(s).padStart(2, '0')}`;
        }
        if (sleepSecondsLeft <= 0) {
            clearInterval(sleepInterval);
            if (badge) badge.style.display = 'none';
            if (player) player.pause();
            showToast("Sleep Timer finished — playback paused", "bx-moon");
        }
    }, 1000);
};

window.toggleTheaterMode = function () {
    document.body.classList.toggle('theater-mode');
    showToast(document.body.classList.contains('theater-mode') ? "Theater Mode On" : "Theater Mode Off", "bx-desktop");
};

function toggleFavorite(channelId, e) {
    if (e) e.stopPropagation();
    const idx = favoriteIds.indexOf(channelId);
    if (idx === -1) {
        favoriteIds.push(channelId);
        showToast("Added to Favorites", "bxs-star");
    } else {
        favoriteIds.splice(idx, 1);
        showToast("Removed from Favorites", "bx-star");
    }
    localStorage.setItem('markoking_favorites', JSON.stringify(favoriteIds));
    processChannelsData();
    renderCategoryButtons();
    renderChannels(activeCategory);
    updateNowPlayingBar();
}

function recordRecentChannel(channelId) {
    recentChannelIds = [channelId, ...recentChannelIds.filter(id => id !== channelId)].slice(0, 12);
    localStorage.setItem('markoking_recent', JSON.stringify(recentChannelIds));
}

// ==========================================
// NOTIFICATIONS & POPUPS
// ==========================================
function saveLocalNotification(p, msgType, msgTitle) {
    let notifs = JSON.parse(localStorage.getItem('markoking_notifs') || '[]');
    let newNotif = {
        id: p.id || new Date().getTime(), title: msgTitle, msg: p.msg || p, type: msgType, date: new Date().toLocaleString(),
        media_url: p.media_url || '', media_type: p.media_type || 'none', link: p.link || '', isRead: false
    };
    let exists = notifs.some(n => (n.id === newNotif.id && n.id !== undefined) || (n.msg === newNotif.msg && n.title === newNotif.title));
    if (!exists) {
        notifs.unshift(newNotif);
        if (notifs.length > 30) notifs.pop();
        localStorage.setItem('markoking_notifs', JSON.stringify(notifs));
        updateBellBadge();
    }
}

function updateBellBadge() {
    let notifs = JSON.parse(localStorage.getItem('markoking_notifs') || '[]');
    let unreadCount = notifs.filter(n => !n.isRead).length;
    let badge = document.getElementById('userNotifBadge');
    if (badge) {
        if (unreadCount > 0) { badge.style.display = 'flex'; badge.innerText = unreadCount; }
        else { badge.style.display = 'none'; }
    }
}

function openNotifications(e) {
    if (e) e.preventDefault();
    closeDropdown();
    let notifs = JSON.parse(localStorage.getItem('markoking_notifs') || '[]');
    notifs.forEach(n => n.isRead = true);
    localStorage.setItem('markoking_notifs', JSON.stringify(notifs));
    updateBellBadge();

    let container = document.getElementById('notifListContainer');
    container.innerHTML = '';
    if (notifs.length === 0) {
        container.innerHTML = '<div style="text-align: center; color: #888; padding: 20px;">No notifications yet.</div>';
    } else {
        const frag = document.createDocumentFragment();
        notifs.forEach(n => {
            let icon = (n.type === 'update') ? 'bx-refresh' : ((n.type === 'global') ? 'bx-broadcast' : 'bx-message-dots');
            let color = (n.type === 'update') ? '#00F0FF' : ((n.type === 'global') ? '#FFAA00' : 'var(--primary-color)');
            let itemDiv = document.createElement('div');
            itemDiv.style.cssText = `background: rgba(0,0,0,0.3); border-left: 3px solid ${color}; padding: 10px; margin-bottom: 10px; border-radius: 8px; cursor: pointer;`;
            itemDiv.innerHTML = `<div style="color:${color}; font-weight:bold; margin-bottom:5px;"><i class='bx ${icon}'></i> ${escapeHtml(n.title)} <span style="float:right; font-size:10px; color:#888;">${escapeHtml(n.date)}</span></div><div style="font-size:13px; color:#ccc;">${escapeHtml(n.msg)}</div>`;
            itemDiv.onclick = () => {
                closeNotifications();
                if (n.type === 'update') showUpdatePopup();
                else showAdminPopup({ id: n.id, msg: n.msg, media_url: n.media_url, media_type: n.media_type, link: n.link });
            };
            frag.appendChild(itemDiv);
        });
        container.appendChild(frag);
    }
    let overlay = document.getElementById('notifPanelOverlay');
    overlay.style.display = 'flex'; setTimeout(() => overlay.classList.add('show'), 10);
}

function closeNotifications() {
    let overlay = document.getElementById('notifPanelOverlay');
    overlay.classList.remove('show'); setTimeout(() => overlay.style.display = 'none', 250);
}

let pendingVersion = null;
function checkAppVersion() {
    if (isLocalFileMode) return;
    fetch(`api.php?action=check_version&_t=${Date.now()}`, { cache: 'no-store' })
        .then(r => r.json()).then(data => {
            if (data.ticker_text) applyLiveTicker(data.ticker_text);
            let localV = localStorage.getItem('markoking_app_version') || "7.2";
            if (data.version && data.version !== localV) {
                saveLocalNotification({ msg: "Naya version " + data.version + " aa gaya hai. Update zarur karein!" }, "update", "App Update");
                showUpdatePopup(data.version);
            }
        }).catch(() => {});
}

function showUpdatePopup(newV = null) {
    pendingVersion = newV || new Date().getTime();
    let pop = document.getElementById('updatePopup'); let overlay = document.getElementById('custom-error-overlay');
    if (pop && overlay) { overlay.style.display = 'block'; pop.style.display = 'block'; setTimeout(() => pop.classList.add('active'), 10); }
}

function closeUpdatePopup() {
    let pop = document.getElementById('updatePopup'); let overlay = document.getElementById('custom-error-overlay');
    if (pop) pop.classList.remove('active');
    setTimeout(() => {
        if (pop) pop.style.display = 'none';
        if (overlay && !document.getElementById('custom-error-popup').classList.contains('active')) { overlay.style.display = 'none'; }
    }, 250);
}

function promptUpdate(e) {
    if (e) e.preventDefault();
    closeDropdown();
    showUpdatePopup();
}

function executeUpdate() {
    showToast("Refreshing app data...", "bx-loader-circle bx-spin");
    if (pendingVersion) localStorage.setItem('markoking_app_version', String(pendingVersion));
    if ('serviceWorker' in navigator) {
        navigator.serviceWorker.getRegistrations().then(regs => regs.forEach(r => r.unregister()));
    }
    if ('caches' in window) { caches.keys().then(names => names.forEach(name => caches.delete(name))); }
    setTimeout(() => {
        let v = pendingVersion || new Date().getTime();
        window.location.href = window.location.origin + window.location.pathname + "?v=" + v;
    }, 900);
}
setInterval(checkAppVersion, 60000);

if ('serviceWorker' in navigator && !isLocalFileMode) {
    navigator.serviceWorker.register('./sw.js', { scope: './' }).catch(() => {});
}

window.installPWA = async function (e) {
    if (e) e.preventDefault();
    closeDropdown();
    if (isStandalonePWA()) {
        showToast("MarkoKING TV pehle se installed hai!", "bx-check-circle");
        return;
    }
    const promptObj = deferredPrompt || window.__deferredInstallPrompt;
    if (promptObj) {
        promptObj.prompt();
        const choice = await promptObj.userChoice;
        deferredPrompt = null;
        window.__deferredInstallPrompt = null;
        if (choice && choice.outcome === 'accepted') {
            showToast("Installing MarkoKING TV...", "bx-check-circle");
        }
    } else {
        const guide = document.getElementById('installGuideOverlay');
        if (guide) {
            guide.style.display = 'flex';
            setTimeout(() => guide.classList.add('show'), 10);
        } else {
            showToast("Browser menu se 'Add to Home screen' ya 'Install app' select karein.", "bx-add-to-queue");
        }
    }
};

window.closeInstallGuide = function () {
    const guide = document.getElementById('installGuideOverlay');
    if (guide) { guide.classList.remove('show'); setTimeout(() => guide.style.display = 'none', 250); }
};

window.closeAndroidAppBanner = function () {
    const banner = document.getElementById('androidAppTopBanner');
    if (banner) banner.style.display = 'none';
};

function showToast(message, icon = "bx-info-circle") {
    const container = document.getElementById('toast-container'); if (!container) return;
    const toast = document.createElement('div'); toast.className = 'toast-msg';
    toast.innerHTML = `<i class='bx ${escapeHtml(icon)}'></i> <span>${escapeHtml(message)}</span>`;
    container.appendChild(toast); setTimeout(() => { toast.style.opacity = '0'; setTimeout(() => toast.remove(), 280); }, 3000);
}

function initTheme() {
    const savedTheme = localStorage.getItem('markoking_theme');
    if (savedTheme === 'light') document.body.classList.add('light-theme'); else document.body.classList.remove('light-theme');
    if (isStandalonePWA()) {
        const card = document.getElementById('pwaInstallCard');
        const menuRow = document.getElementById('menuInstallRow');
        if (card) card.style.display = 'none';
        if (menuRow) menuRow.style.display = 'none';
    }
}

function toggleTheme(e) {
    if (e) e.preventDefault();
    document.body.classList.toggle('light-theme');
    const isLight = document.body.classList.contains('light-theme');
    try { localStorage.setItem('markoking_theme', isLight ? 'light' : 'dark'); } catch (ex) {}
    closeDropdown();
}

function showErrorPopup(title, message, iconClass) {
    const overlay = document.getElementById('custom-error-overlay'); const popup = document.getElementById('custom-error-popup');
    if (!overlay || !popup) return;
    document.getElementById('error-title').textContent = title;
    document.getElementById('error-message').textContent = message;
    document.getElementById('error-icon').className = `bx ${iconClass}`;
    overlay.style.display = 'block'; popup.style.display = 'block'; setTimeout(() => popup.classList.add('active'), 10);
    document.getElementById('error-retry-btn').onclick = () => {
        if (navigator.onLine) {
            hideErrorPopup();
            if (currentPlayingItem) loadChannel(currentPlayingItem);
            else forcePlay();
        } else {
            showToast("Internet is still disconnected!", "bx-x-circle");
        }
    };
}

function hideErrorPopup() {
    const popup = document.getElementById('custom-error-popup'); const overlay = document.getElementById('custom-error-overlay');
    if (popup) popup.classList.remove('active'); setTimeout(() => { if (overlay) overlay.style.display = 'none'; if (popup) popup.style.display = 'none'; }, 250);
}

function toggleDropdown() {
    const dd = document.getElementById("headerDropdown");
    if (dd) dd.classList.toggle("show");
}

function closeDropdown() {
    const dd = document.getElementById("headerDropdown");
    if (dd) dd.classList.remove("show");
}

document.addEventListener('click', function (event) {
    if (!event.target.closest('.dropdown')) closeDropdown();
}, { passive: true });

function checkWelcomePopup() {
    if (!sessionStorage.getItem('markoking_welcome_shown')) {
        setTimeout(() => { const overlay = document.getElementById('welcomeOverlay'); if (overlay) { overlay.style.display = 'flex'; void overlay.offsetWidth; overlay.classList.add('show'); } }, 220);
    }
}
function closeWelcomePopup() {
    const overlay = document.getElementById('welcomeOverlay'); if (overlay) { overlay.classList.remove('show'); setTimeout(() => { overlay.style.display = 'none'; }, 280); }
    sessionStorage.setItem('markoking_welcome_shown', 'true');
}

function showAboutPopup(e) {
    if (e) e.preventDefault();
    closeDropdown();
    updateTelemetryUI();
    const overlay = document.getElementById('aboutOverlay'); if (overlay) { overlay.style.display = 'flex'; void overlay.offsetWidth; overlay.classList.add('show'); }
}
function closeAboutPopup() {
    const overlay = document.getElementById('aboutOverlay'); if (overlay) { overlay.classList.remove('show'); setTimeout(() => { overlay.style.display = 'none'; }, 280); }
}

function fallbackCopyLink(text) {
    try {
        const ta = document.createElement('textarea');
        ta.value = text;
        ta.setAttribute('readonly', '');
        ta.style.cssText = 'position:fixed;top:-9999px;left:-9999px;opacity:0;';
        document.body.appendChild(ta);
        ta.select();
        ta.setSelectionRange(0, text.length);
        const copied = document.execCommand('copy');
        document.body.removeChild(ta);
        if (copied) {
            showToast("Website Link Copied!", "bx-check-circle");
            return;
        }
    } catch (err) {}
    showToast("Link: " + text, "bx-share-alt");
}

function copyShareLink(shareUrl) {
    if (navigator.clipboard && typeof navigator.clipboard.writeText === 'function') {
        navigator.clipboard.writeText(shareUrl)
            .then(() => showToast("Website Link Copied!", "bx-check-circle"))
            .catch(() => fallbackCopyLink(shareUrl));
    } else {
        fallbackCopyLink(shareUrl);
    }
}

function shareApp(e) {
    if (e) e.preventDefault();
    closeDropdown();
    const shareTitle = 'MarkoKING Live TV';
    const shareText = 'Watch Free Live Sports, News & TV Channels on MarkoKING TV!';
    const shareUrl = isLocalFileMode ? 'https://markoking.free.nf' : window.location.href;

    if (window.AndroidBridge && typeof window.AndroidBridge.share === 'function') {
        try {
            window.AndroidBridge.share(shareTitle, shareText, shareUrl);
            return;
        } catch (err) {}
    }
    if (navigator.share) {
        navigator.share({ title: shareTitle, text: shareText, url: shareUrl }).catch((err) => {
            if (!err || err.name !== 'AbortError') copyShareLink(shareUrl);
        });
    } else {
        copyShareLink(shareUrl);
    }
}

function checkAdminPopups() {
    if (isLocalFileMode) return;
    let userId = localStorage.getItem('markoking_userid');
    if (!userId) return;
    fetch('api.php?action=check_popups&userid=' + encodeURIComponent(userId))
        .then(r => r.json()).then(data => {
            if (data.popups && data.popups.length > 0) {
                data.popups.forEach(p => {
                    let msgType = (p.target === 'all') ? 'global' : 'admin';
                    let msgTitle = (p.target === 'all') ? 'Global Broadcast' : 'Support Reply';
                    saveLocalNotification(p, msgType, msgTitle);
                    showAdminPopup(p);
                });
            }
        }).catch(() => {});
}
setInterval(checkAdminPopups, 12000);

function showAdminPopup(p) {
    if (p.media_type && p.media_type !== 'none' && p.media_url) {
        if (p.media_type === 'image') {
            let img = new Image(); img.src = p.media_url; img.style.width = '100%'; img.style.borderRadius = '10px';
            img.onload = () => displayPopupContent(p, img); img.onerror = () => displayPopupContent(p, null);
        } else if (p.media_type === 'video') {
            let vid = document.createElement('video');
            vid.src = p.media_url; vid.style.width = '100%'; vid.style.maxHeight = '200px'; vid.style.objectFit = 'contain'; vid.style.borderRadius = '10px'; vid.controls = true; vid.playsInline = true;
            vid.oncanplay = () => { displayPopupContent(p, vid); vid.play().catch(() => { vid.muted = true; vid.play(); }); };
            vid.onerror = () => displayPopupContent(p, null);
            vid.load();
        }
    } else {
        displayPopupContent(p, null);
    }
}

function displayPopupContent(p, mediaEl) {
    let pop = document.getElementById('adminMsgPopup');
    document.getElementById('adminMsgText').innerText = p.msg || "";
    document.getElementById('quickReplyInput').value = '';
    document.getElementById('currentPopupId').value = p.id || '';
    let mediaBox = document.getElementById('adminPopupMedia');
    if (mediaBox) { mediaBox.innerHTML = ''; if (mediaEl) { mediaBox.style.display = 'block'; mediaBox.appendChild(mediaEl); } else mediaBox.style.display = 'none'; }
    let linkBox = document.getElementById('adminPopupLink');
    if (linkBox) {
        linkBox.innerHTML = '';
        if (p.link && p.link.trim() !== '') {
            let href = p.link.startsWith('http') ? p.link : 'https://' + p.link;
            let a = document.createElement('a');
            a.href = href; a.target = '_blank'; a.className = 'wel-btn btn-dl';
            a.style.cssText = 'width:100%; margin-bottom:15px; text-decoration:none;';
            a.innerHTML = "<i class='bx bx-link-external'></i> Open Link";
            linkBox.appendChild(a);
        }
    }
    pop.style.display = 'block'; setTimeout(() => pop.classList.add('active'), 10);
    let userId = localStorage.getItem('markoking_userid');
    if (p.id && !isLocalFileMode) fetch('api.php?action=mark_read&userid=' + encodeURIComponent(userId) + '&id=' + encodeURIComponent(p.id)).catch(() => {});
}

function closeAdminPopup() {
    let pop = document.getElementById('adminMsgPopup'); pop.classList.remove('active');
    let mediaBox = document.getElementById('adminPopupMedia'); if (mediaBox) mediaBox.innerHTML = '';
    setTimeout(() => pop.style.display = 'none', 250);
}

function sendQuickReply() {
    let replyText = document.getElementById('quickReplyInput').value;
    if (!replyText) { showToast("Pehle reply likhein!", "bx-x-circle"); return; }
    sendChat("Reply from Pop-up: " + replyText, () => closeAdminPopup());
}

function showChatPopup(e, prefill = "") {
    if (e) e.preventDefault();
    closeDropdown();
    const overlay = document.getElementById('chatOverlay');
    if (overlay) {
        overlay.style.display = 'flex';
        void overlay.offsetWidth;
        overlay.classList.add('show');
        if (prefill) document.getElementById('chatMsgInput').value = prefill;
        fetchChatHistory();
        if (chatPollTimer) clearInterval(chatPollTimer);
        if (!isLocalFileMode) chatPollTimer = setInterval(fetchChatHistory, 4000);
    }
}

function closeChatPopup() {
    if (chatPollTimer) { clearInterval(chatPollTimer); chatPollTimer = null; }
    const overlay = document.getElementById('chatOverlay');
    if (overlay) { overlay.classList.remove('show'); setTimeout(() => { overlay.style.display = 'none'; }, 280); }
}

function sendChat(customMsg = null, callback = null) {
    let user = localStorage.getItem('markoking_username') || "Guest";
    let userId = localStorage.getItem('markoking_userid') || "000000";
    let wa = document.getElementById('chatWaInput') ? document.getElementById('chatWaInput').value : "";
    let msg = customMsg !== null ? customMsg : document.getElementById('chatMsgInput').value;
    if (!msg) return showToast("Message likhein!", "bx-x-circle");
    if (isLocalFileMode) return showToast("Online web hosting par chat send hogi.", "bx-info-circle");

    let fd = new FormData(); fd.append('action', 'send_chat'); fd.append('username', user); fd.append('userid', userId); fd.append('wa', wa); fd.append('msg', msg);
    fetch('api.php', { method: 'POST', body: fd }).then(r => r.json()).then(() => {
        showToast("Message Sent!", "bx-check-circle");
        if (document.getElementById('chatMsgInput')) document.getElementById('chatMsgInput').value = '';
        if (!customMsg) fetchChatHistory();
        if (callback) callback();
    }).catch(() => {});
}

function fetchChatHistory() {
    if (isLocalFileMode) return;
    let userId = localStorage.getItem('markoking_userid') || "000000";
    fetch(`api.php?action=get_chat&userid=${encodeURIComponent(userId)}&_t=${Date.now()}`, { cache: 'no-store' })
        .then(r => r.json()).then(data => {
            let box = document.getElementById('chatHistory');
            if (!box) return;
            box.innerHTML = '';
            if (data.chats && data.chats.length > 0) {
                let maxAdminId = 0;
                const frag = document.createDocumentFragment();
                data.chats.forEach(c => {
                    let isAd = c.from_admin;
                    if (isAd && c.id && c.id > maxAdminId) maxAdminId = c.id;
                    let div = document.createElement('div');
                    div.style.cssText = `color:${isAd ? 'var(--primary-color)' : '#fff'}; margin-bottom:8px; text-align:${isAd ? 'left' : 'right'}; background:rgba(0,0,0,0.35); padding:7px 11px; border-radius:10px;`;
                    div.innerHTML = `<b>${isAd ? 'Support:' : 'You:'}</b> ${escapeHtml(c.msg)}<div style="font-size:10px; color:#64748B; margin-top:2px;">${escapeHtml(c.date || '')}</div>`;
                    frag.appendChild(div);
                });
                box.appendChild(frag);
                if (maxAdminId > 0) {
                    localStorage.setItem('markoking_last_seen_chat_id', String(maxAdminId));
                    updateChatUnreadBadge(0);
                }
                box.scrollTop = box.scrollHeight;
            } else { box.innerHTML = '<div style="text-align: center; color: #888;">No messages yet.</div>'; }
        }).catch(() => {});
}

window.debouncedSearchChannels = function () {
    clearTimeout(searchDebounceTimer);
    searchDebounceTimer = setTimeout(searchChannels, 110);
};

function searchChannels() {
    let input = (document.getElementById('channelSearch').value || '').trim().toLowerCase();
    let grid = document.getElementById('channelGrid'); if (!grid) return;
    let channelsToRender = channelLists[activeCategory] || channelLists['all'] || [];
    const matched = input
        ? channelsToRender.filter(ch => ch.name.toLowerCase().includes(input))
        : channelsToRender;

    grid.innerHTML = '';
    if (matched.length > 0) {
        const frag = document.createDocumentFragment();
        matched.forEach(ch => frag.appendChild(buildChannelCard(ch)));
        grid.appendChild(frag);
    } else {
        grid.innerHTML = `<div style="grid-column: 1 / -1; text-align: center; padding: 30px; color: var(--text-light);">
            <p style="font-size: 15px; margin-bottom: 12px;">Channel nahi mila?</p>
            <button class="wel-btn btn-install" onclick="showChatPopup(event, 'Please add channel: ${escapeHtml(input)}')" style="margin: 0 auto;"><i class='bx bx-message-square-add'></i> Request Channel in Chat</button>
        </div>`;
    }
}

window.addEventListener('offline', () => { updateConnBadge(); showErrorPopup("No Internet", "Aapka Internet connection band ho gaya hai.", "bx-wifi-off"); });
window.addEventListener('online', () => {
    updateConnBadge();
    hideErrorPopup();
    showToast("Internet Back Online", "bx-wifi");
    if (currentPlayingItem) loadChannel(currentPlayingItem);
});

function hidePreloaderOnly() {
    const preloader = document.getElementById('preloader');
    if (preloader) {
        preloader.style.opacity = '0';
        setTimeout(() => { preloader.style.visibility = 'hidden'; }, 200);
    }
}

function forceHidePreloader() {
    const preloader = document.getElementById('preloader');
    if (preloader) {
        preloader.style.opacity = '0';
        setTimeout(() => {
            preloader.style.visibility = 'hidden';
            checkUserAccount();
        }, 200);
    }
}

async function checkUserAccount() {
    const status = await checkServerAccountStatus();
    if (status && status.blocked) return;

    const savedName = localStorage.getItem('markoking_username');
    if (!savedName && !(status && status.has_account)) {
        setTimeout(() => {
            const accOverlay = document.getElementById('accountOverlay');
            if (accOverlay) { accOverlay.style.display = 'flex'; void accOverlay.offsetWidth; accOverlay.classList.add('show'); }
        }, 150);
    } else {
        updateAboutInfo(savedName || 'Member');
        checkWelcomePopup();
        sendHeartbeat();
        if (!currentPlayingItem && channelLists[activeCategory] && channelLists[activeCategory].length > 0 && !isUserBlocked) {
            const lastId = localStorage.getItem('markoking_last_channel');
            const list = channelLists[activeCategory];
            const resumeCh = lastId ? (channelLists['all'] || []).find(c => c.id === lastId) : null;
            loadChannel(resumeCh || list[0]);
        }
    }
    fetchUserCount();
}

async function saveUserAccount() {
    const input = document.getElementById('userNameInput');
    const waInput = document.getElementById('userWaInput');
    const name = input.value.trim();
    const wa = waInput ? waInput.value.trim() : '';

    const btn = document.getElementById('createAccBtn');
    if (btn) btn.disabled = true;

    const ipStatus = await checkServerAccountStatus();
    if (ipStatus && ipStatus.blocked) {
        if (btn) btn.disabled = false;
        enforceBlockOverlay(ipStatus.block_reason || 'Your access is blocked.');
        return;
    }

    if (ipStatus && ipStatus.has_account && ipStatus.existing_user) {
        const restoredName = ipStatus.existing_user.name || name || 'Member';
        if (btn) btn.disabled = false;
        const accOverlay = document.getElementById('accountOverlay');
        if (accOverlay) { accOverlay.classList.remove('show'); setTimeout(() => { accOverlay.style.display = 'none'; checkWelcomePopup(); }, 260); }
        showToast(`Welcome back, ${restoredName}!`, "bx-check-circle");
        updateAboutInfo(restoredName);
        updateTelemetryUI();
        if (!currentPlayingItem && channelLists[activeCategory] && channelLists[activeCategory].length > 0 && !isUserBlocked) {
            loadChannel(channelLists[activeCategory][0]);
        }
        return;
    }

    if (name.length < 3) {
        if (btn) btn.disabled = false;
        showToast("Naam kam az kam 3 huroof ka ho!", "bx-x-circle");
        return;
    }

    currentUserId = Math.floor(100000 + Math.random() * 900000).toString();
    localStorage.setItem('markoking_userid', currentUserId);
    localStorage.setItem('markoking_username', name);

    let finalName = name;
    if (!isLocalFileMode) {
        let fd = new FormData();
        fd.append('action', 'register_user');
        fd.append('username', name);
        fd.append('userid', currentUserId);
        fd.append('wa', wa);
        fd.append('device', detectedDevice);
        fd.append('network', userNetwork || 'jazz_tv');

        try {
            const res = await fetch('api.php', { method: 'POST', body: fd });
            const data = await res.json();
            if (data && data.userid) {
                currentUserId = String(data.userid);
                localStorage.setItem('markoking_userid', currentUserId);
            }
            if (data && data.username) {
                finalName = data.username;
                localStorage.setItem('markoking_username', finalName);
            }
            if (data && data.total_users) updateUserCountUI(data.total_users);
            if (data && data.blocked) {
                enforceBlockOverlay(data.block_reason || 'Account blocked by Admin.');
            }
        } catch (e) {}
    }

    if (btn) btn.disabled = false;
    const accOverlay = document.getElementById('accountOverlay');
    if (accOverlay) { accOverlay.classList.remove('show'); setTimeout(() => { accOverlay.style.display = 'none'; checkWelcomePopup(); }, 260); }
    showToast(`Welcome, ${finalName}!`, "bx-check-circle");
    updateAboutInfo(finalName);
    updateTelemetryUI();
    if (!currentPlayingItem && channelLists[activeCategory] && channelLists[activeCategory].length > 0 && !isUserBlocked) {
        loadChannel(channelLists[activeCategory][0]);
    }
}

function fetchUserCount() {
    if (isLocalFileMode) return;
    fetch('api.php').then(r => r.json()).then(data => { if (data && data.total_users) updateUserCountUI(data.total_users); }).catch(() => {});
}
function updateUserCountUI(count) { document.querySelectorAll('.user-count-display').forEach(el => el.innerHTML = `<i class='bx bx-group'></i> Total Family Members: ${escapeHtml(count)}`); }
function updateAboutInfo(name) {
    const aboutNameEl = document.getElementById('aboutUsername');
    if (aboutNameEl) aboutNameEl.innerHTML = `<i class='bx bx-user'></i> Username: <b>${escapeHtml(name)}</b> <span style="font-size:12px;color:#94A3B8;">(ID: #${escapeHtml(currentUserId)})</span>`;
    const welNameEl = document.getElementById('welcomeUserDisplay');
    if (welNameEl) welNameEl.textContent = `Hi, ${name} (ID: #${currentUserId})`;
    const menuNameEl = document.getElementById('menuAccName');
    if (menuNameEl) menuNameEl.textContent = name || 'Member';
    const menuMetaEl = document.getElementById('menuAccMeta');
    if (menuMetaEl) {
        const netLabel = userNetwork === 'jazz_tv' ? 'Jazz TV' : (userNetwork === 'zong_tv' ? 'Zong TV' : 'Network');
        menuMetaEl.textContent = `ID: #${currentUserId || '----'} • ${netLabel}`;
    }
}

async function checkNetworkSelection() {
    const loaderText = document.getElementById('loaderText'); const loaderBar = document.getElementById('loaderBar');
    if (loaderText && loaderBar) { loaderBar.style.width = '100%'; loaderText.innerText = 'SYSTEM READY: 100%'; }
    if (!userNetwork) {
        hidePreloaderOnly();
        const status = await checkServerAccountStatus();
        if (status && status.blocked) return;
        const overlay = document.getElementById('networkModalOverlay');
        if (overlay) overlay.style.display = 'flex';
    } else {
        setTimeout(() => { updateNetworkUI(); initMarkoKingApp(); }, 120);
    }
}

function selectNetwork(network) {
    userNetwork = network; try { localStorage.setItem('markoking_network', network); } catch (e) {}
    const overlay = document.getElementById('networkModalOverlay'); if (overlay) overlay.style.display = 'none';
    updateNetworkUI(); activeCategory = 'all'; currentChannelId = null; initMarkoKingApp();
    showToast(`Switched to ${network === 'jazz_tv' ? 'Jazz' : 'Zong'} TV!`, 'bx-check-circle');
}

function updateNetworkUI() {
    const btnText = document.getElementById('currentNetworkText'); if (!btnText) return;
    if (userNetwork === 'jazz_tv') {
        btnText.innerHTML = "Jazz TV";
        document.documentElement.style.setProperty('--primary-color', '#FF2E7E');
        document.documentElement.style.setProperty('--primary-glow', 'rgba(255, 46, 126, 0.28)');
        document.documentElement.style.setProperty('--plyr-color-main', '#FF2E7E');
    } else {
        btnText.innerHTML = "Zong TV";
        document.documentElement.style.setProperty('--primary-color', '#9AE632');
        document.documentElement.style.setProperty('--primary-glow', 'rgba(154, 230, 50, 0.28)');
        document.documentElement.style.setProperty('--plyr-color-main', '#9AE632');
    }
    const menuMetaEl = document.getElementById('menuAccMeta');
    if (menuMetaEl) {
        const netLabel = userNetwork === 'jazz_tv' ? 'Jazz TV' : 'Zong TV';
        menuMetaEl.textContent = `ID: #${currentUserId || '----'} • ${netLabel}`;
    }
}

const networkBtn = document.getElementById('networkSwitcherBtn'); if (networkBtn) networkBtn.onclick = () => selectNetwork(userNetwork === 'jazz_tv' ? 'zong_tv' : 'jazz_tv');

// ==========================================
// TOUCH GESTURES + PC KEYBOARD SHORTCUTS
// ==========================================
let touchStartX = 0, touchStartY = 0, touchMode = null, startValue = 0, currentBrightness = 100, gestureTimeout;
let currentCropState = 0;

function initGestures() {
    const videoContainer = document.getElementById('videoPlayerContainer'); const indicator = document.getElementById('gestureIndicator');
    const icon = document.getElementById('gestureIcon'); const text = document.getElementById('gestureText');
    if (!videoContainer || !indicator) return;

    videoContainer.addEventListener('touchstart', function (e) {
        if (!player || !player.fullscreen.active) return;
        if (e.target.closest('.plyr__controls') || e.target.closest('.mx-top-bar') || e.target.closest('.smart-controls-overlay') || e.target.closest('.fs-channel-list-overlay')) return;
        const touch = e.touches[0]; touchStartX = touch.clientX; touchStartY = touch.clientY;
        const rect = videoContainer.getBoundingClientRect();
        if (touchStartX < (rect.left + rect.width / 2)) { touchMode = 'brightness'; startValue = currentBrightness; }
        else { touchMode = 'volume'; startValue = player.volume; }
    }, { passive: false });

    videoContainer.addEventListener('touchmove', function (e) {
        if (!touchMode || !player || !player.fullscreen.active) return;
        e.preventDefault(); const deltaY = touchStartY - e.touches[0].clientY;
        if (touchMode === 'volume') {
            let newVol = Math.max(0, Math.min(1, startValue + (deltaY * 0.5 / 100))); player.volume = newVol;
            indicator.style.display = 'flex'; icon.className = `bx ${newVol === 0 ? 'bx-volume-mute' : 'bx-volume-full'}`; text.textContent = Math.round(newVol * 100) + '%';
        } else if (touchMode === 'brightness') {
            let newBright = Math.max(10, Math.min(100, startValue + (deltaY * 0.5))); currentBrightness = newBright;
            const overlay = document.getElementById('brightnessOverlay'); if (overlay) overlay.style.opacity = 1 - (newBright / 100);
            indicator.style.display = 'flex'; icon.className = 'bx bx-sun'; text.textContent = Math.round(newBright) + '%';
        }
    }, { passive: false });

    videoContainer.addEventListener('touchend', function () { touchMode = null; clearTimeout(gestureTimeout); gestureTimeout = setTimeout(() => { indicator.style.display = 'none'; }, 800); }, { passive: true });
}

document.addEventListener('keydown', function (e) {
    if (e.key === 'Escape') closeDropdown();
    if (e.target.tagName === 'INPUT' || e.target.tagName === 'TEXTAREA') return;
    if (!player) return;
    if (e.code === 'Space') { e.preventDefault(); player.togglePlay(); }
    else if (e.key === 'f' || e.key === 'F') { e.preventDefault(); player.fullscreen.toggle(); }
    else if (e.key === 'm' || e.key === 'M') { e.preventDefault(); player.muted = !player.muted; }
    else if (e.key === 't' || e.key === 'T') { e.preventDefault(); toggleTheaterMode(); }
    else if (e.key === 'r' || e.key === 'R') { e.preventDefault(); reloadCurrentStream(); }
    else if (e.key === 'ArrowDown' || e.key === 'ArrowRight') { playNextChannel(); }
    else if (e.key === 'ArrowUp' || e.key === 'ArrowLeft') { playPrevChannel(); }
});

function showFsChannelName(name) {
    const nameOverlay = document.getElementById('fsChannelNameOverlay');
    if (nameOverlay && player && player.fullscreen.active) { nameOverlay.textContent = name; nameOverlay.classList.add('show'); setTimeout(() => nameOverlay.classList.remove('show'), 3500); }
}

function toggleFsChannelList() {
    const listOverlay = document.getElementById('fsChannelListOverlay');
    if (listOverlay) { listOverlay.classList.toggle('active'); if (listOverlay.classList.contains('active')) renderFsChannelList(); }
}

function renderFsChannelList() {
    const container = document.getElementById('fsChannelListItems'); if (!container) return; container.innerHTML = '';
    let channelsToRender = channelLists[activeCategory] || channelLists['all'] || [];
    const frag = document.createDocumentFragment();
    channelsToRender.forEach(ch => {
        const item = document.createElement('div'); item.className = `fs-channel-item ${ch.id === currentChannelId ? 'active' : ''}`;
        item.textContent = ch.name; item.onclick = () => { loadChannel(ch); if (window.innerWidth < 768) toggleFsChannelList(); }; frag.appendChild(item);
    });
    container.appendChild(frag);
}

function setupSmartControls() {
    const overlay = document.getElementById('smartControlsOverlay'); if (overlay) overlay.style.display = 'flex';
    const qBtn = document.getElementById('qualityToggleBtn');
    if (qBtn) qBtn.onclick = function () { const qContainer = document.getElementById('qualityControls'); if (qContainer) { this.classList.toggle('active'); qContainer.style.display = qContainer.style.display === 'none' ? 'flex' : 'none'; } };
    const cropBtn = document.getElementById('cropBtn'); const cropModes = ['contain', 'fill', 'cover']; const cropLabels = ['Fit Screen', 'Stretch', 'Crop Zoom']; const cropIcons = ['bx-collapse', 'bx-move-horizontal', 'bx-crop'];
    if (cropBtn) cropBtn.onclick = function () {
        currentCropState = (currentCropState + 1) % 3; const videoEl = document.getElementById('mainPlayer');
        if (videoEl) { videoEl.style.setProperty('object-fit', cropModes[currentCropState], 'important'); this.innerHTML = `<i class='bx ${cropIcons[currentCropState]}'></i>`; showToast(cropLabels[currentCropState], cropIcons[currentCropState]); }
    };
    const pipBtn = document.getElementById('pipBtn'); if (pipBtn) pipBtn.onclick = () => { if (player) player.pip = !player.pip; };
}

function exitFullscreen() { if (player && player.fullscreen.active) player.fullscreen.exit(); }

// ==========================================
// CHANNEL DATA SYNC & SMOOTH ADAPTIVE PLAYER
// ==========================================
function isOnboardingBlocking() {
    const netOv = document.getElementById('networkModalOverlay');
    const accOv = document.getElementById('accountOverlay');
    const netOpen = netOv && getComputedStyle(netOv).display !== 'none';
    const accOpen = accOv && getComputedStyle(accOv).display !== 'none';
    return netOpen || accOpen || !localStorage.getItem('markoking_username');
}

function resolvePrimaryUrl(ch) {
    if (!ch) return '';
    const m = (ch.main_link || '').trim();
    const f = (ch.fast_link || '').trim();
    const b = (ch.base_link || '').trim();
    return m || f || b;
}

function resolveBackupUrl(ch) {
    if (!ch) return '';
    const primary = resolvePrimaryUrl(ch);
    const candidates = [(ch.base_link || '').trim(), (ch.fast_link || '').trim(), (ch.main_link || '').trim()];
    return candidates.find(u => u && u !== primary) || '';
}

window.skipSyncTriggered = false;
window.skipSync = function () {
    window.skipSyncTriggered = true;
    const ov = document.getElementById('syncDataOverlay');
    if (ov) ov.style.display = 'none';
    processChannelsData(); renderCategoryButtons(); renderChannels(activeCategory); updateBellBadge();
    showToast("Loaded cached channels", "bx-check-circle");
};

async function fetchChannelsSource() {
    if (!isLocalFileMode) {
        try {
            const controller = new AbortController();
            const timeoutId = setTimeout(() => controller.abort(), 5000);
            const response = await fetch('api.php?action=get_channels', { signal: controller.signal });
            clearTimeout(timeoutId);
            if (response.ok) {
                const data = await response.json();
                if (Array.isArray(data) && data.length > 0) return data;
            }
        } catch (e) {}
    }
    // Fallback to static channels.json (used offline or in local Android assets)
    const fallbackRes = await fetch('./channels.json');
    return await fallbackRes.json();
}

async function startDataSync(showBlockingOverlay = false) {
    window.skipSyncTriggered = false;
    const syncOv = document.getElementById('syncDataOverlay');
    const syncBar = document.getElementById('syncProgressBar');
    let syncInterval = null;
    if (showBlockingOverlay && syncOv) {
        syncOv.style.display = 'flex';
        let progress = 20;
        if (syncBar) syncBar.style.width = progress + '%';
        syncInterval = setInterval(() => {
            progress = Math.min(90, progress + 15);
            if (syncBar) syncBar.style.width = progress + '%';
        }, 200);
    }

    try {
        const freshData = await fetchChannelsSource();
        if (syncInterval) clearInterval(syncInterval);
        if (syncBar) syncBar.style.width = '100%';
        if (syncOv) syncOv.style.display = 'none';

        if (!window.skipSyncTriggered && Array.isArray(freshData) && freshData.length > 0) {
            allChannels = freshData;
            localStorage.setItem('markoking_offline_channels', JSON.stringify(freshData));
            processChannelsData();
            renderCategoryButtons();
            renderChannels(activeCategory);
            updateBellBadge();
        }
    } catch (e) {
        if (syncInterval) clearInterval(syncInterval);
        if (syncOv) syncOv.style.display = 'none';
    }
}

function processChannelsData() {
    channelLists = {};
    let filteredChannels = allChannels.filter(c => c.network === userNetwork && !c.hidden);

    if (customChannelOrder.length > 0) {
        const orderMap = new Map(customChannelOrder.map((id, i) => [id, i]));
        filteredChannels.sort((a, b) => {
            const ia = orderMap.has(a.id) ? orderMap.get(a.id) : 999999;
            const ib = orderMap.has(b.id) ? orderMap.get(b.id) : 999999;
            return ia - ib;
        });
    }

    channelLists['all'] = [];
    channelLists['recent'] = [];
    channelLists['favorites'] = [];
    const byId = new Map();

    filteredChannels.forEach(channel => {
        channel.primary_url = resolvePrimaryUrl(channel);
        channel.backup_url = resolveBackupUrl(channel);
        byId.set(channel.id, channel);
        const cat = (channel.main_category || 'others').toLowerCase();
        channelLists[cat] = channelLists[cat] || [];
        channelLists[cat].push(channel);
        channelLists['all'].push(channel);
        if (favoriteIds.includes(channel.id)) channelLists['favorites'].push(channel);
    });

    recentChannelIds.forEach(id => {
        if (byId.has(id)) channelLists['recent'].push(byId.get(id));
    });
}

function forcePlay() {
    if (isUserBlocked || !player) return;
    const p = player.play();
    if (p !== undefined) {
        p.catch((err) => {
            if (err && err.name === 'NotAllowedError' && !player.muted) {
                player.muted = true;
                const retry = player.play();
                if (retry !== undefined) {
                    retry.then(() => showToast("Muted for autoplay — tap volume to unmute", "bx-volume-mute"))
                         .catch(() => showToast("Video chalane ke liye Play button dabayein", "bx-play-circle"));
                }
            } else {
                showToast("Video chalane ke liye Play button dabayein", "bx-play-circle");
            }
        });
    }
}

function mountSmartPlayerUI() {
    const playerEl = document.querySelector('.plyr');
    const fullscreenUI = document.getElementById('fullscreenUI');
    if (playerEl && fullscreenUI && fullscreenUI.children.length > 0) {
        while (fullscreenUI.children.length > 0) {
            playerEl.appendChild(fullscreenUI.children[0]);
        }
    }
    setupSmartControls();
}

function initPlayer() {
    if (player || typeof Plyr === 'undefined') return;
    player = new Plyr('#mainPlayer', { controls: ['play-large', 'play', 'progress', 'current-time', 'mute', 'volume', 'fullscreen'], autoplay: true, ratio: '16:9' });
    player.on('ready', function () {
        mountSmartPlayerUI();
    });
    mountSmartPlayerUI();
    setTimeout(mountSmartPlayerUI, 80);

    player.on('enterfullscreen', function () {
        mountSmartPlayerUI();
        if (screen.orientation && screen.orientation.lock) screen.orientation.lock("landscape").catch(() => {});
        const cropBtn = document.getElementById('cropBtn'); if (cropBtn) cropBtn.style.display = 'flex';
        if (currentPlayingItem) showFsChannelName(currentPlayingItem.name);
    });
    player.on('exitfullscreen', function () {
        if (screen.orientation && screen.orientation.unlock) screen.orientation.unlock();
        const listOverlay = document.getElementById('fsChannelListOverlay'); if (listOverlay) listOverlay.classList.remove('active');
    });

    const overlay = document.getElementById('premiumLoaderOverlay');
    const videoEl = document.getElementById('mainPlayer');
    player.on('waiting', () => { if (overlay) overlay.classList.add('show'); });
    player.on('playing', () => {
        if (overlay) overlay.classList.remove('show');
        hideErrorPopup();
    });
    player.on('ended', () => setTimeout(() => forcePlay(), 900));
    if (videoEl) {
        videoEl.addEventListener('error', () => {
            if (!hlsEngine && currentPlayingItem) {
                tryBackupOrShowError("Stream load nahi ho saka. Dubara try karein.");
            }
        });
    }
    initGestures();
}

function tryBackupOrShowError(message) {
    const overlay = document.getElementById('premiumLoaderOverlay');
    if (currentPlayingItem && !usingBackupStream) {
        const backup = resolveBackupUrl(currentPlayingItem);
        if (backup) {
            usingBackupStream = true;
            showToast("Switching to backup stream...", "bx-refresh");
            loadStreamUrl(backup);
            return;
        }
    }
    if (overlay) overlay.classList.remove('show');
    showErrorPopup("Stream Error", message, "bx-error-circle");
}

function renderPlayerQualityMenu() {
    const container = document.getElementById('qualityControls');
    if (!container) return;
    const autoBadge = activeAdaptiveHeight > 0 ? `${activeAdaptiveHeight}p` : 'ABR';

    let html = `<div class="quality-header">Player Auto Quality</div>`;
    html += `<button class="quality-btn ${selectedLevelIndex === -1 ? 'active' : ''}" data-level="-1">
        <span><i class='bx bx-slider-alt'></i> Auto</span>
        <small style="opacity:0.85;">${escapeHtml(autoBadge)}</small>
    </button>`;

    availableQualityLevels.forEach(lvl => {
        const isActive = selectedLevelIndex === lvl.index;
        html += `<button class="quality-btn ${isActive ? 'active' : ''}" data-level="${lvl.index}">
            <span>${escapeHtml(lvl.label)}</span>
            <small style="opacity:0.7;">${lvl.kbps ? lvl.kbps + ' kbps' : ''}</small>
        </button>`;
    });

    container.innerHTML = html;
    container.querySelectorAll('.quality-btn').forEach(btn => {
        btn.onclick = () => {
            const idx = parseInt(btn.dataset.level, 10);
            applyHlsQualityLevel(isNaN(idx) ? -1 : idx);
        };
    });
    updateNowPlayingBar();
}

function applyHlsQualityLevel(levelIndex) {
    selectedLevelIndex = levelIndex;
    const qControls = document.getElementById('qualityControls');
    const qBtn = document.getElementById('qualityToggleBtn');
    if (qControls) qControls.style.display = 'none';
    if (qBtn) qBtn.classList.remove('active');

    if (hlsEngine) {
        hlsEngine.autoLevelCapping = -1;
        hlsEngine.currentLevel = levelIndex;
        if (levelIndex === -1) {
            showToast("Player Auto Quality Enabled", "bx-slider-alt");
        } else {
            const picked = availableQualityLevels.find(l => l.index === levelIndex);
            showToast(`Quality: ${picked ? picked.label : 'Custom'}`, "bx-check-circle");
        }
    }
    renderPlayerQualityMenu();
}

function loadStreamUrl(streamUrl) {
    if (!streamUrl || !player || isUserBlocked) return;
    const videoEl = document.getElementById('mainPlayer');
    if (!videoEl) return;

    const loader = document.getElementById('premiumLoaderOverlay');
    if (loader) loader.classList.add('show');

    selectedLevelIndex = -1;
    availableQualityLevels = [];
    activeAdaptiveHeight = 0;
    hlsRecoveryAttempts = 0;

    if (hlsEngine) {
        hlsEngine.destroy();
        hlsEngine = null;
    }

    const isHlsStream = /\.m3u8(\?|$)/i.test(streamUrl) || streamUrl.toLowerCase().includes('m3u8');
    if (isHlsStream && typeof Hls !== 'undefined' && Hls.isSupported()) {
        hlsEngine = new Hls({
            enableWorker: true,
            lowLatencyMode: true,
            startLevel: -1,
            autoLevelCapping: -1,
            capLevelToPlayerSize: true,
            backBufferLength: 30,
            maxBufferLength: 18,
            maxMaxBufferLength: 35,
            maxBufferSize: 25 * 1000 * 1000,
            abrEwmaDefaultEstimate: 1000000,
            fragLoadingMaxRetry: 4,
            manifestLoadingMaxRetry: 3,
            levelLoadingMaxRetry: 3,
            manifestLoadingTimeOut: 12000,
            fragLoadingTimeOut: 15000
        });

        hlsEngine.loadSource(streamUrl);
        hlsEngine.attachMedia(videoEl);

        hlsEngine.on(Hls.Events.MANIFEST_PARSED, (_, data) => {
            const seenHeights = new Set();
            const parsed = [];
            (data.levels || hlsEngine.levels || []).forEach((lvl, idx) => {
                const h = lvl.height || 0;
                if (h > 0 && !seenHeights.has(h)) {
                    seenHeights.add(h);
                    parsed.push({
                        index: idx,
                        height: h,
                        label: `${h}p`,
                        kbps: lvl.bitrate ? Math.round(lvl.bitrate / 1000) : 0
                    });
                }
            });
            parsed.sort((a, b) => b.height - a.height);
            availableQualityLevels = parsed;
            if (hlsEngine.currentLevel >= 0 && hlsEngine.levels[hlsEngine.currentLevel]) {
                activeAdaptiveHeight = hlsEngine.levels[hlsEngine.currentLevel].height || 0;
            }
            renderPlayerQualityMenu();
            forcePlay();
        });

        hlsEngine.on(Hls.Events.LEVEL_SWITCHED, (_, data) => {
            const lvl = hlsEngine && hlsEngine.levels ? hlsEngine.levels[data.level] : null;
            if (lvl && lvl.height) {
                activeAdaptiveHeight = lvl.height;
                renderPlayerQualityMenu();
            }
        });

        hlsEngine.on(Hls.Events.ERROR, (_, data) => {
            if (!data.fatal) return;
            if (data.type === Hls.ErrorTypes.NETWORK_ERROR && hlsRecoveryAttempts < 2) {
                hlsRecoveryAttempts += 1;
                setTimeout(() => { if (hlsEngine) hlsEngine.startLoad(); }, 1200);
            } else if (data.type === Hls.ErrorTypes.MEDIA_ERROR && hlsRecoveryAttempts < 2) {
                hlsRecoveryAttempts += 1;
                hlsEngine.recoverMediaError();
            } else {
                tryBackupOrShowError("Channel stream offline hai ya network slow hai.");
            }
        });
    } else {
        videoEl.removeAttribute('src');
        videoEl.src = streamUrl;
        videoEl.load();
        renderPlayerQualityMenu();
        forcePlay();
    }
}

function loadChannel(channel) {
    if (!player || !channel || isUserBlocked) return;
    currentPlayingItem = channel;
    currentChannelId = channel.id;
    usingBackupStream = false;
    localStorage.setItem('markoking_last_channel', channel.id);
    recordRecentChannel(channel.id);

    document.querySelectorAll('.channel-item').forEach(el => el.classList.toggle('active', el.dataset.id === channel.id));
    updateNowPlayingBar();
    if (player.fullscreen && player.fullscreen.active) {
        showFsChannelName(channel.name);
        renderFsChannelList();
    }

    const streamUrl = resolvePrimaryUrl(channel);
    if (streamUrl) {
        loadStreamUrl(streamUrl);
    } else {
        showErrorPopup("No Stream Link", "Is channel ka stream URL maujood nahi hai.", "bx-error-circle");
    }
    sendHeartbeat();
}

function buildChannelCard(ch) {
    const item = document.createElement('div');
    item.className = `channel-item ${ch.id === currentChannelId ? 'active' : ''} ${reorderMode ? 'reorder-ready' : ''}`;
    item.dataset.id = ch.id;

    const eq = document.createElement('div');
    eq.className = 'eq-bars';
    eq.innerHTML = '<span></span><span></span><span></span>';

    const favBtn = document.createElement('button');
    const isFav = favoriteIds.includes(ch.id);
    favBtn.className = `fav-star-btn ${isFav ? 'fav-active' : ''}`;
    favBtn.innerHTML = `<i class='bx ${isFav ? 'bxs-star' : 'bx-star'}'></i>`;
    favBtn.onclick = (e) => toggleFavorite(ch.id, e);

    const logoWrap = document.createElement('div');
    logoWrap.className = 'channel-logo-wrap';

    const img = document.createElement('img');
    img.className = 'channel-logo';
    img.src = ch.logo;
    img.alt = ch.name;
    img.loading = 'lazy';
    img.decoding = 'async';
    img.onerror = function () { this.onerror = null; this.src = 'icon-192.png'; };
    logoWrap.appendChild(img);

    const nameDiv = document.createElement('div');
    nameDiv.className = 'channel-name';
    nameDiv.textContent = ch.name;

    item.appendChild(eq);
    item.appendChild(favBtn);
    item.appendChild(logoWrap);
    item.appendChild(nameDiv);
    item.onclick = () => { if (!reorderMode) loadChannel(ch); };
    return item;
}

function renderChannels(category) {
    activeCategory = category;
    const catTitle = document.getElementById('categoryTitleText');
    const channelsToRender = channelLists[category] || [];
    if (catTitle) catTitle.textContent = `${categories[category] || "Channels"} (${channelsToRender.length})`;
    const grid = document.getElementById('channelGrid'); if (!grid) return;
    document.querySelectorAll('.category-button').forEach(btn => btn.classList.toggle('active', btn.dataset.category === category));

    const frag = document.createDocumentFragment();
    channelsToRender.forEach(ch => frag.appendChild(buildChannelCard(ch)));
    grid.innerHTML = '';
    grid.appendChild(frag);

    initSortableGrid();
    if (channelsToRender.length > 0 && !currentChannelId && !isOnboardingBlocking()) {
        const lastId = localStorage.getItem('markoking_last_channel');
        const resumeCh = lastId ? (channelLists['all'] || []).find(c => c.id === lastId) : null;
        loadChannel(resumeCh || channelsToRender[0]);
    }
}

function renderCategoryButtons() {
    const nav = document.getElementById('categoryNav'); if (!nav) return;
    const frag = document.createDocumentFragment();
    Object.keys(categories).forEach(key => {
        if (channelLists[key] && channelLists[key].length > 0) {
            const btn = document.createElement('button');
            btn.className = `category-button ${key === activeCategory ? 'active' : ''}`;
            btn.textContent = `${categories[key]} (${channelLists[key].length})`;
            btn.dataset.category = key;
            btn.onclick = () => renderChannels(key);
            frag.appendChild(btn);
        }
    });
    nav.innerHTML = '';
    nav.appendChild(frag);
}

async function initMarkoKingApp() {
    forceHidePreloader();
    try { initTheme(); } catch (e) {}
    try { if (!player) initPlayer(); } catch (e) {}
    try {
        const vBtn = document.getElementById('voiceSearchBtn');
        if (vBtn && (window.SpeechRecognition || window.webkitSpeechRecognition)) {
            vBtn.style.display = 'flex';
        }
        updateConnBadge();
    } catch (e) {}

    let cachedData = localStorage.getItem('markoking_offline_channels');
    if (cachedData) { try { allChannels = JSON.parse(cachedData); } catch (e) { allChannels = getHardcodedChannels(); } }
    else { allChannels = getHardcodedChannels(); }

    processChannelsData();
    renderCategoryButtons();
    renderChannels(activeCategory);
    updateBellBadge();
    updateTelemetryUI();

    if (navigator.onLine || isLocalFileMode) startDataSync(false);

    checkAppVersion();
    checkAdminPopups();
}

function startApp() { checkNetworkSelection(); }
if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', startApp); else startApp();

function getHardcodedChannels() {
    return [
        { id: "ch_ptv_sports", name: "PTV Sports", network: "jazz_tv", main_category: "sports", logo: "https://canvas.tamashaweb.com/jazzlive/uploads/channels/logo/1750321954030.webp?id=31", base_link: "", fast_link: "https://cdn22lhr.tamashaweb.com:8087/jazzauth/PTVSports-abr/playlist.m3u8" },
        { id: "ch_ary_news", name: "ARY News", network: "jazz_tv", main_category: "news", logo: "https://canvas.tamashaweb.com/jazzlive/uploads/channels/1684242189-logo.webp?id=58", base_link: "", fast_link: "https://cdn12isb.tamashaweb.com:8087/YlUHeDQb7a/ARYnews-abr/playlist.m3u8" },
        { id: "z_madni", name: "Madni Channel", network: "zong_tv", main_category: "islamic", logo: "https://images.mjunoon.tv:8181/logo/Madni-TV-mjunoon.webp", base_link: "", fast_link: "https://cdn5.mjunoon.tv:8087/web/Madni-121/live/121H/chunks.m3u8" },
        { id: "z_samaa", name: "Samaa TV", network: "zong_tv", main_category: "news", logo: "https://images.mjunoon.tv:8181/logo/samaa-tv-mjunoon.webp", base_link: "", fast_link: "https://cdn5.mjunoon.tv:8087/web/SAMAA-173/live/173H/chunks.m3u8" }
    ];
}
