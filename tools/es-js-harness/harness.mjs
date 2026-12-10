import crypto from 'node:crypto';
import vm from 'node:vm';

/**
 * Harnais Node.js reproduisant les ponts natifs de `JsProviderEngine` (`http`, `html`,
 * `dom`, `crypto`, `extractors`, `setting`, `atob`/`btoa`/`encodeUrl`/`decodeUrl`)
 * pour valider des scripts d'extension `.js` hors ligne ou en CI.
 */
export function createJsBridgeContext({
  settings = {},
  httpResponder = null,
  extractorResolver = async () => [],
  extractorHosts = async () => [],
} = {}) {
  const toBytes = (raw) => {
    const s = String(raw ?? '');
    if (s.toLowerCase().startsWith('b64:')) return Buffer.from(s.slice(4), 'base64');
    if (s.toLowerCase().startsWith('hex:')) return Buffer.from(s.slice(4).trim(), 'hex');
    return Buffer.from(s, 'utf8');
  };

  const decodeB64 = (s) => {
    const clean = String(s ?? '').trim().replace(/-/g, '+').replace(/_/g, '/');
    return Buffer.from(clean, 'base64').toString('utf8');
  };

  const parseHeaders = (raw) => {
    if (!raw) return {};
    if (typeof raw === 'object') return raw;
    try { return JSON.parse(String(raw)); } catch { return {}; }
  };

  const doRequest = async (method, reqUrl, body, headersRaw) => {
    const hdrs = parseHeaders(headersRaw);
    if (httpResponder) {
      return httpResponder({ method, url: reqUrl, body, headers: hdrs });
    }
    const res = await fetch(reqUrl, {
      method,
      headers: hdrs,
      body: method === 'GET' || method === 'HEAD' ? undefined : body,
    });
    const text = await res.text();
    const outHeaders = {};
    res.headers.forEach((v, k) => { outHeaders[k] = v; });
    return { code: res.status, finalUrl: res.url || reqUrl, headers: outHeaders, body: text };
  };

  const parseElements = (rawHtml, baseUrl = '') => {
    const html = String(rawHtml ?? '');
    const elements = [];
    const openTagRe = /<([a-zA-Z0-9-]+)([^>]*)>/g;
    let m;
    while ((m = openTagRe.exec(html)) !== null) {
      const tag = m[1].toLowerCase();
      const attrRaw = m[2] || '';
      const selfClosing = attrRaw.trimEnd().endsWith('/');
      const afterOpen = m.index + m[0].length;
      let innerHtml = '';
      let outerHtml = m[0];
      if (!selfClosing) {
        const closeIdx = html.toLowerCase().indexOf(`</${tag}>`, afterOpen);
        if (closeIdx >= afterOpen) {
          innerHtml = html.slice(afterOpen, closeIdx);
          outerHtml = html.slice(m.index, closeIdx + tag.length + 3);
        }
      }
      const attrs = {};
      const attrRe = /([a-zA-Z0-9:-]+)\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s"'>/]+))/g;
      let am;
      while ((am = attrRe.exec(attrRaw)) !== null) {
        attrs[am[1].toLowerCase()] = am[2] ?? am[3] ?? am[4] ?? '';
      }
      const text = innerHtml.replace(/<[^>]+>/g, ' ').replace(/\s+/g, ' ').trim();
      const abs = (u) => {
        if (!u) return '';
        if (/^https?:\/\//i.test(u)) return u;
        if (u.startsWith('//')) return `https:${u}`;
        if (!baseUrl) return u;
        try { return new URL(u, baseUrl).toString(); } catch { return u; }
      };
      elements.push({
        tag,
        text,
        ownText: text,
        html: outerHtml,
        innerHtml,
        href: abs(attrs.href || ''),
        src: abs(attrs.src || attrs['data-src'] || ''),
        attrs,
        // Bornes dans le document source : elles permettent de savoir qui
        // contient qui, donc d'honorer les combinateurs descendants.
        __start: m.index,
        __end: m.index + outerHtml.length,
      });
    }
    return elements;
  };

  /**
   * Sélecteur CSS simplifié, calqué sur le sous-ensemble de Jsoup réellement
   * utilisé par les extensions : liste séparée par des virgules, balise, `#id`,
   * `.classe` et sélecteurs d'attribut (`[src]`, `[a=v]`, `[a*=v]`, `[a^=v]`,
   * `[a$=v]`). Seule la partie finale du sélecteur est évaluée : les
   * combinateurs descendants (`div a`) sont acceptés mais non vérifiés, ce qui
   * peut rendre des éléments que Jsoup écarterait.
   */
  const matchOneSelector = (el, selector) => {
    const leaf = selector.trim().split(/\s+(?![^[]*\])/).pop();
    if (!leaf) return false;
    const attrConditions = [];
    const base = leaf.replace(/\[([^\]]*)\]/g, (_, cond) => {
      attrConditions.push(cond);
      return '';
    });
    const m = /^([a-zA-Z0-9-]+|\*)?(?:#([a-zA-Z0-9_-]+))?((?:\.[a-zA-Z0-9_-]+)*)$/.exec(base);
    if (!m) return false;
    const [, tag, id, classesRaw] = m;
    if (tag && tag !== '*' && el.tag !== tag.toLowerCase()) return false;
    if (id && el.attrs.id !== id) return false;
    if (classesRaw) {
      const elClasses = String(el.attrs.class || '').split(/\s+/).filter(Boolean);
      if (!classesRaw.split('.').filter(Boolean).every((c) => elClasses.includes(c))) return false;
    }
    for (const cond of attrConditions) {
      const am = /^([a-zA-Z0-9:_-]+)(?:([*^$|~]?=)\s*(.*))?$/.exec(cond.trim());
      if (!am) return false;
      const [, attrName, op, rawValue] = am;
      const key = attrName.toLowerCase();
      if (!(key in el.attrs)) return false;
      if (!op) continue;
      const actual = String(el.attrs[key] ?? '');
      const want = String(rawValue ?? '').trim().replace(/^["']|["']$/g, '');
      if (op === '=' && actual !== want) return false;
      if (op === '*=' && !actual.includes(want)) return false;
      if (op === '^=' && !actual.startsWith(want)) return false;
      if (op === '$=' && !actual.endsWith(want)) return false;
      if (op === '~=' && !actual.split(/\s+/).includes(want)) return false;
      if (op === '|=' && actual !== want && !actual.startsWith(want + '-')) return false;
    }
    return true;
  };

  /**
   * Combinateur descendant (`.bloc a[href]`) : chaque partie a gauche doit
   * correspondre a un element qui CONTIENT le candidat. Sans cela le harnais
   * n'evalue que la partie finale et rend des elements que Jsoup ecarte —
   * un script correct passe alors pour casse, et un script casse pour correct.
   */
  const matchDescendant = (el, selector, all) => {
    const parts = selector.trim().split(/\s+(?![^[]*\])/).filter(Boolean);
    if (parts.length <= 1) return matchOneSelector(el, selector);
    if (!matchOneSelector(el, parts[parts.length - 1])) return false;
    let bound = el;
    for (let i = parts.length - 2; i >= 0; i--) {
      const ancestor = all.find(
        (c) => c !== bound && c.__start <= bound.__start && c.__end >= bound.__end && matchOneSelector(c, parts[i]),
      );
      if (!ancestor) return false;
      bound = ancestor;
    }
    return true;
  };

  const matchSelector = (el, css, all = []) =>
    String(css ?? '')
      .split(',')
      .map((s) => s.trim())
      .filter(Boolean)
      .some((s) => matchDescendant(el, s, all));

  const sandbox = {
    console,
    __settings: { ...settings },
    setting: (k, defVal) => (k in settings ? settings[k] : defVal),
    atob: (s) => decodeB64(s),
    btoa: (s) => Buffer.from(String(s ?? ''), 'utf8').toString('base64'),
    encodeUrl: (s) => encodeURIComponent(String(s ?? '')),
    decodeUrl: (s) => decodeURIComponent(String(s ?? '')),
    http: {
      get: async (url, h) => (await doRequest('GET', url, null, h)).body,
      post: async (url, b, h) => (await doRequest('POST', url, b, h)).body,
      request: async (m, url, b, h) => (await doRequest(m || 'GET', url, b, h)).body,
      getFull: async (url, h) => JSON.stringify(await doRequest('GET', url, null, h)),
      postFull: async (url, b, h) => JSON.stringify(await doRequest('POST', url, b, h)),
      cookies: () => '{}',
    },
    html: {
      absUrl: (base, rel) => {
        if (!rel) return '';
        if (/^https?:\/\//i.test(rel)) return rel;
        if (rel.startsWith('//')) return `https:${rel}`;
        try { return new URL(rel, base).toString(); } catch { return rel; }
      },
      select: (raw, css, base = '') => { const all = parseElements(raw, base); return JSON.stringify(all.filter((e) => matchSelector(e, css, all))); },
      selectFirst: (raw, css, base = '') => { const all = parseElements(raw, base); return JSON.stringify(all.find((e) => matchSelector(e, css, all)) || null); },
      text: (raw, css = '') => {
        const list = parseElements(raw);
        if (!css) return String(raw ?? '').replace(/<[^>]+>/g, ' ').replace(/\s+/g, ' ').trim();
        return (list.find((e) => matchSelector(e, css, list)) || {}).text || '';
      },
      attr: (raw, css, attrName, base = '') => {
        const all = parseElements(raw, base);
        const found = all.find((e) => matchSelector(e, css, all));
        if (!found) return '';
        if (attrName === 'href') return found.href;
        if (attrName === 'src') return found.src;
        return found.attrs[String(attrName).toLowerCase()] || '';
      },
    },
    crypto: {
      btoa: (s) => Buffer.from(String(s ?? ''), 'utf8').toString('base64'),
      atob: (s) => decodeB64(s),
      b64UrlDecode: (s) => decodeB64(s),
      urlEncode: (s) => encodeURIComponent(String(s ?? '')),
      urlDecode: (s) => decodeURIComponent(String(s ?? '')),
      md5: (s) => crypto.createHash('md5').update(String(s ?? ''), 'utf8').digest('hex'),
      sha256: (s) => crypto.createHash('sha256').update(String(s ?? ''), 'utf8').digest('hex'),
      hmacSha256: (k, d) => crypto.createHmac('sha256', toBytes(k)).update(String(d ?? ''), 'utf8').digest('hex'),
      aesCbcDecrypt: (cipherB64, keyStr, ivStr) => {
        try {
          const k = toBytes(keyStr);
          const iv = ivStr ? toBytes(ivStr) : Buffer.alloc(16, 0);
          const algo = k.length === 32 ? 'aes-256-cbc' : k.length === 24 ? 'aes-192-cbc' : 'aes-128-cbc';
          const decipher = crypto.createDecipheriv(algo, k, iv);
          return Buffer.concat([decipher.update(Buffer.from(cipherB64, 'base64')), decipher.final()]).toString('utf8');
        } catch { return ''; }
      },
      aesGcmDecrypt: (cipherB64, keyStr, ivStr, tagBits = 128) => {
        try {
          const raw = Buffer.from(cipherB64, 'base64');
          const tagLen = Math.floor(Number(tagBits) / 8);
          const data = raw.subarray(0, raw.length - tagLen);
          const tag = raw.subarray(raw.length - tagLen);
          const k = toBytes(keyStr);
          const algo = k.length === 32 ? 'aes-256-gcm' : k.length === 24 ? 'aes-192-gcm' : 'aes-128-gcm';
          const decipher = crypto.createDecipheriv(algo, k, toBytes(ivStr));
          decipher.setAuthTag(tag);
          return Buffer.concat([decipher.update(data), decipher.final()]).toString('utf8');
        } catch { return ''; }
      },
    },
    extractors: {
      resolve: async (url, referer) => JSON.stringify(await extractorResolver(url, referer)),
      hosts: async () => JSON.stringify(await extractorHosts()),
    },
  };

  sandbox.dom = (rawHtml, baseUrl = '') => ({
    select: (css) => JSON.parse(sandbox.html.select(rawHtml, css, baseUrl)),
    first: (css) => JSON.parse(sandbox.html.selectFirst(rawHtml, css, baseUrl)),
    text: (css = '') => sandbox.html.text(rawHtml, css),
    attr: (css, attrName) => sandbox.html.attr(rawHtml, css, attrName, baseUrl),
    absUrl: (rel) => sandbox.html.absUrl(baseUrl, rel),
  });

  vm.createContext(sandbox);
  return {
    runScript(scriptSource) {
      vm.runInContext(scriptSource, sandbox);
      return sandbox;
    },
  };
}
