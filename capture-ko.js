// 16 또는 24 kHz 모노, 800 샘플 단위. 출력은 무음이다.
class CaptureKo extends AudioWorkletProcessor {
 constructor(){
  super();
  this.samples=new Int16Array(800);
  this.offset=0;
 }
 process(inputs){
  const channel=inputs[0]?.[0];
  if(channel)for(const sample of channel){
   this.samples[this.offset++]=Math.round(Math.min(1,Math.max(-1,sample))*32767);
   if(this.offset===800){
    this.port.postMessage(this.samples,[this.samples.buffer]);
    this.samples=new Int16Array(800);
    this.offset=0;
   }
  }
  return true;
 }
}
registerProcessor('capture-ko',CaptureKo);
