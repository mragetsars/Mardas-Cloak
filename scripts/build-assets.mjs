import { chmodSync, cpSync, readFileSync, writeFileSync } from "node:fs";

chmodSync("dist/cli.js", 0o755);
cpSync("assets", "dist/assets", { recursive: true });

// Only the standalone, minified YAML reader and its license ship on devices.
cpSync("node_modules/js-yaml/dist/js-yaml.min.js", "dist/profiles/yaml.cjs");
cpSync("node_modules/js-yaml/LICENSE", "dist/profiles/js-yaml-LICENSE.txt");

// Share electron-builder's exact templates with both update clients.
// Only repository slugs are accepted. Local builds keep the existing repository.
const { build } = JSON.parse(readFileSync("gui/package.json", "utf8"));
const repo = process.env.MARDAS_RELEASE_REPOSITORY?.trim();
if (repo && !/^[\w.-]+\/[\w.-]+$/.test(repo)) throw Error("Invalid release repository");
const release = {
  repository: repo ? "https://github.com/" + repo : undefined,
  bundle: build.productName + ".app",
  templates: {
    mac: build.mac.artifactName,
    win: build.nsis.artifactName,
    appimage: build.appImage.artifactName,
    deb: build.deb.artifactName,
  },
};
writeFileSync("dist/release.json", JSON.stringify(release, null, 2) + "\n");
