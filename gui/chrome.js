// Use the platform frame for hit testing, resize, snap, system menus and
// traffic lights. All distances are logical units, including the CSS inset.
export const captionHeight = (platform) => platform === "win32" ? 32 : 38;

export function windowChrome(platform, dark) {
  const height = captionHeight(platform);
  const backgroundColor = dark ? "#000000" : "#ffffff";
  if (platform === "darwin") {
    return { backgroundColor, titleBarStyle: "hiddenInset", trafficLightPosition: { x: 16, y: (height - 14) / 2 } };
  }
  return {
    backgroundColor,
    titleBarStyle: "hidden",
    titleBarOverlay: { height, color: backgroundColor, symbolColor: dark ? "#ededed" : "#171717" },
  };
}
