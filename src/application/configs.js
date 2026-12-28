// Shared profile operations. Only the projection in view() crosses the UI boundary.
import { ProfileReader, preview } from "./profile-reader.js";
import { ConfigError, LIMIT, MAX, clean, fail, profileKey } from "./profile-import.js";
import { download, measure } from "./profile-network.js";
import { ProfileStore } from "./profile-store.js";
import { requiredEngine } from "./engines.js";
import { diagnose } from "./profile-diagnostics.js";
import { FeedSchedule } from "./feed-schedule.js";
import { feedView } from "../profiles/metadata.js";

export class Configs {
  #runtime;
  #schedule;
  #quality = new Map();
  #probe;
  #stopped = false;
  #data = { rows: [], feeds: [] };
  #times = new Map();
  #locked = false;
  #busy = false;
  #testing = false;
  #store;
  #notify;
  #download;
  #reader;
  #session;
  #dirty = false;
  #timer;
  #saveFailed = false;

  constructor(file, storage, notify, fetchFeed = download) {
    this.#notify = notify;
    this.#store = new ProfileStore(file, storage);
    this.#download = fetchFeed;
    this.#reader = new ProfileReader(fetchFeed);
    try {
      this.#data = this.#store.read();
    } catch {
      this.#locked = true;
    }
  }

  configure(runtime) {
    this.#runtime = runtime;
    this.#schedule?.stop();
    this.#schedule = new FeedSchedule(() => this.#data.feeds, runtime.refresh);
    this.#schedule.plan();
  }

  available(row) { return this.#runtime?.available?.(row) ?? true; }

  latency(code) {
    const result = this.#quality.get(code);
    return result?.attempts ? result.delay : this.#times.get(code) ?? null;
  }

  close() {
    this.#stopped = true;
    this.#reader.clear();
    this.#schedule?.stop();
    this.#probe?.stop.abort();
    this.detach();
  }

  find(code) { return this.#data.rows.find(row => row.code === code); }

  canConnect(code) {
    const row = this.find(code);
    return !!row && this.available(row);
  }

  #owner(id) {
    return this.#data.feeds.find(f => f.id === id) || this.find(id);
  }

  // One allowance per subscription, even across switches between its servers.
  // Count only this engine's payload after the last server snapshot.
  #sample() {
    const s = this.#session;
    if (!s) return;
    const now = s.engine.meter.bytes();
    const delta = Math.max(0, now - s.bytes);
    s.bytes = now;
    return this.#debit(s.id, delta);
  }

