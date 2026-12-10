(function () {
  "use strict";

  const V2RAY_API_URL = "https://api.hlainghtetaung.com/vpn-key/api.php";
  const MEC_JS_URL = "https://raw.githubusercontent.com/hlainghtetaungdev/mec/refs/heads/main/ssh.js";
  const CACHE_KEY_V2RAY = "hyperkhit_v2ray_servers_v1";
  const CACHE_KEY_MEC = "hyperkhit_mec_servers_v1";
  const CACHE_KEY_SELECTED_ID = "hyperkhit_selected_server_id_v1";

  const COUNTRY_MATCHERS = [
    { keys: ["singapore", "sg", "🇸🇬"], flag: "🇸🇬", country: "Singapore" },
    { keys: ["thailand", "bangkok", "th", "🇹🇭"], flag: "🇹🇭", country: "Thailand" },
    { keys: ["japan", "tokyo", "osaka", "jp", "🇯🇵"], flag: "🇯🇵", country: "Japan" },
    { keys: ["united states", "usa", "los angeles", "new york", "us", "🇺🇸"], flag: "🇺🇸", country: "United States" },
    { keys: ["germany", "frankfurt", "de", "🇩🇪"], flag: "🇩🇪", country: "Germany" },
    { keys: ["united kingdom", "uk", "london", "gb", "🇬🇧"], flag: "🇬🇧", country: "United Kingdom" },
    { keys: ["hong kong", "hk", "🇭🇰"], flag: "🇭🇰", country: "Hong Kong" },
    { keys: ["korea", "seoul", "kr", "🇰🇷"], flag: "🇰🇷", country: "South Korea" },
    { keys: ["taiwan", "taipei", "tw", "🇹🇼"], flag: "🇹🇼", country: "Taiwan" },
    { keys: ["netherlands", "amsterdam", "nl", "🇳🇱"], flag: "🇳🇱", country: "Netherlands" },
    { keys: ["france", "paris", "fr", "🇫🇷"], flag: "🇫🇷", country: "France" },
    { keys: ["india", "mumbai", "in", "🇮🇳"], flag: "🇮🇳", country: "India" },
    { keys: ["indonesia", "jakarta", "id", "🇮🇩"], flag: "🇮🇩", country: "Indonesia" },
    { keys: ["malaysia", "kuala lumpur", "my", "🇲🇾"], flag: "🇲🇾", country: "Malaysia" },
    { keys: ["vietnam", "vn", "🇻🇳"], flag: "🇻🇳", country: "Vietnam" },
    { keys: ["myanmar", "yangon", "mm", "🇲🇲"], flag: "🇲🇲", country: "Myanmar" },
    { keys: ["australia", "sydney", "au", "🇦🇺"], flag: "🇦🇺", country: "Australia" },
    { keys: ["canada", "toronto", "ca", "🇨🇦"], flag: "🇨🇦", country: "Canada" }
  ];

  const state = {
    v2rayServers: [],
    mecServers: [],
    allServers: [],
    selectedServerId: null,
    activeCategory: "ALL",
    searchQuery: "",
    vpnStatus: "DISCONNECTED",
    statusMessage: "Tap the power button to start encrypted tunnel",
    isRefreshing: false,
    localTimerHandle: null,
    connectedAtEpochMs: null
  };

  // DOM References
  const el = {
    networkModePill: document.getElementById("networkModePill"),
    refreshServersBtn: document.getElementById("refreshServersBtn"),
    refreshIcon: document.getElementById("refreshIcon"),
    openTelegramBtn: document.getElementById("openTelegramBtn"),
    openWebsiteBtn: document.getElementById("openWebsiteBtn"),
    statusBadge: document.getElementById("statusBadge"),
    statusBadgeText: document.getElementById("statusBadgeText"),
    powerStage: document.querySelector(".power-stage"),
    connectBtn: document.getElementById("connectBtn"),
    connectBtnLabel: document.getElementById("connectBtnLabel"),
    timerDisplay: document.getElementById("timerDisplay"),
    statusMessage: document.getElementById("statusMessage"),
    downloadSpeedText: document.getElementById("downloadSpeedText"),
    uploadSpeedText: document.getElementById("uploadSpeedText"),
    serverCountSummary: document.getElementById("serverCountSummary"),
    openSelectorBtn: document.getElementById("openSelectorBtn"),
    selectedServerAvatar: document.getElementById("selectedServerAvatar"),
    selectedServerName: document.getElementById("selectedServerName"),
    selectedServerBadge: document.getElementById("selectedServerBadge"),
    selectedServerSub: document.getElementById("selectedServerSub"),
    countAllQuick: document.getElementById("countAllQuick"),
    countV2RayQuick: document.getElementById("countV2RayQuick"),
    countMecQuick: document.getElementById("countMecQuick"),
    serverSheetBackdrop: document.getElementById("serverSheetBackdrop"),
    closeSelectorBtn: document.getElementById("closeSelectorBtn"),
    sheetSubtitle: document.getElementById("sheetSubtitle"),
    serverSearchInput: document.getElementById("serverSearchInput"),
    serverListContainer: document.getElementById("serverListContainer")
  };

  function hasBridge() {
    return typeof window.AndroidBridge === "object" && window.AndroidBridge !== null;
  }

  function openExternal(url) {
    if (hasBridge() && typeof window.AndroidBridge.openExternalUrl === "function") {
      window.AndroidBridge.openExternalUrl(url);
    } else {
      window.open(url, "_blank", "noopener,noreferrer");
    }
  }

  function safeDecodeBase64(input) {
    try {
      const compact = String(input || "").replace(/[\r\n\s]/g, "").replace(/-/g, "+").replace(/_/g, "/");
      const pad = (4 - (compact.length % 4)) % 4;
      const padded = compact + "=".repeat(pad);
      const bin = atob(padded);
      const bytes = new Uint8Array(bin.length);
      for (let i = 0; i < bin.length; i++) {
        bytes[i] = bin.charCodeAt(i);
      }
      if (typeof TextDecoder !== "undefined") {
        return new TextDecoder("utf-8").decode(bytes);
      }
      return decodeURIComponent(escape(bin));
    } catch (_) {
      return null;
    }
  }

  function resolveLocation(name, address) {
    const combined = ((name || "") + " " + (address || "")).toLowerCase();
    for (let i = 0; i < COUNTRY_MATCHERS.length; i++) {
      const item = COUNTRY_MATCHERS[i];
      for (let k = 0; k < item.keys.length; k++) {
        const token = item.keys[k];
        if (token.length <= 2) {
          const boundaryRegex = new RegExp("(^|[^a-z])" + token + "([^a-z]|$)", "i");
          if (boundaryRegex.test(combined)) {
            return { flag: item.flag, country: item.country };
          }
        } else if (combined.indexOf(token) !== -1) {
          return { flag: item.flag, country: item.country };
        }
      }
    }
    return { flag: "🌐", country: "Global" };
  }

  function parseV2RayLine(line, idx) {
    const trimmed = String(line || "").trim();
    if (!trimmed || trimmed.startsWith("#") || trimmed.startsWith("//")) return null;

    const lower = trimmed.toLowerCase();
    if (lower.startsWith("vless://")) {
      return parseUriKey(trimmed, "VLESS", "v2ray_" + idx);
    }
    if (lower.startsWith("trojan://")) {
      return parseUriKey(trimmed, "TROJAN", "v2ray_" + idx);
    }
    if (lower.startsWith("vmess://")) {
      const b64 = trimmed.slice(8).trim();
      const decoded = safeDecodeBase64(b64);
      let name = "VMess Node " + (idx + 1);
      let address = "";
      if (decoded) {
        try {
          const obj = JSON.parse(decoded);
          if (obj.ps && String(obj.ps).trim()) name = String(obj.ps).trim();
          else if (obj.add) name = obj.add + ":" + (obj.port || 443);
          address = obj.add || "";
        } catch (_) {}
      }
      const loc = resolveLocation(name, address);
      return {
        id: "vmess_" + hashString(trimmed),
        name: name,
        protocol: "VMESS",
        category: "V2RAY",
        flag: loc.flag,
        country: loc.country,
        bridgePayload: {
          id: "vmess_" + hashString(trimmed),
          name: name,
          protocol: "vmess",
          rawLink: trimmed
        }
      };
    }
    if (lower.startsWith("ss://")) {
      return parseUriKey(trimmed, "SS", "ss_" + idx);
    }
    return null;
  }

  function parseUriKey(uriStr, protoBadge, fallbackPrefix) {
    const hashIdx = uriStr.indexOf("#");
    let remark = "";
    if (hashIdx !== -1) {
      try {
        remark = decodeURIComponent(uriStr.slice(hashIdx + 1)).trim();
      } catch (_) {
        remark = uriStr.slice(hashIdx + 1).trim();
      }
    }
    let hostPart = "";
    try {
      const atIdx = uriStr.indexOf("@");
      const schemeIdx = uriStr.indexOf("://");
      const afterCreds = atIdx !== -1 ? uriStr.slice(atIdx + 1) : uriStr.slice(schemeIdx + 3);
      hostPart = afterCreds.split(/[?#/]/)[0];
    } catch (_) {}

    const name = remark || hostPart || protoBadge + " Server";
    const loc = resolveLocation(name, hostPart);
    const id = fallbackPrefix + "_" + hashString(uriStr);
    return {
      id: id,
      name: name,
      protocol: protoBadge,
      category: "V2RAY",
      flag: loc.flag,
      country: loc.country,
      bridgePayload: {
        id: id,
        name: name,
        protocol: protoBadge.toLowerCase(),
        rawLink: uriStr
      }
    };
  }

  function parseV2RaySubscription(rawBody) {
    const cleaned = String(rawBody || "").trim().replace(/^\uFEFF/, "");
    if (!cleaned) return [];

    let text = cleaned;
    const hasScheme = /(vless|vmess|trojan|ss):\/\//i.test(cleaned);
    if (!hasScheme) {
      const decoded = safeDecodeBase64(cleaned);
      if (decoded && /(vless|vmess|trojan|ss):\/\//i.test(decoded)) {
        text = decoded;
      }
    }

    const lines = text.split(/\r?\n/);
    const seen = new Set();
    const list = [];
    for (let i = 0; i < lines.length; i++) {
      const item = parseV2RayLine(lines[i], i);
      if (item && !seen.has(item.bridgePayload.rawLink)) {
        seen.add(item.bridgePayload.rawLink);
        list.push(item);
      }
    }
    return list;
  }

  function extractJsonSliceFromJs(rawText) {
    const noBlockComments = String(rawText || "").replace(/\/\*[\s\S]*?\*\//g, "");
    const noLineComments = noBlockComments
      .split(/\r?\n/)
      .map(function (line) {
        return line.trimStart().startsWith("//") ? "" : line;
      })
      .join("\n")
      .trim();

    const arrStart = noLineComments.indexOf("[");
    const objStart = noLineComments.indexOf("{");
    let startIdx = -1;
    if (arrStart >= 0 && objStart >= 0) startIdx = Math.min(arrStart, objStart);
    else startIdx = arrStart >= 0 ? arrStart : objStart;

    if (startIdx < 0) return noLineComments;
    const endChar = noLineComments[startIdx] === "[" ? "]" : "}";
    const endIdx = noLineComments.lastIndexOf(endChar);
    return endIdx > startIdx ? noLineComments.slice(startIdx, endIdx + 1) : noLineComments.slice(startIdx);
  }

  function collectMecObjects(node, out) {
    if (!node || typeof node !== "object") return;
    if (Array.isArray(node)) {
      for (let i = 0; i < node.length; i++) collectMecObjects(node[i], out);
      return;
    }
    if (node.host || node.address || node.ip) {
      out.push(node);
      return;
    }
    const keys = Object.keys(node);
    for (let i = 0; i < keys.length; i++) {
      collectMecObjects(node[keys[i]], out);
    }
  }

  function parseMecJsResponse(rawBody) {
    const slice = extractJsonSliceFromJs(rawBody);
    if (!slice) return [];

    let root = null;
    try {
      root = JSON.parse(slice);
    } catch (_) {
      try {
        root = JSON.parse("[" + slice + "]");
      } catch (__) {
        root = null;
      }
    }

    const rawObjects = [];
    if (root) {
      collectMecObjects(root, rawObjects);
    }

    const seen = new Set();
    const list = [];
    for (let i = 0; i < rawObjects.length; i++) {
      const obj = rawObjects[i];
      const host = String(obj.host || obj.address || obj.ip || "").trim();
      const port = Number(obj.port || 80);
      const username = String(obj.username || obj.user || "").trim();
      const password = String(obj.password || obj.pass || "");
      const payload = String(obj.payload || "");
      const proto = String(obj.protocol || "ssh").trim().toLowerCase();
      if (!host || !username || !payload || (proto && proto !== "ssh" && proto !== "ssh-payload")) {
        continue;
      }
      const dedupeKey = username + "@" + host + ":" + port + "#" + payload;
      if (seen.has(dedupeKey)) continue;
      seen.add(dedupeKey);

      const serverNumber = list.length + 1;
      const serverName = "Server " + serverNumber;
      const id = "mec_" + hashString(dedupeKey);
      list.push({
        id: id,
        name: serverName,
        serverNumber: String(serverNumber),
        protocol: "MEC SSH",
        category: "MEC",
        flag: "",
        country: "",
        bridgePayload: {
          id: id,
          name: serverName,
          host: host,
          port: port,
          username: username,
          password: password,
          protocol: "ssh",
          payload: payload
        }
      });
    }
    return list;
  }

  function hashString(str) {
    let h = 2166136261;
    for (let i = 0; i < str.length; i++) {
      h ^= str.charCodeAt(i);
      h += (h << 1) + (h << 4) + (h << 7) + (h << 8) + (h << 24);
    }
    return (h >>> 0).toString(16);
  }

  function loadCachedServers() {
    try {
      const v2 = JSON.parse(localStorage.getItem(CACHE_KEY_V2RAY) || "[]");
      const mec = JSON.parse(localStorage.getItem(CACHE_KEY_MEC) || "[]");
      if (Array.isArray(v2)) state.v2rayServers = v2;
      if (Array.isArray(mec)) state.mecServers = mec;
      state.selectedServerId = localStorage.getItem(CACHE_KEY_SELECTED_ID) || null;
      rebuildMergedServers();
    } catch (_) {}
  }

  function saveCachedServers() {
    try {
      localStorage.setItem(CACHE_KEY_V2RAY, JSON.stringify(state.v2rayServers));
      localStorage.setItem(CACHE_KEY_MEC, JSON.stringify(state.mecServers));
      if (state.selectedServerId) {
        localStorage.setItem(CACHE_KEY_SELECTED_ID, state.selectedServerId);
      }
    } catch (_) {}
  }

  function rebuildMergedServers() {
    state.allServers = state.v2rayServers.concat(state.mecServers);
    if (
      state.allServers.length > 0 &&
      !state.allServers.some(function (s) { return s.id === state.selectedServerId; })
    ) {
      state.selectedServerId = state.allServers[0].id;
    }
    renderAll();
  }

  async function fetchTextNoCache(url) {
    const sep = url.indexOf("?") === -1 ? "?" : "&";
    const bustUrl = url + sep + "_t=" + Date.now();
    const res = await fetch(bustUrl, { cache: "no-store" });
    if (!res.ok) throw new Error("HTTP " + res.status);
    return await res.text();
  }

  async function refreshAllServers() {
    if (state.isRefreshing) return;
    state.isRefreshing = true;
    el.refreshIcon.classList.add("spin");
    updateModePill();

    const results = await Promise.allSettled([
      fetchTextNoCache(V2RAY_API_URL).then(parseV2RaySubscription),
      fetchTextNoCache(MEC_JS_URL).then(parseMecJsResponse)
    ]);

    let fetchedCount = 0;
    if (results[0].status === "fulfilled" && results[0].value.length > 0) {
      state.v2rayServers = results[0].value;
      fetchedCount += results[0].value.length;
    }
    if (results[1].status === "fulfilled" && results[1].value.length > 0) {
      state.mecServers = results[1].value;
      fetchedCount += results[1].value.length;
    }

    saveCachedServers();
    rebuildMergedServers();

    const anyRejected = results[0].status === "rejected" || results[1].status === "rejected";
    if (anyRejected && hasBridge() && typeof window.AndroidBridge.requestNativeSync === "function") {
      window.AndroidBridge.requestNativeSync();
      return;
    }

    state.isRefreshing = false;
    el.refreshIcon.classList.remove("spin");
    updateModePill();

    if (fetchedCount === 0 && state.allServers.length > 0) {
      el.sheetSubtitle.textContent = "Showing offline cached servers";
    } else if (fetchedCount > 0) {
      el.sheetSubtitle.textContent = "Synced " + state.allServers.length + " live servers";
    }
  }

  window.onNativeServersSync = function (v2rayRaw, mecRaw) {
    let added = 0;
    if (v2rayRaw) {
      const parsedV2 = parseV2RaySubscription(v2rayRaw);
      if (parsedV2.length > 0) {
        state.v2rayServers = parsedV2;
        added += parsedV2.length;
      }
    }
    if (mecRaw) {
      const parsedMec = parseMecJsResponse(mecRaw);
      if (parsedMec.length > 0) {
        state.mecServers = parsedMec;
        added += parsedMec.length;
      }
    }
    saveCachedServers();
    rebuildMergedServers();
    state.isRefreshing = false;
    el.refreshIcon.classList.remove("spin");
    updateModePill();
    el.sheetSubtitle.textContent =
      added > 0
        ? "Synced " + state.allServers.length + " live servers"
        : state.allServers.length > 0
          ? "Showing offline cached servers"
          : "Unable to reach server endpoints";
  };

  function getSelectedServer() {
    return (
      state.allServers.find(function (s) { return s.id === state.selectedServerId; }) ||
      state.allServers[0] ||
      null
    );
  }

  function updateModePill() {
    const isFile = window.location.protocol === "file:";
    const isOffline = typeof navigator !== "undefined" && navigator.onLine === false;
    if (isFile || isOffline) {
      el.networkModePill.textContent = "OFFLINE";
      el.networkModePill.classList.add("offline");
    } else {
      el.networkModePill.textContent = "LIVE";
      el.networkModePill.classList.remove("offline");
    }
  }

  function formatDuration(totalSec) {
    const sec = Math.max(0, Math.floor(totalSec || 0));
    const h = Math.floor(sec / 3600);
    const m = Math.floor((sec % 3600) / 60);
    const s = sec % 60;
    const pad = function (n) { return n < 10 ? "0" + n : String(n); };
    return h > 0 ? pad(h) + ":" + pad(m) + ":" + pad(s) : pad(m) + ":" + pad(s);
  }

  function formatSpeed(bps) {
    const val = Math.max(0, Number(bps || 0));
    if (val < 1024) return Math.round(val) + " B/s";
    if (val < 1024 * 1024) return (val / 1024).toFixed(1) + " KB/s";
    return (val / (1024 * 1024)).toFixed(2) + " MB/s";
  }

  function getProtoBadgeClass(proto) {
    switch (proto) {
      case "VLESS": return "proto-vless";
      case "VMESS": return "proto-vmess";
      case "TROJAN": return "proto-trojan";
      case "MEC SSH": return "proto-mec";
      default: return "proto-ss";
    }
  }

  function renderSelectedServerCard() {
    const selected = getSelectedServer();
    if (!selected) {
      el.selectedServerAvatar.textContent = "🌐";
      el.selectedServerName.textContent = state.isRefreshing ? "Loading servers…" : "No servers available";
      el.selectedServerBadge.textContent = "--";
      el.selectedServerBadge.className = "proto-badge proto-ss";
      el.selectedServerSub.textContent = "Tap refresh to fetch servers";
      return;
    }

    if (selected.category === "MEC") {
      el.selectedServerAvatar.textContent = selected.serverNumber || "M";
      el.selectedServerSub.textContent = "MEC SSH • HTTP Payload Tunnel";
    } else {
      el.selectedServerAvatar.textContent = selected.flag || "🌐";
      el.selectedServerSub.textContent = selected.country || "V2Ray Tunnel";
    }

    el.selectedServerName.textContent = selected.name;
    el.selectedServerBadge.textContent = selected.protocol;
    el.selectedServerBadge.className = "proto-badge " + getProtoBadgeClass(selected.protocol);
  }

  function renderVpnStatus() {
    const s = state.vpnStatus;
    el.statusBadge.className = "status-badge";
    el.powerStage.classList.remove("active", "connected");

    if (s === "CONNECTED") {
      el.statusBadge.classList.add("status-connected");
      el.statusBadgeText.textContent = "CONNECTED";
      el.connectBtn.className = "power-btn state-connected";
      el.connectBtnLabel.textContent = "DISCONNECT";
      el.powerStage.classList.add("active", "connected");
    } else if (s === "CONNECTING") {
      el.statusBadge.classList.add("status-connecting");
      el.statusBadgeText.textContent = "CONNECTING";
      el.connectBtn.className = "power-btn state-connecting";
      el.connectBtnLabel.textContent = "CANCEL";
      el.powerStage.classList.add("active");
    } else if (s === "ERROR") {
      el.statusBadge.classList.add("status-error");
      el.statusBadgeText.textContent = "ERROR";
      el.connectBtn.className = "power-btn state-error";
      el.connectBtnLabel.textContent = "RETRY";
    } else {
      el.statusBadge.classList.add("status-disconnected");
      el.statusBadgeText.textContent = "DISCONNECTED";
      el.connectBtn.className = "power-btn state-disconnected";
      el.connectBtnLabel.textContent = "CONNECT";
      el.timerDisplay.textContent = "00:00";
      el.downloadSpeedText.textContent = "0 B/s";
      el.uploadSpeedText.textContent = "0 B/s";
    }

    el.statusMessage.textContent = state.statusMessage;
  }

  function renderServerCounts() {
    el.serverCountSummary.textContent = state.allServers.length + " servers";
    el.countAllQuick.textContent = String(state.allServers.length);
    el.countV2RayQuick.textContent = String(state.v2rayServers.length);
    el.countMecQuick.textContent = String(state.mecServers.length);
  }

  function renderServerList() {
    const query = state.searchQuery.trim().toLowerCase();
    const filtered = state.allServers.filter(function (srv) {
      const catMatch = state.activeCategory === "ALL" || srv.category === state.activeCategory;
      if (!catMatch) return false;
      if (!query) return true;
      return (
        srv.name.toLowerCase().indexOf(query) !== -1 ||
        srv.protocol.toLowerCase().indexOf(query) !== -1 ||
        (srv.country && srv.country.toLowerCase().indexOf(query) !== -1)
      );
    });

    while (el.serverListContainer.firstChild) {
      el.serverListContainer.removeChild(el.serverListContainer.firstChild);
    }

    if (filtered.length === 0) {
      const empty = document.createElement("div");
      empty.className = "empty-state";
      empty.textContent = state.isRefreshing
        ? "Fetching servers…"
        : "No servers match your filter. Tap refresh to sync.";
      el.serverListContainer.appendChild(empty);
      return;
    }

    const selected = getSelectedServer();
    const frag = document.createDocumentFragment();

    for (let i = 0; i < filtered.length; i++) {
      const srv = filtered[i];
      const isSelected = selected && selected.id === srv.id;

      const row = document.createElement("button");
      row.type = "button";
      row.className = "server-row" + (isSelected ? " selected" : "");

      const avatar = document.createElement("div");
      avatar.className = "server-avatar";
      avatar.textContent = srv.category === "MEC" ? (srv.serverNumber || String(i + 1)) : (srv.flag || "🌐");

      const meta = document.createElement("div");
      meta.className = "server-row-meta";

      const title = document.createElement("span");
      title.className = "server-row-name";
      title.textContent = srv.name;
      meta.appendChild(title);

      if (srv.category !== "MEC" && srv.country) {
        const sub = document.createElement("span");
        sub.className = "server-row-sub";
        sub.textContent = srv.country;
        meta.appendChild(sub);
      }

      const right = document.createElement("div");
      right.className = "server-row-right";

      const badge = document.createElement("span");
      badge.className = "proto-badge " + getProtoBadgeClass(srv.protocol);
      badge.textContent = srv.protocol;
      right.appendChild(badge);

      if (isSelected) {
        const check = document.createElement("span");
        check.className = "selected-check";
        check.textContent = "✓";
        right.appendChild(check);
      }

      row.appendChild(avatar);
      row.appendChild(meta);
      row.appendChild(right);

      row.addEventListener("click", function () {
        selectServer(srv);
      });

      frag.appendChild(row);
    }

    el.serverListContainer.appendChild(frag);
  }

  function renderAll() {
    renderServerCounts();
    renderSelectedServerCard();
    renderVpnStatus();
    renderServerList();
  }

  function selectServer(server) {
    state.selectedServerId = server.id;
    saveCachedServers();
    renderSelectedServerCard();
    renderServerList();
    closeServerSheet();

    if (state.vpnStatus === "CONNECTED" || state.vpnStatus === "CONNECTING") {
      triggerConnect(server);
    }
  }

  function triggerConnect(explicitServer) {
    const server = explicitServer || getSelectedServer();
    if (!server) {
      state.vpnStatus = "ERROR";
      state.statusMessage = "No server loaded. Please tap Refresh first.";
      renderVpnStatus();
      return;
    }

    state.vpnStatus = "CONNECTING";
    state.statusMessage = "Connecting to " + server.name + "…";
    renderVpnStatus();

    const jsonConfig = JSON.stringify(server.bridgePayload);
    if (hasBridge() && typeof window.AndroidBridge.connectVpn === "function") {
      window.AndroidBridge.connectVpn(jsonConfig);
    } else {
      state.statusMessage = "AndroidBridge unavailable in browser preview";
      state.vpnStatus = "DISCONNECTED";
      renderVpnStatus();
    }
  }

  function triggerDisconnect() {
    state.vpnStatus = "DISCONNECTED";
    state.statusMessage = "Disconnecting…";
    renderVpnStatus();

    if (hasBridge() && typeof window.AndroidBridge.disconnectVpn === "function") {
      window.AndroidBridge.disconnectVpn();
    }
  }

  function openServerSheet(category) {
    if (category) {
      setCategory(category);
    }
    el.serverSheetBackdrop.classList.remove("hidden");
    el.serverSheetBackdrop.setAttribute("aria-hidden", "false");
    renderServerList();
  }

  function closeServerSheet() {
    el.serverSheetBackdrop.classList.add("hidden");
    el.serverSheetBackdrop.setAttribute("aria-hidden", "true");
  }

  function setCategory(category) {
    state.activeCategory = category;
    const tabs = document.querySelectorAll(".cat-tab");
    tabs.forEach(function (btn) {
      btn.classList.toggle("active", btn.getAttribute("data-category") === category);
    });
    renderServerList();
  }

  // Native -> WebView Real-Time Callbacks
  window.onVpnStateChanged = function (newState, message) {
    const normalized = String(newState || "DISCONNECTED").toUpperCase();
    state.vpnStatus = normalized;
    if (message) {
      state.statusMessage = String(message);
    }
    renderVpnStatus();
  };

  window.onVpnStatsUpdated = function (stats) {
    if (!stats || typeof stats !== "object") return;
    if (typeof stats.durationSeconds === "number") {
      el.timerDisplay.textContent = formatDuration(stats.durationSeconds);
    }
    el.downloadSpeedText.textContent = formatSpeed(stats.downloadBps);
    el.uploadSpeedText.textContent = formatSpeed(stats.uploadBps);
  };

  function bindEvents() {
    el.connectBtn.addEventListener("click", function () {
      if (state.vpnStatus === "CONNECTED" || state.vpnStatus === "CONNECTING") {
        triggerDisconnect();
      } else {
        triggerConnect();
      }
    });

    el.refreshServersBtn.addEventListener("click", function () {
      refreshAllServers();
    });

    el.openSelectorBtn.addEventListener("click", function () {
      openServerSheet();
    });

    el.closeSelectorBtn.addEventListener("click", closeServerSheet);

    el.serverSheetBackdrop.addEventListener("click", function (evt) {
      if (evt.target === el.serverSheetBackdrop) closeServerSheet();
    });

    document.querySelectorAll(".cat-tab").forEach(function (btn) {
      btn.addEventListener("click", function () {
        setCategory(btn.getAttribute("data-category") || "ALL");
      });
    });

    document.querySelectorAll("[data-open-category]").forEach(function (btn) {
      btn.addEventListener("click", function () {
        openServerSheet(btn.getAttribute("data-open-category") || "ALL");
      });
    });

    el.serverSearchInput.addEventListener("input", function (evt) {
      state.searchQuery = evt.target.value || "";
      renderServerList();
    });

    el.openTelegramBtn.addEventListener("click", function () {
      openExternal("https://t.me/hyperkhit");
    });

    el.openWebsiteBtn.addEventListener("click", function () {
      openExternal("https://www.hyperkhit.com");
    });

    window.addEventListener("online", updateModePill);
    window.addEventListener("offline", updateModePill);
  }

  function bootstrap() {
    bindEvents();
    updateModePill();
    loadCachedServers();

    if (hasBridge() && typeof window.AndroidBridge.getVpnStatus === "function") {
      try {
        const nativeStatus = String(window.AndroidBridge.getVpnStatus() || "DISCONNECTED").toUpperCase();
        state.vpnStatus = nativeStatus;
        renderVpnStatus();
      } catch (_) {}
    }

    refreshAllServers();
  }

  bootstrap();
})();
