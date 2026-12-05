/* 共通の小さな関数（docs/03_screens.md「4. 共通の表示ルール」に対応） */
(function () {
  'use strict';

  /** HTML をエスケープする（NFR-04：本文は HTML として描画しない） */
  function escapeHtml(str) {
    return String(str ?? '')
      .replace(/&/g, '&amp;')
      .replace(/</g, '&lt;')
      .replace(/>/g, '&gt;')
      .replace(/"/g, '&quot;')
      .replace(/'/g, '&#39;');
  }

  /** エスケープしたうえで URL をリンク化する。改行は CSS（pre-wrap）で反映 */
  function formatBody(str) {
    const escaped = escapeHtml(str);
    return escaped.replace(/https?:\/\/[^\s<]+/g, (url) =>
      `<a href="${url}" target="_blank" rel="noopener noreferrer" data-stop>${url}</a>`);
  }

  /** 文字数をコードポイント単位で数える（C-05：絵文字も1文字） */
  function cpLength(str) {
    return Array.from(str ?? '').length;
  }

  const pad = (n) => String(n).padStart(2, '0');

  /** 一覧用の日時表示：たった今／◯分前／◯時間前／12月5日／2025年12月5日 */
  function formatRelative(iso, now = new Date()) {
    const d = new Date(iso);
    const diff = (now - d) / 1000;
    if (diff < 60) return 'たった今';
    if (diff < 3600) return `${Math.floor(diff / 60)}分前`;
    if (diff < 86400) return `${Math.floor(diff / 3600)}時間前`;
    if (d.getFullYear() === now.getFullYear()) return `${d.getMonth() + 1}月${d.getDate()}日`;
    return `${d.getFullYear()}年${d.getMonth() + 1}月${d.getDate()}日`;
  }

  /** 詳細用の日時表示：2026年12月5日 12:10 */
  function formatDetail(iso) {
    const d = new Date(iso);
    return `${d.getFullYear()}年${d.getMonth() + 1}月${d.getDate()}日 ${pad(d.getHours())}:${pad(d.getMinutes())}`;
  }

  /** コメントなどの時刻表示：今日なら 11:30、それ以外は一覧と同じ */
  function formatShort(iso, now = new Date()) {
    const d = new Date(iso);
    if (d.toDateString() === now.toDateString()) {
      const diff = (now - d) / 1000;
      if (diff < 3600) return formatRelative(iso, now);
      return `${pad(d.getHours())}:${pad(d.getMinutes())}`;
    }
    return formatRelative(iso, now);
  }

  /** 登録月：2026年11月に登録 */
  function formatJoined(iso) {
    const d = new Date(iso);
    return `${d.getFullYear()}年${d.getMonth() + 1}月に登録`;
  }

  /** 件数表示：0 も表示、1万以上は「1.2万」 */
  function formatCount(n) {
    if (n >= 10000) {
      const v = Math.floor(n / 1000) / 10;
      return `${v}万`;
    }
    return String(n);
  }

  /** 名前から決まる色（既定アイコン用） */
  function colorFor(seed) {
    const colors = ['#1d9bf0', '#7856ff', '#f91880', '#00ba7c', '#ff7a00', '#ffd400', '#5c6bc0', '#26a69a'];
    let h = 0;
    for (const ch of String(seed)) h = (h * 31 + ch.codePointAt(0)) >>> 0;
    return colors[h % colors.length];
  }

  /** ダミー画像（外部通信しないよう SVG の data URI を作る） */
  function placeholderImage(seed, label) {
    const c1 = colorFor(seed + 'a');
    const c2 = colorFor(seed + 'b');
    const svg = `<svg xmlns="http://www.w3.org/2000/svg" width="800" height="500" viewBox="0 0 800 500">
<defs><linearGradient id="g" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="${c1}"/><stop offset="1" stop-color="${c2}"/></linearGradient></defs>
<rect width="800" height="500" fill="url(#g)"/>
<circle cx="640" cy="120" r="60" fill="rgba(255,255,255,.35)"/>
<path d="M0 420 L220 260 L380 380 L520 290 L800 450 L800 500 L0 500 Z" fill="rgba(255,255,255,.25)"/>
<text x="40" y="80" font-family="sans-serif" font-size="40" font-weight="bold" fill="#fff">${escapeHtml(label || 'image')}</text>
</svg>`;
    return 'data:image/svg+xml;charset=utf-8,' + encodeURIComponent(svg);
  }

  /** ファイルを data URL に読み込む */
  function readFileAsDataURL(file) {
    return new Promise((resolve, reject) => {
      const r = new FileReader();
      r.onload = () => resolve(r.result);
      r.onerror = reject;
      r.readAsDataURL(file);
    });
  }

  const sleep = (ms) => new Promise((res) => setTimeout(res, ms));

  window.U = {
    escapeHtml, formatBody, cpLength, formatRelative, formatDetail, formatShort,
    formatJoined, formatCount, colorFor, placeholderImage, readFileAsDataURL, sleep,
  };
})();
