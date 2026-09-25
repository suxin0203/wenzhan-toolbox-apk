// 远程配置场景测试服务器：/config?mode=xxx 返回对应场景 JSON
const http = require('http');
const url = require('url');

const scenarios = {
  normal: {
    appEnabled: true, disabledMessage: '',
    update: { versionCode: 1, versionName: '0.1.1', forceUpdate: false, downloadUrl: '', updateLog: '' },
    popup: { enabled: false, id: '', title: '', content: '', buttonText: '知道了', once: true },
  },
  popup: {
    appEnabled: true, disabledMessage: '',
    update: { versionCode: 1, versionName: '0.1.1', forceUpdate: false, downloadUrl: '', updateLog: '' },
    popup: { enabled: true, id: 'test-001', title: '测试公告', content: '这是一条远程公告\n第二行内容', buttonText: '知道了', once: true },
  },
  update: {
    appEnabled: true, disabledMessage: '',
    update: { versionCode: 99, versionName: '9.9.9', forceUpdate: false, downloadUrl: 'https://example.com/app.apk', updateLog: '新版本测试\n第二行' },
    popup: { enabled: false, id: '', title: '', content: '', buttonText: '知道了', once: true },
  },
  force: {
    appEnabled: true, disabledMessage: '',
    update: { versionCode: 99, versionName: '9.9.9', forceUpdate: true, downloadUrl: 'https://example.com/app.apk', updateLog: '重要更新，必须升级' },
    popup: { enabled: false, id: '', title: '', content: '', buttonText: '知道了', once: true },
  },
  disabled: {
    appEnabled: false, disabledMessage: '该版本已被远程停用，请联系作者',
    update: { versionCode: 1, versionName: '0.1.1', forceUpdate: false, downloadUrl: '', updateLog: '' },
    popup: { enabled: false, id: '', title: '', content: '', buttonText: '知道了', once: true },
  },
};

http.createServer((req, res) => {
  const fs2 = require('fs');
  let mode = 'normal';
  try { mode = fs2.readFileSync('D:/WenzhanToolbox/.scenario', 'utf8').trim(); } catch (e) {}
  if (!scenarios[mode]) mode = 'normal';
  const body = JSON.stringify(scenarios[mode]);
  console.log(new Date().toISOString(), 'mode=' + mode);
  res.writeHead(200, { 'Content-Type': 'application/json; charset=utf-8' });
  res.end(body);
}).listen(18080, () => console.log('scenario server on 18080'));
