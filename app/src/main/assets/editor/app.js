(() => {
  'use strict';
  const $ = id => document.getElementById(id);
  const Cart = window.Pocket8Cart;
  const palette = ['#000000','#1d2b53','#7e2553','#008751','#ab5236','#5f574f','#c2c3c7','#fff1e8','#ff004d','#ffa300','#ffec27','#00e436','#29adff','#83769c','#ff77a8','#ffccaa'];
  const labelPalette = palette.concat(['#291814','#111d35','#422136','#125359','#742f29','#49333b','#a28879','#f3ef7d','#be1250','#ff6c24','#a8e72e','#00b543','#065ab5','#754665','#ff6e59','#ff9d81']);
  let project = null, saveTimer = 0, selectedColor = 8, selectedLabelColor = 8, selectedSprite = 1, spriteUndo = [], mapUndo = [], labelUndo = [], strokeBefore = null, codeEditor = null, lastMapPoint = null, cartSource = '', suppressCodeChange = false, currentMode = 'code';
  const getSource = () => cartSource;
  const setSource = (value, dirty=true) => {
    cartSource = String(value || '');
    if (codeEditor) {
      const lua = Cart.readLua(cartSource);
      if (codeEditor.get() !== lua) {
        suppressCodeChange = true;
        codeEditor.set(lua);
        suppressCodeChange = false;
      }
    }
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
    project = next;
    setSource(next.source,false);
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
  function setMode(mode){
    if(!document.querySelector(`.tool[data-tool="${mode}"]`))return;
    currentMode=mode;
    document.querySelectorAll('.tool').forEach(node=>node.classList.toggle('active',node.dataset.tool===mode));
    if(mode==='sprite')drawSprite(); if(mode==='map')drawMap(); if(mode==='flags')drawFlags(); if(mode==='sfx')loadSfx(); if(mode==='music')loadMusic(); if(mode==='label')drawLabel();
    emit('modeChanged',{mode});
  }
  function openProject(id,discardCurrent=false){ if(!discardCurrent)flushSave(); else clearTimeout(saveTimer); try{setProject(call('open',id));emit('saveStateChanged',{state:'saved'});}catch(error){notify(error.message);} }
  function renameProject(name){const clean=String(name||'').trim();if(!clean||!project)return;project={...project,name:clean.slice(0,80)};scheduleSave();emit('projectRenamed',{project:{id:project.id,name:project.name}});}

  function updateLines(lua){ if(suppressCodeChange)return; cartSource=Cart.writeLua(cartSource,lua); emit('documentChanged',{projectId:project?.id||'',revision:Date.now()}); scheduleSave(); }

  function section(name,minLines,width){return Cart.readSection(getSource(),name,minLines,width);}
  function writeSection(name,lines){setSource(Cart.writeSection(getSource(),name,lines));}
  function gfxPixel(lines,x,y){return parseInt(lines[y]?.[x]||'0',16)||0;} function setGfxPixel(lines,x,y,color){const row=lines[y].split('');row[x]=color.toString(16);lines[y]=row.join('');}
  function spriteOrigin(id=selectedSprite){id=Math.max(0,Math.min(255,id));return [(id%16)*8,Math.floor(id/16)*8];}
  function setSpriteSelection(id){selectedSprite=Math.max(0,Math.min(255,id|0));$('sprite-id-label').textContent='Sprite '+selectedSprite;const bank=Math.floor(selectedSprite/16);if(+$('sprite-bank').value!==bank)$('sprite-bank').value=bank;drawSprite();}
  function drawSpriteSlots(lines=section('gfx',128,128)){
    const bank=+$('sprite-bank').value||0;
    document.querySelectorAll('#sprite-slots button').forEach((button,index)=>{const id=bank*16+index,canvas=button.querySelector('canvas'),ctx=canvas.getContext('2d'),[ox,oy]=spriteOrigin(id);button.classList.toggle('active',id===selectedSprite);button.setAttribute('aria-label','Sprite '+id);button.setAttribute('aria-pressed',String(id===selectedSprite));button.querySelector('span').textContent=id;ctx.imageSmoothingEnabled=false;for(let y=0;y<8;y++)for(let x=0;x<8;x++){ctx.fillStyle=palette[gfxPixel(lines,ox+x,oy+y)];ctx.fillRect(x*4,y*4,4,4);}});
  }
  function drawSprite(){const lines=section('gfx',128,128),ctx=$('sprite-canvas').getContext('2d'),[ox,oy]=spriteOrigin();ctx.imageSmoothingEnabled=false;for(let y=0;y<8;y++)for(let x=0;x<8;x++){ctx.fillStyle=palette[gfxPixel(lines,ox+x,oy+y)];ctx.fillRect(x*16,y*16,16,16);}ctx.strokeStyle='rgba(255,255,255,.12)';for(let i=0;i<=8;i++){ctx.beginPath();ctx.moveTo(i*16,0);ctx.lineTo(i*16,128);ctx.stroke();ctx.beginPath();ctx.moveTo(0,i*16);ctx.lineTo(128,i*16);ctx.stroke();}drawSpriteSlots(lines);}
  function spritePoint(event){const r=$('sprite-canvas').getBoundingClientRect();return [Math.max(0,Math.min(7,Math.floor((event.clientX-r.left)*8/r.width))),Math.max(0,Math.min(7,Math.floor((event.clientY-r.top)*8/r.height)))];}
  function paintSprite(event){const lines=section('gfx',128,128),[ox,oy]=spriteOrigin(),[px,py]=spritePoint(event),tool=$('sprite-tool').value,color=tool==='eraser'?0:selectedColor;if(tool==='fill'){const target=gfxPixel(lines,ox+px,oy+py);if(target!==color){const queue=[[px,py]],seen=new Set;while(queue.length){const [x,y]=queue.pop(),key=x+','+y;if(x<0||x>7||y<0||y>7||seen.has(key)||gfxPixel(lines,ox+x,oy+y)!==target)continue;seen.add(key);setGfxPixel(lines,ox+x,oy+y,color);queue.push([x-1,y],[x+1,y],[x,y-1],[x,y+1]);}}}else{const mirrorX=$('mirror').checked?7-px:px;setGfxPixel(lines,ox+px,oy+py,color);if($('mirror').checked)setGfxPixel(lines,ox+mirrorX,oy+py,color);}writeSection('gfx',lines);drawSprite();}
  function transformSprite(kind){spriteUndo.push(getSource());const lines=section('gfx',128,128),[ox,oy]=spriteOrigin(),before=Array.from({length:8},(_,y)=>Array.from({length:8},(_,x)=>gfxPixel(lines,ox+x,oy+y)));for(let y=0;y<8;y++)for(let x=0;x<8;x++){let sx=x,sy=y;if(kind==='h')sx=7-x;if(kind==='v')sy=7-y;if(kind==='r'){sx=y;sy=7-x;}setGfxPixel(lines,ox+x,oy+y,before[sy][sx]);}writeSection('gfx',lines);drawSprite();}
  function buildSpriteSlots(){
    for(let bank=0;bank<16;bank++){const option=document.createElement('option');option.value=bank;option.textContent=(bank*16)+'–'+(bank*16+15);$('sprite-bank').append(option);}
    for(let index=0;index<16;index++){const button=document.createElement('button'),canvas=document.createElement('canvas'),number=document.createElement('span');canvas.width=32;canvas.height=32;button.append(canvas,number);button.onclick=()=>setSpriteSelection((+$('sprite-bank').value||0)*16+index);$('sprite-slots').append(button);}
    $('sprite-bank').value=0;drawSpriteSlots();
  }

  function tilePixel(tile,x,y,gfx){return gfxPixel(gfx,(tile%16)*8+x,Math.floor(tile/16)*8+y)}
  function mapData(){const explicit=section('map',32,256),gfx=section('gfx',128,128),rows=Array.from({length:64},(_,y)=>Array(128).fill(0));for(let y=0;y<32;y++)for(let x=0;x<128;x++)rows[y][x]=parseInt(explicit[y].slice(x*2,x*2+2),16)||0;for(let y=32;y<64;y++)for(let x=0;x<128;x++)rows[y][x]=parseInt((gfx[64+(y-32)]||'').slice(x*2,x*2+2),16)||0;return {rows,explicit,gfx};}
  function writeMap(data){for(let y=0;y<32;y++)data.explicit[y]=data.rows[y].map(v=>v.toString(16).padStart(2,'0')).join('');for(let y=32;y<64;y++)data.gfx[64+y-32]=data.rows[y].map(v=>v.toString(16).padStart(2,'0')).join('');writeSection('map',data.explicit);writeSection('gfx',data.gfx);}
  function drawMap(){const ctx=$('map-canvas').getContext('2d'),data=mapData(),gfx=data.gfx,sx=Math.max(0,Math.min(112,+$('map-x').value||0)),sy=Math.max(0,Math.min(48,+$('map-y').value||0));ctx.imageSmoothingEnabled=false;for(let my=0;my<16;my++)for(let mx=0;mx<16;mx++){const tile=data.rows[sy+my][sx+mx];for(let py=0;py<8;py++)for(let px=0;px<8;px++){ctx.fillStyle=palette[tilePixel(tile,px,py,gfx)];ctx.fillRect(mx*8+px,my*8+py,1,1);}}}
  function mapPoint(event){const r=$('map-canvas').getBoundingClientRect(),mx=Math.floor((event.clientX-r.left)*16/r.width),my=Math.floor((event.clientY-r.top)*16/r.height);return[Math.max(0,Math.min(127,(+$('map-x').value||0)+mx)),Math.max(0,Math.min(63,(+$('map-y').value||0)+my))];}
  function setMapTileSelection(value){$('tile-id').value=value;document.querySelectorAll('#tile-picker button').forEach((button,i)=>button.classList.toggle('active',i===value));}
  function paintMap(event){const data=mapData(),[x,y]=mapPoint(event),tool=$('map-tool').value,tile=Math.max(0,Math.min(255,+$('tile-id').value||0));if(tool==='pick'){setMapTileSelection(data.rows[y][x]);return;}if(tool==='fill'){const target=data.rows[y][x];if(target!==tile){const queue=[[x,y]],seen=new Set;while(queue.length){const [px,py]=queue.pop(),key=px+','+py;if(px<0||px>127||py<0||py>63||seen.has(key)||data.rows[py][px]!==target)continue;seen.add(key);data.rows[py][px]=tile;queue.push([px-1,py],[px+1,py],[px,py-1],[px,py+1]);}}}else if(lastMapPoint){let [px,py]=lastMapPoint,dx=Math.abs(x-px),sx=px<x?1:-1,dy=-Math.abs(y-py),sy=py<y?1:-1,error=dx+dy;while(true){data.rows[py][px]=tile;if(px===x&&py===y)break;const twice=2*error;if(twice>=dy){error+=dy;px+=sx;}if(twice<=dx){error+=dx;py+=sy;}}}else data.rows[y][x]=tile;lastMapPoint=[x,y];writeMap(data);drawMap();}
  function drawTilePicker(){for(let i=0;i<256;i++){const button=document.createElement('button');button.textContent=i;button.onclick=()=>setMapTileSelection(i);$('tile-picker').append(button);}setMapTileSelection(1);}

  function drawLabel(){const pixels=Cart.readLabel(getSource()),ctx=$('label-canvas').getContext('2d');ctx.imageSmoothingEnabled=false;for(let y=0;y<128;y++)for(let x=0;x<128;x++){ctx.fillStyle=labelPalette[pixels[y*128+x]]||labelPalette[0];ctx.fillRect(x,y,1,1);}}
  function labelPoint(event){const rect=$('label-canvas').getBoundingClientRect();return[Math.max(0,Math.min(127,Math.floor((event.clientX-rect.left)*128/rect.width))),Math.max(0,Math.min(127,Math.floor((event.clientY-rect.top)*128/rect.height)))];}
  function paintLabel(event){const pixels=Cart.readLabel(getSource()),[x,y]=labelPoint(event),tool=$('label-tool').value,color=tool==='eraser'?0:selectedLabelColor,index=y*128+x;if(tool==='fill'){const target=pixels[index];if(target!==color){const queue=[index],seen=new Uint8Array(128*128);while(queue.length){const current=queue.pop(),px=current%128,py=Math.floor(current/128);if(seen[current]||pixels[current]!==target)continue;seen[current]=1;pixels[current]=color;if(px>0)queue.push(current-1);if(px<127)queue.push(current+1);if(py>0)queue.push(current-128);if(py<127)queue.push(current+128);}}}else pixels[index]=color;setSource(Cart.writeLabel(getSource(),pixels));drawLabel();}
  function buildLabelPalette(){labelPalette.forEach((color,index)=>{const button=document.createElement('button');button.style.background=color;button.title='Label color '+index;button.setAttribute('aria-label','Label color '+index);button.classList.toggle('active',index===selectedLabelColor);button.setAttribute('aria-pressed',String(index===selectedLabelColor));button.onclick=()=>{selectedLabelColor=index;document.querySelectorAll('#label-palette button').forEach((node,i)=>{const active=i===index;node.classList.toggle('active',active);node.setAttribute('aria-pressed',String(active));});};$('label-palette').append(button);});}

  function drawFlags(){
    const sprite=Math.max(0,Math.min(255,+$('flag-sprite').value||0)),value=Cart.readFlag(getSource(),sprite);
    $('flag-value').textContent='0x'+value.toString(16).padStart(2,'0');
    document.querySelectorAll('#flags-grid input').forEach((input,bit)=>{input.checked=!!(value&(1<<bit));});
  }
  function writeFlags(){
    const sprite=Math.max(0,Math.min(255,+$('flag-sprite').value||0));let value=0;
    document.querySelectorAll('#flags-grid input').forEach((input,bit)=>{if(input.checked)value|=1<<bit;});
    setSource(Cart.writeFlag(getSource(),sprite,value));drawFlags();
  }
  function buildFlags(){for(let bit=0;bit<8;bit++){const label=document.createElement('label'),input=document.createElement('input');input.type='checkbox';input.onchange=writeFlags;label.append(input,document.createTextNode('Flag '+bit));$('flags-grid').append(label);}}

  function currentSfxFromUi(){return{editorMode:+$('sfx-notes').dataset.editorMode||0,speed:+$('sfx-speed').value||1,loopStart:+$('sfx-loop-start').value||0,loopEnd:+$('sfx-loop-end').value||0,notes:Array.from(document.querySelectorAll('.note-row'),row=>({pitch:+row.children[1].value||0,waveform:+row.children[2].value||0,volume:+row.children[3].value||0,effect:+row.children[4].value||0}))};}
  function loadSfx(){
    const sfx=Cart.readSfx(getSource(),+$('sfx-id').value||0);$('sfx-notes').dataset.editorMode=sfx.editorMode;$('sfx-speed').value=sfx.speed||1;$('sfx-loop-start').value=sfx.loopStart;$('sfx-loop-end').value=sfx.loopEnd;
    document.querySelectorAll('.note-row').forEach((row,i)=>{const note=sfx.notes[i];row.children[1].value=note.pitch;row.children[2].value=note.waveform;row.children[3].value=note.volume;row.children[4].value=note.effect;});
  }
  function writeSfx(){setSource(Cart.writeSfx(getSource(),+$('sfx-id').value||0,currentSfxFromUi()));}
  function buildSfx(){for(let i=0;i<32;i++){const row=document.createElement('div');row.className='note-row';const number=document.createElement('span');number.textContent=i;row.append(number);[[0,63],[0,15],[0,7],[0,7]].forEach(([min,max])=>{const input=document.createElement('input');input.type='number';input.min=min;input.max=max;input.value=0;input.addEventListener('change',writeSfx);row.append(input);});$('sfx-notes').append(row);}}

  function readMusicUi(){let flags=0;document.querySelectorAll('#music-flags input').forEach((input,bit)=>{if(input.checked)flags|=1<<bit;});return{flags,channels:Array.from(document.querySelectorAll('.music-channel'),label=>({enabled:label.querySelector('[type=checkbox]').checked,sfx:+label.querySelector('[type=number]').value||0}))};}
  function loadMusic(){const music=Cart.readMusic(getSource(),+$('music-pattern').value||0);document.querySelectorAll('#music-flags input').forEach((input,bit)=>input.checked=!!(music.flags&(1<<bit)));document.querySelectorAll('.music-channel').forEach((label,i)=>{label.querySelector('[type=checkbox]').checked=music.channels[i].enabled;label.querySelector('[type=number]').value=music.channels[i].sfx;});}
  function writeMusic(){setSource(Cart.writeMusic(getSource(),+$('music-pattern').value||0,readMusicUi()));}
  function buildMusic(){['Loop start','Loop end','Stop'].forEach((name,bit)=>{const label=document.createElement('label'),input=document.createElement('input');input.type='checkbox';input.onchange=writeMusic;label.append(input,document.createTextNode(name));$('music-flags').append(label);});for(let i=0;i<4;i++){const label=document.createElement('label');label.className='music-channel';const enabled=document.createElement('input');enabled.type='checkbox';enabled.onchange=writeMusic;const number=document.createElement('input');number.type='number';number.min=0;number.max=63;number.value=i;number.onchange=writeMusic;label.append(enabled,document.createTextNode('Channel '+(i+1)+' / SFX'),number);$('music-channels').append(label);}}

  function fillSelect(id,count,selected=0){const select=$(id);for(let i=0;i<count;i++){const option=document.createElement('option');option.value=i;option.textContent=i;select.append(option);}select.value=selected;}
  fillSelect('flag-sprite',256,1);fillSelect('sfx-id',64);fillSelect('music-pattern',64);
  codeEditor=window.createPocket8Editor($('code'),'',{
    onChange:updateLines,
    onState:state=>emit('selectionChanged',state),
    onFocus:state=>emit('focusChanged',state),
    onDiagnostics:items=>emit('diagnosticsChanged',{items}),
    onTokenStats:stats=>emit('tokenStatsChanged',stats),
    onCompletion:state=>emit('completionVisibilityChanged',state),
  });
  palette.forEach((color,i)=>{const b=document.createElement('button');b.style.background=color;b.title='Color '+i;b.setAttribute('aria-label','PICO-8 color '+i);b.classList.toggle('active',i===selectedColor);b.setAttribute('aria-pressed',String(i===selectedColor));b.onclick=()=>{selectedColor=i;document.querySelectorAll('#palette button').forEach((n,j)=>{const active=j===i;n.classList.toggle('active',active);n.setAttribute('aria-pressed',String(active));});};$('palette').append(b);});
  buildSpriteSlots();buildLabelPalette();
  const sc=$('sprite-canvas');sc.addEventListener('pointerdown',e=>{strokeBefore=getSource();sc.setPointerCapture(e.pointerId);paintSprite(e);});sc.addEventListener('pointermove',e=>{if(e.buttons&&$('sprite-tool').value!=='fill')paintSprite(e);});sc.addEventListener('pointerup',()=>{if(strokeBefore&&strokeBefore!==getSource()){spriteUndo.push(strokeBefore);if(spriteUndo.length>30)spriteUndo.shift();}strokeBefore=null;});$('sprite-undo').onclick=()=>{const prior=spriteUndo.pop();if(prior){setSource(prior);drawSprite();}};$('sprite-clear').onclick=()=>{spriteUndo.push(getSource());const lines=section('gfx',128,128),[ox,oy]=spriteOrigin();for(let y=0;y<8;y++)for(let x=0;x<8;x++)setGfxPixel(lines,ox+x,oy+y,0);writeSection('gfx',lines);drawSprite();};$('sprite-flip-h').onclick=()=>transformSprite('h');$('sprite-flip-v').onclick=()=>transformSprite('v');$('sprite-rotate').onclick=()=>transformSprite('r');
  $('sprite-prev').onclick=()=>setSpriteSelection(selectedSprite-1);$('sprite-next').onclick=()=>setSpriteSelection(selectedSprite+1);$('sprite-bank').onchange=()=>setSpriteSelection((+$('sprite-bank').value||0)*16);
  const mc=$('map-canvas');mc.addEventListener('pointerdown',e=>{strokeBefore=getSource();lastMapPoint=null;mc.setPointerCapture(e.pointerId);paintMap(e);});mc.addEventListener('pointermove',e=>{if(e.buttons&&$('map-tool').value==='draw')paintMap(e);});mc.addEventListener('pointerup',()=>{if(strokeBefore&&strokeBefore!==getSource()){mapUndo.push(strokeBefore);if(mapUndo.length>30)mapUndo.shift();}strokeBefore=null;lastMapPoint=null;});$('map-x').oninput=drawMap;$('map-y').oninput=drawMap;$('map-undo').onclick=()=>{const prior=mapUndo.pop();if(prior){setSource(prior);drawMap();}};drawTilePicker();
  buildFlags();$('flag-sprite').oninput=drawFlags;buildSfx();$('sfx-id').oninput=loadSfx;['sfx-speed','sfx-loop-start','sfx-loop-end'].forEach(id=>$(id).onchange=writeSfx);buildMusic();$('music-pattern').oninput=loadMusic;
  const lc=$('label-canvas');lc.addEventListener('pointerdown',e=>{strokeBefore=getSource();lc.setPointerCapture(e.pointerId);paintLabel(e);});lc.addEventListener('pointermove',e=>{if(e.buttons&&$('label-tool').value!=='fill')paintLabel(e);});lc.addEventListener('pointerup',()=>{if(strokeBefore&&strokeBefore!==getSource()){labelUndo.push(strokeBefore);if(labelUndo.length>30)labelUndo.shift();}strokeBefore=null;});$('label-undo').onclick=()=>{const prior=labelUndo.pop();if(prior){setSource(prior);drawLabel();}};$('label-clear').onclick=()=>{labelUndo.push(getSource());setSource(Cart.writeLabel(getSource(),new Uint8Array(128*128)));drawLabel();};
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
      case 'openProject': openProject(command.id,!!command.discardCurrent);break;
      case 'renameProject': renameProject(command.name);break;
      case 'run': run();break;
      case 'flushSave': flushSave();break;
      case 'setViewportInset': codeEditor.setBottomInset(command.bottom);break;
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
