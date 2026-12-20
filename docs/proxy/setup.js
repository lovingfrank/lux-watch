// Modified in the lovingfrank fork, 2026. See NOTICE and docs/FORK.md.
import { parseProxyUri, validateProfile, transferProfile } from './profile.js';
const el = id => document.getElementById(id);
const messages = {
  'zh-CN': {
    title: 'Lux Watch 代理设置', language: '语言', instructions: '手表打开“语言与代理”，点击“从手机接收”。在 Android Chrome 中选择手表并发送，再到手表核对和保存。',
    importHeading: '导入配置', uriLabel: '代理链接', import: '导入链接', scan: '扫描二维码', stopCamera: '停止扫码', profileHeading: '代理配置',
    protocol: '协议', https: 'HTTPS（代理端 TLS）', host: '服务器', port: '端口', username: '用户名（可选）', password: '密码（可选）',
    httpsHint: 'HTTP 可以访问 HTTPS 网站。HTTPS 模式还要求代理服务器自身支持 TLS。', send: '发送到手表', cancel: '取消发送',
    privacy: '配置只在浏览器内处理，并通过蓝牙加密发送。此页面不会上传或记住你的代理密码。',
    imported: '已导入，请核对服务器和端口。', scanning: '请将二维码放入摄像头画面。', scan_timeout: '扫码超时，请重新扫描或粘贴代理链接。',
    scan_stopped: '已停止扫码。', scan_unsupported: '此浏览器不支持二维码识别，请粘贴代理链接或手动填写。',
    choosing: '请选择手表。', connecting: '正在连接手表…', sending: '正在加密发送配置…',
    reading_key: '正在读取手表配置服务…', encrypting: '正在准备加密配置…',
    OperationError: '加密或蓝牙操作失败，请重新开启手表接收后重试。', DataError: '手表返回的数据格式无效，请重新连接。',
    confirm: '已送达，等待你在手表核对并点击“保存配置”。', saved: '手表已确认保存配置，可以关闭页面。',
    profile_type_invalid: '不支持的代理协议。', profile_host_invalid: '请检查服务器地址。', profile_port_invalid: '端口必须为 1 到 65535 的整数。',
    profile_credentials_invalid: '用户名或密码不能包含换行。', profile_too_large: '配置过长，请缩短服务器名称或凭据。',
    profile_link_invalid: '代理链接无效，请检查协议和字段。', profile_rejected: '手表拒绝了配置，请检查后重新发送。',
    bluetooth_unsupported: '请使用支持蓝牙的 Android Chrome，并通过 HTTPS 打开页面。',
    device_disconnected: '蓝牙连接已断开，尚未收到保存确认。请在手表检查配置后重试。',
    transfer_timeout: '等待保存确认超时，请在手表检查配置后重试。', cancelled: '发送已取消，尚未确认保存。',
    cancelled_on_watch: '已在手表取消保存。', NotFoundError: '未选择设备或摄像头不可用。',
    NotAllowedError: '访问被拒绝，请检查蓝牙或摄像头权限。', SecurityError: '浏览器阻止了访问，请通过 HTTPS 打开并检查权限。',
    NetworkError: '蓝牙连接失败，请重新打开手表接收页面后重试。', unknown: '操作失败，请检查权限、连接和配置后重试。'
  },
  en: {
    title: 'Lux Watch proxy setup', language: 'Language', instructions: 'On the watch open Language and proxy, then Receive from phone. Select the watch in Android Chrome, send, then review and save on the watch.',
    importHeading: 'Import a profile', uriLabel: 'Proxy URL', import: 'Import URL', scan: 'Scan QR code', stopCamera: 'Stop scanning', profileHeading: 'Proxy profile',
    protocol: 'Protocol', https: 'HTTPS (TLS to proxy)', host: 'Server', port: 'Port', username: 'Username (optional)', password: 'Password (optional)',
    httpsHint: 'HTTP can reach HTTPS sites. HTTPS mode also requires TLS support on the proxy server.', send: 'Send to watch', cancel: 'Cancel transfer',
    privacy: 'Your profile is processed in this browser and encrypted for Bluetooth transfer. This page does not upload or remember your proxy password.',
    imported: 'Imported. Check the server and port.', scanning: 'Point the camera at the QR code.', scan_timeout: 'Scan timed out. Try again or paste a proxy URL.',
    scan_stopped: 'Scanning stopped.', scan_unsupported: 'QR detection is unavailable. Paste a proxy URL or enter the fields.',
    choosing: 'Select your watch.', connecting: 'Connecting to the watch…', sending: 'Encrypting and sending the profile…',
    reading_key: 'Reading the watch configuration service…', encrypting: 'Preparing the encrypted profile…',
    OperationError: 'Encryption or Bluetooth failed. Reopen watch reception and retry.', DataError: 'Invalid data from the watch. Reconnect and retry.',
    confirm: 'Delivered. Review the profile and tap Save configuration on the watch.', saved: 'The watch confirmed the profile was saved. You can close this page.',
    profile_type_invalid: 'Unsupported proxy protocol.', profile_host_invalid: 'Check the server address.', profile_port_invalid: 'Port must be an integer from 1 to 65535.',
    profile_credentials_invalid: 'Credentials cannot contain line breaks.', profile_too_large: 'The profile is too long. Shorten the server name or credentials.',
    profile_link_invalid: 'Invalid proxy URL. Check the protocol and fields.', profile_rejected: 'The watch rejected this profile. Check it and send again.',
    bluetooth_unsupported: 'Use Android Chrome with Bluetooth support and open this page over HTTPS.',
    device_disconnected: 'Bluetooth disconnected before a save acknowledgement. Check the profile on the watch before retrying.',
    transfer_timeout: 'Save acknowledgement timed out. Check the watch before retrying.', cancelled: 'Transfer cancelled. Saving has not been confirmed.',
    cancelled_on_watch: 'Saving was cancelled on the watch.', NotFoundError: 'No device selected, or camera unavailable.',
    NotAllowedError: 'Access denied. Check Bluetooth or camera permissions.', SecurityError: 'The browser blocked access. Use HTTPS and check permissions.',
    NetworkError: 'Bluetooth failed. Reopen the receive screen on the watch and retry.', unknown: 'The operation failed. Check permissions, connection and profile.'
  }
};
let statusKey = '';
let transferController;
let cameraController;
let stream;
function show(key) { statusKey = key; el('status').textContent = messages[el('language').value][key] || messages[el('language').value].unknown; el('status').scrollIntoView({ block: 'nearest' }); }
function render() {
  const language = el('language').value;
  document.documentElement.lang = language;
  for (const node of document.querySelectorAll('[data-label]')) node.textContent = messages[language][node.dataset.label];
  document.title = messages[language].title;
  if (statusKey) show(statusKey);
}
el('language').value = navigator.language?.toLowerCase().startsWith('zh') ? 'zh-CN' : 'en';
el('language').addEventListener('change', render);
render();
function populate(profile) { for (const key of ['type', 'host', 'port', 'username', 'password']) el(key).value = profile[key]; }
el('import').addEventListener('click', () => {
  try { populate(parseProxyUri(el('uri').value)); el('uri').value = ''; show('imported'); }
  catch (error) { show(error.message); }
});
function stopCamera() {
  cameraController?.abort();
  stream?.getTracks().forEach(track => track.stop());
  el('camera').srcObject = null;
}
el('stop-camera').addEventListener('click', () => { stopCamera(); show('scan_stopped'); });
el('scan').addEventListener('click', async () => {
  const controller = new AbortController();
  cameraController = controller;
  el('scan').disabled = true;
  el('stop-camera').hidden = false;
  try {
    if (!('BarcodeDetector' in window) || !navigator.mediaDevices) throw new Error('scan_unsupported');
    if (BarcodeDetector.getSupportedFormats && !(await BarcodeDetector.getSupportedFormats()).includes('qr_code')) throw new Error('scan_unsupported');
    const detector = new BarcodeDetector({ formats: ['qr_code'] });
    stream = await navigator.mediaDevices.getUserMedia({ video: { facingMode: 'environment' }, audio: false });
    if (controller.signal.aborted) return;
    const video = el('camera'); video.hidden = false; video.srcObject = stream; await video.play();
    show('scanning');
    const deadline = Date.now() + 30000;
    while (!controller.signal.aborted && Date.now() < deadline) {
      const codes = await detector.detect(video);
      if (controller.signal.aborted) return;
      if (codes.length) { populate(parseProxyUri(codes[0].rawValue)); show('imported'); return; }
      await new Promise(resolve => setTimeout(resolve, 200));
    }
    if (!controller.signal.aborted) show('scan_timeout');
  } catch (error) { if (!controller.signal.aborted) show(messages[el('language').value][error.message] ? error.message : error.name); }
  finally { stopCamera(); cameraController = null; el('camera').hidden = true; el('stop-camera').hidden = true; el('scan').disabled = !!transferController; }
});
el('profile').addEventListener('submit', async event => {
  event.preventDefault();
  if (transferController) return;
  stopCamera();
  const controller = new AbortController();
  transferController = controller;
  try {
    const profile = validateProfile({ type: el('type').value, host: el('host').value.trim(), port: Number(el('port').value),
      username: el('username').value, password: el('password').value });
    el('fields').disabled = true; el('cancel').hidden = false; el('import').disabled = true; el('scan').disabled = true;
    await transferProfile(profile, { bluetooth: navigator.bluetooth, signal: controller.signal, onState: show });
    el('password').value = ''; el('uri').value = '';
  } catch (error) { show(messages[el('language').value][error.message] ? error.message : error.name); }
  finally { transferController = null; el('fields').disabled = false; el('cancel').hidden = true; el('import').disabled = false; el('scan').disabled = !!transferController; }
});
el('cancel').addEventListener('click', () => transferController?.abort());
window.addEventListener('pagehide', () => { transferController?.abort(); stopCamera(); el('password').value = ''; el('uri').value = ''; });
document.addEventListener('visibilitychange', () => { if (document.hidden) stopCamera(); });
