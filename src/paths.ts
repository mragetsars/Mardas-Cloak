import { homedir } from "node:os";
import { join } from "node:path";

// When run under sudo, look in the invoking user's home, not root's.
export function userHome(): string {
  if (process.env.SUDO_USER && (process.env.HOME === "/root" || process.getuid?.() === 0)) {
    return join(process.platform === "darwin" ? "/Users" : "/home", process.env.SUDO_USER);
  }
  return homedir();
}
