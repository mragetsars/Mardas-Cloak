import type { Connection } from "./connection.js";
import type { PersonalTransport, Server } from "./serverlist.js";

type Endpoint = Server & { personal: PersonalTransport };
type Network = { addServer(server: Pick<Server, "hostname" | "ip" | "at">): Promise<void> };
type Launch<Row> = (row: Row, network: Network | null, signal: AbortSignal, exited: (server: Endpoint) => void) => Promise<Endpoint>;
type Accounting<Row> = { attach(row: Row, transport: PersonalTransport): void; detach(): void };

/** Owns one personal transport. A pending replacement never owns the current session. */
export class ProfileSession<Row> {
  #active: Endpoint | null = null;
  #revision = 0;

  constructor(
    private readonly connection: Pick<Connection, "server" | "selectPersonal" | "clearPersonal">,
    private readonly accounting: Accounting<Row>,
    private readonly launch: Launch<Row>,
    private readonly onFailure: () => void,
  ) {}

  get stopped(): boolean {
    return !!this.#active && this.connection.server === this.#active && !this.#active.personal.alive();
  }

  async activate(row: Row, network: Network | null, signal: AbortSignal, ensureProxy: () => Promise<void>): Promise<Endpoint> {
    signal.throwIfAborted();
    const revision = ++this.#revision;
    const next = await this.launch(row, network, signal, server => {
      if (this.#active === server && this.connection.server === server) this.onFailure();
    });
    const check = () => {
      signal.throwIfAborted();
      if (revision !== this.#revision || !next.personal.alive()) throw new Error("Profile no longer available");
    };
    try {
      check();
      await ensureProxy();
      check();
      this.accounting.attach(row, next.personal);
    } catch (error) {
      next.personal.close();
      throw error;
    }
    const old = this.#active;
    this.connection.selectPersonal(next);
    this.#active = next;
    old?.personal.close();
    return next;
  }

  /** Called after a switch to a built-in provider, including an unsuccessful switch. */
  releaseReplaced(): boolean {
    if (!this.#active || this.connection.server === this.#active) return false;
    this.stop();
    return true;
  }

  stop(): void {
    ++this.#revision;
    const old = this.#active;
    if (!old) return;
    this.#active = null;
    this.accounting.detach();
    if (this.connection.server === old) this.connection.clearPersonal();
    else old.personal.close();
  }
}
