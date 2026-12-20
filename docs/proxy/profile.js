// Modified in the lovingfrank fork, 2026. See NOTICE and docs/FORK.md.
import { SERVICE_UUID, KEY_UUID, TOKEN_UUID, STATUS_UUID, sealToken, chunks } from '../token/token-crypto.js';

const protocols = new Set(['http', 'https', 'socks5']);

export function validateProfile(profile) {
  if (!protocols.has(profile.type)) throw new Error('profile_type_invalid');
  if (typeof profile.host !== 'string' || !profile.host.trim() || profile.host.length > 253 ||
      /[\s/\\@?#\u0000-\u001f]/u.test(profile.host)) throw new Error('profile_host_invalid');
  if (!Number.isInteger(profile.port) || profile.port < 1 || profile.port > 65535) throw new Error('profile_port_invalid');
  for (const field of ['username', 'password']) {
    if (typeof profile[field] !== 'string' || /[\r\n]/u.test(profile[field])) throw new Error('profile_credentials_invalid');
  }
  const clean = { type: profile.type, host: profile.host.trim().replace(/^\[|\]$/g, ''),
    port: profile.port, username: profile.username, password: profile.password };
  if (new TextEncoder().encode(JSON.stringify(clean)).length > 400) throw new Error('profile_too_large');
  return clean;
}

export function parseProxyUri(text) {
  let url;
  try { url = new URL(text.trim()); } catch { throw new Error('profile_link_invalid'); }
  const type = url.protocol === 'socks:' ? 'socks5' : url.protocol.slice(0, -1);
  if (url.search || url.hash || (url.pathname && url.pathname !== '/')) throw new Error('profile_link_invalid');
  try {
    return validateProfile({ type, host: url.hostname.replace(/^\[|\]$/g, ''),
      port: Number(url.port || (type === 'https' ? 443 : type === 'http' ? 80 : 1080)),
      username: decodeURIComponent(url.username), password: decodeURIComponent(url.password) });
  } catch (error) {
    if (error instanceof URIError) throw new Error('profile_link_invalid');
    throw error;
  }
}

/** A send succeeds only after the watch reports that the user saved the profile. */
export async function transferProfile(profile, { bluetooth, signal, onState = () => {},
  timeoutMs = 90000, pollMs = 250, seal = sealToken } = {}) {
  const payload = JSON.stringify(validateProfile(profile));
  if (!bluetooth) throw new Error('bluetooth_unsupported');
  if (signal?.aborted) throw new Error('cancelled');
  onState('choosing');
  const device = await bluetooth.requestDevice({ filters: [{ services: [SERVICE_UUID] }] });
  let rejectStop;
  const stopped = new Promise((_, reject) => { rejectStop = reject; });
  stopped.catch(() => {});
  const cancel = () => rejectStop(new Error('cancelled'));
  const disconnected = () => rejectStop(new Error('device_disconnected'));
  signal?.addEventListener('abort', cancel, { once: true });
  device.addEventListener('gattserverdisconnected', disconnected);
  const timer = setTimeout(() => rejectStop(new Error('transfer_timeout')), timeoutMs);
  const step = promise => Promise.race([promise, stopped]);
  try {
    if (signal?.aborted) throw new Error('cancelled');
    onState('connecting');
    const server = await step(device.gatt.connect());
    onState('reading_key');
    const service = await step(server.getPrimaryService(SERVICE_UUID));
    const key = await step(service.getCharacteristic(KEY_UUID));
    const target = await step(service.getCharacteristic(TOKEN_UUID));
    const status = await step(service.getCharacteristic(STATUS_UUID));
    const value = await step(key.readValue());
    const publicKey = new Uint8Array(value.buffer, value.byteOffset, value.byteLength);
    onState('encrypting');
    const message = await step(seal(publicKey, payload));
    onState('sending');
    for (const part of chunks(message)) await step(target.writeValueWithResponse(part));
    let confirmed = false;
    while (true) {
      const result = new TextDecoder().decode(await step(status.readValue()));
      if (result === 'saved') { onState('saved'); return; }
      if (result === 'invalid') throw new Error('profile_rejected');
      if (result === 'cancelled') throw new Error('cancelled_on_watch');
      if (result === 'confirm' && !confirmed) { confirmed = true; onState('confirm'); }
      await step(new Promise(resolve => setTimeout(resolve, pollMs)));
    }
  } finally {
    clearTimeout(timer);
    signal?.removeEventListener('abort', cancel);
    device.removeEventListener('gattserverdisconnected', disconnected);
    device.gatt?.disconnect();
  }
}
