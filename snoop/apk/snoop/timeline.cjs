// node timeline.cjs FILE 10:58:17 8 [--handle ACL]
// 기기마다 기록 시각대가 다를 수 있으므로 실제 로그와 대조한 덤프 시각을 입력한다.
const {info,load}=require('./bc.cjs');
const {snapshot,transfer}=info;
const shutter=Buffer.from(snapshot.shutter);
const request=Buffer.from(transfer.command);

function timeline(frames,center,radius) {
  if (!/^(?:[01]\d|2[0-3]):[0-5]\d:[0-5]\d$/.test(center) ||
      !Number.isFinite(radius) || radius<0 || radius>43200) throw Error('HH:MM:SS 및 전후 초 범위를 확인하세요.');
  const [h,m,s]=center.split(':').map(Number);
  const target=h*3600+m*60+s;
  const last=new Map(), rows=[];
  for (const f of frames) {
    const key=f.aclHandle+'/'+f.epoch;
    const tx=f.dir==='S', control=f.cmd===snapshot.control;
    if (tx && control && f.payload.equals(shutter)) last.set(key,f.ts);
    const delta=Math.abs((f.ts%86400)-target);
    if (Math.min(delta,86400-delta)>radius) continue;
    const line=[new Date(f.ts*1000).toISOString().slice(0,-1),f.i,'ACL='+f.aclHandle,
      f.dir,'cmd='+f.cmd.toString(16),'len='+f.payload.length];
    if (tx && control && f.payload.equals(shutter)) line.push('촬영 요청');
    else if (control && f.payload.subarray(0,request.length).equals(request))
      line.push(tx?'파일 전송 요청':'파일 전송 응답');
    else if (!tx && f.cmd===snapshot.report) {
      const gap=f.ts-last.get(key);
      line.push('알림',f.payload.subarray(0,8).toString('hex'),
        gap>=0 && gap<=10?'촬영 요청 후 '+gap.toFixed(3)+'초':'10초 내 선행 촬영 요청 없음');
    }
    rows.push(line.join(' '));
  }
  return rows;
}
if (require.main===module) {
  const args=process.argv.slice(2);
  for (const row of timeline(load(args),args[1],Number(args[2]??5))) console.log(row);
}
module.exports={timeline};