  #debit(id, delta) {
    const q = this.#owner(id)?.quota;
    if (!q || !delta || !q.remaining) return;
    q.remaining = Math.max(0, q.remaining - delta);
    q.estimated = true;
    this.#dirty = true;
    return true;
  }

  #save(data) {
    this.#store.write(data);
    this.#dirty = this.#saveFailed = false;
  }

  #flush() {
    this.#sample();
    if (!this.#dirty) return;
    try { this.#save(this.#data); } catch { this.#saveFailed = true; }
  }

  detach() {
    if (this.#session && this.#probe?.code === this.#session.code) this.#probe.stop.abort();
    clearInterval(this.#timer);
    this.#flush();
    this.#session = undefined;
  }

  attach(row, engine) {
    this.detach();
    this.#probe?.stop.abort();
    if (engine.handshakeMs) this.#quality.set(row.code, {
      handshake: engine.handshakeMs, startup: engine.startupMs, at: Date.now(),
    });
    if (!engine.meter) return;
    const session = this.#session = { id: row.source || row.code, code: row.code, engine, bytes: engine.meter.bytes() };
    // The dashboard otherwise updates only on controller events. Keep the
    // display moving while traffic flows, batching writes to encrypted storage.
    let ticks = 0;
    this.#timer = setInterval(() => {
      const changed = this.#sample();
      const failed = this.#saveFailed;
      if (++ticks % 15 === 0) this.#flush();
      if (changed || this.#saveFailed !== failed) this.#notify();
    }, 3000);
    this.#timer.unref();
    const feed = row.source && this.#owner(row.source);
    if (!feed || Date.now() - (feed.quota?.updated || 0) < 15 * 60000) return;
    // Existing feeds can pick up their allowance without changing the server
    // list. A delayed response must never replace a newer refresh or edit.
    void this.#download(feed.url, engine.dial, true).then(({ quota, meta }) => {
      if ((!quota && !meta?.expires) || this.#session !== session || this.#owner(session.id) !== feed || this.#busy) return;
      this.#sample();
      if (quota) feed.quota = quota;
      if (meta) feed.meta = { ...feed.meta, ...meta };
      this.#dirty = true;
      this.#flush();
      this.#notify();
    }).catch(() => {});
  }

  view() {
    this.#sample();
    return {
      weakStorage: this.#store.weak,
      locked: this.#locked, saveFailed: this.#saveFailed, busy: this.#busy, testing: this.#testing,
      probing: this.#probe?.code,
      rows: this.#data.rows.map(row => {
        const { code, name, alias, protocol, flag, source, quota } = row;
        const { network, security } = row.definition.transport;
        const metrics = this.#quality.get(code);
        return { code, name: alias || name, protocol, flag, source, quota: quota && { ...quota },
          ms: this.#times.get(code), network, security, engine: requiredEngine(row),
          available: this.available(row), metrics: metrics && { ...metrics } };
      }),
      feeds: this.#data.feeds.map(feed => feedView(feed, Date.now())),
    };
  }

  async #diagnose(code, extended) {
    if (this.#probe || this.#busy) return { error: "busy" };
    const row = this.find(code);
    if (!row || !this.#runtime || !this.available(row)) return { error: "unavailable" };
    const active = this.#session?.code === code && this.#session.engine;
    if (!active && this.#runtime.globalOn()) return { error: "activeOnly" };
    const stop = new AbortController();
    const signal = AbortSignal.any([stop.signal, AbortSignal.timeout(extended ? 90000 : 50000)]);
    this.#probe = { code, stop };
    this.#notify();
    let candidate;
    try {
      if (!active) candidate = await this.#runtime.launch(row, null, signal, () => stop.abort());
      const result = await diagnose(active || candidate.personal, signal, extended, this.#runtime.exchange);
      if (!this.find(code)) return { error: "cancelled" };
      this.#quality.set(code, result);
      return result.passed ? {} : { error: "probeFailed" };
    } catch {
      if (stop.signal.aborted) return { error: "cancelled" };
      if (this.find(code)) this.#quality.set(code, { at: Date.now(), attempts: 1, passed: 0, delay: null });
      return { error: "probeFailed" };
    } finally {
      const bytes = candidate?.personal.meter?.bytes();
      candidate?.personal.close();
      if (!this.#stopped && bytes && this.find(code) && this.#debit(row.source || code, bytes)) this.#flush();
      this.#probe = undefined;
      this.#notify();
    }
  }

  async #ping(only) {
    if (this.#testing) return;
    this.#testing = true;
    this.#notify();
    const results = new Map();
    const pending = this.#data.rows.filter(r => !["quic", "udp"].includes(r.definition.transport.network) &&
      (!only || r.code === only || r.source === only));
    const current = this.#data.rows;
    let last = Date.now();
    const worker = async () => {
      while (pending.length && !this.#stopped && current === this.#data.rows) {
        const row = pending.shift();
        const key = row.host + ":" + row.port;
        if (!results.has(key)) results.set(key, measure(row).catch(() => null));
        const ms = await results.get(key);
        if (current === this.#data.rows) this.#times.set(row.code, ms);
        if (Date.now() - last > 300) { last = Date.now(); this.#notify(); }
      }
    };
    try { await Promise.all(Array.from({ length: 6 }, worker)); }
    finally { this.#testing = false; this.#notify(); }
  }

  async change(op, value, title, inUse = () => false) {
    if (this.#stopped) return { error: "cancelled" };
    if (op === "cancelProbe") { this.#probe?.stop.abort(); return {}; }
    if (op === "diagnose" || op === "speed") return this.#diagnose(value, op === "speed");
    if (this.#locked) return { error: "storage" };
    if (op === "ping") { await this.#ping(value); return {}; }
    if (this.#busy) return { error: "busy" };
    this.#busy = true;
    this.#notify();
    this.#sample();
    let { rows, feeds } = this.#data;
    let count = 0, skipped = 0, first;
    try {
      if (typeof value !== "string" || value.length > LIMIT) fail("limit");
      value = value.trim();
      const name = clean(title);
      if (op === "add" || op === "refresh" || op === "preview") {
        const response = await this.#reader.read(op, value, feeds, this.#session?.engine.dial);
        if (this.#stopped) { this.#reader.clear(); fail("cancelled"); }
        if (op === "preview") return preview(response, row => this.available(row));
        const { url, feed, source, parsed } = response;
        this.#sample();
        skipped = parsed.skipped;
        const previous = new Map(rows.filter(r => r.source === source).map(r => [profileKey(r), r]));
        if (url) {
          const next = { id: source, url, name: name || feed?.name || response.meta?.title || new URL(url).hostname,
            updated: Date.now(), meta: response.meta, format: parsed.format, auto: feed?.auto ?? false,
            quota: response.quota ?? (feed?.quota?.manual ? feed.quota : undefined) };
          feeds = feed ? feeds.map(f => f === feed ? next : f) : [...feeds, next];
          rows = rows.filter(r => r.source !== source);
        }
        rows = rows.slice();
        for (const row of parsed.rows) {
          const prior = previous.get(row.code);
          if (prior && !url) { skipped++; continue; }
          if (prior) row.code = prior.code;
          row.alias = !url && parsed.rows.length === 1 && name ? name : prior?.alias;
          rows.push(row);
          first ??= row.code;
          count++;
        }
        if (!count) fail("duplicate");
      } else if (op === "auto") {
        if (!feeds.some(f => f.id === value) || !["on", "off"].includes(title)) fail();
        feeds = feeds.map(f => f.id === value ? { ...f, auto: title === "on" } : f);
      } else if (op === "quota") {
        const target = this.#owner(value);
        if (!target || target.source || (target.quota && !target.quota.manual)) fail();
        const n = Number(title);
        if (title !== "" && (!Number.isSafeInteger(n) || n < 0)) fail("amount");
        const quota = title === "" ? undefined : { total: n, remaining: n, updated: Date.now(), estimated: true, manual: true };
        const replace = item => item === target ? { ...item, quota } : item;
        rows = rows.map(replace);
        feeds = feeds.map(replace);
      } else if (op === "remove") {
        if (!value || this.find(value)?.source) fail();
        rows = rows.filter(r => r.code !== value && r.source !== value);
        feeds = feeds.filter(f => f.id !== value);
      } else if (op === "rename" && name) {
        rows = rows.map(r => r.code === value ? { ...r, alias: name } : r);
        feeds = feeds.map(f => f.id === value ? { ...f, name } : f);
      } else fail();
      if (rows.length > MAX || feeds.length > 100) fail("limit");
      const kept = new Set(rows.map(r => r.code));
      if (this.#data.rows.some(r => !kept.has(r.code) && inUse(r.code))) fail("active");
      if (this.#stopped) fail("cancelled");
      if (kept.size !== rows.length) fail("duplicate");
      const data = { rows, feeds };
      this.#save(data);
      this.#data = data;
      if (this.#probe && !kept.has(this.#probe.code)) this.#probe.stop.abort();
      for (const map of [this.#times, this.#quality]) for (const id of map.keys()) if (!kept.has(id)) map.delete(id);
      this.#schedule?.plan();
      return { count, skipped, first };
    } catch (e) {
      return { error: e instanceof ConfigError ? e.message : "invalid" };
    } finally {
      this.#busy = false;
      this.#notify();
    }
  }
}
