import assert from "node:assert/strict";
import { mkdtempSync, rmSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { spawnSync } from "node:child_process";
import { parseLinks } from "../dist/profiles/import.js";
import { inspectProfiles } from "../dist/profiles/inspect.js";
import { subscriptionInfo, feedView } from "../dist/profiles/metadata.js";
import { engineConfig, singConfig, requiredEngine, enginesFor } from "../dist/application/engines.js";
import { Configs } from "../dist/application/configs.js";
import { FeedSchedule } from "../dist/application/feed-schedule.js";
import { diagnose, summarize, exchange } from "../dist/application/profile-diagnostics.js";
import { download } from "../dist/application/profile-network.js";

const id = "00000000-0000-4000-8000-000000000001";
const one = input => parseLinks(input).rows[0];
const link = "vless://" + id + "@proxy.example:443?security=tls&type=ws&path=%2Fedge#Red";
const yaml = `proxies:
  - {name: Red, type: vless, server: proxy.example, port: 443, uuid: ${id}, tls: true, network: ws, ws-opts: {path: /edge}}
  - {type: socks5, name: Green, server: another.example, port: 1080}
  - {type: reject}
rules:
  - MATCH,DIRECT`;
const parsed = parseLinks(yaml);
assert.equal(parsed.format, "YAML");
assert.equal(parsed.rows.length, 2);
assert.equal(parsed.skipped, 1);
assert.equal(parsed.rows[0].code, one(link).code);
assert.equal(one(Buffer.from(yaml).toString("base64url")).code, one(link).code);
const sing = JSON.stringify({ outbounds: [{ type:"vless", server:"proxy.example", server_port:443, uuid:id,
  tls:{ enabled:true }, transport:{ type:"ws", path:"/edge" } }] });
assert.equal(one(sing).code, one(link).code);
assert.equal(one(JSON.stringify({ outbounds:[{ protocol:"vless", settings:{ vnext:[{ address:"proxy.example",port:443, users:[{id}] }] },
  streamSettings:{ network:"ws",security:"tls",wsSettings:{ path:"/edge" } } }] })).code, one(link).code);
assert.equal(one(JSON.stringify({version:1,servers:[{ server:"proxy.example",server_port:443,method:"aes-128-gcm",password:"p" }]})).protocol,"Shadowsocks");
const k = Buffer.alloc(32, 13).toString("base64");
const wg = `[Interface]
PrivateKey = ${k}
Address = 10.0.0.2/32
[Peer]
PublicKey = ${Buffer.alloc(32, 14).toString("base64")}
AllowedIPs = 0.0.0.0/0, ::/0
Endpoint = proxy.example:51820`;
const ovpn = `client
dev tun
remote proxy.example 1194 udp
remote-cert-tls server
<ca>
-----BEGIN CERTIFICATE-----
test
-----END CERTIFICATE-----
</ca>
<auth-user-pass>
alice
password
</auth-user-pass>`;
const sshKey = "ssh-ed25519 " + Buffer.concat([Buffer.from("0000000b7373682d6564323535313900000020","hex"),Buffer.alloc(32,1)]).toString("base64");
const samples = [link, "trojan://abc@proxy.example:443", "ss://aes-128-gcm:abc@proxy.example:443",
  "vmess://" + Buffer.from(JSON.stringify({add:"proxy.example",port:443,id,tls:"tls",net:"ws"})).toString("base64"),
  "https://user:pass@proxy.example:443", "socks5://proxy.example:1080", "http://proxy.example:9090",
  "hy2://password@proxy.example:443?sni=proxy.example", wg,
  "tuic://" + id + ":secret@proxy.example:443", "ssh://alice:secret@proxy.example:22?hostKey=" + encodeURIComponent(sshKey),
  "hysteria2://secret@proxy.example?obfs=salamander&obfs-password=abc", ovpn].map(one);
assert.deepEqual(samples.map(row => row.protocol), ["VLESS","Trojan","Shadowsocks","VMess","HTTPS","SOCKS5","HTTP","Hysteria 2","WireGuard","TUIC","SSH","Hysteria 2","OpenVPN"]);
assert.equal(requiredEngine(samples[7]),"xray");
assert.equal(requiredEngine(samples[11]),"sing-box");
assert.equal(enginesFor(null,"").available(samples[10]),false);
for (const row of samples) {
  const xray = requiredEngine(row) === "xray";
  const config = (xray ? engineConfig : singConfig)(row,"192.0.2.5",18080,"u","p");
  assert.equal(config.inbounds[0].listen,"127.0.0.1");
  const path = xray ? process.env.TEST_XRAY : process.env.TEST_SING;
  if (path && row.protocol !== "OpenVPN") {
    const r = spawnSync(path, xray ? ["run","-test","-config","stdin:"] : ["check","-c","stdin"],
      { input:JSON.stringify(config), encoding:"utf8", timeout:10000 });
    assert.equal(r.status, 0, row.protocol + " " + r.stdout + r.stderr);
  }
}
for (const input of [wg.replace("0.0.0.0/0","10.0.0.0/8"), wg + "\nPostUp = something", ovpn + "\nup something", ovpn + "\nremote example.org",
  "socks://127.0.0.1:8080", "hy2://p@server.example?insecure=1", link.replace("tls","reality"), link.replace("tls","tls&allowInsecure=true"),
  "ssh://a:b@server.example:22", "proxies: &a [*a]", "proxies: !!js/function 'bad'", sing.replace('"enabled":true','"enabled":true,"insecure":true'),
  "unsupported://name@server.example:123", "a".repeat(2097153)]) assert.throws(() => parseLinks(input));
for (const url of ["http://example.org", "https://127.1/test","https://0x7f000001","https://user:pass@127.0.0.1"]) await assert.rejects(download(url));
const summary = await inspectProfiles([link]);
assert.equal(summary.groups[0].engine,"xray");
for (const word of ["Red",id,"proxy.example","edge"]) assert(!JSON.stringify(summary).includes(word));

const info = subscriptionInfo({ "subscription-userinfo":"download=100; upload=50; total=1000; expire=1800000000",
  "profile-title":"base64:" + Buffer.from("اشتراک").toString("base64"), "profile-update-interval":"999" },10);
assert.equal(info.meta.title,"اشتراک");
assert.equal(info.meta.interval,168);
assert.equal(info.quota.remaining,850);
const partial = subscriptionInfo({ "subscription-userinfo":"expire=1800000000000; download=0" });
assert.equal(partial.quota,undefined);
assert.equal(partial.meta.download,0);
assert.equal(feedView(partial,1800000000000).expired,true);
assert.equal(feedView(partial,1).expired,false);
assert.equal(subscriptionInfo({ "subscription-userinfo":"expire=0" }).meta.expires, undefined);

const feed = { id:"a", auto:false, updated:1, meta:{interval:1} };
let calls = 0, now = 3600001;
const scheduler = new FeedSchedule(() => [feed], async () => { calls++; return {error:"network"}; }, () => now);
await scheduler.run();
assert.equal(calls,0);
feed.auto = true;
await scheduler.run();
await scheduler.run();
assert.equal(calls,1);
assert.equal(scheduler.next(feed),now+900000);
scheduler.stop();

assert.deepEqual(summarize([{ms:50},null,{ms:100,ip:"192.0.2.1"}]),
  { delay:75, jitter:50, passed:2, attempts:3, exit:"192.0.2.1" });
await assert.rejects(exchange(async () => { throw Error("offline"); }, new AbortController().signal),/offline/);
const probe = async () => ({ms:80,ip:"192.0.2.4",mbps:1.2});
const report = await diagnose({}, new AbortController().signal, true, probe);
assert.equal(report.down,1.2);
assert.equal(report.up,1.2);
assert.equal(report.udpLoss,undefined);
assert.equal(report.passed,5);
const dir = mkdtempSync(join(tmpdir(),"cloak-profiles-"));
const vault = { isEncryptionAvailable:()=>true, encryptString:s=>Buffer.from(s), decryptString:b=>b.toString() };
let downloads = 0;
const store = new Configs(join(dir,"db"),vault,()=>{},async () => { downloads++; return {...info,text:yaml}; });
try {
  let closes = 0, global = false, slow = false;
  store.configure({available: r => r.protocol !== "SOCKS5", globalOn:()=>global, refresh:async()=>({}),
    launch:async () => ({personal:{ close:() => closes++ }}),
    exchange:(_,signal) => slow ? new Promise((_,reject) => signal.addEventListener("abort",reject,{once:true})) : probe() });
  const check = await store.change("preview","https://provider.example/private-token");
  assert.equal(check.ready,1);
  assert.equal(check.missing,1);
  assert.equal(store.view().rows.length,0);
  assert(!JSON.stringify(check).includes("private-token"));
  const result = await store.change("add","https://provider.example/private-token");
  assert.equal(downloads,1);
  assert.equal(result.count,2);
  const view = store.view(), source = view.feeds[0].id, code = result.first;
  assert.equal(view.feeds[0].name,info.meta.title);
  assert.equal(view.feeds[0].auto,false);
  assert.equal(view.feeds[0].format,"YAML");
  assert.equal(view.rows[1].available,false);
  assert.equal((await store.change("diagnose",view.rows[1].code)).error,"unavailable");
  for (const secret of ["private-token","proxy.example",id,"credentials","provider.example"]) assert(!JSON.stringify(view).includes(secret));
  await store.change("auto",source,"on");
  assert.equal(store.view().feeds[0].auto,true);
  assert.equal((await store.change("diagnose",code)).error,undefined);
  assert.equal(store.latency(code),80);
  assert.equal(closes,1);
  global = true;
  assert.equal((await store.change("diagnose",code)).error,"activeOnly");
  global = false;
  slow = true;
  const pending = store.change("diagnose",code);
  await Promise.resolve();
  assert.equal(store.view().probing,code);
  assert.equal((await store.change("diagnose",code)).error,"busy");
  await store.change("cancelProbe");
  assert.equal((await pending).error,"cancelled");
  assert.equal(closes,2);
  assert.equal(store.view().probing,undefined);
  assert.equal((await store.change("add","https://user:pass@server.example:443")).count,1);
} finally { store.close(); rmSync(dir,{recursive:true,force:true}); }
console.log("ok - profile imports, engines, diagnostics, scheduling, metadata and private views");
