# JavaScript extension runtime bridge

JavaScript providers run in QuickJS and use host capabilities rather than Android APIs directly.

## Rendered pages

```javascript
const html = await http.getRendered(url, headersJson?, waitMs?)
const responseJson = await http.getRenderedFull(url, headersJson?, waitMs?)
```

The host loads an HTTP(S) GET page in a disposable WebView, waits for page JavaScript, and returns the live DOM. `waitMs` is bounded to 500–15,000 ms. Calls are serialized to limit memory use. File/content access is disabled and DOM output is capped at four million characters. If rendering is unavailable, the host falls back to native HTTP.

Use native `http.get` first. Render only pages whose useful DOM is built client-side; it is significantly more expensive.

## Shared cookies

```javascript
const currentJson = http.cookies("https://example.com/")
const accepted = http.setCookies("https://example.com/", JSON.stringify({ consent: "yes" }))
```

Cookies are shared by WebView and native HTTP. `setCookies` accepts simple name/value pairs only. The host validates names and values and does not accept cookie-attribute injection.

## Cryptography

```javascript
const encoded = crypto.b64UrlEncode("text")
const cipherBase64 = crypto.aesCbcEncrypt(plain, key, iv)

const pair = JSON.parse(crypto.generateP256KeyPair())
const signature = crypto.ecdsaSignP256(pair.privateKey, nonce, "raw")
const publicKey = crypto.publicKeyP256(pair.privateKey)
```

P-256 private keys are URL-safe Base64 PKCS#8 values by default. `ecdsaSignP256` returns URL-safe Base64 and supports `raw` (`r || s`, 64 bytes) or `der`. `publicKeyP256` returns URL-safe Base64 SPKI. A raw 32-byte scalar may be supplied with a `b64:` or `hex:` prefix.
