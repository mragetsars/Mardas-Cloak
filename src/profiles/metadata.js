import { clean, decode } from "./model.js";

// The absence of a field is distinct from an explicit zero. Some providers
// use zero as "unlimited", others mean "no allocation". Don't guess.
export function subscriptionInfo(headers, updated = Date.now()) {
  const counters = new Map();
  const raw = headers["subscription-userinfo"];
  for (const part of typeof raw === "string" ? raw.split(";") : []) {
    const field = /^\s*(upload|download|total|expire)\s*=\s*(.*?)\s*$/i.exec(part);
    if (!field) continue;
    const k = field[1].toLowerCase(), n = Number(field[2]);
    counters.set(k, !counters.has(k) && /^\d+$/.test(field[2]) && Number.isSafeInteger(n) ? n : undefined);
  }
  const { upload, download, total, expire } = Object.fromEntries(counters);
  const expires = expire && (expire >= 1e12 ? expire : expire * 1000);
  const meta = {};
  if (expires && expires <= 8640000000000000) meta.expires = expires;
  if (upload != null) meta.upload = upload;
  if (download != null) meta.download = download;
  if (total != null) meta.total = total;
  const interval = Number(headers["profile-update-interval"]);
  if (Number.isFinite(interval) && interval > 0) meta.interval = Math.max(1, Math.min(168, Math.ceil(interval)));
  const name = headers["profile-title"];
  if (typeof name === "string") {
    const title = clean(/^base64:/i.test(name) ? decode(name.slice(7)) : name);
    if (title && !title.includes("://")) meta.title = title;
  }
  const quota = total > 0 && upload != null && download != null ?
    { total, remaining: Math.max(0, total - upload - download), updated, manual:false, estimated:false } : undefined;
  return { quota, meta };
}

export const parseQuota = (header, updated) => subscriptionInfo({ "subscription-userinfo":header }, updated).quota;

export function feedView(feed, now) {
  const { id, name, updated, meta, quota, auto, format } = feed;
  return { id, name, updated, format, auto:!!auto, interval:meta?.interval || 6, expires:meta?.expires,
    expired: meta?.expires ? now >= meta.expires : undefined,
    upload:meta?.upload, download:meta?.download, total:meta?.total, quota:quota && { ...quota } };
}
