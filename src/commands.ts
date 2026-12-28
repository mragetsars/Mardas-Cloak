/** Public commands only. A method on the controller is private to the host unless listed here. */
export const CONTRACT_VERSION = 1;

const shared = [
  "state", "config", "power", "connect", "disconnect", "retryOffline",
  "cancelOffline", "connectAnyway", "setShare", "setLang", "setPort", "setLogin",
  "setRelay", "setRelays", "setRelayOn", "checkRelay", "setBridge", "bridgeCode",
  "bridgeSetup", "bridgeFinish", "checkBridges", "closeRelayTest", "relaySetup", "openSettings",
  "openSplit", "appIcons", "traffic", "hideSite", "setCounting", "motionEnv",
  "setReduceMotion", "motionNoticeSeen", "setReports", "opened", "setupStep", "noticeSeen",
  "setSplitDefault", "setSmart", "checkSite", "shareOpen", "importCheck", "importSettings",
  "newsShown", "posts", "postImages", "postSeen", "badgesSeen", "badgeClicked",
  "setNetRule", "addRule", "toggleRule", "removeRule", "setBlockList", "addBlockRule",
  "toggleBlockRule", "removeBlockRule", "setYoutubeAds", "logs", "copy", "copyLogs",
  "reloadList", "checkServers", "checkServersAgain", "setSort", "addAccount", "useAccount",
  "removeAccount", "refreshAccounts", "avatars", "dismissLow", "retrySignIn", "hideSignIn",
  "showSignIn", "connectRelay", "connectHub", "checkEntitled", "tvWait", "tvFind",
  "tvSend", "showWifiName", "trustCa", "untrustCa", "dismissTrust", "restartToUpdate",
  "update",
] as const;
const desktop = [
  "toggleGlobal", "submitPassword", "cancelPassword", "setKillSwitch", "setSmartDns", "allowRouter",
  "bridgeUpdateClosed", "firefoxSetup", "openFirefox", "copySnippet", "phoneOpen", "copyEnv",
  "relaunch", "installUpdateFile", "showUpdateFile", "autostart",
] as const;
const android = [
  "setPush", "postQr", "disguise",
] as const;

export type Action = (typeof shared | typeof desktop | typeof android)[number];

export function actionsFor(host: "desktop" | "android"): ReadonlySet<Action> {
  return new Set([...shared, ...(host === "desktop" ? desktop : android)]);
}

export function reportableAction(name: string, args: unknown[]): boolean {
  return name !== "config" && !(name === "connect" && typeof args[0] === "string" && args[0].startsWith("cfg-"));
}
