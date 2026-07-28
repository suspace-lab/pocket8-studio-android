(function(root,factory){const api=factory();if(typeof module==='object'&&module.exports)module.exports=api;else root.PixtridgeAudioIR=api;})(typeof globalThis!=='undefined'?globalThis:this,function(){
'use strict';
const clone=value=>JSON.parse(JSON.stringify(value));
const clamp=(value,min,max)=>Math.max(min,Math.min(max,value|0));
const audio=resources=>resources?.audio||null;
const profile=resources=>audio(resources)?.sfx?.profile?.id||'pico8-compatible';
const bank=(document,id=0)=>(document?.banks||[]).find(item=>item.id===id);
const item=(items,id)=>(items||[]).find(value=>value.id===id);
const lane=(sound,name,count,unit,fill=0)=>{
  const existing=sound.lanes?.[name];
  if(existing)return existing;
  return{unit,values:Array(count).fill(fill),loop:null};
};
function picoSpeed(rate){
  for(let speed=1;speed<=255;speed++)if(rate?.numerator*183*speed===22050*rate?.denominator)return speed;
  return 16;
}
function ticSpeed(rate){
  for(let speed=-4;speed<=3;speed++){
    const n=speed>0?60*(1+speed):60,d=speed>0?1:1-speed;
    if(rate?.numerator*d===n*rate?.denominator)return speed;
  }
  return 0;
}
function rateFor(profileId,speed){
  if(profileId==='tic80'){const numerator=speed>0?60*(1+speed):60,denominator=speed>0?1:1-speed,divisor=gcd(numerator,denominator);return{numerator:numerator/divisor,denominator:denominator/divisor,unit:'steps-per-second'};}
  const numerator=22050,denominator=183*clamp(speed,1,255),g=gcd(numerator,denominator);
  return{numerator:numerator/g,denominator:denominator/g,unit:'steps-per-second'};
}
function gcd(a,b){while(b){const n=a%b;a=b;b=n;}return a||1;}
function readSfx(resources,id,bankId=0){
  const document=audio(resources)?.sfx,profileId=document?.profile?.id||'pico8-compatible',sound=item(bank(document,bankId)?.sounds,id);
  if(!sound)return null;
  const count=sound.tickCount||(profileId==='tic80'?30:32),lanes=sound.lanes||{},base=sound.baseNote||0;
  const notes=Array.from({length:count},(_,tick)=>{
    const chord=lanes.chord?.values?.[tick]||0;
    return{pitch:profileId==='tic80'?clamp(base+(sound.reverseChord?-1:1)*chord,0,95):lanes.note?.values?.[tick]||0,
      waveform:lanes.waveform?.values?.[tick]||0,volume:lanes.volume?.values?.[tick]||0,
      effect:lanes.effect?.values?.[tick]||0,chord,finePitch:lanes.finePitch?.values?.[tick]||0};
  });
  const loop=sound.playbackLoop,extensions=sound.extensions?.[profileId==='tic80'?'tic80':'pico8']||{};
  return{id:sound.id,profile:profileId,tickCount:count,notes,
    speed:profileId==='tic80'?ticSpeed(sound.stepRate):picoSpeed(sound.stepRate),
    loopStart:loop?.start||0,loopEnd:loop?loop.start+loop.length:0,
    editorMode:extensions.editorMode||0,baseNote:base,
    stereo:clone(sound.stereo||{left:true,right:true}),reverseChord:!!sound.reverseChord,
    pitchScale:sound.pitchScale||1,laneLoops:{
      waveform:clone(lanes.waveform?.loop||null),volume:clone(lanes.volume?.loop||null),
      chord:clone(lanes.chord?.loop||null),finePitch:clone(lanes.finePitch?.loop||null)}};
}
function writeSfx(resources,id,value,bankId=0){
  const next=clone(resources),document=next.audio.sfx,profileId=document.profile.id,targetBank=bank(document,bankId),sound=item(targetBank.sounds,id);
  if(!sound)throw new Error(`Missing SFX ${id} in bank ${bankId}`);
  const count=sound.tickCount;
  sound.stepRate=rateFor(profileId,value.speed);
  sound.playbackLoop=value.loopStart<value.loopEnd?{start:value.loopStart,length:value.loopEnd-value.loopStart}:null;
  sound.stereo=clone(value.stereo||{left:true,right:true});sound.reverseChord=!!value.reverseChord;sound.pitchScale=value.pitchScale||1;
  if(profileId==='tic80')sound.baseNote=clamp(value.baseNote||0,0,95);
  sound.lanes=sound.lanes||{};
  const writeLane=(name,unit,values,loopValue=null)=>{const existing=sound.lanes[name]||{},nextLane={unit,values:Array.from({length:count},(_,i)=>values[i]||0),loop:clone(loopValue)};if(existing.extensions)nextLane.extensions=clone(existing.extensions);sound.lanes[name]=nextLane;};
  writeLane('waveform','waveform-index',value.notes.map(note=>note.waveform),profileId==='tic80'?value.laneLoops?.waveform:null);
  writeLane('volume','amplitude',value.notes.map(note=>note.volume),profileId==='tic80'?value.laneLoops?.volume:null);
  if(profileId==='tic80'){
    writeLane('chord','semitone-offset',value.notes.map(note=>note.chord),value.laneLoops?.chord);
    writeLane('finePitch','frequency-delta',value.notes.map(note=>note.finePitch),value.laneLoops?.finePitch);
  }else{
    writeLane('note','absolute-semitone',value.notes.map(note=>note.pitch));
    writeLane('effect','effect-index',value.notes.map(note=>note.effect));
    sound.extensions=sound.extensions||{};sound.extensions.pico8=sound.extensions.pico8||{};sound.extensions.pico8.editorMode=value.editorMode||0;
  }
  return next;
}
function picoFrame(resources,id){
  const sequence=bank(audio(resources)?.music,0)?.sequences?.[0],frame=item(sequence?.frames,id);
  if(!frame)return{flags:0,channels:Array.from({length:4},()=>({enabled:false,sfx:0}))};
  const flow=frame.flow||{};
  return{flags:(flow.loopStart?1:0)|(flow.loopEnd?2:0)|(flow.stop?4:0),channels:Array.from({length:4},(_,i)=>{const source=frame.channels?.[i];return{enabled:!!source?.enabled,sfx:source?.id||0};})};
}
function writePicoFrame(resources,id,music){
  const next=clone(resources),sequence=bank(next.audio.music,0).sequences[0],frame=item(sequence.frames,id);
  frame.channels=Array.from({length:4},(_,i)=>({kind:'sfx',id:clamp(music.channels?.[i]?.sfx||0,0,63),enabled:!!music.channels?.[i]?.enabled}));
  frame.flow={loopStart:!!(music.flags&1),loopEnd:!!(music.flags&2),stop:!!(music.flags&4)};
  return next;
}
function ticBank(resources,bankId=0){return bank(audio(resources)?.music,bankId);}
function ticPattern(resources,id,bankId=0){return clone(item(ticBank(resources,bankId)?.patterns,id));}
function writeTicPattern(resources,id,pattern,bankId=0){
  const next=clone(resources),target=item(ticBank(next,bankId).patterns,id);Object.assign(target,clone(pattern),{id});return next;
}
function ticSequence(resources,id,bankId=0){return clone(item(ticBank(resources,bankId)?.sequences,id));}
function writeTicSequence(resources,id,sequence,bankId=0){
  const next=clone(resources),target=item(ticBank(next,bankId).sequences,id);Object.assign(target,clone(sequence),{id});return next;
}
return{clone,audio,profile,bank,item,readSfx,writeSfx,picoFrame,writePicoFrame,ticBank,ticPattern,writeTicPattern,ticSequence,writeTicSequence,rateFor,picoSpeed,ticSpeed};
});
