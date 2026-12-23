// 화면에 파일 패널이 없는 경우에도 이번 요청 이후의 콜백만 수집한다.
async function trial(address,uuid,listOnly) {
  const ui=window.MamaGlasses, bridge=window.MyAI;
  if (!ui?.note || !ui?.files || !bridge) throw Error('안경 인터페이스 없음');
  const original={note:ui.note,files:ui.files}, notes=[];
  let names=null, saved='';
  ui.note=function(text){notes.push(String(text));return original.note.call(this,text)};
  ui.files=function(json){names=typeof json==='string'?JSON.parse(json):json;return original.files.call(this,json)};
  async function step(action,ready,seconds) {
    let i=notes.length;
    action();
    const end=Date.now()+seconds*1000;
    while (Date.now()<end) {
      while (i<notes.length) {
        const n=notes[i++];
        if (n==='명령을 보내지 못했습니다') continue; // 앱이 아직 재시도할 수 있다.
        if (/실패|못했습니다|없습니다|오류|거부했습니다|시간 초과|미확인|먼저 중지/.test(n)) throw Error(n);
        if (ready(n)) return;
      }
      if (ready('')) return;
      await new Promise(resolve=>setTimeout(resolve,200));
    }
    throw Error('단계 응답 시간 초과');
  }
  try {
    await step(()=>bridge.glassesFileConnect(address,uuid),n=>/^안경 연결됨/.test(n),12);
    await new Promise(resolve=>setTimeout(resolve,400)); // GATT 알림 구독 완료 여유
    await step(()=>bridge.glassesTransfer(),n=>/^안경 Wi-Fi 주소 · (?:\d+\.){3}\d+$/.test(n),50);
    await step(()=>bridge.glassesList(),()=>Array.isArray(names),15);
    if (listOnly) return {notes,count:names.length};
    const pick=names.filter(n=>/^[\w .()-]+\.(?:jpe?g|png)$/i.test(n)).sort().at(-1);
    if (!pick) throw Error('목록에서 사진을 찾지 못했습니다');
    await step(()=>bridge.glassesDownload(pick),n=>n==='안경 파일 저장 · Pictures/MaMa-AI/'+pick,30);
    saved=pick;
    return {notes,saved,count:names.length};
  } catch(e) {return {notes,error:e.message}}
  finally {Object.assign(ui,original)}
}

module.exports={trial};
