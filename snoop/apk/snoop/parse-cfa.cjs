// node parse-cfa.cjs FILE [--handle ACL] [--att ATT] [--all]
const {parse,handle}=require('./att.cjs');
const args=process.argv.slice(2);
const acl=handle(args,'--handle'), att=handle(args,'--att');
const log=parse(require('node:fs').readFileSync(args[0]));
const selected=log.frames.filter(f=>(acl===null||acl===f.aclHandle)&&(att===null||att===f.attHandle));
const hex=n=>n===null?'-':'0x'+n.toString(16);
const groups=new Map(), patterns=new Map();
console.log('records='+log.records+' attFrames='+log.frames.length+' selected='+selected.length+
  ' joined='+log.joined+' incompleteACL='+log.incomplete);
if (log.records) console.log('time span:',new Date(log.first*1000).toISOString(),'~',new Date(log.last*1000).toISOString());
for (const f of selected) {
  const key='ACL='+hex(f.aclHandle)+' ATT='+hex(f.attHandle)+' '+f.dir+' '+f.name;
  const line=key+' '+f.value.toString('hex');
  groups.set(key,(groups.get(key)||0)+1);
  patterns.set(line,(patterns.get(line)||0)+1);
  if (args.includes('--all')) console.log(f.i,'+'+(f.ts-log.first).toFixed(6)+'s',line);
}
for (const [title,map,limit] of [['핸들별 요약',groups,groups.size],['값 패턴 상위 60',patterns,60]]) {
  console.log('## '+title);
  for (const [k,n] of [...map].sort((a,b)=>b[1]-a[1]).slice(0,limit)) console.log(n,k.slice(0,160));
}
