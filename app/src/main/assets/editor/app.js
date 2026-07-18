(() => {
  'use strict';
  const $ = id => document.getElementById(id);
  const Cart = window.Pocket8Cart;
  const SfxEditor = window.Pocket8SfxEditor;
  const MusicEditor = window.Pocket8MusicEditor;
  const palette = ['#000000','#1d2b53','#7e2553','#008751','#ab5236','#5f574f','#c2c3c7','#fff1e8','#ff004d','#ffa300','#ffec27','#00e436','#29adff','#83769c','#ff77a8','#ffccaa'];
  const labelPalette = palette.concat(['#291814','#111d35','#422136','#125359','#742f29','#49333b','#a28879','#f3ef7d','#be1250','#ff6c24','#a8e72e','#00b543','#065ab5','#754665','#ff6e59','#ff9d81']);
  let project = null, saveTimer = 0, selectedColor = 8, selectedLabelColor = 8, selectedSprite = 1, spriteUndo = [], spriteRedo = [], mapUndo = [], labelUndo = [], labelRedo = [], strokeBefore = null, codeEditor = null, lastMapPoint = null, cartSource = '', suppressCodeChange = false, currentMode = 'code', codeTabs = [], currentCodeTab = 0;
  let spriteSurface = 'sprite', spritePane = 'sprite', spriteTool = 'pen', spriteBrushSize = 1, spriteGrid = true, labelZoom = 'fit', surfaceGesture = null;
  const surfaceSelections = {sprite:null,label:null}, surfaceClipboards = {sprite:null,label:null};
  let currentSfx = null, selectedSfxInstrument = 0, selectedSfxEffect = 0, selectedSfxStep = 0, sfxView = 'pitch', sfxZoom = 'fit', lastSfxPoint = null, lastSfxVolumePoint = null, sfxGestureBefore = null, sfxUndo = [], sfxRedo = [], audioContext = null, previewNodes = [], previewState = null, previewAnimation = 0, previewScheduleTimer = 0;
  let currentMusicPattern = 0, musicUndo = [], musicRedo = [], musicClipboard = null;
  const getSource = () => cartSource;
  function cleanCodeTabName(value,index){let name=String(value||'').trim().replace(/[^a-zA-Z0-9._ -]+/g,'-').slice(0,48);if(!name)name=index?'tab'+(index+1)+'.lua':'main.lua';if(!name.toLowerCase().endsWith('.lua'))name+='.lua';return name;}
  function parseCodeTabs(lua){
    const result=[],lines=String(lua||'').split('\n');let name='main.lua',buffer=[];
    const push=()=>result.push({name:cleanCodeTabName(name,result.length),code:buffer.join('\n')});
    lines.forEach(line=>{const match=line.match(/^-->8(?:\s+(.*))?$/);if(match){push();name=match[1]||'';buffer=[];}else buffer.push(line);});push();
    return result.length?result:[{name:'main.lua',code:''}];
  }
  function serializeCodeTabs(){return codeTabs.map((tab,index)=>(index?'-->8 '+cleanCodeTabName(tab.name,index)+'\n':'')+tab.code).join('\n');}
  function emitCodeTabs(){emit('codeTabsChanged',{tabs:codeTabs.map(tab=>tab.name),current:currentCodeTab});}
  function syncCodeTabs(lua,reset=false){
    if(!reset&&codeTabs.length&&serializeCodeTabs()===lua)return;
    codeTabs=parseCodeTabs(lua);currentCodeTab=reset?0:Math.max(0,Math.min(codeTabs.length-1,currentCodeTab));
    if(codeEditor){suppressCodeChange=true;codeEditor.set(codeTabs[currentCodeTab].code);suppressCodeChange=false;}
    emitCodeTabs();
  }
  function selectCodeTab(index){
    const next=Math.max(0,Math.min(codeTabs.length-1,index|0));if(next===currentCodeTab)return;
    currentCodeTab=next;suppressCodeChange=true;codeEditor.set(codeTabs[next].code);suppressCodeChange=false;emitCodeTabs();codeEditor.focus();
  }
  function addCodeTab(requested){
    const used=new Set(codeTabs.map(tab=>tab.name.toLowerCase()));let name=cleanCodeTabName(requested,codeTabs.length),stem=name.replace(/\.lua$/i,''),suffix=2;
    while(used.has(name.toLowerCase())){name=stem+' '+suffix+'.lua';suffix++;}
    codeTabs.push({name,code:'-- '+name+'\n'});currentCodeTab=codeTabs.length-1;cartSource=Cart.writeLua(cartSource,serializeCodeTabs());
    suppressCodeChange=true;codeEditor.set(codeTabs[currentCodeTab].code);suppressCodeChange=false;emitCodeTabs();scheduleSave();codeEditor.focus();
  }
  const setSource = (value, dirty=true, resetTabs=false) => {
    cartSource = String(value || '');
    syncCodeTabs(Cart.readLua(cartSource),resetTabs);
    if (dirty && project) scheduleSave();
  };

  function call(method, ...args) {
    if (!window.AndroidHost || typeof AndroidHost[method] !== 'function') throw new Error('Android bridge unavailable');
    const value = AndroidHost[method](...args);
    if (typeof value !== 'string') return value;
    const parsed = JSON.parse(value);
    if (parsed && parsed.error) throw new Error(parsed.error);
    return parsed;
  }
  function emit(type, payload={}) {
    if (!window.AndroidHost || typeof AndroidHost.postMessage !== 'function') return;
    try { AndroidHost.postMessage(JSON.stringify({type,...payload})); }
    catch (error) { console.warn('Native message failed', type, error); }
  }
  function bootstrap() {
    try {
      const data = call('bootstrap');
      project = data.project;
      setProject(project);
      emit('editorReady',{project:{id:project.id,name:project.name},mode:currentMode});
    } catch (error) { notify(error.message); }
  }
  function setProject(next) {
    stopPreview();
    project = next;
    setSource(next.source,false,true);
    drawSprite(); drawMap(); drawFlags(); loadSfx(); loadMusic(); drawLabel();
    emit('projectOpened',{project:{id:project.id,name:project.name,modifiedAt:project.modifiedAt}});
  }
  function scheduleSave() { emit('saveStateChanged',{state:'unsaved'}); clearTimeout(saveTimer); saveTimer=setTimeout(flushSave,700); }
  function flushSave() {
    clearTimeout(saveTimer); saveTimer=0; if(!project)return '';
    emit('saveStateChanged',{state:'saving'});
    try { project=call('save',project.id,project.name,getSource()); emit('saveStateChanged',{state:'saved'}); }
    catch(error){ emit('saveStateChanged',{state:'error',message:error.message}); notify(error.message); }
    return getSource();
  }
  function notify(message){ if(window.AndroidHost) AndroidHost.notify(String(message)); }
  function run(){ flushSave(); emit('runStateChanged',{state:'starting'}); call('run',project.id,getSource(),(project.name||'cart')+'.p8'); }
  function showRuntimeError(message){
    setMode('code');
    const match=String(message).match(/:(\d+):/),line=match?Math.max(1,+match[1]):1;
    const lines=codeEditor.get().split('\n'),safeLine=Math.min(lines.length,line),from=lines.slice(0,safeLine-1).reduce((sum,value)=>sum+value.length+1,0),to=Math.min(codeEditor.get().length,from+Math.max(1,lines[safeLine-1]?.length||1));
    codeEditor.setDiagnostics([{from,to,severity:'error',source:'runtime',message:String(message)}]);
    codeEditor.scrollToLine(safeLine,1);
    emit('saveStateChanged',{state:'error',message:String(message)});
  }
  function setMode(requestedMode){
    const legacySurface=requestedMode==='label'?'label':requestedMode==='flags'?'flags':null;
    const mode=legacySurface?'sprite':requestedMode;
    if(!document.querySelector(`.tool[data-tool="${mode}"]`))return;
    if((currentMode==='sfx'||currentMode==='music')&&mode!==currentMode)stopPreview();
    currentMode=mode;
    document.querySelectorAll('.tool').forEach(node=>node.classList.toggle('active',node.dataset.tool===mode));
    if(mode==='sprite'){if(legacySurface)setSpriteSurface(legacySurface);else drawSpriteSurface();} if(mode==='map')drawMap(); if(mode==='sfx')loadSfx(); if(mode==='music')loadMusic();
    emit('modeChanged',{mode});
  }
  function openProject(id,discardCurrent=false){ if(!discardCurrent)flushSave(); else clearTimeout(saveTimer); try{setProject(call('open',id));emit('saveStateChanged',{state:'saved'});}catch(error){notify(error.message);} }
  function renameProject(name){const clean=String(name||'').trim();if(!clean||!project)return;project={...project,name:clean.slice(0,80)};scheduleSave();emit('projectRenamed',{project:{id:project.id,name:project.name}});}

  function updateLines(lua){ if(suppressCodeChange)return;codeTabs[currentCodeTab].code=lua;cartSource=Cart.writeLua(cartSource,serializeCodeTabs()); emit('documentChanged',{projectId:project?.id||'',revision:Date.now()}); scheduleSave(); }

  function section(name,minLines,width){return Cart.readSection(getSource(),name,minLines,width);}
  function writeSection(name,lines){setSource(Cart.writeSection(getSource(),name,lines));}
  function gfxPixel(lines,x,y){return parseInt(lines[y]?.[x]||'0',16)||0;} function setGfxPixel(lines,x,y,color){const row=lines[y].split('');row[x]=color.toString(16);lines[y]=row.join('');}
  function spriteOrigin(id=selectedSprite){id=Math.max(0,Math.min(255,id));return [(id%16)*8,Math.floor(id/16)*8];}
  function surfaceSize(surface){return surface==='sprite'?8:128;}
  function surfaceCanvas(surface){return $(surface==='sprite'?'sprite-canvas':'label-canvas');}
  function readSurfacePixels(surface,source=getSource()){
    if(surface==='label')return new Uint8Array(Cart.readLabel(source));
    const lines=Cart.readSection(source,'gfx',128,128),pixels=new Uint8Array(64),[ox,oy]=spriteOrigin();
    for(let y=0;y<8;y++)for(let x=0;x<8;x++)pixels[y*8+x]=gfxPixel(lines,ox+x,oy+y);
    return pixels;
  }
  function writeSurfacePixels(surface,pixels,base=getSource()){
    if(surface==='label')setSource(Cart.writeLabel(base,pixels));
    else{
      const lines=Cart.readSection(base,'gfx',128,128),[ox,oy]=spriteOrigin();
      for(let y=0;y<8;y++)for(let x=0;x<8;x++)setGfxPixel(lines,ox+x,oy+y,pixels[y*8+x]);
      setSource(Cart.writeSection(base,'gfx',lines));
    }
    if(surface==='sprite')drawSprite();else drawLabel();
  }
  function normalizeSelection(selection){
    if(!selection)return null;return{x0:Math.min(selection.x0,selection.x1),y0:Math.min(selection.y0,selection.y1),x1:Math.max(selection.x0,selection.x1),y1:Math.max(selection.y0,selection.y1)};
  }
  function drawSurfacePixels(surface,pixels){
    const canvas=surfaceCanvas(surface),ctx=canvas.getContext('2d'),size=surfaceSize(surface),scale=canvas.width/size,colors=surface==='sprite'?palette:labelPalette;
    ctx.imageSmoothingEnabled=false;ctx.clearRect(0,0,canvas.width,canvas.height);
    for(let y=0;y<size;y++)for(let x=0;x<size;x++){ctx.fillStyle=colors[pixels[y*size+x]]||colors[0];ctx.fillRect(x*scale,y*scale,scale,scale);}
    if(surface==='sprite'&&spriteGrid){ctx.strokeStyle='rgba(255,255,255,.14)';ctx.lineWidth=1;for(let i=0;i<=8;i++){const value=i*scale;ctx.beginPath();ctx.moveTo(value,0);ctx.lineTo(value,canvas.height);ctx.stroke();ctx.beginPath();ctx.moveTo(0,value);ctx.lineTo(canvas.width,value);ctx.stroke();}}
    const selection=normalizeSelection(surfaceSelections[surface]);
    if(selection){ctx.save();ctx.strokeStyle='#ffec27';ctx.lineWidth=surface==='sprite'?2:1;ctx.setLineDash(surface==='sprite'?[5,3]:[3,2]);ctx.strokeRect(selection.x0*scale+.5,selection.y0*scale+.5,(selection.x1-selection.x0+1)*scale-1,(selection.y1-selection.y0+1)*scale-1);ctx.restore();}
  }
  function updateCanvasStatus(point=null){
    const toolNames={pen:'Pencil',eraser:'Erase',fill:'Fill',picker:'Pick',line:'Line',rect:'Rect',oval:'Oval',select:'Select',stamp:'Stamp',pan:'Pan'};
    const coordinate=point?' · '+point.x+','+point.y:'';
    $('sprite-canvas-status').textContent=spriteSurface==='sprite'?'8×8 · SPR '+String(selectedSprite).padStart(3,'0')+' · '+toolNames[spriteTool]+' · '+spriteBrushSize+'px'+coordinate:'128×128 · Label · '+toolNames[spriteTool]+' · '+spriteBrushSize+'px · '+(labelZoom==='fit'?'Fit':labelZoom+'×')+coordinate;
  }
  function drawSprite(){const lines=section('gfx',128,128);drawSurfacePixels('sprite',readSurfacePixels('sprite'));drawSpriteSlots(lines);drawFlags();if(spriteSurface==='sprite')updateCanvasStatus();}
  function drawLabel(){drawSurfacePixels('label',readSurfacePixels('label'));if(spriteSurface==='label')updateCanvasStatus();}
  function drawSpriteSurface(){if(spriteSurface==='sprite')drawSprite();else drawLabel();}
  function setSpriteSurface(surface){
    spritePane=surface==='label'?'label':surface==='flags'?'flags':'sprite';
    spriteSurface=spritePane==='label'?'label':'sprite';surfaceGesture=null;
    ['sprite','flags','label'].forEach(pane=>{const button=$('sprite-surface-'+pane),active=spritePane===pane;button.classList.toggle('active',active);button.setAttribute('aria-selected',String(active));});
    $('sprite-canvas').classList.toggle('hidden',spriteSurface!=='sprite');$('label-canvas').classList.toggle('hidden',spriteSurface!=='label');
    $('palette').classList.toggle('hidden',spriteSurface!=='sprite');$('label-palette').classList.toggle('hidden',spriteSurface!=='label');
    $('sprite-id-controls').classList.toggle('hidden',spriteSurface!=='sprite');document.querySelectorAll('.sprite-only-controls').forEach(control=>control.classList.toggle('hidden',spriteSurface!=='sprite'));$('label-zoom-controls').classList.toggle('hidden',spriteSurface!=='label');
    drawSpriteSurface();
    ensureActiveSpriteToolVisible();
    requestAnimationFrame(()=>{const tool=document.querySelector('.tool[data-tool="sprite"]');if(spritePane==='flags')$('sprite-flag-controls').scrollIntoView({behavior:'smooth',block:'start'});else tool?.scrollTo({top:0,behavior:'smooth'});});
  }
  function setSpriteSelection(id){
    selectedSprite=Math.max(0,Math.min(255,id|0));surfaceSelections.sprite=null;$('sprite-id-label').textContent='SPR '+String(selectedSprite).padStart(3,'0');
    const bank=Math.floor(selectedSprite/64);if(+$('sprite-bank').value!==bank)$('sprite-bank').value=bank;drawSprite();
  }
  function drawSpriteSlots(lines=section('gfx',128,128)){
    const bank=+$('sprite-bank').value||0;
    document.querySelectorAll('#sprite-slots button').forEach((button,index)=>{const id=bank*64+index,canvas=button.querySelector('canvas'),ctx=canvas.getContext('2d'),[ox,oy]=spriteOrigin(id);button.classList.toggle('active',id===selectedSprite);button.setAttribute('aria-label','Sprite '+id);button.setAttribute('aria-pressed',String(id===selectedSprite));button.querySelector('span').textContent=String(id).padStart(3,'0');ctx.imageSmoothingEnabled=false;for(let y=0;y<8;y++)for(let x=0;x<8;x++){ctx.fillStyle=palette[gfxPixel(lines,ox+x,oy+y)];ctx.fillRect(x*4,y*4,4,4);}});
  }
  function setSurfaceColor(surface,index){
    if(surface==='sprite')selectedColor=Math.max(0,Math.min(15,index|0));else selectedLabelColor=Math.max(0,Math.min(31,index|0));
    const container=$(surface==='sprite'?'palette':'label-palette'),selected=surface==='sprite'?selectedColor:selectedLabelColor;
    container.querySelectorAll('button').forEach((button,i)=>{const active=i===selected;button.classList.toggle('active',active);button.setAttribute('aria-pressed',String(active));});updateCanvasStatus();
  }
  function selectSpriteTool(tool){
    spriteTool=tool;document.querySelectorAll('[data-sprite-tool]').forEach(button=>{const active=button.dataset.spriteTool===tool;button.classList.toggle('active',active);button.setAttribute('aria-pressed',String(active));});updateCanvasStatus();
    ensureActiveSpriteToolVisible();
  }
  function ensureActiveSpriteToolVisible(){requestAnimationFrame(()=>{const tools=$('sprite-tools'),active=tools?.querySelector('.active');if(!tools||!active)return;const left=active.offsetLeft-(tools.clientWidth-active.offsetWidth)/2;tools.scrollTo({left:Math.max(0,left),behavior:'smooth'});});}
  function selectBrushSize(size){
    spriteBrushSize=Math.max(1,Math.min(4,size|0));document.querySelectorAll('[data-brush-size]').forEach(button=>{const active=+button.dataset.brushSize===spriteBrushSize;button.classList.toggle('active',active);button.setAttribute('aria-pressed',String(active));});updateCanvasStatus();
  }
  function setLabelZoom(value){
    labelZoom=value==='fit'?'fit':String(Math.max(4,Math.min(8,+value||4)));const canvas=$('label-canvas'),stage=canvas.closest('.sprite-stage');canvas.style.width=labelZoom==='fit'?'min(100%, 48vh)':(128*+labelZoom)+'px';stage.classList.toggle('zoomed',labelZoom!=='fit');if(labelZoom==='fit'){stage.scrollLeft=0;stage.scrollTop=0;}
    document.querySelectorAll('[data-label-zoom]').forEach(button=>{const active=button.dataset.labelZoom===labelZoom;button.classList.toggle('active',active);button.setAttribute('aria-pressed',String(active));});drawLabel();
  }
  function surfacePoint(event,surface){const rect=surfaceCanvas(surface).getBoundingClientRect(),size=surfaceSize(surface);return{x:Math.max(0,Math.min(size-1,Math.floor((event.clientX-rect.left)*size/rect.width))),y:Math.max(0,Math.min(size-1,Math.floor((event.clientY-rect.top)*size/rect.height)))};}
  function rasterLine(start,end,visit){let x=start.x,y=start.y,dx=Math.abs(end.x-x),sx=x<end.x?1:-1,dy=-Math.abs(end.y-y),sy=y<end.y?1:-1,error=dx+dy;while(true){visit(x,y);if(x===end.x&&y===end.y)break;const twice=2*error;if(twice>=dy){error+=dy;x+=sx;}if(twice<=dx){error+=dx;y+=sy;}}}
  function plotBrush(pixels,size,x,y,color){
    const offset=Math.floor((spriteBrushSize-1)/2),mirror=$('mirror').checked;
    for(let by=0;by<spriteBrushSize;by++)for(let bx=0;bx<spriteBrushSize;bx++){const px=x+bx-offset,py=y+by-offset;if(px>=0&&px<size&&py>=0&&py<size)pixels[py*size+px]=color;const mirrored=size-1-px;if(mirror&&mirrored>=0&&mirrored<size&&py>=0&&py<size)pixels[py*size+mirrored]=color;}
  }
  function floodSurface(pixels,size,start,color){const target=pixels[start.y*size+start.x];if(target===color)return false;const queue=[start.y*size+start.x],seen=new Uint8Array(size*size);while(queue.length){const current=queue.pop(),x=current%size,y=Math.floor(current/size);if(seen[current]||pixels[current]!==target)continue;seen[current]=1;pixels[current]=color;if(x>0)queue.push(current-1);if(x<size-1)queue.push(current+1);if(y>0)queue.push(current-size);if(y<size-1)queue.push(current+size);}return true;}
  function applyPrimitive(pixels,surface,start,end,tool){
    const size=surfaceSize(surface),color=tool==='eraser'?0:(surface==='sprite'?selectedColor:selectedLabelColor),plot=(x,y)=>plotBrush(pixels,size,x,y,color);
    if(tool==='fill')return floodSurface(pixels,size,start,color);
    if(tool==='pen'||tool==='eraser'||tool==='line'){rasterLine(start,end,plot);return true;}
    if(tool==='rect'){rasterLine({x:start.x,y:start.y},{x:end.x,y:start.y},plot);rasterLine({x:end.x,y:start.y},{x:end.x,y:end.y},plot);rasterLine({x:end.x,y:end.y},{x:start.x,y:end.y},plot);rasterLine({x:start.x,y:end.y},{x:start.x,y:start.y},plot);return true;}
    if(tool==='oval'){const cx=(start.x+end.x)/2,cy=(start.y+end.y)/2,rx=Math.abs(end.x-start.x)/2,ry=Math.abs(end.y-start.y)/2,steps=Math.max(12,Math.ceil(Math.max(rx,ry)*10));for(let step=0;step<steps;step++){const angle=step/steps*Math.PI*2;plot(Math.round(cx+Math.cos(angle)*rx),Math.round(cy+Math.sin(angle)*ry));}return true;}
    if(tool==='stamp'){
      const clipboard=surfaceClipboards[surface];if(!clipboard)return false;const left=start.x-Math.floor(clipboard.width/2),top=start.y-Math.floor(clipboard.height/2);
      for(let y=0;y<clipboard.height;y++)for(let x=0;x<clipboard.width;x++){const px=left+x,py=top+y;if(px>=0&&px<size&&py>=0&&py<size)pixels[py*size+px]=clipboard.pixels[y*clipboard.width+x];}return true;
    }
    return false;
  }
  function copySelection(surface){
    const selection=normalizeSelection(surfaceSelections[surface]);if(!selection)return;const pixels=readSurfacePixels(surface),size=surfaceSize(surface),width=selection.x1-selection.x0+1,height=selection.y1-selection.y0+1,copy=new Uint8Array(width*height);
    for(let y=0;y<height;y++)for(let x=0;x<width;x++)copy[y*width+x]=pixels[(selection.y0+y)*size+selection.x0+x];surfaceClipboards[surface]={width,height,pixels:copy};
  }
  function beginSurfaceGesture(surface,event){
    event.preventDefault();const canvas=surfaceCanvas(surface),point=surfacePoint(event,surface),stage=canvas.closest('.sprite-stage');canvas.setPointerCapture(event.pointerId);updateCanvasStatus(point);
    surfaceGesture={surface,tool:spriteTool,before:getSource(),start:point,last:point,changed:false,panX:event.clientX,panY:event.clientY,scrollLeft:stage.scrollLeft,scrollTop:stage.scrollTop};
    if(spriteTool==='pan')return;
    if(spriteTool==='picker'){const pixels=readSurfacePixels(surface);setSurfaceColor(surface,pixels[point.y*surfaceSize(surface)+point.x]);surfaceGesture=null;return;}
    if(spriteTool==='select'){surfaceSelections[surface]={x0:point.x,y0:point.y,x1:point.x,y1:point.y};drawSurfacePixels(surface,readSurfacePixels(surface));return;}
    if(['line','rect','oval'].includes(spriteTool)){const pixels=readSurfacePixels(surface,surfaceGesture.before);applyPrimitive(pixels,surface,point,point,spriteTool);drawSurfacePixels(surface,pixels);return;}
    const pixels=readSurfacePixels(surface),changed=applyPrimitive(pixels,surface,point,point,spriteTool);if(changed){writeSurfacePixels(surface,pixels);surfaceGesture.changed=true;}
  }
  function moveSurfaceGesture(event){
    if(!surfaceGesture||!event.buttons)return;event.preventDefault();const gesture=surfaceGesture,point=surfacePoint(event,gesture.surface);updateCanvasStatus(point);
    if(gesture.tool==='pan'){const stage=surfaceCanvas(gesture.surface).closest('.sprite-stage');stage.scrollLeft=gesture.scrollLeft-(event.clientX-gesture.panX);stage.scrollTop=gesture.scrollTop-(event.clientY-gesture.panY);return;}
    if(gesture.tool==='select'){surfaceSelections[gesture.surface].x1=point.x;surfaceSelections[gesture.surface].y1=point.y;drawSurfacePixels(gesture.surface,readSurfacePixels(gesture.surface));return;}
    if(['line','rect','oval'].includes(gesture.tool)){const pixels=readSurfacePixels(gesture.surface,gesture.before);applyPrimitive(pixels,gesture.surface,gesture.start,point,gesture.tool);drawSurfacePixels(gesture.surface,pixels);gesture.last=point;return;}
    if(gesture.tool==='pen'||gesture.tool==='eraser'){const pixels=readSurfacePixels(gesture.surface);applyPrimitive(pixels,gesture.surface,gesture.last,point,gesture.tool);writeSurfacePixels(gesture.surface,pixels);gesture.changed=true;gesture.last=point;}
  }
  function endSurfaceGesture(){
    if(!surfaceGesture)return;const gesture=surfaceGesture;
    if(['line','rect','oval'].includes(gesture.tool)){const pixels=readSurfacePixels(gesture.surface,gesture.before);applyPrimitive(pixels,gesture.surface,gesture.start,gesture.last,gesture.tool);writeSurfacePixels(gesture.surface,pixels,gesture.before);gesture.changed=true;}
    if(gesture.tool==='select'){copySelection(gesture.surface);drawSurfacePixels(gesture.surface,readSurfacePixels(gesture.surface));}
    if(gesture.changed&&getSource()!==gesture.before){const undo=gesture.surface==='sprite'?spriteUndo:labelUndo,redo=gesture.surface==='sprite'?spriteRedo:labelRedo;undo.push(gesture.before);if(undo.length>30)undo.shift();redo.length=0;}
    surfaceGesture=null;updateCanvasStatus();
  }
  function undoSurface(){const undo=spriteSurface==='sprite'?spriteUndo:labelUndo,redo=spriteSurface==='sprite'?spriteRedo:labelRedo;if(!undo.length)return;redo.push(getSource());setSource(undo.pop());drawSpriteSurface();}
  function redoSurface(){const undo=spriteSurface==='sprite'?spriteUndo:labelUndo,redo=spriteSurface==='sprite'?spriteRedo:labelRedo;if(!redo.length)return;undo.push(getSource());setSource(redo.pop());drawSpriteSurface();}
  function clearSurface(){const before=getSource(),pixels=readSurfacePixels(spriteSurface);pixels.fill(0);writeSurfacePixels(spriteSurface,pixels);const undo=spriteSurface==='sprite'?spriteUndo:labelUndo,redo=spriteSurface==='sprite'?spriteRedo:labelRedo;undo.push(before);if(undo.length>30)undo.shift();redo.length=0;}
  function transformSurface(kind){
    const before=getSource(),size=surfaceSize(spriteSurface),pixels=readSurfacePixels(spriteSurface),next=new Uint8Array(pixels.length);
    for(let y=0;y<size;y++)for(let x=0;x<size;x++){let sx=x,sy=y;if(kind==='h')sx=size-1-x;if(kind==='v')sy=size-1-y;if(kind==='r'){sx=y;sy=size-1-x;}next[y*size+x]=pixels[sy*size+sx];}
    writeSurfacePixels(spriteSurface,next);const undo=spriteSurface==='sprite'?spriteUndo:labelUndo,redo=spriteSurface==='sprite'?spriteRedo:labelRedo;undo.push(before);if(undo.length>30)undo.shift();redo.length=0;
  }
  function drawFlags(){const value=Cart.readFlag(getSource(),selectedSprite);$('flag-value').textContent='0x'+value.toString(16).padStart(2,'0');document.querySelectorAll('#sprite-flags button').forEach((button,bit)=>{const active=!!(value&(1<<bit));button.classList.toggle('active',active);button.setAttribute('aria-pressed',String(active));});}
  function toggleFlag(bit){const value=Cart.readFlag(getSource(),selectedSprite)^(1<<bit);setSource(Cart.writeFlag(getSource(),selectedSprite,value));drawFlags();}
  function buildFlags(){const colors=palette.slice(8,16);for(let bit=0;bit<8;bit++){const button=document.createElement('button');button.type='button';button.style.setProperty('--flag-color',colors[bit]);button.setAttribute('aria-label','Sprite flag '+bit);button.setAttribute('aria-pressed','false');button.onclick=()=>toggleFlag(bit);$('sprite-flags').append(button);}}
  function buildSpriteSlots(){
    for(let bank=0;bank<4;bank++){const option=document.createElement('option');option.value=bank;option.textContent='Bank '+bank+' · '+(bank*64)+'–'+(bank*64+63);$('sprite-bank').append(option);}
    for(let index=0;index<64;index++){const button=document.createElement('button'),canvas=document.createElement('canvas'),number=document.createElement('span');canvas.width=32;canvas.height=32;button.append(canvas,number);button.onclick=()=>setSpriteSelection((+$('sprite-bank').value||0)*64+index);$('sprite-slots').append(button);}
    $('sprite-bank').value=0;drawSpriteSlots();
  }

  function tilePixel(tile,x,y,gfx){return gfxPixel(gfx,(tile%16)*8+x,Math.floor(tile/16)*8+y)}
  function mapData(){const explicit=section('map',32,256),gfx=section('gfx',128,128),rows=Array.from({length:64},(_,y)=>Array(128).fill(0));for(let y=0;y<32;y++)for(let x=0;x<128;x++)rows[y][x]=parseInt(explicit[y].slice(x*2,x*2+2),16)||0;for(let y=32;y<64;y++)for(let x=0;x<128;x++)rows[y][x]=parseInt((gfx[64+(y-32)]||'').slice(x*2,x*2+2),16)||0;return {rows,explicit,gfx};}
  function writeMap(data){for(let y=0;y<32;y++)data.explicit[y]=data.rows[y].map(v=>v.toString(16).padStart(2,'0')).join('');for(let y=32;y<64;y++)data.gfx[64+y-32]=data.rows[y].map(v=>v.toString(16).padStart(2,'0')).join('');writeSection('map',data.explicit);writeSection('gfx',data.gfx);}
  function drawMap(){const ctx=$('map-canvas').getContext('2d'),data=mapData(),gfx=data.gfx,sx=Math.max(0,Math.min(112,+$('map-x').value||0)),sy=Math.max(0,Math.min(48,+$('map-y').value||0));ctx.imageSmoothingEnabled=false;for(let my=0;my<16;my++)for(let mx=0;mx<16;mx++){const tile=data.rows[sy+my][sx+mx];for(let py=0;py<8;py++)for(let px=0;px<8;px++){ctx.fillStyle=palette[tilePixel(tile,px,py,gfx)];ctx.fillRect(mx*8+px,my*8+py,1,1);}}ctx.strokeStyle='rgba(167,175,189,.22)';ctx.lineWidth=.35;for(let cell=0;cell<=16;cell++){const p=cell*8+.175;ctx.beginPath();ctx.moveTo(p,0);ctx.lineTo(p,128);ctx.stroke();ctx.beginPath();ctx.moveTo(0,p);ctx.lineTo(128,p);ctx.stroke();}}
  function mapPoint(event){const r=$('map-canvas').getBoundingClientRect(),mx=Math.floor((event.clientX-r.left)*16/r.width),my=Math.floor((event.clientY-r.top)*16/r.height);return[Math.max(0,Math.min(127,(+$('map-x').value||0)+mx)),Math.max(0,Math.min(63,(+$('map-y').value||0)+my))];}
  function setMapTileSelection(value){$('tile-id').value=value;document.querySelectorAll('#tile-picker button').forEach((button,i)=>button.classList.toggle('active',i===value));}
  function paintMap(event){const data=mapData(),[x,y]=mapPoint(event),tool=$('map-tool').value,tile=Math.max(0,Math.min(255,+$('tile-id').value||0));if(tool==='pick'){setMapTileSelection(data.rows[y][x]);return;}if(tool==='fill'){const target=data.rows[y][x];if(target!==tile){const queue=[[x,y]],seen=new Set;while(queue.length){const [px,py]=queue.pop(),key=px+','+py;if(px<0||px>127||py<0||py>63||seen.has(key)||data.rows[py][px]!==target)continue;seen.add(key);data.rows[py][px]=tile;queue.push([px-1,py],[px+1,py],[px,py-1],[px,py+1]);}}}else if(lastMapPoint){let [px,py]=lastMapPoint,dx=Math.abs(x-px),sx=px<x?1:-1,dy=-Math.abs(y-py),sy=py<y?1:-1,error=dx+dy;while(true){data.rows[py][px]=tile;if(px===x&&py===y)break;const twice=2*error;if(twice>=dy){error+=dy;px+=sx;}if(twice<=dx){error+=dx;py+=sy;}}}else data.rows[y][x]=tile;lastMapPoint=[x,y];writeMap(data);drawMap();}
  function drawTilePicker(){for(let i=0;i<256;i++){const button=document.createElement('button');button.textContent=i;button.onclick=()=>setMapTileSelection(i);$('tile-picker').append(button);}setMapTileSelection(1);}

  const instrumentNames=['Triangle','Tilt saw','Saw','Square','Pulse','Organ','Noise','Phaser'];
  const instrumentGlyphs=['△','╱','╱│','▔▁','▮▁','⌁','▥','≈'];
  const instrumentColors=['#29adff','#00e436','#ffec27','#ffa300','#ff77a8','#83769c','#c2c3c7','#ff004d'];
  const effectNames=['None','Slide','Vibrato','Drop','Fade in','Fade out','Arp fast','Arp slow'];
  const effectLabels=['—','SL','VB','DR','IN','OUT','AF','AS'];
  const clamp=SfxEditor.clamp;
  function currentSfxFromUi(){
    if(!currentSfx)currentSfx=Cart.readSfx(getSource(),+$('sfx-id').value||0);
    currentSfx.speed=clamp(+$('sfx-speed').value||1,1,255);
    currentSfx.loopStart=clamp(+$('sfx-loop-start').value||0,0,31);
    currentSfx.loopEnd=clamp(+$('sfx-loop-end').value||0,0,31);
    return currentSfx;
  }
  function recordSfxSnapshot(before){if(before===getSource())return;sfxUndo.push(before);if(sfxUndo.length>30)sfxUndo.shift();sfxRedo=[];}
  function commitSfxMutation(mutation){const before=getSource();mutation();writeSfx();recordSfxSnapshot(before);}
  function undoSfx(){const prior=sfxUndo.pop();if(!prior)return;stopPreview();sfxRedo.push(getSource());setSource(prior);loadSfx();}
  function redoSfx(){const next=sfxRedo.pop();if(!next)return;stopPreview();sfxUndo.push(getSource());setSource(next);loadSfx();}
  function updateSfxSelection(){
    const note=currentSfx?.notes[selectedSfxStep]||{pitch:0,volume:0,waveform:0,effect:0};
    $('sfx-step-summary').textContent=`Step ${String(selectedSfxStep).padStart(2,'0')} · ${SfxEditor.pitchName(note.pitch)} · Vol ${note.volume} · ${instrumentNames[note.waveform&7]} · ${effectNames[note.effect&7]}`;
    $('sfx-waveform-label').textContent=instrumentNames[selectedSfxInstrument];$('sfx-effect-label').textContent=effectNames[selectedSfxEffect];
    document.querySelectorAll('#sfx-instruments button').forEach((button,i)=>{const active=i===selectedSfxInstrument;button.classList.toggle('active',active);button.setAttribute('aria-pressed',String(active));});
    document.querySelectorAll('#sfx-effects button').forEach((button,i)=>{const active=i===selectedSfxEffect;button.classList.toggle('active',active);button.setAttribute('aria-pressed',String(active));});
    document.querySelectorAll('.sfx-tracker-row').forEach((row,i)=>row.classList.toggle('active',i===selectedSfxStep));
  }
  function selectSfxStep(index,pick=false){
    selectedSfxStep=clamp(index|0,0,31);const note=currentSfx?.notes[selectedSfxStep];
    if(pick&&note?.volume){selectedSfxInstrument=note.waveform&7;selectedSfxEffect=note.effect&7;}
    updateSfxSelection();drawSfxCharts();scrollSfxStepIntoView();
  }
  function selectSfxInstrument(index,apply=true){
    selectedSfxInstrument=clamp(index|0,0,7);const note=currentSfx?.notes[selectedSfxStep];
    if(apply&&note?.volume)commitSfxMutation(()=>{note.waveform=selectedSfxInstrument;});else updateSfxSelection();
  }
  function selectSfxEffect(index,apply=true){
    selectedSfxEffect=clamp(index|0,0,7);const note=currentSfx?.notes[selectedSfxStep];
    if(apply&&note?.volume)commitSfxMutation(()=>{note.effect=selectedSfxEffect;});else updateSfxSelection();
  }
  function setSfxView(view,persist=true){
    sfxView=view==='tracker'?'tracker':'pitch';
    $('sfx-view-pitch').classList.toggle('active',sfxView==='pitch');$('sfx-view-pitch').setAttribute('aria-selected',String(sfxView==='pitch'));
    $('sfx-view-tracker').classList.toggle('active',sfxView==='tracker');$('sfx-view-tracker').setAttribute('aria-selected',String(sfxView==='tracker'));
    $('sfx-pitch-workspace').classList.toggle('hidden',sfxView!=='pitch');$('sfx-tracker-workspace').classList.toggle('hidden',sfxView!=='tracker');
    $('sfx-view-hint').textContent=sfxView==='tracker'?'Tracker exposes all 32 steps for precise Pitch, Waveform, Volume, and Effect editing. Tap a step number to select it.':'Pitch mode matches PICO-8’s drawing workflow: drag directly over the 32-step Pitch and Volume lanes. Waveform and effect apply to the selected step and become the brush for newly drawn notes; Tracker remains available for precise edits.';
    if(currentSfx){currentSfx.editorMode=(currentSfx.editorMode&~1)|(sfxView==='tracker'?1:0);if(persist)writeSfx(false);}
    if(sfxView==='tracker')renderSfxTracker();else{drawSfxCharts();scrollSfxStepIntoView();}
  }
  function scrollSfxStepIntoView(){if(sfxZoom!=='2x')return;requestAnimationFrame(()=>{const scroll=$('sfx-timeline-scroll'),canvas=$('sfx-pitch-canvas'),width=canvas.getBoundingClientRect().width,left=36/640*width,column=(632-36)/32/640*width,target=left+(selectedSfxStep+.5)*column;scroll.scrollTo({left:Math.max(0,target-scroll.clientWidth/2),behavior:'smooth'});});}
  function setSfxZoom(zoom){sfxZoom=zoom==='2x'?'2x':'fit';$('sfx-timeline-scroll').classList.toggle('zoomed',sfxZoom==='2x');$('sfx-zoom-fit').classList.toggle('active',sfxZoom==='fit');$('sfx-zoom-fit').setAttribute('aria-pressed',String(sfxZoom==='fit'));$('sfx-zoom-2x').classList.toggle('active',sfxZoom==='2x');$('sfx-zoom-2x').setAttribute('aria-pressed',String(sfxZoom==='2x'));scrollSfxStepIntoView();}
  function setSfxId(id){sfxUndo=[];sfxRedo=[];$('sfx-id').value=(id+64)%64;loadSfx();}
  function loadSfx(){
    stopPreview();currentSfx=Cart.readSfx(getSource(),+$('sfx-id').value||0);
    $('sfx-speed').value=currentSfx.speed||1;$('sfx-loop-start').value=currentSfx.loopStart;$('sfx-loop-end').value=currentSfx.loopEnd;
    selectedSfxStep=clamp(selectedSfxStep,0,31);const note=currentSfx.notes[selectedSfxStep];if(note.volume){selectedSfxInstrument=note.waveform&7;selectedSfxEffect=note.effect&7;}
    setSfxView((currentSfx.editorMode&1)?'tracker':'pitch',false);updateSfxSelection();drawSfxCharts();
  }
  function writeSfx(redraw=true){
    const value=currentSfxFromUi();$('sfx-speed').value=value.speed;$('sfx-loop-start').value=value.loopStart;$('sfx-loop-end').value=value.loopEnd;
    setSource(Cart.writeSfx(getSource(),+$('sfx-id').value||0,value));
    updateSfxSelection();if(redraw)drawSfxCharts();
  }
  function buildSfx(){
    instrumentNames.forEach((name,index)=>{const button=document.createElement('button'),glyph=document.createElement('span');glyph.className='sfx-wave-icon';glyph.textContent=instrumentGlyphs[index];button.append(glyph);button.style.background=`color-mix(in srgb, ${instrumentColors[index]} 24%, var(--surface-control))`;button.title=name;button.setAttribute('aria-label',name+' waveform');button.onclick=()=>selectSfxInstrument(index);$('sfx-instruments').append(button);});
    effectNames.forEach((name,index)=>{const button=document.createElement('button');button.textContent=effectLabels[index];button.title=name;button.setAttribute('aria-label',name+' effect');button.onclick=()=>selectSfxEffect(index);$('sfx-effects').append(button);});
    selectSfxInstrument(0,false);selectSfxEffect(0,false);
  }
  function sfxChart(channel='pitch'){const pitch=channel==='pitch',canvas=$(pitch?'sfx-pitch-canvas':'sfx-volume-canvas');return{canvas,ctx:canvas.getContext('2d'),left:36,top:pitch?10:8,right:632,bottom:pitch?326:104};}
  function previewStep(){
    if(!previewState||previewState.kind!=='sfx'||!audioContext)return-1;
    const elapsed=audioContext.currentTime-previewState.start;if(elapsed<0)return-1;
    if(previewState.loopStart<previewState.loopEnd&&elapsed>=previewState.loopStart*previewState.step){const size=previewState.loopEnd-previewState.loopStart+1;return previewState.loopStart+(Math.floor(elapsed/previewState.step)-previewState.loopStart)%size;}
    return Math.floor(elapsed/previewState.step);
  }
  function drawSfxGrid(chart,levels){
    const {ctx,left,top,right,bottom}=chart,width=right-left,height=bottom-top,column=width/32;
    ctx.clearRect(0,0,chart.canvas.width,chart.canvas.height);ctx.fillStyle='#080b12';ctx.fillRect(0,0,chart.canvas.width,chart.canvas.height);
    const loopStart=clamp(currentSfx.loopStart|0,0,31),loopEnd=clamp(currentSfx.loopEnd|0,0,31);
    if(loopStart<loopEnd){ctx.fillStyle='rgba(89,106,165,.2)';ctx.fillRect(left+loopStart*column,top,(loopEnd-loopStart+1)*column,height);}
    ctx.font='11px system-ui';ctx.textBaseline='middle';ctx.textAlign='right';
    levels.forEach(level=>{const y=bottom-level.value/levels[levels.length-1].max*height;ctx.strokeStyle='rgba(167,175,189,.18)';ctx.beginPath();ctx.moveTo(left,y);ctx.lineTo(right,y);ctx.stroke();ctx.fillStyle='#707887';ctx.fillText(level.label,left-6,y);});
    for(let step=0;step<=32;step++){const x=left+step*column;ctx.strokeStyle=step%4===0?'rgba(167,175,189,.25)':'rgba(167,175,189,.08)';ctx.beginPath();ctx.moveTo(x,top);ctx.lineTo(x,bottom);ctx.stroke();if(step<32&&step%4===0){ctx.fillStyle='#707887';ctx.textAlign='center';ctx.fillText(String(step),x+column*.5,bottom+14);ctx.textAlign='right';}}
    const playing=previewStep();if(playing>=0&&playing<32){ctx.fillStyle='rgba(255,236,39,.2)';ctx.fillRect(left+playing*column,top,column,height);}
    ctx.strokeStyle='#596aa5';ctx.lineWidth=2;ctx.strokeRect(left+selectedSfxStep*column+1,top+1,column-2,height-2);
    ctx.strokeStyle='#343d4c';ctx.lineWidth=1;ctx.strokeRect(left+.5,top+.5,width-1,height-1);return{width,height,column};
  }
  function drawSfxPitch(){
    if(!currentSfx)return;const chart=sfxChart('pitch'),{ctx,left,top,bottom}=chart,{column,height}=drawSfxGrid(chart,[{value:0,max:63,label:'C0'},{value:24,max:63,label:'C2'},{value:48,max:63,label:'C4'},{value:60,max:63,label:'C5'}]);
    currentSfx.notes.forEach((note,index)=>{const x=left+(index+.5)*column,barWidth=Math.max(5,column*.56),y=bottom-clamp(note.pitch,0,63)/63*height;if(!note.volume)return;ctx.fillStyle='#1d2b53';ctx.fillRect(x-barWidth/2,y,barWidth,bottom-y);ctx.fillStyle=instrumentColors[note.waveform&7];ctx.fillRect(x-barWidth/2,y-4,barWidth,6);if(note.effect){ctx.fillStyle='#fff1e8';ctx.font='9px system-ui';ctx.textAlign='center';ctx.fillText(effectLabels[note.effect&7],x,Math.max(top+7,y-10));}});
  }
  function drawSfxVolume(){
    if(!currentSfx)return;const chart=sfxChart('volume'),{ctx,left,bottom}=chart,{column,height}=drawSfxGrid(chart,[{value:0,max:7,label:'0'},{value:4,max:7,label:'4'},{value:7,max:7,label:'7'}]);
    currentSfx.notes.forEach((note,index)=>{const x=left+(index+.5)*column,barWidth=Math.max(5,column*.58),value=clamp(note.volume,0,7),y=bottom-value/7*height;if(!value)return;ctx.fillStyle=instrumentColors[note.waveform&7];ctx.globalAlpha=.82;ctx.fillRect(x-barWidth/2,y,barWidth,bottom-y);ctx.globalAlpha=1;ctx.fillStyle='#ff77a8';ctx.fillRect(x-barWidth/2,y-3,barWidth,4);});
  }
  function drawSfxCharts(){drawSfxPitch();drawSfxVolume();}
  function sfxPoint(event,channel){
    const chart=sfxChart(channel),rect=chart.canvas.getBoundingClientRect(),x=(event.clientX-rect.left)*chart.canvas.width/rect.width,y=(event.clientY-rect.top)*chart.canvas.height/rect.height,step=clamp(Math.floor((x-chart.left)/(chart.right-chart.left)*32),0,31);
    return channel==='pitch'?{x:step,pitch:clamp(Math.round((chart.bottom-y)/(chart.bottom-chart.top)*63),0,63)}:{x:step,volume:clamp(Math.round((chart.bottom-y)/(chart.bottom-chart.top)*7),0,7)};
  }
  function paintSfx(event,channel){
    if(!currentSfx)return;const point=sfxPoint(event,channel),prior=channel==='pitch'?lastSfxPoint:lastSfxVolumePoint,key=channel==='pitch'?'pitch':'volume',points=SfxEditor.interpolatePoints(prior,point,key,0,channel==='pitch'?63:7);
    points.forEach(item=>{currentSfx.notes[item.x]=SfxEditor.patchNote(currentSfx.notes[item.x],channel,item[key],{waveform:selectedSfxInstrument,effect:selectedSfxEffect,volume:7});});
    selectedSfxStep=point.x;if(channel==='pitch')lastSfxPoint=point;else lastSfxVolumePoint=point;writeSfx();
  }
  function buildTrackerSelect(values,value,onchange,label){const select=document.createElement('select');select.setAttribute('aria-label',label);values.forEach((name,index)=>{const option=document.createElement('option');option.value=index;option.textContent=name;select.append(option);});select.value=value;select.onchange=onchange;return select;}
  function renderSfxTracker(){
    if(!currentSfx)return;const rows=$('sfx-tracker-rows');rows.replaceChildren();
    currentSfx.notes.forEach((note,index)=>{const row=document.createElement('div'),step=document.createElement('button');row.className='sfx-tracker-row';step.type='button';step.textContent=String(index).padStart(2,'0');step.setAttribute('aria-label','Select step '+index);step.onclick=()=>selectSfxStep(index,true);row.append(step);
      const mutate=(key,value)=>commitSfxMutation(()=>{note[key]=+value;selectedSfxStep=index;});
      row.append(buildTrackerSelect(Array.from({length:64},(_,i)=>SfxEditor.pitchName(i)),note.pitch,event=>mutate('pitch',event.target.value),'Pitch for step '+index));
      row.append(buildTrackerSelect(instrumentNames,note.waveform&7,event=>mutate('waveform',event.target.value),'Waveform for step '+index));
      row.append(buildTrackerSelect(Array.from({length:8},(_,i)=>String(i)),note.volume,event=>mutate('volume',event.target.value),'Volume for step '+index));
      row.append(buildTrackerSelect(effectNames,note.effect&7,event=>mutate('effect',event.target.value),'Effect for step '+index));rows.append(row);
    });updateSfxSelection();
  }

  function ensureAudio(){const Audio=window.AudioContext||window.webkitAudioContext;if(!Audio)throw new Error('Audio preview is unavailable');if(!audioContext)audioContext=new Audio();return audioContext.resume().then(()=>audioContext);}
  function trackNode(node){previewNodes.push(node);return node;}
  function noteFrequency(pitch){return 65.406*Math.pow(2,clamp(pitch,0,63)/12);}
  function periodicWave(kind){
    const real=new Float32Array(12),imag=new Float32Array(12);
    for(let harmonic=1;harmonic<12;harmonic++)imag[harmonic]=kind==='pulse'?2*Math.sin(Math.PI*harmonic*.25)/(Math.PI*harmonic):kind==='organ'?(harmonic<=5?[1,.72,.45,.24,.12][harmonic-1]:0):kind==='tilt'?1/(harmonic*Math.sqrt(harmonic)):0;
    return audioContext.createPeriodicWave(real,imag,{disableNormalization:false});
  }
  function scheduleVoice(note,next,start,duration,notes=null,index=0,speed=16){
    if(!note.volume)return;const context=audioContext,gain=trackNode(context.createGain()),level=Math.max(.0001,note.volume/7*.17),end=start+duration,wave=note.waveform&7;
    gain.connect(context.destination);gain.gain.setValueAtTime(note.effect===4?.0001:level,start);if(note.effect===4)gain.gain.exponentialRampToValueAtTime(level,end);if(note.effect===5)gain.gain.exponentialRampToValueAtTime(.0001,end);if(note.effect===1&&next?.volume)gain.gain.linearRampToValueAtTime(Math.max(.0001,next.volume/7*.17),end);
    if(wave===6){
      const length=Math.max(1,Math.ceil(context.sampleRate*duration)),buffer=context.createBuffer(1,length,context.sampleRate),data=buffer.getChannelData(0);for(let i=0;i<length;i++)data[i]=Math.random()*2-1;
      const source=trackNode(context.createBufferSource()),filter=trackNode(context.createBiquadFilter());source.buffer=buffer;filter.type='bandpass';filter.frequency.setValueAtTime(noteFrequency(note.pitch),start);filter.Q.value=.8;if(note.effect===1&&next?.volume)filter.frequency.linearRampToValueAtTime(noteFrequency(next.pitch),end);if(note.effect===3)filter.frequency.exponentialRampToValueAtTime(40,end);source.connect(filter);filter.connect(gain);source.start(start);source.stop(end);return;
    }
    const oscillator=trackNode(context.createOscillator()),types=['triangle','sawtooth','sawtooth','square','square','sine','square','sawtooth'];oscillator.type=types[wave];if(wave===1)oscillator.setPeriodicWave(periodicWave('tilt'));if(wave===4)oscillator.setPeriodicWave(periodicWave('pulse'));if(wave===5)oscillator.setPeriodicWave(periodicWave('organ'));
    const frequency=noteFrequency(note.pitch);oscillator.frequency.setValueAtTime(frequency,start);
    if(note.effect===1&&next?.volume)oscillator.frequency.linearRampToValueAtTime(noteFrequency(next.pitch),end);else if(note.effect===3)oscillator.frequency.exponentialRampToValueAtTime(24,end);
    if((note.effect===6||note.effect===7)&&notes){const group=Math.floor(index/4)*4,arpNotes=notes.slice(group,group+4).filter(item=>item.volume),ticks=(note.effect===6?4:8)*(speed<=8?.5:1),interval=Math.max(1/120,ticks/120);for(let at=start,step=0;at<end;at+=interval,step++)oscillator.frequency.setValueAtTime(noteFrequency((arpNotes[step%Math.max(1,arpNotes.length)]||note).pitch),at);}
    oscillator.connect(gain);oscillator.start(start);oscillator.stop(end);
    if(note.effect===2){const lfo=trackNode(context.createOscillator()),depth=trackNode(context.createGain());lfo.frequency.value=7;depth.gain.value=Math.max(1,frequency/48);lfo.connect(depth);depth.connect(oscillator.frequency);lfo.start(start);lfo.stop(end);}
    if(wave===7){const second=trackNode(context.createOscillator());second.type='sawtooth';second.frequency.setValueAtTime(frequency,start);second.detune.value=11;second.connect(gain);second.start(start);second.stop(end);}
  }
  function sfxLength(sfx){const count=sfx.loopStart>0&&sfx.loopEnd===0?sfx.loopStart:32;return{count,step:clamp(sfx.speed||1,1,255)/120};}
  function scheduleSfx(sfx,start){const timing=sfxLength(sfx);for(let index=0;index<timing.count;index++)scheduleVoice(sfx.notes[index],sfx.notes[index+1],start+index*timing.step,timing.step*.96,sfx.notes,index,sfx.speed);return timing;}
  function fillLoopPreview(){
    if(!previewState||previewState.kind!=='sfx'||!previewState.looping)return;const state=previewState,horizon=audioContext.currentTime+2;
    while(state.scheduledUntil<horizon){const index=state.nextIndex,nextIndex=index>=state.loopEnd?state.loopStart:index+1;scheduleVoice(currentSfx.notes[index],currentSfx.notes[nextIndex],state.scheduledUntil,state.step*.96,currentSfx.notes,index,currentSfx.speed);state.scheduledUntil+=state.step;state.nextIndex=nextIndex;}
  }
  function currentMusicPreviewSegment(){if(!previewState?.kind?.startsWith('music')||!audioContext)return null;const now=audioContext.currentTime;return previewState.segments?.find(segment=>now>=segment.start&&now<segment.end)||null;}
  function updateMusicPlayingState(){const segment=currentMusicPreviewSegment(),pattern=segment?.pattern;document.querySelectorAll('.music-pattern-slot').forEach(button=>button.classList.toggle('playing',+button.dataset.pattern===pattern));if($('music-status')&&previewState?.kind?.startsWith('music'))$('music-status').textContent=segment?'Playing pattern '+String(pattern).padStart(2,'0')+' · step '+String(Math.max(0,Math.min(31,Math.floor((audioContext.currentTime-segment.start)/(segment.baseStep||.1))))).padStart(2,'0'):'Preparing pattern…';}
  function updatePreviewButtons(){const kind=previewState?.kind||'';$('sfx-play').setAttribute('aria-pressed',String(kind==='sfx'));$('music-play').setAttribute('aria-pressed',String(kind==='music-pattern'));$('music-play-flow').setAttribute('aria-pressed',String(kind==='music-flow'));}
  function stopPreview(redraw=true){cancelAnimationFrame(previewAnimation);previewAnimation=0;clearInterval(previewScheduleTimer);previewScheduleTimer=0;previewNodes.forEach(node=>{try{if(typeof node.stop==='function')node.stop();if(typeof node.disconnect==='function')node.disconnect();}catch(_){}});previewNodes=[];previewState=null;if($('sfx-play'))updatePreviewButtons();if(redraw&&currentSfx)drawSfxCharts();if(redraw&&$('music-channels')){drawMusicChannels();updateMusicPlayingState();updateMusicStatus();}}
  function animatePreview(){if(!previewState||!audioContext)return;if(Number.isFinite(previewState.end)&&audioContext.currentTime>=previewState.end){stopPreview();return;}if(previewState.kind==='sfx')drawSfxCharts();if(previewState.kind.startsWith('music')){drawMusicChannels();updateMusicPlayingState();}previewAnimation=requestAnimationFrame(animatePreview);}
  async function previewSfx(){
    writeSfx(false);stopPreview();await ensureAudio();const start=audioContext.currentTime+.04,step=clamp(currentSfx.speed||1,1,255)/120,loopStart=clamp(currentSfx.loopStart|0,0,31),loopEnd=clamp(currentSfx.loopEnd|0,0,31),looping=loopStart<loopEnd;
    if(looping){previewState={kind:'sfx',start,step,count:32,end:Infinity,loopStart,loopEnd,looping:true,scheduledUntil:start,nextIndex:0};fillLoopPreview();previewScheduleTimer=setInterval(fillLoopPreview,500);}
    else{const timing=scheduleSfx(currentSfx,start);previewState={kind:'sfx',start,step:timing.step,count:timing.count,end:start+timing.step*timing.count,loopStart,loopEnd,looping:false};}
    updatePreviewButtons();animatePreview();
  }

  function musicAt(pattern){return Cart.readMusic(getSource(),clamp(pattern,0,63));}
  function readMusicUi(){let flags=0;document.querySelectorAll('#music-flags button').forEach(button=>{if(button.classList.contains('active'))flags|=1<<(+button.dataset.bit||0);});return{flags,channels:Array.from(document.querySelectorAll('.music-channel'),card=>({enabled:card.querySelector('.music-channel-toggle').classList.contains('active'),sfx:+card.querySelector('.music-channel-sfx').value||0}))};}
  function writeMusic(){setSource(Cart.writeMusic(getSource(),currentMusicPattern,readMusicUi()));}
  function recordMusicSnapshot(before){if(before===getSource())return;musicUndo.push(before);if(musicUndo.length>30)musicUndo.shift();musicRedo=[];updateMusicHistoryButtons();}
  function commitMusicMutation(mutator){stopPreview();const before=getSource(),music=MusicEditor.clonePattern(musicAt(currentMusicPattern));mutator(music);setSource(Cart.writeMusic(before,currentMusicPattern,music));recordMusicSnapshot(before);loadMusic();}
  function undoMusic(){const prior=musicUndo.pop();if(!prior)return;stopPreview();musicRedo.push(getSource());setSource(prior);loadMusic();}
  function redoMusic(){const next=musicRedo.pop();if(!next)return;stopPreview();musicUndo.push(getSource());setSource(next);loadMusic();}
  function updateMusicHistoryButtons(){if(!$('music-undo'))return;$('music-undo').disabled=!musicUndo.length;$('music-redo').disabled=!musicRedo.length;$('music-paste').disabled=!musicClipboard;}
  function musicSlotSummary(id,sfx=Cart.readSfx(getSource(),id)){const audible=sfx.notes.filter(note=>note.volume).length,loop=sfx.loopStart<sfx.loopEnd?'LOOP '+sfx.loopStart+'→'+sfx.loopEnd:sfx.loopStart>0&&sfx.loopEnd===0?'LEN '+sfx.loopStart:'32 steps';return{audible,sfx,text:'SFX '+String(id).padStart(2,'0')+' · '+audible+' notes · SPD '+(sfx.speed||1)+' · '+loop};}
  function refreshMusicSfxOptions(select,summaries){Array.from(select.options).forEach(option=>{const summary=summaries[+option.value];option.textContent=String(option.value).padStart(2,'0')+' '+(summary.audible?'●':'○');option.setAttribute('aria-label','SFX '+String(option.value).padStart(2,'0')+(summary.audible?', '+summary.audible+' notes':', empty'));});}
  function renderMusicPatternStrip(){document.querySelectorAll('.music-pattern-slot').forEach(button=>{const pattern=+button.dataset.pattern,music=musicAt(pattern),active=pattern===currentMusicPattern,enabled=music.channels.filter(channel=>channel.enabled).length;button.classList.toggle('active',active);button.setAttribute('aria-selected',String(active));button.querySelectorAll('.music-pattern-dots i').forEach((dot,index)=>dot.classList.toggle('on',music.channels[index].enabled));const flags=(music.flags&1?'↳':'')+(music.flags&2?'↩':'')+(music.flags&4?'■':'');button.querySelector('.music-pattern-flags').textContent=flags;button.setAttribute('aria-label','Pattern '+String(pattern).padStart(2,'0')+', '+enabled+' channels'+(flags?', flags '+flags:''));});updateMusicPlayingState();}
  function drawMusicChannel(card,index,music){
    const channel=music.channels[index],summary=musicSlotSummary(channel.sfx),canvas=card.querySelector('canvas'),ctx=canvas.getContext('2d'),width=canvas.width,height=canvas.height,row=height/32,segment=currentMusicPreviewSegment(),playing=!!(segment&&segment.pattern===currentMusicPattern&&channel.enabled),activeStep=playing?MusicEditor.channelStep(summary.sfx,audioContext.currentTime-segment.start):-1;
    card.classList.toggle('disabled',!channel.enabled);card.classList.toggle('playing',playing);card.querySelector('.music-channel-toggle').classList.toggle('active',channel.enabled);card.querySelector('.music-channel-toggle').setAttribute('aria-pressed',String(channel.enabled));card.querySelector('.music-channel-toggle').textContent=channel.enabled?'●':'○';card.querySelector('.music-channel-sfx').value=channel.sfx;card.querySelector('.music-channel-summary').textContent=summary.text;
    ctx.clearRect(0,0,width,height);ctx.fillStyle='#080a0f';ctx.fillRect(0,0,width,height);ctx.strokeStyle='#202944';ctx.lineWidth=1;for(let step=0;step<=32;step+=8){const y=Math.round(step*row)+.5;ctx.beginPath();ctx.moveTo(0,y);ctx.lineTo(width,y);ctx.stroke();}
    summary.sfx.notes.forEach((note,step)=>{const y=step*row;if(step===activeStep){ctx.fillStyle='rgba(101,213,138,.24)';ctx.fillRect(0,y,width,row);}if(!channel.enabled||!note.volume)return;const x=12+note.pitch/63*(width-28),size=Math.max(3,2+note.volume*1.15);ctx.fillStyle=palette[[12,13,14,9,10,11,6,8][note.waveform&7]];ctx.globalAlpha=.52+note.volume/15;ctx.fillRect(Math.round(x-size/2),Math.round(y+Math.max(0,(row-size*.42)/2)),Math.round(size),Math.max(2,Math.round(Math.min(row-1,size*.42))));ctx.globalAlpha=1;});
    if(!channel.enabled){ctx.fillStyle='rgba(8,10,15,.58)';ctx.fillRect(0,0,width,height);ctx.fillStyle='#707887';ctx.font='700 20px system-ui';ctx.textAlign='center';ctx.textBaseline='middle';ctx.fillText('OFF',width/2,height/2);}canvas.setAttribute('aria-label','Channel '+(index+1)+', '+summary.text+(activeStep>=0?', playing step '+activeStep:''));
  }
  function drawMusicChannels(){if(!$('music-channels'))return;const music=musicAt(currentMusicPattern);document.querySelectorAll('.music-channel').forEach((card,index)=>drawMusicChannel(card,index,music));}
  function updateMusicStatus(){if(!$('music-status')||previewState?.kind?.startsWith('music'))return;const music=musicAt(currentMusicPattern),count=music.channels.filter(channel=>channel.enabled).length,labels=[];if(music.flags&1)labels.push('Loop start');if(music.flags&2)labels.push('Loop back');if(music.flags&4)labels.push('Stop');$('music-status').textContent=count?count+' active channel'+(count===1?'':'s')+(labels.length?' · '+labels.join(' · '):''):'Empty pattern · enable a channel and choose an SFX.';}
  function loadMusic(scroll=false){
    currentMusicPattern=clamp(+$('music-pattern').value||currentMusicPattern,0,63);$('music-pattern').value=currentMusicPattern;$('music-pattern-title').textContent='Pattern '+String(currentMusicPattern).padStart(2,'0');const music=musicAt(currentMusicPattern);
    document.querySelectorAll('#music-flags button').forEach(button=>{const active=!!(music.flags&(1<<(+button.dataset.bit||0)));button.classList.toggle('active',active);button.setAttribute('aria-pressed',String(active));});
    const summaries=Array.from({length:64},(_,id)=>musicSlotSummary(id));document.querySelectorAll('.music-channel').forEach((card,index)=>{const select=card.querySelector('.music-channel-sfx');refreshMusicSfxOptions(select,summaries);select.value=music.channels[index].sfx;});renderMusicPatternStrip();drawMusicChannels();updateMusicHistoryButtons();updateMusicStatus();
    if(scroll)requestAnimationFrame(()=>document.querySelector('.music-pattern-slot.active')?.scrollIntoView({behavior:'smooth',block:'nearest',inline:'center'}));
  }
  function setMusicPattern(pattern){const next=clamp(pattern,0,63);stopPreview();if(next!==currentMusicPattern){currentMusicPattern=next;musicUndo=[];musicRedo=[];}$('music-pattern').value=next;loadMusic(true);}
  function openMusicSfx(channelIndex){const channel=musicAt(currentMusicPattern).channels[channelIndex];stopPreview();$('sfx-id').value=channel.sfx;sfxUndo=[];sfxRedo=[];loadSfx();setMode('sfx');}
  function buildMusic(){
    [{name:'Loop start',icon:'↳'},{name:'Loop back',icon:'↩'},{name:'Stop',icon:'■'}].forEach((item,bit)=>{const button=document.createElement('button');button.type='button';button.dataset.bit=bit;button.setAttribute('aria-pressed','false');const icon=document.createElement('span'),label=document.createElement('span');icon.textContent=item.icon;label.textContent=item.name;button.append(icon,label);button.onclick=()=>commitMusicMutation(music=>music.flags^=1<<bit);$('music-flags').append(button);});
    for(let pattern=0;pattern<64;pattern++){const button=document.createElement('button');button.type='button';button.className='music-pattern-slot';button.dataset.pattern=pattern;button.setAttribute('role','option');const number=document.createElement('strong'),dots=document.createElement('span'),flags=document.createElement('span');number.textContent=String(pattern).padStart(2,'0');dots.className='music-pattern-dots';for(let index=0;index<4;index++)dots.append(document.createElement('i'));flags.className='music-pattern-flags';button.append(number,dots,flags);button.onclick=()=>setMusicPattern(pattern);$('music-pattern-strip').append(button);}
    for(let index=0;index<4;index++){const card=document.createElement('article');card.className='music-channel';card.dataset.channel=index;const head=document.createElement('div');head.className='music-channel-head';const title=document.createElement('strong');title.textContent='CH '+(index+1);const toggle=document.createElement('button');toggle.type='button';toggle.className='music-channel-toggle';toggle.setAttribute('aria-label','Enable channel '+(index+1));toggle.onclick=()=>commitMusicMutation(music=>music.channels[index].enabled=!music.channels[index].enabled);head.append(title,toggle);const stepper=document.createElement('div');stepper.className='music-sfx-stepper';const previous=document.createElement('button'),select=document.createElement('select'),next=document.createElement('button');previous.type=next.type='button';previous.textContent='−';next.textContent='+';previous.setAttribute('aria-label','Previous SFX for channel '+(index+1));next.setAttribute('aria-label','Next SFX for channel '+(index+1));select.className='music-channel-sfx';select.setAttribute('aria-label','SFX for channel '+(index+1));for(let id=0;id<64;id++){const option=document.createElement('option');option.value=id;option.textContent=String(id).padStart(2,'0');select.append(option);}previous.onclick=()=>commitMusicMutation(music=>music.channels[index].sfx=clamp(music.channels[index].sfx-1,0,63));next.onclick=()=>commitMusicMutation(music=>music.channels[index].sfx=clamp(music.channels[index].sfx+1,0,63));select.onchange=()=>commitMusicMutation(music=>music.channels[index].sfx=+select.value||0);stepper.append(previous,select,next);const summary=document.createElement('div');summary.className='music-channel-summary';const canvas=document.createElement('canvas');canvas.className='music-channel-canvas';canvas.width=240;canvas.height=256;canvas.onclick=()=>openMusicSfx(index);const edit=document.createElement('button');edit.type='button';edit.className='music-edit-sfx';edit.textContent='Edit SFX';edit.onclick=()=>openMusicSfx(index);card.append(head,stepper,summary,canvas,edit);$('music-channels').append(card);}
  }
  function scheduleMusicChannel(sfx,start,duration){const step=clamp(sfx.speed||1,1,255)/120,loopStart=clamp(sfx.loopStart||0,0,31),loopEnd=clamp(sfx.loopEnd||0,0,31),looping=loopStart<loopEnd,count=loopStart>0&&loopEnd===0?loopStart:32;let index=0,elapsed=0,guard=0;while(elapsed<duration-.0001&&guard++<2048){if(!looping&&index>=count)break;const nextIndex=looping&&index>=loopEnd?loopStart:index+1,next=sfx.notes[nextIndex]||sfx.notes[index];scheduleVoice(sfx.notes[index],next,start+elapsed,Math.min(step*.96,duration-elapsed),sfx.notes,index,sfx.speed);elapsed+=step;index=nextIndex;}}
  function scheduleMusicPattern(pattern,start){const music=musicAt(pattern),duration=MusicEditor.patternDuration(music,id=>Cart.readSfx(getSource(),id)),enabled=music.channels.filter(channel=>channel.enabled);enabled.forEach(channel=>scheduleMusicChannel(Cart.readSfx(getSource(),channel.sfx),start,duration));const base=enabled.length?clamp(Cart.readSfx(getSource(),enabled[0].sfx).speed||1,1,255)/120:.1;return{pattern,start,end:start+duration,baseStep:base,music};}
  function fillMusicFlowPreview(){if(previewState?.kind!=='music-flow'||!audioContext)return;previewState.segments=previewState.segments.filter(segment=>segment.end>audioContext.currentTime-1);const horizon=audioContext.currentTime+3;let guard=0;while(previewState.nextPattern!==null&&previewState.scheduledUntil<horizon&&guard++<64){const pattern=previewState.nextPattern,music=musicAt(pattern),segment=scheduleMusicPattern(pattern,previewState.scheduledUntil);previewState.segments.push(segment);previewState.scheduledUntil=segment.end;if(MusicEditor.isPatternEmpty(music)){previewState.nextPattern=null;previewState.end=segment.end;break;}previewState.nextPattern=MusicEditor.nextPattern(pattern,musicAt);if(previewState.nextPattern===null)previewState.end=segment.end;}}
  async function previewMusic(flow=false){writeMusic();stopPreview();await ensureAudio();const start=audioContext.currentTime+.04;if(flow){previewState={kind:'music-flow',segments:[],scheduledUntil:start,nextPattern:currentMusicPattern,end:Infinity};fillMusicFlowPreview();previewScheduleTimer=setInterval(fillMusicFlowPreview,500);}else{const segment=scheduleMusicPattern(currentMusicPattern,start);previewState={kind:'music-pattern',segments:[segment],end:segment.end};}updatePreviewButtons();animatePreview();}

  function fillSelect(id,count,selected=0){const select=$(id);for(let i=0;i<count;i++){const option=document.createElement('option');option.value=i;option.textContent=i;select.append(option);}select.value=selected;}
  fillSelect('sfx-id',64);fillSelect('music-pattern',64);
  Array.from($('sfx-id').options).forEach(option=>option.textContent=String(option.value).padStart(2,'0'));
  Array.from($('music-pattern').options).forEach(option=>option.textContent=String(option.value).padStart(2,'0'));
  codeEditor=window.createPocket8Editor($('code'),'',{
    onChange:updateLines,
    onState:state=>emit('selectionChanged',state),
    onFocus:state=>emit('focusChanged',state),
    onDiagnostics:items=>emit('diagnosticsChanged',{items}),
    onTokenStats:stats=>emit('tokenStatsChanged',stats),
    onCompletion:state=>emit('completionVisibilityChanged',state),
  });
  function buildColorPalette(id,colors,surface){colors.forEach((color,index)=>{const button=document.createElement('button');button.type='button';button.style.background=color;button.title=(surface==='sprite'?'PICO-8':'Label')+' color '+index;button.setAttribute('aria-label',(surface==='sprite'?'PICO-8':'Label')+' color '+index);button.onclick=()=>setSurfaceColor(surface,index);$(id).append(button);});setSurfaceColor(surface,surface==='sprite'?selectedColor:selectedLabelColor);}
  buildColorPalette('palette',palette,'sprite');buildColorPalette('label-palette',labelPalette,'label');buildSpriteSlots();buildFlags();setSpriteSelection(selectedSprite);setLabelZoom('fit');
  $('sprite-surface-sprite').onclick=()=>setSpriteSurface('sprite');$('sprite-surface-flags').onclick=()=>setSpriteSurface('flags');$('sprite-surface-label').onclick=()=>setSpriteSurface('label');
  document.querySelectorAll('[data-sprite-tool]').forEach(button=>button.onclick=()=>selectSpriteTool(button.dataset.spriteTool));
  document.querySelectorAll('[data-brush-size]').forEach(button=>button.onclick=()=>selectBrushSize(+button.dataset.brushSize));
  document.querySelectorAll('[data-label-zoom]').forEach(button=>button.onclick=()=>setLabelZoom(button.dataset.labelZoom));
  ['sprite','label'].forEach(surface=>{const canvas=surfaceCanvas(surface);canvas.addEventListener('pointerdown',event=>beginSurfaceGesture(surface,event));canvas.addEventListener('pointermove',moveSurfaceGesture);canvas.addEventListener('pointerup',endSurfaceGesture);canvas.addEventListener('pointercancel',endSurfaceGesture);});
  $('sprite-undo').onclick=undoSurface;$('sprite-redo').onclick=redoSurface;$('sprite-clear').onclick=clearSurface;
  $('sprite-flip-h').onclick=()=>transformSurface('h');$('sprite-flip-v').onclick=()=>transformSurface('v');$('sprite-rotate').onclick=()=>transformSurface('r');
  $('sprite-grid').onclick=()=>{spriteGrid=!spriteGrid;$('sprite-grid').classList.toggle('active',spriteGrid);$('sprite-grid').setAttribute('aria-pressed',String(spriteGrid));drawSpriteSurface();};
  $('sprite-prev').onclick=()=>setSpriteSelection(selectedSprite-1);$('sprite-next').onclick=()=>setSpriteSelection(selectedSprite+1);$('sprite-bank').onchange=()=>setSpriteSelection((+$('sprite-bank').value||0)*64);
  const mc=$('map-canvas');mc.addEventListener('pointerdown',e=>{strokeBefore=getSource();lastMapPoint=null;mc.setPointerCapture(e.pointerId);paintMap(e);});mc.addEventListener('pointermove',e=>{if(e.buttons&&$('map-tool').value==='draw')paintMap(e);});mc.addEventListener('pointerup',()=>{if(strokeBefore&&strokeBefore!==getSource()){mapUndo.push(strokeBefore);if(mapUndo.length>30)mapUndo.shift();}strokeBefore=null;lastMapPoint=null;});$('map-x').oninput=drawMap;$('map-y').oninput=drawMap;$('map-undo').onclick=()=>{const prior=mapUndo.pop();if(prior){setSource(prior);drawMap();}};drawTilePicker();
  buildSfx();setSfxZoom('fit');$('sfx-id').oninput=()=>{sfxUndo=[];sfxRedo=[];loadSfx();};$('sfx-prev').onclick=()=>setSfxId((+$('sfx-id').value||0)-1);$('sfx-next').onclick=()=>setSfxId((+$('sfx-id').value||0)+1);
  ['sfx-speed','sfx-loop-start','sfx-loop-end'].forEach(id=>$(id).onchange=()=>{const before=getSource();stopPreview();writeSfx();recordSfxSnapshot(before);});
  document.querySelectorAll('[data-sfx-adjust]').forEach(button=>button.onclick=()=>{const [id,delta]=button.dataset.sfxAdjust.split(':'),input=$(id),before=getSource();input.value=clamp((+input.value||+input.min||0)+(+delta||0),+input.min,+input.max);stopPreview();writeSfx();recordSfxSnapshot(before);});
  $('sfx-view-pitch').onclick=()=>{const before=getSource();setSfxView('pitch');recordSfxSnapshot(before);};$('sfx-view-tracker').onclick=()=>{const before=getSource();setSfxView('tracker');recordSfxSnapshot(before);};
  $('sfx-zoom-fit').onclick=()=>setSfxZoom('fit');$('sfx-zoom-2x').onclick=()=>setSfxZoom('2x');$('sfx-undo').onclick=undoSfx;$('sfx-redo').onclick=redoSfx;
  $('sfx-mute-step').onclick=()=>commitSfxMutation(()=>{currentSfx.notes[selectedSfxStep].volume=0;});$('sfx-apply-all').onclick=()=>commitSfxMutation(()=>currentSfx.notes.forEach(note=>{if(note.volume){note.waveform=selectedSfxInstrument;note.effect=selectedSfxEffect;}}));
  [['sfx-pitch-canvas','pitch'],['sfx-volume-canvas','volume']].forEach(([id,channel])=>{const canvas=$(id),finish=()=>{if(sfxGestureBefore!==null)recordSfxSnapshot(sfxGestureBefore);sfxGestureBefore=null;lastSfxPoint=null;lastSfxVolumePoint=null;};canvas.addEventListener('pointerdown',event=>{stopPreview();sfxGestureBefore=getSource();lastSfxPoint=null;lastSfxVolumePoint=null;canvas.setPointerCapture(event.pointerId);paintSfx(event,channel);});canvas.addEventListener('pointermove',event=>{if(sfxGestureBefore!==null)paintSfx(event,channel);});canvas.addEventListener('pointerup',finish);canvas.addEventListener('pointercancel',finish);});
  $('sfx-play').onclick=()=>previewSfx().catch(error=>notify(error.message));$('sfx-stop').onclick=()=>stopPreview();
  buildMusic();$('music-pattern').onchange=()=>setMusicPattern(+$('music-pattern').value||0);$('music-pattern-prev').onclick=()=>setMusicPattern(currentMusicPattern-1);$('music-pattern-next').onclick=()=>setMusicPattern(currentMusicPattern+1);
  $('music-play').onclick=()=>previewMusic(false).catch(error=>notify(error.message));$('music-play-flow').onclick=()=>previewMusic(true).catch(error=>notify(error.message));$('music-stop').onclick=()=>stopPreview();
  $('music-undo').onclick=undoMusic;$('music-redo').onclick=redoMusic;$('music-copy').onclick=()=>{musicClipboard=MusicEditor.clonePattern(musicAt(currentMusicPattern));updateMusicHistoryButtons();$('editor-announcer').textContent='Pattern copied';};
  $('music-paste').onclick=()=>{if(!musicClipboard)return;commitMusicMutation(music=>{const pasted=MusicEditor.clonePattern(musicClipboard);music.flags=pasted.flags;music.channels=pasted.channels;});};$('music-clear').onclick=()=>commitMusicMutation(music=>{music.flags=0;music.channels.forEach(channel=>channel.enabled=false);});
  function receive(value){
    const command=typeof value==='string'?JSON.parse(value):value;
    if(!command||typeof command.type!=='string')throw new TypeError('Invalid editor command');
    switch(command.type){
      case 'setDocument': setSource(String(command.text||''),false);break;
      case 'insertText': codeEditor.insert(String(command.text||''),command.cursorOffset);break;
      case 'wrapSelection': codeEditor.wrap(String(command.prefix||''),String(command.suffix||''));break;
      case 'undo': codeEditor.command('undo');break;
      case 'redo': codeEditor.command('redo');break;
      case 'indent': codeEditor.command('indent');break;
      case 'find': codeEditor.command('find');break;
      case 'goto': codeEditor.command('goto');break;
      case 'focusEditor': codeEditor.focus();break;
      case 'scrollToLine': codeEditor.scrollToLine(command.line,command.column);break;
      case 'setDiagnostics': codeEditor.setDiagnostics(command.items||[]);break;
      case 'setMode': setMode(command.mode);break;
      case 'selectCodeTab': selectCodeTab(command.index);break;
      case 'addCodeTab': addCodeTab(command.name);break;
      case 'openProject': openProject(command.id,!!command.discardCurrent);break;
      case 'renameProject': renameProject(command.name);break;
      case 'run': run();break;
      case 'flushSave': flushSave();break;
      case 'setViewportInset': codeEditor.setBottomInset(command.bottom);break;
      case 'setImeVisibility': codeEditor.setImeVisible(!!command.visible);break;
      case 'restoreEditorState': codeEditor.restoreState(command);break;
      case 'showRuntimeError': showRuntimeError(command.message);break;
      case 'requestEditorState': emit('editorStateChanged',{state:codeEditor.state(),mode:currentMode});break;
      default: throw new TypeError('Unsupported editor command: '+command.type);
    }
    return true;
  }
  function request(value){
    const command=typeof value==='string'?JSON.parse(value):value;
    if(command?.type==='getDocument')return{source:flushSave(),project:{id:project?.id||'',name:project?.name||'cart'}};
    if(command?.type==='requestEditorState')return{state:codeEditor.state(),mode:currentMode,project:{id:project?.id||'',name:project?.name||'cart'}};
    throw new TypeError('Unsupported editor request');
  }
  window.pocket8Ide={receive,request,destroy:()=>codeEditor.destroy()};
  window.app={run,setMode,flushSave,exportSource:()=>flushSave(),openProject,showRuntimeError};
  window.addEventListener('beforeunload',()=>codeEditor.destroy(),{once:true});
  bootstrap();
})();
