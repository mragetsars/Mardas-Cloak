import { useColor } from "./ui.js";
// Foxhole A3 on a half-block grid. The tray dot carries connection state without moving the mark.
export type Mood = "off" | "waiting" | "proxy" | "global";

const ART = [
  "........#.............#........",
  ".......###...........###.......",
  ".......####.........####.......",
  ".......#####.......#####.......",
  "......#######.....#######......",
  "......###################......",
  "......###################......",
  ".....#####################.....",
  ".....#####################.....",
  ".....#####################.....",
  "....####...#########...####....",
  "....####....#######....####....",
  "...######....#####....######...",
  "..########...#####...########..",
  ".#############################.",
  "###############################",
  ".#############################.",
  ".....#####################.....",
  "........###############........",
  "..........###.....###..........",
  "...............................",
  ".............#####.............",
  "..............###..............",
  "...............#...............",
];
const M = 6;
export const FOX_W = ART[0].length + 2 * M;
export const FOX_H = ART.length / 2;
// A round dot by the chin, as on the tray's icon: its color is the state's
const DOT = [[1, 0], [2, 0], [0, 1], [1, 1], [2, 1], [3, 1], [0, 2], [1, 2], [2, 2], [3, 2], [1, 3], [2, 3]];

export function fox(mood: Mood, t: number, plain = false, relay = false): string[] {
  const px = ART.map((row) => Array.from<number, number | null>({ length: FOX_W }, (_, x) => row[x - M] === "#" ? 209 : null));
  const dot = { off: null, waiting: t % 800 < 400 ? 220 : null, proxy: relay ? 141 : 49, global: relay ? 177 : 204 }[mood];
  if (dot !== null) for (const [x, y] of DOT) px[20 + y][M + 25 + x] = dot;
  return cells(px, plain || !useColor);
}

/** Draw the upper and lower halves of a cell in a single pass. */
function cells(px: (number | null)[][], plain: boolean): string[] {
  const lines: string[] = [];
  for (let y = 0; y < px.length; y += 2) {
    let line = "";
    let style = "";
    for (let x = 0; x < FOX_W; x++) {
      const [top, bottom] = [px[y][x], px[y + 1][x]];
      const [fg, bg, ch] = top === null
        ? [bottom, null, bottom === null ? " " : "▄"]
        : [top, bottom === top ? null : bottom, bottom === top ? "█" : "▀"];
      const next = !plain ? [fg === null ? "" : `38;5;${fg}`, bg === null ? "" : `48;5;${bg}`].filter(Boolean).join(";") : "";
      if (next !== style) line += `\x1b[0${next && ";"}${next}m`;
      style = next;
      line += ch;
    }
    lines.push(style ? line + "\x1b[0m" : line);
  }
  return lines;
}
