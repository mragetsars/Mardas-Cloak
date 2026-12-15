// Use the platform frame for hit testing, resize, snap, system menus and
// traffic lights. All distances are logical units, including the CSS inset.
export function windowChrome(platform, dark) {
  const backgroundColor = dark ? "#000000" : "#ffffff";
  if (platform === "darwin") {
    return { backgroundColor, titleBarStyle: "hiddenInset", trafficLightPosition: { x: 16, y: 21 } };
  }
  return {
    backgroundColor,
    titleBarStyle: "hidden",
    titleBarOverlay: { height: 56, color: backgroundColor, symbolColor: dark ? "#ededed" : "#171717" },
  };
}
