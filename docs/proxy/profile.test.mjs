// Modified in the lovingfrank fork, 2026. See NOTICE and docs/FORK.md.
import test from 'node:test';
import assert from 'node:assert/strict';
import { parseProxyUri, validateProfile, transferProfile } from './profile.js';
import { KEY_UUID, TOKEN_UUID, STATUS_UUID } from '../token/token-crypto.js';

const profile = { type: 'http', host: 'proxy.example.com', port: 8080, username: '', password: '' };
function fakeWatch(states, options = {}) {
  const device = new EventTarget();
  const writes = [];
  let reads = 0;
  let disconnects = 0;
  const backing = new Uint8Array(70).fill(0);
  backing[3] = 4;
  const characteristics = {
    [KEY_UUID]: { readValue: async () => new DataView(backing.buffer, 3, 65) },
    [TOKEN_UUID]: { writeValueWithResponse: async part => { writes.push(part); } },
    [STATUS_UUID]: { readValue: async () => {
      if (options.disconnect) { device.dispatchEvent(new Event('gattserverdisconnected')); }
      const state = states[Math.min(reads++, states.length - 1)];
      return new DataView(new TextEncoder().encode(state).buffer);
    } }
  };
  device.gatt = {
    connect: async () => ({ getPrimaryService: async () => ({ getCharacteristic: async uuid => characteristics[uuid] }) }),
    disconnect: () => { disconnects++; device.dispatchEvent(new Event('gattserverdisconnected')); }
  };
  return {
    bluetooth: { requestDevice: async () => device },
    seal: async key => { assert.equal(key.length, 65); assert.equal(key[0], 4); return new Uint8Array([1, 2, 3]); },
    writes, disconnects: () => disconnects
  };
}

test('imports encoded credentials and explicit HTTP port', () => {
  assert.deepEqual(parseProxyUri('http://a%40b:p%3Ass@proxy.example.com:7890'),
    { ...profile, port: 7890, username: 'a@b', password: 'p:ss' });
});
test('imports bracketed IPv6 SOCKS profile without losing the address', () => {
  assert.deepEqual(parseProxyUri('socks5://[2001:db8::1]:1080'), { ...profile, type: 'socks5', host: '2001:db8::1', port: 1080 });
});
test('requires an integer port and rejects embedded paths or line breaks', () => {
  assert.throws(() => validateProfile({ ...profile, port: 1.5 }), /profile_port_invalid/);
  assert.throws(() => parseProxyUri('http://proxy.example.com/a'), /profile_link_invalid/);
  assert.throws(() => validateProfile({ ...profile, password: 'a\nb' }), /profile_credentials_invalid/);
});
test('enforces the transfer byte limit with multibyte credentials', () => {
  assert.throws(() => validateProfile({ ...profile, password: '密'.repeat(150) }), /profile_too_large/);
});
test('does not report success for receipt until the watch confirms saving', async () => {
  const watch = fakeWatch(['confirm', 'confirm', 'saved']);
  const states = [];
  await transferProfile(profile, { ...watch, pollMs: 1, onState: state => states.push(state) });
  assert.deepEqual(states, ['choosing', 'connecting', 'reading_key', 'encrypting', 'sending', 'confirm', 'saved']);
  assert.equal(watch.writes.length, 1);
  assert.equal(watch.disconnects(), 1);
});
test('receiving alone times out instead of claiming that the profile was saved', async () => {
  const watch = fakeWatch(['confirm']);
  const states = [];
  await assert.rejects(transferProfile(profile, { ...watch, pollMs: 1, timeoutMs: 25, onState: state => states.push(state) }), /transfer_timeout/);
  assert.ok(!states.includes('saved'));
  assert.equal(watch.disconnects(), 1);
});
test('watch rejection and cancellation both finish without a success state', async () => {
  for (const [state, error] of [['invalid', 'profile_rejected'], ['cancelled', 'cancelled_on_watch']]) {
    const watch = fakeWatch([state]);
    await assert.rejects(transferProfile(profile, { ...watch, pollMs: 1 }), new RegExp(error));
    assert.equal(watch.disconnects(), 1);
  }
});
test('Bluetooth loss is detected and the connection is cleaned up', async () => {
  const watch = fakeWatch(['ready'], { disconnect: true });
  await assert.rejects(transferProfile(profile, { ...watch }), /device_disconnected/);
  assert.equal(watch.disconnects(), 1);
});
test('user cancellation interrupts waiting for confirmation', async () => {
  const watch = fakeWatch(['confirm']);
  const controller = new AbortController();
  await assert.rejects(transferProfile(profile, { ...watch, pollMs: 1, signal: controller.signal,
    onState: state => { if (state === 'confirm') controller.abort(); } }), /cancelled/);
  assert.equal(watch.disconnects(), 1);
});
test('malformed or unsupported profiles never open a Bluetooth chooser', async () => {
  let chosen = false;
  await assert.rejects(transferProfile({ ...profile, type: 'ftp' }, { bluetooth: { requestDevice: () => { chosen = true; } } }), /profile_type_invalid/);
  assert.equal(chosen, false);
});
