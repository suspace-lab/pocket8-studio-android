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
    const nativePitch=clamp(base+(sound.reverseChord?-1:1)*chord,0,95),authoredPitch=lanes.note?.values?.[tick];
    return{pitch:profileId==='tic80'&&Number.isInteger(authoredPitch)?clamp(authoredPitch,0,95):profileId==='tic80'?nativePitch:authoredPitch||0,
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
      chord:clone(lanes.chord?.loop||null),finePitch:clone(lanes.finePitch?.loop||null)},
    _native:profileId==='tic80'?{pitches:notes.map(note=>note.pitch),loopStart:loop?.start||0,loopEnd:loop?loop.start+loop.length:0}:null};
}
function writeSfx(resources,id,value,bankId=0){
  const next=clone(resources),document=next.audio.sfx,profileId=document.profile.id,targetBank=bank(document,bankId),sound=item(targetBank.sounds,id);
  if(!sound)throw new Error(`Missing SFX ${id} in bank ${bankId}`);
  const count=sound.tickCount;
  sound.stepRate=rateFor(profileId,value.speed);
  const nextPlaybackLoop=value.loopStart<value.loopEnd?{start:value.loopStart,length:value.loopEnd-value.loopStart}:null,native=value._native||{},loopChanged=value.loopStart!==(native.loopStart||0)||value.loopEnd!==(native.loopEnd||0);
  sound.playbackLoop=nextPlaybackLoop;
  sound.stereo=clone(value.stereo||{left:true,right:true});
  sound.lanes=sound.lanes||{};
  const writeLane=(name,unit,values,loopValue=undefined)=>{const existing=sound.lanes[name]||{},nextLane={unit,values:Array.from({length:count},(_,i)=>values[i]||0),loop:clone(loopValue===undefined?existing.loop||null:loopValue)};if(existing.extensions)nextLane.extensions=clone(existing.extensions);sound.lanes[name]=nextLane;};
  const authoringLoop=nextPlaybackLoop;
  writeLane('waveform','waveform-index',value.notes.map(note=>note.waveform),profileId==='tic80'&&loopChanged?authoringLoop:undefined);
  writeLane('volume','amplitude',value.notes.map(note=>note.volume),profileId==='tic80'&&loopChanged?authoringLoop:undefined);
  if(profileId==='tic80'){
    const pitches=value.notes.map(note=>clamp(note.pitch,0,95)),previousPitches=native.pitches||pitches,pitchChanged=pitches.some((pitch,index)=>pitch!==previousPitches[index]),reverse=!!sound.reverseChord,direction=reverse?-1:1;
    if(pitchChanged){
      const audiblePitches=value.notes.flatMap((note,index)=>note.volume?[pitches[index]]:[]);
      if(audiblePitches.length){
        const low=Math.min(...audiblePitches),high=Math.max(...audiblePitches),minimumBase=reverse?high:high-15,maximumBase=reverse?low+15:low;
        sound.baseNote=clamp(sound.baseNote,minimumBase,maximumBase);
      }
      const base=sound.baseNote,existingChord=sound.lanes.chord?.values||[];
      writeLane('chord','semitone-offset',pitches.map((pitch,index)=>value.notes[index].volume?direction*(pitch-base):(existingChord[index]||0)),loopChanged?authoringLoop:undefined);
    }else if(loopChanged)writeLane('chord','semitone-offset',sound.lanes.chord?.values||[],authoringLoop);
    writeLane('finePitch','frequency-delta',value.notes.map(note=>note.finePitch||0),loopChanged?authoringLoop:undefined);
    writeLane('note','absolute-semitone',pitches);
    writeLane('effect','effect-index',value.notes.map(note=>note.effect||0));
    sound.extensions=sound.extensions||{};
    sound.extensions['pixtridge.authoring']=Object.assign({},sound.extensions['pixtridge.authoring'],{model:'pico8-sfx-steps'});
  }else{
    writeLane('note','absolute-semitone',value.notes.map(note=>note.pitch));
    writeLane('effect','effect-index',value.notes.map(note=>note.effect));
    sound.extensions=sound.extensions||{};sound.extensions.pico8=sound.extensions.pico8||{};sound.extensions.pico8.editorMode=value.editorMode||0;
  }
  return next;
}
function patternSfx(pattern){
  const row=pattern?.rows?.find(value=>typeof value?.note==='number');
  return row?clamp(row.sfx||0,0,63):null;
}
function patternAuthoring(pattern){return pattern?.extensions?.['pixtridge.authoring']||null;}
function simplePattern(pattern){
  let playable=0;
  return(pattern?.rows||[]).every((row,index)=>{
    const hasNote=typeof row?.note==='number',hasCommand=(row?.command||'none')!=='none';
    if(hasNote)playable++;
    return!hasCommand&&(!hasNote||index===0)&&playable<=1;
  });
}
function blankPattern(pattern){
  if(pattern?.extensions&&Object.keys(pattern.extensions).length)return false;
  return(pattern?.rows||[]).every(row=>typeof row?.note!=='number'
    &&(row?.command||'none')==='none'
    &&(!row?.extensions||!Object.keys(row.extensions).length));
}
function referencedPatterns(musicBank){
  const result=new Set();
  (musicBank?.sequences||[]).forEach(sequence=>(sequence.frames||[]).forEach(frame=>(frame.channels||[]).forEach(source=>{if(source?.kind==='pattern'&&source.enabled!==false)result.add(source.id);})));
  return result;
}
function authoringPattern(pattern,sfx,sound){
  pattern.rows=Array.from({length:64},(_,row)=>({note:row===0?(sound?.baseNote||0):null,sfx,command:'none',param1:0,param2:0}));
  pattern.extensions=Object.assign({},pattern.extensions,{'pixtridge.authoring':{generatedFromSfx:sfx}});
  return pattern.id;
}
function patternForSfx(musicBank,sfx,sfxBank){
  const patterns=musicBank.patterns||[];
  const matching=patterns.find(pattern=>patternSfx(pattern)===sfx
    &&(patternAuthoring(pattern)||simplePattern(pattern)));
  if(matching)return matching.id;
  const referenced=referencedPatterns(musicBank),available=patterns.find(pattern=>!referenced.has(pattern.id)
    &&(patternAuthoring(pattern)||blankPattern(pattern)));
  if(!available)throw new Error('TIC-80 Music has no free Pattern slot for this SFX.');
  return authoringPattern(available,sfx,item(sfxBank?.sounds,sfx));
}
function picoFrame(resources,id,bankId=0,sequenceId=0){
  const musicBank=bank(audio(resources)?.music,bankId),sequence=item(musicBank?.sequences,sequenceId),frame=item(sequence?.frames,id);
  if(!frame)return{flags:0,channels:Array.from({length:4},()=>({enabled:false,sfx:0}))};
  const flow=frame.flow||{};
  const tic=profile(resources)==='tic80';
  return{flags:(flow.loopStart?1:0)|(flow.loopEnd?2:0)|(flow.stop?4:0),channels:Array.from({length:4},(_,i)=>{
    const source=frame.channels?.[i];
    if(!source)return{enabled:false,sfx:0};
    if(!tic||source.kind==='sfx')return{enabled:!!source.enabled,sfx:source.id||0};
    const pattern=item(musicBank?.patterns,source.id),row=pattern?.rows?.find(value=>typeof value?.note==='number');
    return{enabled:!!source.enabled,sfx:row?.sfx||0};
  })};
}
function writePicoFrame(resources,id,music,bankId=0,sequenceId=0){
  const next=clone(resources),tic=profile(next)==='tic80',musicBank=bank(next.audio.music,bankId),sfxBank=bank(next.audio.sfx,bankId),sequence=item(musicBank.sequences,sequenceId),frame=item(sequence.frames,id),previousChannels=frame.channels||[];
  frame.channels=Array.from({length:4},(_,i)=>{
    const channel=music.channels?.[i]||{},sfx=clamp(channel.sfx||0,0,63);
    if(!tic)return{kind:'sfx',id:sfx,enabled:!!channel.enabled};
    if(!channel.enabled)return null;
    const previous=previousChannels[i],previousPattern=previous?.kind==='pattern'?item(musicBank.patterns,previous.id):null;
    const patternId=previousPattern&&patternSfx(previousPattern)===sfx?previous.id:patternForSfx(musicBank,sfx,sfxBank);
    return{kind:'pattern',id:patternId,enabled:true};
  });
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
