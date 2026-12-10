import assert from 'node:assert/strict';
import crypto from 'node:crypto';
import { createJsBridgeContext } from './harness.mjs';

async function main() {
  const key = Buffer.from('0123456789abcdef', 'utf8');
  const iv = Buffer.from('fedcba9876543210', 'utf8');
  const cipher = crypto.createCipheriv('aes-128-cbc', key, iv);
  const cbcB64 = Buffer.concat([cipher.update('https://cdn.example/master.m3u8', 'utf8'), cipher.final()]).toString('base64');

  const gcmIv = Buffer.from('1234567890ab', 'utf8');
  const gcmCipher = crypto.createCipheriv('aes-128-gcm', key, gcmIv);
  const gcmEnc = Buffer.concat([gcmCipher.update('https://cdn.example/720.m3u8', 'utf8'), gcmCipher.final(), gcmCipher.getAuthTag()]);
  const gcmB64 = gcmEnc.toString('base64');

  const harness = createJsBridgeContext({
    settings: { domain: 'https://source.example' },
    httpResponder: async ({ url }) => ({
      code: 200,
      finalUrl: url,
      headers: { 'content-type': 'text/html' },
      body: `<div class="list"><a class="ep" href="/v/99">Ep 99</a></div>`,
    }),
    extractorHosts: async () => ['uqload.net', 'do7go.com', 'voe.sx'],
    extractorResolver: async (url) => [
      { url: `${url}/stream.m3u8`, server: 'Uqload', streamType: 'HLS', quality: 'Q1080' },
    ],
  });

  const sampleScript = `
    // @manifest {"id":"js.verify","name":"Verify","version":1,"versionName":"1.0","apiVersion":1,"languages":["fr"],"types":["ANIME"]}
    async function categories() {
      return [{ key: "recent", title: "Récents" }];
    }
    async function loadLinks(reqJson) {
      const page = await http.get(setting("domain", "") + "/watch/1");
      const d = dom(page, "https://source.example");
      const link = d.first("a.ep");
      const decCbc = crypto.aesCbcDecrypt("${cbcB64}", "hex:${key.toString('hex')}", "hex:${iv.toString('hex')}");
      const decGcm = crypto.aesGcmDecrypt("${gcmB64}", "0123456789abcdef", "1234567890ab", 128);
      const md5 = crypto.md5("hello");
      const hosts = JSON.parse(await extractors.hosts());
      const resolved = JSON.parse(await extractors.resolve(link.href));
      return { link, decCbc, decGcm, md5, hosts, resolved };
    }
  `;

  const env = harness.runScript(sampleScript);
  const cats = await env.categories();
  assert.equal(cats.length, 1);
  assert.equal(cats[0].key, 'recent');

  const out = await env.loadLinks('{}');
  assert.equal(out.link.href, 'https://source.example/v/99');
  assert.equal(out.decCbc, 'https://cdn.example/master.m3u8');
  assert.equal(out.decGcm, 'https://cdn.example/720.m3u8');
  assert.equal(out.md5, '5d41402abc4b2a76b9719d911017c592');
  assert.deepEqual(Array.from(out.hosts), ['uqload.net', 'do7go.com', 'voe.sx']);
  assert.equal(out.resolved[0].url, 'https://source.example/v/99/stream.m3u8');

  console.log('ALL JS BRIDGE CHECKS PASSED (http, dom, crypto hex/cbc/gcm/md5, extractors.hosts/resolve)');
}

main().catch((err) => {
  console.error(err);
  process.exit(1);
});
