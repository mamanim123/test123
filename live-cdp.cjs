const {execFileSync} = require('node:child_process');
const fs = require('node:fs');
const path = require('node:path');
const pkg = 'app.glasses.voice.fieldtest';

function liveTarget(requested) {
  const adb = process.env.ADB || (process.platform === 'win32' && process.env.LOCALAPPDATA
    ? path.join(process.env.ANDROID_HOME || path.join(process.env.LOCALAPPDATA,'Android','Sdk'),'platform-tools','adb.exe')
    : 'adb');
  const run = (...args) => execFileSync(adb,args,{encoding:'utf8',timeout:10000}).trim();
  const serial = run('get-serialno');
  const pid = run('shell','pidof',pkg);
  if (!/^\d+$/.test(pid)) throw Error('Live 앱을 먼저 실행하세요.');
  const version = run('shell','dumpsys','package',pkg).match(/versionCode=(\d+)/)?.[1];
  const latest = fs.readFileSync(path.join(__dirname,'glasses-android','version-code.txt'),'utf8').trim();
  if (!version || version!==latest) throw Error('Live 설치 버전 '+version+' / 최신 빌드 '+latest);
  const ports = run('forward','--list').split(/\r?\n/).map(l=>l.trim().split(/\s+/))
    .filter(([id,port,socket])=>id===serial && /^tcp:\d+$/.test(port) && socket==='localabstract:webview_devtools_remote_'+pid)
    .map(([,port])=>'http://127.0.0.1:'+port.slice(4));
  if (!ports.length || (requested && !ports.includes(requested))) throw Error('포워딩이 최신 Live PID와 일치하지 않습니다.');
  return requested || ports[0];
}

function livePage(pages) {
  const matches=pages.filter(p=>p.type==='page' && p.webSocketDebuggerUrl && /dashboard\.html(?:$|[?#])/.test(p.url));
  if (matches.length!==1) throw Error('Live 대시보드 수 확인 필요 · '+matches.length);
  return matches[0];
}
module.exports={liveTarget,livePage};
