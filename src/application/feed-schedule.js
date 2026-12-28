// A single unref'ed timer for all subscriptions. No network calls until the user opts in.
export class FeedSchedule {
  #timer;
  #retry = new Map();
  #stopped = false;

  constructor(feeds, refresh, clock = Date.now) {
    this.feeds = feeds;
    this.refresh = refresh;
    this.clock = clock;
  }

  next(feed) {
    const interval = (feed.meta?.interval ?? 6) * 3600000;
    return Math.max(feed.updated + interval, this.#retry.get(feed.id)?.at ?? 0);
  }

  plan() {
    clearTimeout(this.#timer);
    if (this.#stopped) return;
    const feeds = this.feeds();
    for (const id of this.#retry.keys()) if (!feeds.some(f => f.id === id && f.auto)) this.#retry.delete(id);
    let due = Infinity;
    for (const feed of feeds) if (feed.auto) due = Math.min(due, this.next(feed));
    if (due !== Infinity) {
      this.#timer = setTimeout(() => void this.run(), Math.max(1000, Math.min(86400000, due - this.clock())));
      this.#timer.unref();
    }
  }

  async run() {
    if (this.#stopped) return;
    const feed = this.feeds().find(f => f.auto && this.next(f) <= this.clock());
    if (feed) {
      const delay = Math.min(6 * 3600000, 2 * (this.#retry.get(feed.id)?.delay ?? 450000));
      this.#retry.set(feed.id, { delay, at:this.clock() + delay });
      try {
        const result = await this.refresh(feed.id);
        if (!result.error) this.#retry.delete(feed.id);
      } catch { /* wait for the next scheduled attempt */ }
    }
    this.plan();
  }

  stop() {
    this.#stopped = true;
    clearTimeout(this.#timer);
  }
}
