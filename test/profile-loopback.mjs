// Opt-in Linux test. TEST_XRAY and TEST_SING are absolute paths to verified engines.
// A local HTTP proxy terminates every CONNECT itself. No outbound DNS or internet.
import assert from "node:assert/strict";
import { spawnSync } from "node:child_process";
import { once } from "node:events";
import { createServer } from "node:http";
import { createServer as https } from "node:https";
import { mkdtempSync, readFileSync, rmSync } from "node:fs";
import { join } from "node:path";
import { tmpdir } from "node:os";
import { gzipSync } from "node:zlib";
import { fileURLToPath } from "node:url";
import { launch, enginesFor } from "../dist/application/engine.js";
import { singConfig } from "../dist/application/engines.js";
import { parseLinks } from "../dist/profiles/import.js";
import { diagnose } from "../dist/application/profile-diagnostics.js";
import { download } from "../dist/application/profile-network.js";

if (!process.env.CLOAK_TEST_DIR) {
  const dir = mkdtempSync(join(tmpdir(),"cloak-loopback-"));
  try {
    const cert = join(dir,"ca.pem");
    const r = spawnSync("openssl",["req","-x509","-newkey","rsa:2048","-nodes","-days","1","-subj","/CN=example.org",
      "-addext","subjectAltName=DNS:one.one.one.one,DNS:www.gstatic.com,DNS:www.cloudflare.com,DNS:speed.cloudflare.com,IP:192.0.2.2",
      "-keyout",join(dir,"key.pem"),"-out",cert]);
    assert.equal(r.status,0,"OpenSSL required");
    const child = spawnSync(process.execPath,[fileURLToPath(import.meta.url)],
      { stdio:"inherit",timeout:60000,env:{...process.env,NODE_EXTRA_CA_CERTS:cert,CLOAK_TEST_DIR:dir} });
    assert.equal(child.status,0);
  } finally { rmSync(dir,{recursive:true,force:true}); }
} else {
  const dir = process.env.CLOAK_TEST_DIR;
  const cert = readFileSync(join(dir,"ca.pem"),"utf8");
  const engine = enginesFor(process.env.TEST_XRAY,process.env.TEST_SING);
  const tls = https({cert,key:readFileSync(join(dir,"key.pem"))},(req,res) => {
    if (req.url === "/sub") {
      res.writeHead(302,{Location:"/list"}).end();
    } else if (req.url === "/list") {
      res.writeHead(200,{"subscription-userinfo":"upload=1; download=10; total=50; expire=1800000000","content-encoding":"gzip"});
      res.end(gzipSync("socks5://example.org:1080"));
    } else if (req.url === "/too-large") {
      res.writeHead(200,{"content-encoding":"gzip"}).end(gzipSync(Buffer.alloc(2097153)));
    } else if (req.url === "/invalid") {
      res.writeHead(302,{Location:"https://127.0.0.1/private"}).end();
    } else if (req.url === "/__up") {
      let size = 0;
      req.on("data",chunk => size += chunk.length).on("end",() => res.writeHead(size === 65536 ? 200 : 400).end());
    } else if (req.url === "/__down?bytes=262144") res.end(Buffer.alloc(262144));
    else res.end("ip=192.0.2.3\n");
  });
  const proxy = createServer();
  let connections = 0;
  proxy.on("connect",(req,socket) => {
    connections++;
    assert.equal(req.headers["proxy-authorization"], "Basic " + Buffer.from("alice:test").toString("base64"));
    socket.write("HTTP/1.1 200 OK\r\n\r\n");
    tls.emit("connection",socket);
  });
  proxy.listen(0,"127.0.0.1");
  await once(proxy,"listening");
  let server;
  try {
    const { rows:[row] } = parseLinks("http://alice:test@192.0.2.1:" + proxy.address().port);
    const runtime = { command:(r,_,...rest) => engine.command(r,"127.0.0.1",...rest) };
    server = await launch(runtime,row,null,AbortSignal.timeout(20000),()=>{});
    const personal = server.personal;
    const result = await diagnose(personal,AbortSignal.timeout(20000),true);
    assert.equal(result.passed,5);
    assert.equal(result.exit,"192.0.2.3");
    assert(result.down > 0 && result.up > 0);
    assert(personal.meter.bytes() >= 327680);
    const feed = await download("https://192.0.2.2/sub",personal.dial);
    assert.equal(feed.quota.remaining,39);
    assert.equal(feed.meta.expires,1800000000000);
    assert.equal(parseLinks(feed.text).rows[0].protocol,"SOCKS5");
    await assert.rejects(download("https://192.0.2.2/too-large",personal.dial),/limit/);
    await assert.rejects(download("https://192.0.2.2/invalid",personal.dial));
    assert(connections >= 12);
    if (process.env.TEST_SING) {
      const text = "client\ndev tun\nremote proxy.example 1194 udp\nremote-cert-tls server\n<ca>\n" + cert +
        "</ca>\n<auth-user-pass>\nalice\ntest\n</auth-user-pass>";
      const config = singConfig(parseLinks(text).rows[0],"192.0.2.5",18080,"user","pass");
      const check = spawnSync(process.env.TEST_SING,["check","-c","stdin"],{input:JSON.stringify(config),timeout:10000});
      assert.equal(check.status,0,check.stderr.toString());
    }
    console.log("ok - real Xray loopback, handshake, HTTPS, throughput, metering, gzip, redirects and limits");
  } finally { server?.personal.close(); proxy.close(); tls.close(); }
}
