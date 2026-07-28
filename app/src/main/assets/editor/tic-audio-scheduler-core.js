(function(root,factory){
  const api=factory();
  if(typeof module==='object'&&module.exports)module.exports=api;
  else root.PixtridgeTicAudioScheduler=api;
})(typeof globalThis!=='undefined'?globalThis:this,function(){
  'use strict';
  const clamp=(value,min,max)=>Math.max(min,Math.min(max,value|0));

  function rowDuration(sequence){
    return 60/Math.max(1,Number(sequence?.tempo)||1)*Math.max(1,Number(sequence?.speed)||1)/6;
  }

  function laneIndex(loop,tick){
    if(!loop||!loop.length||tick<loop.start)return tick;
    return loop.start+(tick-loop.start)%loop.length;
  }

  function resolveSfxTick(sound,tick){
    const notes=sound?.notes||[],at=lane=>notes[laneIndex(sound?.laneLoops?.[lane],tick)]||notes[tick]||{},direction=sound?.reverseChord?-1:1,chord=at('chord');
    return{
      waveform:at('waveform').waveform||0,
      volume:at('volume').volume||0,
      chord:chord.chord||0,
      finePitch:at('finePitch').finePitch||0,
      pitch:clamp((sound?.baseNote||0)+direction*(chord.chord||0),0,95),
    };
  }

  function patternEvents(pattern,sequence){
    const duration=rowDuration(sequence),limit=clamp(sequence?.rows||64,1,64),events=[];
    let row=0,time=0,guard=0;
    while(row<limit&&guard++<256){
      const value=pattern?.rows?.[row]||{note:null,sfx:0,command:'none',param1:0,param2:0},parameter=((value.param1||0)<<4)|(value.param2||0),delay=value.command==='delay'?parameter/256*duration:0;
      events.push({row,time:time+delay,duration,note:value.note,sfx:value.sfx||0,command:value.command||'none',param1:value.param1||0,param2:value.param2||0});
      const jump=value.command==='jump'?parameter:null;
      time+=duration;
      if(jump!==null&&jump<limit&&jump!==row)row=jump;else row++;
    }
    return{events,duration:time,truncated:guard>=256};
  }

  function trackEvents(sequence,patternById,startFrame=0){
    const events=[];let time=0;
    for(let frame=clamp(startFrame,0,15);frame<16;frame++){
      const sources=sequence?.frames?.[frame]?.channels||[],active=sources.map((source,channel)=>({source,channel})).filter(item=>item.source?.kind==='pattern'&&item.source.enabled!==false);
      if(!active.length&&events.length)break;
      let frameDuration=rowDuration(sequence)*clamp(sequence?.rows||64,1,64);
      active.forEach(({source,channel})=>{const plan=patternEvents(patternById(source.id),sequence);frameDuration=Math.max(frameDuration,plan.duration);plan.events.forEach(event=>events.push({...event,time:event.time+time,frame,channel,pattern:source.id}));});
      time+=frameDuration;
    }
    return{events,duration:time};
  }

  return{rowDuration,laneIndex,resolveSfxTick,patternEvents,trackEvents};
});
