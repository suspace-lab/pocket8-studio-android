(function(root,factory){const api=factory();if(typeof module==='object'&&module.exports)module.exports=api;else root.PixtridgeMusicEditor=api;})(typeof globalThis!=='undefined'?globalThis:this,function(){
'use strict';
const clamp=(value,min,max)=>Math.max(min,Math.min(max,value|0));
function clonePattern(music){return{flags:(music?.flags||0)&7,channels:Array.from({length:4},(_,index)=>{const channel=music?.channels?.[index]||{};return{enabled:!!channel.enabled,sfx:clamp(channel.sfx||0,0,63)};})};}
function isPatternEmpty(music){return !clonePattern(music).channels.some(channel=>channel.enabled);}
function patternDuration(music,getSfx){
  const channels=clonePattern(music).channels;
  for(const channel of channels){
    if(!channel.enabled)continue;
    const sfx=getSfx(channel.sfx),looping=(sfx.loopStart|0)<(sfx.loopEnd|0);
    if(looping)continue;
    const count=(sfx.loopStart|0)>0&&(sfx.loopEnd|0)===0?clamp(sfx.loopStart,1,32):32;
    return Math.max(1/120,clamp(sfx.speed||1,1,255)/120*count);
  }
  let duration=0;
  channels.forEach(channel=>{if(channel.enabled){const sfx=getSfx(channel.sfx);duration=Math.max(duration,clamp(sfx.speed||1,1,255)/120*32);}});
  return Math.max(.1,duration);
}
function nextPattern(current,getMusic){
  current=clamp(current,0,63);const music=clonePattern(getMusic(current));
  if(music.flags&4)return null;
  if(music.flags&2){for(let index=current;index>=0;index--)if(clonePattern(getMusic(index)).flags&1)return index;return 0;}
  const next=current+1;if(next>63||isPatternEmpty(getMusic(next)))return null;return next;
}
function flowSettings(getMusic){
  let loopEnd=null,loopStart=null,songEnd=null;
  for(let index=0;index<64;index++){
    const flags=clonePattern(getMusic(index)).flags;
    if(loopEnd===null&&(flags&2))loopEnd=index;
    if(songEnd===null&&(flags&4))songEnd=index;
  }
  if(loopEnd!==null)for(let index=loopEnd;index>=0;index--)if(clonePattern(getMusic(index)).flags&1){loopStart=index;break;}
  return{loopStart,loopEnd:loopStart===null?null:loopEnd,songEnd};
}
function withFlowSettings(patterns,settings){
  const next=Array.from({length:64},(_,index)=>clonePattern(patterns?.[index]));
  next.forEach(pattern=>pattern.flags&=~7);
  const start=settings?.loopStart==null?null:clamp(settings.loopStart,0,63),end=settings?.loopEnd==null?null:clamp(settings.loopEnd,0,63),songEnd=settings?.songEnd==null?null:clamp(settings.songEnd,0,63);
  if(start!==null&&end!==null){const low=Math.min(start,end),high=Math.max(start,end);next[low].flags|=1;next[high].flags|=2;}
  if(songEnd!==null)next[songEnd].flags|=4;
  return next;
}
function channelStep(sfx,elapsed){
  const step=clamp(sfx.speed||1,1,255)/120,index=Math.max(0,Math.floor(Math.max(0,elapsed)/step)),start=clamp(sfx.loopStart||0,0,31),end=clamp(sfx.loopEnd||0,0,31);
  if(start<end&&index>end)return start+((index-start)%(end-start+1));
  const count=start>0&&end===0?start:32;return index<count?index:-1;
}
return{clonePattern,isPatternEmpty,patternDuration,nextPattern,flowSettings,withFlowSettings,channelStep};
});
