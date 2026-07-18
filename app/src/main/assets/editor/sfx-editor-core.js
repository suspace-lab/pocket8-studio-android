(function(root,factory){
  const api=factory();
  if(typeof module==='object'&&module.exports)module.exports=api;
  root.Pocket8SfxEditor=api;
})(typeof globalThis!=='undefined'?globalThis:this,function(){
  'use strict';
  const clamp=(value,min,max)=>Math.max(min,Math.min(max,value));
  const pitchNames=['C','C♯','D','D♯','E','F','F♯','G','G♯','A','A♯','B'];

  function pitchName(pitch){
    const value=clamp(Number(pitch)||0,0,63)|0;
    return pitchNames[value%12]+Math.floor(value/12);
  }

  function interpolatePoints(from,to,key,min,max){
    if(!from)return [{x:clamp(to.x|0,0,31),[key]:clamp(Math.round(to[key]),min,max)}];
    const start=clamp(from.x|0,0,31),end=clamp(to.x|0,0,31),distance=Math.abs(end-start),direction=end>=start?1:-1;
    return Array.from({length:distance+1},(_,step)=>{
      const ratio=distance?step/distance:1;
      return{x:start+step*direction,[key]:clamp(Math.round(from[key]+(to[key]-from[key])*ratio),min,max)};
    });
  }

  function patchNote(note,channel,value,brush){
    const next={pitch:clamp(note?.pitch|0,0,63),waveform:clamp(note?.waveform|0,0,7),volume:clamp(note?.volume|0,0,7),effect:clamp(note?.effect|0,0,7)};
    if(channel==='erase'){next.volume=0;return next;}
    if(channel==='volume'){next.volume=clamp(value|0,0,7);return next;}
    next.pitch=clamp(value|0,0,63);
    next.waveform=clamp(brush?.waveform|0,0,7);
    next.effect=clamp(brush?.effect|0,0,7);
    if(next.volume===0)next.volume=clamp(brush?.volume==null?7:brush.volume|0,1,7);
    return next;
  }

  return{clamp,pitchName,interpolatePoints,patchNote};
});
