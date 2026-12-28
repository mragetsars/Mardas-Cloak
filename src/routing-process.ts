import { execFile, spawn } from "node:child_process";
import { basename } from "node:path";
import { promisify } from "node:util";
import { logStream } from "./log.js";
import { verbose } from "./ui.js";
import type { Priv } from "./routing.js";

const exec = promisify(execFile);

async function run(argv: string[], quiet = false): Promise<void> {
  try {
    await exec(argv[0], argv.slice(1), { windowsHide: true }); // no console window flashing up from the desktop app
  } catch (err) {
    // The tool's own words: netsh prints its errors on stdout
    const { stderr, stdout, message } = err as { stderr?: string; stdout?: string; message: string };
    if (!quiet) throw new Error(`${argv.join(" ")} → ${(stderr || stdout || message).trim()}`);
  }
}

/**
 * Already running as root (or as Administrator on Windows). tun2socks stderr is
 * shown (CLI use), or with `toLog` sent to the in-app log (the TUI's screen).
 */
export function directPriv(toLog = false): Priv {
  return {
    run,
    spawn: (argv, lifeline = false) => {
      const stdin = lifeline ? "pipe" : "ignore";
      if (!toLog) return spawn(argv[0], argv.slice(1), { stdio: [stdin, "ignore", verbose ? "inherit" : "ignore"] });
      const p = spawn(argv[0], argv.slice(1), { stdio: [stdin, "ignore", "pipe"], windowsHide: true });
      logStream(basename(argv[0]), p.stderr!);
      return p;
    },
  };
}

/**
 * Stops a child on purpose: detaches its exit listeners first (so the "died
 * unexpectedly" callback doesn't fire), signals it, runs `extra` (e.g. pkill),
 * and waits up to 3s for it to exit.
 */
export async function stopProcess(p: ReturnType<typeof spawn> | null, extra: () => Promise<void>): Promise<void> {
  if (!p || p.exitCode !== null || p.signalCode !== null) return void (await extra());
  p.removeAllListeners("exit");
  const exited = new Promise((r) => p.once("exit", r));
  p.kill("SIGTERM");
  await extra();
  await Promise.race([exited, new Promise((r) => setTimeout(r, 3000))]);
}
