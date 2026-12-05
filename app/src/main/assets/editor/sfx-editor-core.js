(function(root,factory){
  const api=factory();
  if(typeof module==='object'&&module.exports)module.exports=api;
  root.PixtridgeSfxEditor=api;
})(typeof globalThis!=='undefined'?globalThis:this,function(){
  'use strict';
  const clamp=(value,min,max)=>Math.max(min,Math.min(max,value));
  const pitchNames=['C','C♯','D','D♯','E','F','F♯','G','G♯','A','A♯','B'];

  function pitchName(pitch){
    const value=clamp(Number(pitch)||0,0,95)|0;
    return pitchNames[value%12]+Math.floor(value/12);
  }

  function interpolatePoints(from,to,key,min,max,xMax=31){
    if(!from)return [{x:clamp(to.x|0,0,xMax),[key]:clamp(Math.round(to[key]),min,max)}];
    const start=clamp(from.x|0,0,xMax),end=clamp(to.x|0,0,xMax),distance=Math.abs(end-start),direction=end>=start?1:-1;
    return Array.from({length:distance+1},(_,step)=>{
      const ratio=distance?step/distance:1;
      return{x:start+step*direction,[key]:clamp(Math.round(from[key]+(to[key]-from[key])*ratio),min,max)};
    });
  }

  function patchNote(note,channel,value,brush){
    const pitchMax=brush?.pitchMax??63,waveformMax=brush?.waveformMax??7,volumeMax=brush?.volumeMax??7;
    const next={...(note||{}),pitch:clamp(note?.pitch|0,0,pitchMax),waveform:clamp(note?.waveform|0,0,waveformMax),volume:clamp(note?.volume|0,0,volumeMax),effect:clamp(note?.effect|0,0,7)};
    if(channel==='erase'){next.volume=0;return next;}
    if(channel==='volume'){
      const wasSilent=next.volume===0;
      next.volume=clamp(value|0,0,volumeMax);
      if(wasSilent&&next.volume>0){
        next.waveform=clamp(brush?.waveform|0,0,waveformMax);
        next.effect=clamp(brush?.effect|0,0,7);
      }
      return next;
    }
    next.pitch=clamp(value|0,0,pitchMax);
    next.waveform=clamp(brush?.waveform|0,0,waveformMax);
    next.effect=clamp(brush?.effect|0,0,7);
    if(next.volume===0)next.volume=clamp(brush?.volume==null?volumeMax:brush.volume|0,1,volumeMax);
    return next;
  }

  function pitchWindow(notes,excludedStep=-1,pitchMax=95,span=15){
    const audible=(notes||[]).filter((note,index)=>index!==excludedStep&&Number(note?.volume)>0);
    if(!audible.length)return{min:0,max:pitchMax};
    const pitches=audible.map(note=>clamp(note.pitch|0,0,pitchMax));
    return{
      min:Math.max(0,Math.max(...pitches)-span),
      max:Math.min(pitchMax,Math.min(...pitches)+span),
    };
  }

  function playbackRange(loopStart,loopEnd,tickCount=32){
    const last=Math.max(0,tickCount-1),start=clamp(loopStart|0,0,last),end=clamp(loopEnd|0,0,last);
    if(start<end)return{mode:'loop',start,end,count:end-start+1};
    if(start>0&&end===0)return{mode:'length',start:0,end:start-1,count:start};
    return null;
  }

  return{clamp,pitchName,interpolatePoints,patchNote,pitchWindow,playbackRange};
});
