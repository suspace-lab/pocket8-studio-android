(() => {
  'use strict';
  const $ = id => document.getElementById(id);
  const VisualIR = window.PixtridgeVisualIR;
  const SpriteCore = window.PixtridgeSpriteEditorCore;
  const MapCore = window.PixtridgeMapEditorCore;
  const PaletteCore = window.PixtridgePaletteEditorCore;
  const ArtworkCore = window.PixtridgeArtworkEditorCore;
  const AudioIR = window.PixtridgeAudioIR;
  const TicScheduler = window.PixtridgeTicAudioScheduler;
  const SfxEditor = window.PixtridgeSfxEditor;
  const MusicEditor = window.PixtridgeMusicEditor;
  const renderIcons = (root=document) => window.renderPixtridgeIcons?.(root);
  function iconNode(name){const icon=document.createElement('i');icon.dataset.lucide=name;return icon;}
  function replaceIcons(node,names){const key=names.join(',');if(node.dataset.iconKey===key)return;node.dataset.iconKey=key;node.replaceChildren(...names.map(iconNode));renderIcons(node);}
  const picoPalette = ['#000000','#1d2b53','#7e2553','#008751','#ab5236','#5f574f','#c2c3c7','#fff1e8','#ff004d','#ffa300','#ffec27','#00e436','#29adff','#83769c','#ff77a8','#ffccaa'];
  let palette = picoPalette.slice();
  let labelPalette = palette.concat(['#291814','#111d35','#422136','#125359','#742f29','#49333b','#a28879','#f3ef7d','#be1250','#ff6c24','#a8e72e','#00b543','#065ab5','#754665','#ff6e59','#ff9d81']);
  const sharedToolItems=[
    {value:'pen',label:'Pencil',icon:'pencil'},{value:'eraser',label:'Erase',icon:'eraser'},{value:'fill',label:'Fill',icon:'paint-bucket'},{value:'picker',label:'Pick',icon:'pipette'},{value:'line',label:'Line',icon:'slash'},{value:'rect',label:'Rect',icon:'square'},{value:'oval',label:'Oval',icon:'circle'},{value:'select',label:'Select',icon:'scan'},{value:'stamp',label:'Stamp',icon:'stamp',hidden:true},{value:'move',label:'Move',icon:'repeat-2'},{value:'rotate',label:'Rotate',icon:'rotate-cw',kind:'action'},
  ];
  let project = null, saveTimer = 0, selectedColor = 8, selectedLabelColor = 8, selectedSprite = 1, visualUndo = [], visualRedo = [], strokeBefore = null, codeEditor = null, lastMapPoint = null, projectSections = {}, suppressCodeChange = false, currentMode = 'code', codeTabs = [], currentCodeTab = 0;
  let spriteSurface = 'sprite', spriteTool = 'pen', spriteGrid = true, labelZoom = 'fit', surfaceGesture = null, spritePicker = null, mapSpritePicker = null, spriteTools = null, mapTools = null, mapActions = null, mapTool = 'pen';
  let currentVisualBank = 0, currentVisualSheet = 'shared', currentVisualPalette = 'display';
  let spriteView = {x:0,y:0,zoom:1}, mapView = {x:0,y:0,zoom:1}, spriteBoundaryOpacity = 0, mapBoundaryOpacity = 0, spriteCanvasController = null, mapCanvasController = null, mapEditGesture = null, mapSelection = null, mapClipboard = null;
  const surfaceSelections = {sprite:null,label:null}, surfaceClipboards = {sprite:null,label:null};
  let currentSfx = null, selectedSfxInstrument = 0, selectedSfxEffect = 0, selectedSfxStep = 0, sfxView = 'pitch', sfxMetaMenuOpen = '', sfxLoopMode = 'off', sfxEraseActive = false, sfxSlotPicker = null, trackerChoiceContext = null, lastSfxPoint = null, lastSfxVolumePoint = null, sfxGestureBefore = null, sfxConstraintNoticeShown = false, ticWaveformGestureBefore = null, lastTicWaveformPoint = null, sfxUndo = [], sfxRedo = [], audioContext = null, previewNodes = [], previewState = null, previewAnimation = 0, previewScheduleTimer = 0, trackerPreviewStep = -1;
  let currentAudioBank = 0, currentMusicPattern = 0, musicUndo = [], musicRedo = [], musicClipboard = null, musicPatternPicker = null, musicSfxPickers = [], selectedMusicChannel = null, musicFlowPattern = null;
  let currentTicTrack = 0, currentTicFrame = 0, currentTicPattern = 0, ticMusicBuilt = false;
  const cloneSections = value => JSON.parse(JSON.stringify(value||{}));
  const getResourceState = () => JSON.stringify(projectSections);
  const sectionsFor = value => value == null ? projectSections : typeof value === 'string' ? JSON.parse(value||'{}') : value;
  const audioCapabilities = () => project?.capabilities?.audio||{};
  const audioProfile = state => AudioIR?.profile(sectionsFor(state))||project?.target||'pico8-compatible';
  const isTicAudio = state => audioProfile(state)==='tic80';
  const sfxTickCount = () => currentSfx?.tickCount||audioCapabilities().tickCount||32;
  const sfxVolumeMax = () => audioCapabilities().volumeMax||7;
  const sfxWaveformCount = () => audioCapabilities().waveformCount||8;
  const sfxCount = () => audioCapabilities().sfxCount||project?.capabilities?.sfxCount||64;
  const musicFrameCount = () => audioCapabilities().musicFrames||64;
  const musicSequenceCount = () => audioCapabilities().musicSequences||1;
  const audioBankIds = () => (projectSections?.audio?.sfx?.banks||[]).map(bank=>bank.id);
  const audioBankCount = () => Math.max(1,audioBankIds().length);
  function readAudioSfx(state,id){return AudioIR.readSfx(sectionsFor(state),id,currentAudioBank);}
  function writeAudioSfx(state,id,value){return AudioIR.writeSfx(sectionsFor(state),id,value,currentAudioBank);}
  function readPicoMusic(state,id){return AudioIR.picoFrame(sectionsFor(state),id,currentAudioBank,currentTicTrack);}
  function writePicoMusic(state,id,value){return AudioIR.writePicoFrame(sectionsFor(state),id,value,currentAudioBank,currentTicTrack);}
  function cleanProjectFileName(value,index){let name=String(value||'').trim().replace(/[\\/\x00-\x1f]+/g,'-').replace(/^[. ]+|[. ]+$/g,'').slice(0,80);if(!name)name=index?'file '+(index+1)+'.lua':'main.lua';if(name.lastIndexOf('.')<=0)name+='.lua';return name;}
  const isLuaFile=name=>String(name||'').toLowerCase().endsWith('.lua');
  function parseCodeTabs(lua){
    const result=[],lines=String(lua||'').split('\n');let name='main.lua',buffer=[];
    const push=()=>result.push({name:cleanProjectFileName(name,result.length),code:buffer.join('\n')});
    lines.forEach(line=>{const match=line.match(/^-->8(?:\s+(.*))?$/);if(match){push();name=match[1]||'';buffer=[];}else buffer.push(line);});push();
    return result.length?result:[{name:'main.lua',code:''}];
  }
  function projectFilesFromJson(files,lua){
    if(!Array.isArray(files)||!files.length)return parseCodeTabs(lua);
    return files.map((file,index)=>({name:cleanProjectFileName(file?.name,index),code:String(file?.content??'')}));
  }
  function serializeLuaFiles(){return codeTabs.filter(tab=>isLuaFile(tab.name)).map((tab,index)=>(index?'-->8 '+cleanProjectFileName(tab.name,index)+'\n':'')+tab.code).join('\n');}
  function serializedProjectFiles(){return codeTabs.map(tab=>({name:tab.name,content:tab.code}));}
  function emitCodeTabs(){emit('codeTabsChanged',{tabs:codeTabs.map(tab=>tab.name),current:currentCodeTab});}
  function syncCodeTabs(lua,reset=false,files=null){
    if(!reset&&codeTabs.length&&serializeLuaFiles()===lua)return;
    codeTabs=projectFilesFromJson(files,lua);currentCodeTab=reset?0:Math.max(0,Math.min(codeTabs.length-1,currentCodeTab));
    if(codeEditor){suppressCodeChange=true;codeEditor.set(codeTabs[currentCodeTab].code);suppressCodeChange=false;}
    emitCodeTabs();
  }
  function selectCodeTab(index){
    const next=Math.max(0,Math.min(codeTabs.length-1,index|0));if(next===currentCodeTab)return;
    currentCodeTab=next;suppressCodeChange=true;codeEditor.set(codeTabs[next].code);suppressCodeChange=false;emitCodeTabs();codeEditor.focus();
  }
  function addCodeTab(requested){
    const used=new Set(codeTabs.map(tab=>tab.name.toLowerCase()));let name=cleanProjectFileName(requested,codeTabs.length),dot=name.lastIndexOf('.'),stem=dot>0?name.slice(0,dot):name,extension=dot>0?name.slice(dot):'',suffix=2;
    while(used.has(name.toLowerCase())){name=stem+' '+suffix+extension;suffix++;}
    codeTabs.push({name,code:isLuaFile(name)?'-- '+name+'\n':''});currentCodeTab=codeTabs.length-1;
    suppressCodeChange=true;codeEditor.set(codeTabs[currentCodeTab].code);suppressCodeChange=false;emitCodeTabs();scheduleSave();codeEditor.focus();
  }
  function deleteCodeTab(index,expectedName){
    if(codeTabs.length<=1)return;
    let removed=Math.max(0,Math.min(codeTabs.length-1,index|0));
    if(expectedName&&codeTabs[removed].name!==expectedName){
      removed=codeTabs.findIndex(tab=>tab.name===expectedName);
      if(removed<0)return;
    }
    if(codeTabs[removed].name.toLowerCase()==='main.lua')return;
    codeTabs.splice(removed,1);
    if(removed<currentCodeTab)currentCodeTab--;
    else if(currentCodeTab>=codeTabs.length)currentCodeTab=codeTabs.length-1;
    suppressCodeChange=true;codeEditor.set(codeTabs[currentCodeTab].code);suppressCodeChange=false;
    emitCodeTabs();scheduleSave();codeEditor.focus();
  }
  const setResourceState = (value, dirty=true, resetTabs=false, files=null) => {
    projectSections = cloneSections(sectionsFor(value));
    if(files)syncCodeTabs(serializeLuaFiles(),resetTabs,files);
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
      if(project)setProject(project);
      emit('editorReady',{project:project?{id:project.id,name:project.name}:null,mode:currentMode});
    } catch (error) {
      console.error('Editor bootstrap failed', error?.stack||error);
      notify(error.message);
    }
  }
  function setProject(next) {
    stopPreview(false);
    setSpriteBankOpen(false);
    setMapTileBankOpen(false);
    closeSfxMetaMenu();
    project = next;
    codeEditor?.setTarget(next.target);
    applyTargetCapabilities(next.capabilities);
    setResourceState(next.resources||{},false,true,next.files);
    visualUndo=[];visualRedo=[];surfaceSelections.sprite=null;surfaceSelections.label=null;mapSelection=null;surfaceClipboards.sprite=null;surfaceClipboards.label=null;mapClipboard=null;
    sfxUndo=[];sfxRedo=[];musicUndo=[];musicRedo=[];currentSfx=null;currentAudioBank=0;currentTicTrack=0;currentTicFrame=0;currentTicPattern=0;
    currentVisualBank=0;currentVisualSheet=next.target==='tic80'?'tiles':'shared';currentVisualPalette=next.target==='tic80'?'vbank0':'display';
    configureVisualEditor();
    configureAudioEditor();
    refreshVisualPalette();
    drawSprite(); drawMap(); drawFlags();
    if(next.capabilities?.editors?.sfx)loadSfx();
    if(next.capabilities?.editors?.music)loadMusic();
    if(next.target!=='tic80')drawLabel();
    emit('projectOpened',{project:{id:project.id,name:project.name,target:project.target,modifiedAt:project.modifiedAt}});
  }
  function applyTargetCapabilities(capabilities={}){
    const editors=capabilities.editors||{};
    document.querySelectorAll('.tool[data-tool]').forEach(node=>{
      const mode=node.dataset.tool,key=mode==='sprite'?'sprites':mode;
      node.classList.toggle('target-unavailable',editors[key]===false);
      node.setAttribute('aria-disabled',String(editors[key]===false));
    });
  }
  function replaceSelectOptions(select,values,label){
    if(!select)return;
    const previous=String(select.value);
    select.replaceChildren(...values.map(value=>{const node=document.createElement('option');node.value=String(value);node.textContent=label(value);return node;}));
    if(values.some(value=>String(value)===previous))select.value=previous;
  }
  function configureVisualEditor(){
    if(!hasVisual(projectSections))return;
    const banks=VisualIR.bankIds(projectSections),bankIds=banks.length?banks:[0];
    if(!bankIds.includes(currentVisualBank))currentVisualBank=bankIds[0];
    replaceSelectOptions($('visual-bank'),bankIds,value=>'Bank '+value);
    replaceSelectOptions($('map-bank'),bankIds,value=>'Bank '+value);
    $('visual-bank').value=String(currentVisualBank);$('map-bank').value=String(currentVisualBank);
    const sheets=VisualIR.sheetIds(projectSections,currentVisualBank);
    if(!sheets.includes(currentVisualSheet))currentVisualSheet=sheets[0]||'shared';
    replaceSelectOptions($('visual-sheet'),sheets,value=>value==='sprites'?'Foreground sprites':value==='tiles'?'Tiles':value);
    $('visual-sheet').value=currentVisualSheet;
    const paletteIds=PaletteCore.ids(project?.target);
    if(!paletteIds.includes(currentVisualPalette))currentVisualPalette=paletteIds[0];
    replaceSelectOptions($('visual-palette'),paletteIds,value=>value==='display'?'Display':value==='vbank0'?'Video bank 0':'Video bank 1');
    $('visual-palette').value=currentVisualPalette;
    $('visual-bank').closest('label')?.classList.toggle('hidden',bankIds.length<2);
    $('map-bank').closest('label')?.classList.toggle('hidden',bankIds.length<2);
    $('visual-sheet').closest('label')?.classList.toggle('hidden',sheets.length<2);
    $('visual-palette').closest('label')?.classList.toggle('hidden',paletteIds.length<2);
    $('visual-color-editor')?.classList.toggle('hidden',project?.target!=='tic80');
    document.querySelector('.map-memory-note')?.classList.toggle('hidden',project?.target==='tic80');
    const labelAvailable=ArtworkCore.available(projectSections);
    spritePicker?.setLabelAvailable(labelAvailable);
    if(!labelAvailable&&spriteSurface==='label')setSpriteSurface('sprite');
  }
  function refreshVisualPalette(){
    if(!hasVisual(projectSections))return;
    palette=PaletteCore.colors(projectSections,currentVisualBank,currentVisualPalette);
    if(!palette.length)palette=picoPalette.slice();
    labelPalette=PaletteCore.colors(projectSections,0,'label');
    if(!labelPalette.length)labelPalette=palette.slice();
    selectedColor=clamp(selectedColor,0,palette.length-1);
    selectedLabelColor=clamp(selectedLabelColor,0,labelPalette.length-1);
    buildColorPalette('palette',palette,'sprite');buildColorPalette('label-palette',labelPalette,'label');
    if($('visual-color'))$('visual-color').value=palette[selectedColor]||'#000000';
    buildFlags();
  }
  function changeVisualBank(value){
    currentVisualBank=Number(value)|0;currentVisualSheet=VisualIR.sheetIds(projectSections,currentVisualBank)[0]||currentVisualSheet;
    configureVisualEditor();refreshVisualPalette();surfaceSelections.sprite=null;mapSelection=null;drawSprite();drawMap();
  }
  function recordVisualEdit(before){
    if(before===getResourceState())return;
    visualUndo.push(before);if(visualUndo.length>30)visualUndo.shift();visualRedo.length=0;
  }
  function redrawVisualEditors(){configureVisualEditor();refreshVisualPalette();drawSprite();drawMap();if(project?.target!=='tic80')drawLabel();}
  function undoVisual(){if(!visualUndo.length)return;visualRedo.push(getResourceState());setResourceState(visualUndo.pop());redrawVisualEditors();}
  function redoVisual(){if(!visualRedo.length)return;visualUndo.push(getResourceState());setResourceState(visualRedo.pop());redrawVisualEditors();}
  function scheduleSave() { emit('saveStateChanged',{state:'unsaved'}); clearTimeout(saveTimer); saveTimer=setTimeout(flushSave,700); }
  function flushSave() {
    clearTimeout(saveTimer); saveTimer=0; if(!project)return '';
    emit('saveStateChanged',{state:'saving'});
    try { project=call('saveStructured',project.id,project.name,JSON.stringify(serializedProjectFiles()),JSON.stringify(projectSections));projectSections=cloneSections(project.resources||projectSections);emit('saveStateChanged',{state:'saved'}); }
    catch(error){ emit('saveStateChanged',{state:'error',message:error.message}); notify(error.message); }
    return getResourceState();
  }
  function notify(message){ if(window.AndroidHost) AndroidHost.notify(String(message)); }
  function run(){ if(!project)return;flushSave(); emit('runStateChanged',{state:'starting'}); call('run',project.id); }
  function showRuntimeError(message,fileIndex=null,mappedLine=null){
    setMode('code');
    if(Number.isInteger(fileIndex)&&fileIndex>=0&&fileIndex<codeTabs.length)selectCodeTab(fileIndex);
    const match=String(message).match(/:(\d+):/),line=Number.isFinite(mappedLine)?Math.max(1,+mappedLine):(match?Math.max(1,+match[1]):1);
    const lines=codeEditor.get().split('\n'),safeLine=Math.min(lines.length,line),from=lines.slice(0,safeLine-1).reduce((sum,value)=>sum+value.length+1,0),to=Math.min(codeEditor.get().length,from+Math.max(1,lines[safeLine-1]?.length||1));
    codeEditor.setDiagnostics([{from,to,severity:'error',source:'runtime',message:String(message)}]);
    codeEditor.scrollToLine(safeLine,1);
    emit('saveStateChanged',{state:'error',message:String(message)});
  }
  function setMode(requestedMode){
    const legacySurface=requestedMode==='label'?'label':requestedMode==='flags'?'sprite':null;
    const mode=legacySurface?'sprite':requestedMode;
    if(!document.querySelector(`.tool[data-tool="${mode}"]`))return;
    const capabilityKey=mode==='sprite'?'sprites':mode;
    if(project?.capabilities?.editors?.[capabilityKey]===false){
      notify(`${mode.toUpperCase()} editing is not available for ${project.target} projects yet`);
      return;
    }
    if((currentMode==='sfx'||currentMode==='music')&&mode!==currentMode)stopPreview();
    if(mode!=='sprite')setSpriteBankOpen(false);
    if(mode!=='map')setMapTileBankOpen(false);
    if(mode!=='sfx')closeSfxMetaMenu();
    currentMode=mode;
    document.querySelectorAll('.tool').forEach(node=>node.classList.toggle('active',node.dataset.tool===mode));
    if(mode==='sprite'){if(legacySurface)setSpriteSurface(legacySurface);else drawSpriteSurface();} if(mode==='map')drawMap(); if(mode==='sfx')loadSfx(); if(mode==='music')loadMusic();
    emit('modeChanged',{mode});
  }
  function openProject(id,discardCurrent=false){ if(!discardCurrent)flushSave(); else clearTimeout(saveTimer); try{setProject(call('open',id));emit('saveStateChanged',{state:'saved'});}catch(error){notify(error.message);} }
  function playProject(id){openProject(id);run();}
  function clearProject(){clearTimeout(saveTimer);saveTimer=0;project=null;setResourceState({},false,true,[]);}
  function renameProject(name){const clean=String(name||'').trim();if(!clean||!project)return;project={...project,name:clean.slice(0,80)};scheduleSave();emit('projectRenamed',{project:{id:project.id,name:project.name}});}

  function updateLines(value){if(suppressCodeChange)return;codeTabs[currentCodeTab].code=value;emit('documentChanged',{projectId:project?.id||'',revision:Date.now()});scheduleSave();}

  const hasVisual=state=>!!VisualIR?.visual(sectionsFor(state));
  function surfaceSize(surface){return surface==='sprite'?8:128;}
  function surfaceCanvas(surface){return $(surface==='sprite'?'sprite-canvas':'label-canvas');}
  function readSurfacePixels(surface,source=getResourceState()){
    const resources=sectionsFor(source);
      if(surface==='label')return ArtworkCore.read(resources)||new Uint8Array(128*128);
      return SpriteCore.read(resources,{id:selectedSprite,bank:currentVisualBank,sheet:currentVisualSheet});
  }
  function writeSurfacePixels(surface,pixels,base=getResourceState()){
    const resources=sectionsFor(base);
    setResourceState(surface==='label'
      ?ArtworkCore.write(resources,pixels)
      :SpriteCore.write(resources,pixels,{id:selectedSprite,bank:currentVisualBank,sheet:currentVisualSheet}));
    if(surface==='sprite')drawSprite();else drawLabel();
  }
  function normalizeSelection(selection){
    if(!selection)return null;return{x0:Math.min(selection.x0,selection.x1),y0:Math.min(selection.y0,selection.y1),x1:Math.max(selection.x0,selection.x1),y1:Math.max(selection.y0,selection.y1)};
  }
  function drawSurfacePixels(surface,pixels){
    const canvas=surfaceCanvas(surface),ctx=canvas.getContext('2d'),size=surfaceSize(surface),scale=canvas.width/size,colors=surface==='sprite'?palette:labelPalette;
    if(surface==='sprite'){
      spriteView=PixtridgeGridCanvas.render({canvas,view:spriteView,width:8,height:8,visibleWidth:8,visibleHeight:8,minZoom:.5,maxZoom:8,grid:spriteGrid,gridColor:'rgba(255,255,255,.14)',gridLineWidth:1,boundaryLineWidth:1.5,boundaryOpacity:spriteBoundaryOpacity,selection:normalizeSelection(surfaceSelections.sprite),selectionColor:'#ffec27',selectionLineWidth:2,selectionDash:[5,3],colorAt:(x,y)=>colors[pixels[clamp(Math.floor(y),0,7)*8+clamp(Math.floor(x),0,7)]]||colors[0]});return;
    }
    ctx.imageSmoothingEnabled=false;ctx.clearRect(0,0,canvas.width,canvas.height);
    for(let y=0;y<size;y++)for(let x=0;x<size;x++){ctx.fillStyle=colors[pixels[y*size+x]]||colors[0];ctx.fillRect(x*scale,y*scale,scale,scale);}
    if(surface==='sprite'&&spriteGrid){ctx.strokeStyle='rgba(255,255,255,.14)';ctx.lineWidth=1;for(let i=0;i<=8;i++){const value=i*scale;ctx.beginPath();ctx.moveTo(value,0);ctx.lineTo(value,canvas.height);ctx.stroke();ctx.beginPath();ctx.moveTo(0,value);ctx.lineTo(canvas.width,value);ctx.stroke();}}
    const selection=normalizeSelection(surfaceSelections[surface]);
    if(selection){ctx.save();ctx.strokeStyle='#ffec27';ctx.lineWidth=surface==='sprite'?2:1;ctx.setLineDash(surface==='sprite'?[5,3]:[3,2]);ctx.strokeRect(selection.x0*scale+.5,selection.y0*scale+.5,(selection.x1-selection.x0+1)*scale-1,(selection.y1-selection.y0+1)*scale-1);ctx.restore();}
  }
  function updateCanvasStatus(point=null){
    const toolNames={pen:'Pencil',eraser:'Erase',fill:'Fill',picker:'Pick',line:'Line',rect:'Rect',oval:'Oval',select:'Select',stamp:'Stamp',move:'Move'};
    const coordinate=point?' · '+point.x+','+point.y:'';
    $('sprite-canvas-status').textContent=spriteSurface==='sprite'?'8×8 · SPR '+String(selectedSprite).padStart(3,'0')+' · '+toolNames[spriteTool]+' · '+spriteView.zoom.toFixed(1)+'×'+coordinate:'128×128 · Label · '+toolNames[spriteTool]+' · '+(labelZoom==='fit'?'Fit':labelZoom+'×')+coordinate;
  }
  function drawSprite(){if(!hasVisual(projectSections))return;drawSurfacePixels('sprite',readSurfacePixels('sprite'));drawSpriteSlots();drawFlags();if(spriteSurface==='sprite')updateCanvasStatus();}
  function drawLabel(){if(!hasVisual(projectSections))return;drawSurfacePixels('label',readSurfacePixels('label'));if(spriteSurface==='label')updateCanvasStatus();}
  function drawSpriteSurface(){if(spriteSurface==='sprite')drawSprite();else drawLabel();}
  function setSpriteSurface(surface){
    spriteSurface=surface==='label'?'label':'sprite';surfaceGesture=null;
    if(spriteSurface!=='sprite')setSpriteBankOpen(false);
    $('sprite-canvas').classList.toggle('hidden',spriteSurface!=='sprite');$('label-canvas').classList.toggle('hidden',spriteSurface!=='label');
    $('palette').classList.toggle('hidden',spriteSurface!=='sprite');$('label-palette').classList.toggle('hidden',spriteSurface!=='label');
    document.querySelectorAll('.sprite-only-controls').forEach(control=>control.classList.toggle('hidden',spriteSurface!=='sprite'));$('label-zoom-controls').classList.toggle('hidden',spriteSurface!=='label');
    spritePicker?.setLabelSelected(spriteSurface==='label');
    updateStampToolVisibility();
    drawSpriteSurface();
    ensureActiveSpriteToolVisible();
    requestAnimationFrame(()=>$('sprite-editor-scroll')?.scrollTo({top:0,behavior:'smooth'}));
  }
  function setSpriteSelection(id){
    selectedSprite=Math.max(0,Math.min(255,id|0));surfaceSelections.sprite=null;
    spritePicker?.setSelection(selectedSprite);drawSprite();ensureSelectedSpriteVisible();
  }
  function setSpriteBankOpen(open){
    spritePicker?.setOpen(!!open&&spriteSurface==='sprite');
  }
  function drawSpriteThumbnail(canvas,id){const ctx=canvas.getContext('2d');if(!hasVisual(projectSections)){ctx.clearRect(0,0,canvas.width,canvas.height);return;}const pixels=VisualIR.readSprite(projectSections,id,currentVisualBank,currentVisualSheet),scale=canvas.width/8;ctx.imageSmoothingEnabled=false;for(let y=0;y<8;y++)for(let x=0;x<8;x++){ctx.fillStyle=palette[pixels[y*8+x]]||palette[0];ctx.fillRect(x*scale,y*scale,scale,scale);}}
  function drawSpriteSlots(){spritePicker?.refresh(projectSections);}
  function ensureSelectedSpriteVisible(){spritePicker?.scrollSelectedIntoView();}
  function setSurfaceColor(surface,index){
    if(surface==='sprite')selectedColor=Math.max(0,Math.min(15,index|0));else selectedLabelColor=Math.max(0,Math.min(31,index|0));
    const container=$(surface==='sprite'?'palette':'label-palette'),selected=surface==='sprite'?selectedColor:selectedLabelColor;
    container.querySelectorAll('button').forEach((button,i)=>{const active=i===selected;button.classList.toggle('active',active);button.setAttribute('aria-pressed',String(active));});
    if(surface==='sprite'&&$('visual-color'))$('visual-color').value=palette[selectedColor]||'#000000';
    updateCanvasStatus();
  }
  function updateStampToolVisibility(){const available=!!surfaceClipboards[spriteSurface];spriteTools?.setHidden('stamp',!available);if(!available&&spriteTool==='stamp')selectSpriteTool('select');}
  function selectSpriteTool(tool){
    if(tool==='stamp'&&!surfaceClipboards[spriteSurface])return;
    spriteTool=tool;spriteTools?.setSelected(tool);updateCanvasStatus();
    ensureActiveSpriteToolVisible();
  }
  function ensureActiveSpriteToolVisible(){spriteTools?.scrollSelectedIntoView();}
  function setLabelZoom(value){
    labelZoom=value==='fit'?'fit':String(Math.max(4,Math.min(8,+value||4)));const canvas=$('label-canvas'),stage=canvas.closest('.sprite-stage'),size=labelZoom==='fit'?'':(128*+labelZoom)+'px';canvas.style.width=size;canvas.style.height=size;stage.classList.toggle('zoomed',labelZoom!=='fit');if(labelZoom==='fit'){stage.scrollLeft=0;stage.scrollTop=0;}
    document.querySelector('.label-zoom').dataset.selected=labelZoom==='fit'?'0':labelZoom==='4'?'1':'2';
    document.querySelectorAll('[data-label-zoom]').forEach(button=>{const active=button.dataset.labelZoom===labelZoom;button.classList.toggle('active',active);button.setAttribute('aria-pressed',String(active));});drawLabel();
  }
  function surfacePoint(event,surface){const rect=surfaceCanvas(surface).getBoundingClientRect(),size=surfaceSize(surface);if(surface==='sprite'){const point=PixtridgeGridCanvas.screenToGrid(spriteView,(event.clientX-rect.left)/rect.width,(event.clientY-rect.top)/rect.height,{width:8,height:8,visibleWidth:8,visibleHeight:8,minZoom:.5,maxZoom:8});if(point.x<0||point.x>=8||point.y<0||point.y>=8)return null;return{x:Math.floor(point.x),y:Math.floor(point.y)};}return{x:Math.max(0,Math.min(size-1,Math.floor((event.clientX-rect.left)*size/rect.width))),y:Math.max(0,Math.min(size-1,Math.floor((event.clientY-rect.top)*size/rect.height)))};}
  function rasterLine(start,end,visit){let x=start.x,y=start.y,dx=Math.abs(end.x-x),sx=x<end.x?1:-1,dy=-Math.abs(end.y-y),sy=y<end.y?1:-1,error=dx+dy;while(true){visit(x,y);if(x===end.x&&y===end.y)break;const twice=2*error;if(twice>=dy){error+=dy;x+=sx;}if(twice<=dx){error+=dx;y+=sy;}}}
  function plotBrush(pixels,size,x,y,color){
    const mirror=$('mirror').checked,mirrored=size-1-x;
    if(x>=0&&x<size&&y>=0&&y<size)pixels[y*size+x]=color;
    if(mirror&&mirrored>=0&&mirrored<size&&y>=0&&y<size)pixels[y*size+mirrored]=color;
  }
  function floodSurface(pixels,size,start,color){const target=pixels[start.y*size+start.x];if(target===color)return false;const queue=[start.y*size+start.x],seen=new Uint8Array(size*size);while(queue.length){const current=queue.pop(),x=current%size,y=Math.floor(current/size);if(seen[current]||pixels[current]!==target)continue;seen[current]=1;pixels[current]=color;if(x>0)queue.push(current-1);if(x<size-1)queue.push(current+1);if(y>0)queue.push(current-size);if(y<size-1)queue.push(current+size);}return true;}
  function shiftSurfacePixels(pixels,size,dx,dy){const next=new Uint8Array(pixels.length),wrap=value=>(value%size+size)%size;for(let y=0;y<size;y++)for(let x=0;x<size;x++)next[wrap(y+dy)*size+wrap(x+dx)]=pixels[y*size+x];return next;}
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
    for(let y=0;y<height;y++)for(let x=0;x<width;x++)copy[y*width+x]=pixels[(selection.y0+y)*size+selection.x0+x];surfaceClipboards[surface]={width,height,pixels:copy};updateStampToolVisibility();
  }
  function beginSurfaceGesture(surface,event){
    event.preventDefault();const canvas=surfaceCanvas(surface),point=surfacePoint(event,surface);canvas.setPointerCapture(event.pointerId);if(!point){surfaceGesture=null;return;}updateCanvasStatus(point);
    surfaceGesture={surface,tool:spriteTool,before:getResourceState(),start:point,last:point,changed:false};
    if(spriteTool==='move')return;
    if(spriteTool==='picker'){const pixels=readSurfacePixels(surface);setSurfaceColor(surface,pixels[point.y*surfaceSize(surface)+point.x]);surfaceGesture=null;return;}
    if(spriteTool==='select'){surfaceSelections[surface]={x0:point.x,y0:point.y,x1:point.x,y1:point.y};drawSurfacePixels(surface,readSurfacePixels(surface));return;}
    if(['line','rect','oval'].includes(spriteTool)){const pixels=readSurfacePixels(surface,surfaceGesture.before);applyPrimitive(pixels,surface,point,point,spriteTool);drawSurfacePixels(surface,pixels);return;}
    const pixels=readSurfacePixels(surface),changed=applyPrimitive(pixels,surface,point,point,spriteTool);if(changed){writeSurfacePixels(surface,pixels);surfaceGesture.changed=true;}
  }
  function moveSurfaceGesture(event){
    if(!surfaceGesture||(event.pointerType==='mouse'&&!event.buttons))return;event.preventDefault();const gesture=surfaceGesture,point=surfacePoint(event,gesture.surface);if(!point)return;updateCanvasStatus(point);
    if(gesture.tool==='move'){const size=surfaceSize(gesture.surface),dx=point.x-gesture.start.x,dy=point.y-gesture.start.y,pixels=shiftSurfacePixels(readSurfacePixels(gesture.surface,gesture.before),size,dx,dy);drawSurfacePixels(gesture.surface,pixels);gesture.last=point;gesture.changed=dx!==0||dy!==0;return;}
    if(gesture.tool==='select'){surfaceSelections[gesture.surface].x1=point.x;surfaceSelections[gesture.surface].y1=point.y;drawSurfacePixels(gesture.surface,readSurfacePixels(gesture.surface));return;}
    if(['line','rect','oval'].includes(gesture.tool)){const pixels=readSurfacePixels(gesture.surface,gesture.before);applyPrimitive(pixels,gesture.surface,gesture.start,point,gesture.tool);drawSurfacePixels(gesture.surface,pixels);gesture.last=point;return;}
    if(gesture.tool==='pen'||gesture.tool==='eraser'){const pixels=readSurfacePixels(gesture.surface);applyPrimitive(pixels,gesture.surface,gesture.last,point,gesture.tool);writeSurfacePixels(gesture.surface,pixels);gesture.changed=true;gesture.last=point;}
  }
  function endSurfaceGesture(){
    if(!surfaceGesture)return;const gesture=surfaceGesture;
    if(gesture.tool==='move'&&gesture.changed){const size=surfaceSize(gesture.surface),pixels=shiftSurfacePixels(readSurfacePixels(gesture.surface,gesture.before),size,gesture.last.x-gesture.start.x,gesture.last.y-gesture.start.y);writeSurfacePixels(gesture.surface,pixels,gesture.before);}
    if(['line','rect','oval'].includes(gesture.tool)){const pixels=readSurfacePixels(gesture.surface,gesture.before);applyPrimitive(pixels,gesture.surface,gesture.start,gesture.last,gesture.tool);writeSurfacePixels(gesture.surface,pixels,gesture.before);gesture.changed=true;}
    if(gesture.tool==='select'){copySelection(gesture.surface);drawSurfacePixels(gesture.surface,readSurfacePixels(gesture.surface));}
    if(gesture.changed)recordVisualEdit(gesture.before);
    surfaceGesture=null;updateCanvasStatus();
  }
  function cancelSurfaceGesture(){if(!surfaceGesture)return;const gesture=surfaceGesture;if(gesture.changed&&getResourceState()!==gesture.before)setResourceState(gesture.before,false);surfaceGesture=null;drawSpriteSurface();updateCanvasStatus();}
  function undoSurface(){undoVisual();}
  function redoSurface(){redoVisual();}
  function clearSurface(){const before=getResourceState(),pixels=readSurfacePixels(spriteSurface);pixels.fill(0);writeSurfacePixels(spriteSurface,pixels);recordVisualEdit(before);}
  function transformSurface(kind){
    const before=getResourceState(),size=surfaceSize(spriteSurface),pixels=readSurfacePixels(spriteSurface),next=new Uint8Array(pixels.length);
    for(let y=0;y<size;y++)for(let x=0;x<size;x++){let sx=x,sy=y;if(kind==='h')sx=size-1-x;if(kind==='v')sy=size-1-y;if(kind==='r'){sx=y;sy=size-1-x;}next[y*size+x]=pixels[sy*size+sx];}
    writeSurfacePixels(spriteSurface,next);recordVisualEdit(before);
  }
  function drawFlags(){if(!hasVisual(projectSections))return;const value=VisualIR.readFlag(projectSections,selectedSprite+(project?.target==='tic80'&&currentVisualSheet==='sprites'?256:0),currentVisualBank);$('flag-value').textContent='0x'+value.toString(16).padStart(2,'0');document.querySelectorAll('#sprite-flags button').forEach((button,bit)=>{const active=!!(value&(1<<bit));button.classList.toggle('active',active);button.setAttribute('aria-pressed',String(active));});}
  function toggleFlag(bit){const before=getResourceState(),id=selectedSprite+(project?.target==='tic80'&&currentVisualSheet==='sprites'?256:0),value=VisualIR.readFlag(projectSections,id,currentVisualBank)^(1<<bit);setResourceState(VisualIR.writeFlag(projectSections,id,value,currentVisualBank));recordVisualEdit(before);drawFlags();}
  function buildFlags(){const root=$('sprite-flags');root.replaceChildren();const colors=palette.slice(8,16);for(let bit=0;bit<8;bit++){const button=document.createElement('button');button.type='button';button.style.setProperty('--flag-color',colors[bit]||palette[bit%palette.length]);button.setAttribute('aria-label','Sprite flag '+bit);button.setAttribute('aria-pressed','false');button.onclick=()=>toggleFlag(bit);root.append(button);}}
  function mapDimensions(source=getResourceState()){if(hasVisual(source)){const item=VisualIR.readMap(sectionsFor(source),currentVisualBank,0);return{width:item.width,height:item.height};}return{width:project?.capabilities?.mapWidth||128,height:project?.capabilities?.mapHeight||64};}
  function mapData(source=getResourceState()){
    const resources=sectionsFor(source);
    const item=MapCore.read(resources,currentVisualBank,0);return{width:item.width,height:item.height,cells:item.cells};
  }
  function mapCells(source=getResourceState()){const data=mapData(source);if(data.cells)return data.cells.slice();const cells=new Uint8Array(data.width*data.height);for(let y=0;y<data.height;y++)for(let x=0;x<data.width;x++)cells[y*data.width+x]=data.rows[y][x];return cells;}
  function writeMapCells(cells,base=getResourceState()){
    const resources=sectionsFor(base);
    setResourceState(MapCore.write(resources,cells,currentVisualBank,0));drawMap();
  }
  function drawMap(previewCells=null){
    if(!hasVisual(projectSections))return;
    const canvas=$('map-canvas'),data=mapData(),cells=previewCells||mapCells(),viewport={width:data.width,height:data.height,visibleWidth:16,visibleHeight:16,minZoom:.125,maxZoom:8},tileCache=new Map(),sheetId=MapCore.tileSheet(project?.target);
    const pixelsFor=tile=>{if(!tileCache.has(tile))tileCache.set(tile,hasVisual(projectSections)?VisualIR.readSprite(projectSections,tile,currentVisualBank,sheetId):null);return tileCache.get(tile);};
    if(mapCanvasController)mapCanvasController.options.viewport=viewport;
    mapView=PixtridgeGridCanvas.render({canvas,view:mapView,...viewport,grid:true,boundaryLineWidth:1.5,boundaryOpacity:mapBoundaryOpacity,selection:normalizeSelection(mapSelection),selectionColor:'#ffec27',selectionLineWidth:1.5,selectionDash:[4,3],colorAt:(x,y)=>{const tileX=clamp(Math.floor(x),0,data.width-1),tileY=clamp(Math.floor(y),0,data.height-1),tile=cells[tileY*data.width+tileX],spriteX=clamp(Math.floor((x-tileX)*8),0,7),spriteY=clamp(Math.floor((y-tileY)*8),0,7),pixels=pixelsFor(tile);return palette[pixels?pixels[spriteY*8+spriteX]:0]||palette[0];}});
    canvas.setAttribute('aria-label','Map editor canvas, '+mapView.zoom.toFixed(1)+' times zoom. Draw with one finger; pan and zoom with two fingers.');drawMapTilePicker();
  }
  function mapPoint(event){const r=$('map-canvas').getBoundingClientRect(),{width,height}=mapDimensions(),point=PixtridgeGridCanvas.screenToGrid(mapView,(event.clientX-r.left)/r.width,(event.clientY-r.top)/r.height,{width,height,visibleWidth:16,visibleHeight:16,minZoom:.125,maxZoom:8});if(point.x<0||point.x>=width||point.y<0||point.y>=height)return null;return{x:Math.floor(point.x),y:Math.floor(point.y)};}
  function updateMapToolControl(){mapTools?.setSelected(mapTool);}
  function updateMapStampVisibility(){mapTools?.setHidden('stamp',!mapClipboard);if(!mapClipboard&&mapTool==='stamp')setMapTool('select');}
  function setMapTool(tool){if(tool==='stamp'&&!mapClipboard)return;mapTool=['pen','eraser','fill','picker','line','rect','oval','select','stamp','move'].includes(tool)?tool:'pen';lastMapPoint=null;updateMapToolControl();mapTools?.scrollSelectedIntoView();}
  function undoMap(){undoVisual();}
  function recordMapEdit(before){recordVisualEdit(before);}
  function setMapTileBankOpen(open){mapSpritePicker?.setOpen(!!open&&currentMode==='map');}
  function drawMapTilePicker(){mapSpritePicker?.refresh(projectSections);}
  function setMapTileSelection(value){const tile=clamp(value|0,0,255);$('tile-id').value=tile;mapSpritePicker?.setSelection(tile,{scroll:true});drawMapTilePicker();}
  function mapApplyPrimitive(cells,start,end,tool,value){
    const{width,height}=mapDimensions();let changed=false,set=(x,y,next=value)=>{if(x<0||x>=width||y<0||y>=height)return;const index=y*width+x;if(cells[index]!==next){cells[index]=next;changed=true;}};
    if(tool==='fill'){const target=cells[start.y*width+start.x];if(target===value)return false;const queue=[start.y*width+start.x],seen=new Uint8Array(cells.length);while(queue.length){const index=queue.pop(),x=index%width,y=Math.floor(index/width);if(seen[index]||cells[index]!==target)continue;seen[index]=1;set(x,y);if(x>0)queue.push(index-1);if(x<width-1)queue.push(index+1);if(y>0)queue.push(index-width);if(y<height-1)queue.push(index+width);}return changed;}
    if(tool==='pen'||tool==='eraser'||tool==='line'){rasterLine(start,end,(x,y)=>set(x,y,tool==='eraser'?0:value));return changed;}
    if(tool==='rect'){rasterLine({x:start.x,y:start.y},{x:end.x,y:start.y},set);rasterLine({x:end.x,y:start.y},{x:end.x,y:end.y},set);rasterLine({x:end.x,y:end.y},{x:start.x,y:end.y},set);rasterLine({x:start.x,y:end.y},{x:start.x,y:start.y},set);return changed;}
    if(tool==='oval'){const cx=(start.x+end.x)/2,cy=(start.y+end.y)/2,rx=Math.abs(end.x-start.x)/2,ry=Math.abs(end.y-start.y)/2,steps=Math.max(12,Math.ceil(Math.max(rx,ry)*10));for(let step=0;step<steps;step++){const angle=step/steps*Math.PI*2;set(Math.round(cx+Math.cos(angle)*rx),Math.round(cy+Math.sin(angle)*ry));}return changed;}
    if(tool==='stamp'&&mapClipboard){const left=start.x-Math.floor(mapClipboard.width/2),top=start.y-Math.floor(mapClipboard.height/2);for(let y=0;y<mapClipboard.height;y++)for(let x=0;x<mapClipboard.width;x++)set(left+x,top+y,mapClipboard.cells[y*mapClipboard.width+x]);}
    return changed;
  }
  function shiftedMapCells(cells,dx,dy){const{width,height}=mapDimensions(),next=new Uint8Array(cells.length),wrap=(value,size)=>(value%size+size)%size;for(let y=0;y<height;y++)for(let x=0;x<width;x++)next[wrap(y+dy,height)*width+wrap(x+dx,width)]=cells[y*width+x];return next;}
  function movedMapCells(cells,dx,dy){const{width,height}=mapDimensions(),selection=normalizeSelection(mapSelection);if(!selection)return shiftedMapCells(cells,dx,dy);const next=cells.slice();for(let y=selection.y0;y<=selection.y1;y++)for(let x=selection.x0;x<=selection.x1;x++)next[y*width+x]=0;for(let y=selection.y0;y<=selection.y1;y++)for(let x=selection.x0;x<=selection.x1;x++){const nx=x+dx,ny=y+dy;if(nx>=0&&nx<width&&ny>=0&&ny<height)next[ny*width+nx]=cells[y*width+x];}return next;}
  function copyMapSelection(){const selection=normalizeSelection(mapSelection);if(!selection)return;const cells=mapCells(),mapWidth=mapDimensions().width,width=selection.x1-selection.x0+1,height=selection.y1-selection.y0+1,copy=new Uint8Array(width*height);for(let y=0;y<height;y++)for(let x=0;x<width;x++)copy[y*width+x]=cells[(selection.y0+y)*mapWidth+selection.x0+x];mapClipboard={width,height,cells:copy};updateMapStampVisibility();}
  function beginMapEdit(event){
    const point=mapPoint(event);if(!point){mapEditGesture=null;return;}const before=getResourceState(),cells=mapCells(before),tile=clamp(+$('tile-id').value||0,0,255);mapEditGesture={before,tool:mapTool,start:point,last:point,changed:false,tile};
    if(mapTool==='picker'){setMapTileSelection(cells[point.y*mapDimensions().width+point.x]);mapEditGesture=null;return;}
    if(mapTool==='select'){mapSelection={x0:point.x,y0:point.y,x1:point.x,y1:point.y};drawMap();return;}
    if(mapTool==='move')return;
    if(['line','rect','oval'].includes(mapTool)){mapApplyPrimitive(cells,point,point,mapTool,tile);drawMap(cells);return;}
    const changed=mapApplyPrimitive(cells,point,point,mapTool,tile);if(changed){writeMapCells(cells,before);mapEditGesture.changed=true;}
  }
  function moveMapEdit(event){
    if(!mapEditGesture)return;const gesture=mapEditGesture,point=mapPoint(event),previous=gesture.last;if(!point)return;gesture.last=point;
    if(gesture.tool==='move'){const cells=movedMapCells(mapCells(gesture.before),point.x-gesture.start.x,point.y-gesture.start.y);gesture.changed=point.x!==gesture.start.x||point.y!==gesture.start.y;drawMap(cells);return;}
    if(gesture.tool==='select'){mapSelection.x1=point.x;mapSelection.y1=point.y;drawMap();return;}
    if(['line','rect','oval'].includes(gesture.tool)){const cells=mapCells(gesture.before);mapApplyPrimitive(cells,gesture.start,point,gesture.tool,gesture.tile);drawMap(cells);return;}
    if(gesture.tool==='pen'||gesture.tool==='eraser'){const cells=mapCells(),changed=mapApplyPrimitive(cells,previous,point,gesture.tool,gesture.tile);if(changed){writeMapCells(cells);gesture.changed=true;}}
  }
  function endMapEdit(){
    if(!mapEditGesture)return;const gesture=mapEditGesture;
    if(gesture.tool==='move'&&gesture.changed){const dx=gesture.last.x-gesture.start.x,dy=gesture.last.y-gesture.start.y,selection=normalizeSelection(mapSelection),moved=movedMapCells(mapCells(gesture.before),dx,dy),{width,height}=mapDimensions();if(selection)mapSelection={x0:clamp(selection.x0+dx,0,width-1),y0:clamp(selection.y0+dy,0,height-1),x1:clamp(selection.x1+dx,0,width-1),y1:clamp(selection.y1+dy,0,height-1)};writeMapCells(moved,gesture.before);}
    if(['line','rect','oval'].includes(gesture.tool)){const cells=mapCells(gesture.before);gesture.changed=mapApplyPrimitive(cells,gesture.start,gesture.last,gesture.tool,gesture.tile);if(gesture.changed)writeMapCells(cells,gesture.before);else drawMap();}
    if(gesture.tool==='select'){copyMapSelection();drawMap();}
    if(gesture.changed)recordMapEdit(gesture.before);mapEditGesture=null;lastMapPoint=null;
  }
  function cancelMapEdit(){if(!mapEditGesture)return;const gesture=mapEditGesture;if(gesture.changed&&getResourceState()!==gesture.before)setResourceState(gesture.before,false);mapEditGesture=null;lastMapPoint=null;drawMap();}
  function rotateMapSelection(){const selection=normalizeSelection(mapSelection);if(!selection||selection.x1-selection.x0!==selection.y1-selection.y0){$('editor-announcer').textContent='Select a square map area to rotate';return;}const before=getResourceState(),cells=mapCells(before),next=cells.slice(),mapWidth=mapDimensions().width,size=selection.x1-selection.x0+1;for(let y=0;y<size;y++)for(let x=0;x<size;x++)next[(selection.y0+y)*mapWidth+selection.x0+x]=cells[(selection.y0+size-1-x)*mapWidth+selection.x0+y];writeMapCells(next,before);recordMapEdit(before);}
  function clearMap(){const before=getResourceState(),cells=mapCells(before);if(!cells.some(Boolean))return;cells.fill(0);writeMapCells(cells,before);recordMapEdit(before);mapSelection=null;}

  const instrumentNames=['Triangle','Tilt saw','Saw','Square','Pulse','Organ','Noise','Phaser'];
  const instrumentWavePaths=[
    ['M1 14 L8.5 4 L16 14 L23.5 4 L31 14'],
    ['M1 14 L22 4 L22 14 L31 10'],
    ['M1 14 L15 4 L15 14 L31 4'],
    ['M1 14 L1 4 L16 4 L16 14 L31 14'],
    ['M1 14 L9 14 L9 4 L15 4 L15 14 L31 14'],
    ['M1 13 C4 13 4 5 8 5 S12 13 16 13 S20 5 24 5 S28 13 31 13'],
    ['M1 10 L5 4 L9 15 L13 7 L17 11 L21 3 L25 14 L29 6 L31 10'],
    ['M1 7 C6 2 10 2 16 7 S26 12 31 7','M1 12 C6 7 10 7 16 12 S26 17 31 12'],
  ];
  const instrumentColors=['#29adff','#00e436','#ffec27','#ffa300','#ff77a8','#83769c','#c2c3c7','#ff004d'];
  const effectNames=['None','Slide','Vibrato','Drop','Fade in','Fade out','Arp fast','Arp slow'];
  const effectLabels=['—','SL','VB','DR','IN','OUT','AF','AS'];
  function waveformName(index){
    if(isTicAudio())return `Wave ${String(index).padStart(2,'0')}`;
    return index<instrumentNames.length?instrumentNames[index]:`Custom ${index-8}`;
  }
  function waveformColor(index){return instrumentColors[index%instrumentColors.length];}
  function sfxWaveIcon(index){
    const svg=document.createElementNS('http://www.w3.org/2000/svg','svg');svg.classList.add('sfx-wave-icon');svg.setAttribute('viewBox','0 0 32 18');svg.setAttribute('aria-hidden','true');
    instrumentWavePaths[index%instrumentWavePaths.length].forEach(data=>{const path=document.createElementNS('http://www.w3.org/2000/svg','path');path.setAttribute('d',data);svg.append(path);});return svg;
  }
  const clamp=SfxEditor.clamp;
  function sfxSpeedBounds(){return isTicAudio()?{min:-4,max:3,defaultValue:0}:{min:1,max:255,defaultValue:16};}
  function sfxSpeedInputValue(){const value=Number($('sfx-speed').value),bounds=sfxSpeedBounds();return clamp(Number.isFinite(value)?value:bounds.defaultValue,bounds.min,bounds.max);}
  function ticPitchBounds(step){return isTicAudio()?SfxEditor.pitchWindow(currentSfx?.notes||[],step,95,15):{min:0,max:sfxPitchMax()};}
  function announceSfxConstraint(message){
    $('editor-announcer').textContent=message;
    if(!sfxConstraintNoticeShown){sfxConstraintNoticeShown=true;notify(message);}
  }
  function ticLoopBounds(start=0){
    const last=sfxTickCount()-1;
    return isTicAudio()?{startMax:Math.min(15,last),endMax:Math.min(last,clamp(start,0,15)+15)}:{startMax:last,endMax:last};
  }
  function approveTicLaneLoopOverride(){
    if(!isTicAudio()||currentSfx?._native?.loopOverrideApproved)return true;
    const hasNativeLoops=Object.values(currentSfx?.laneLoops||{}).some(Boolean);
    if(!hasNativeLoops)return true;
    const approved=window.confirm('This imported TIC-80 SFX has independent lane loops. Replace them with the shared Playback Loop?');
    if(approved)currentSfx._native.loopOverrideApproved=true;
    return approved;
  }
  function configureAudioEditor(){
    const tic=isTicAudio(),ticks=audioCapabilities().tickCount||(tic?30:32),volumeMax=audioCapabilities().volumeMax||(tic?15:7);
    $('tic-sfx-controls')?.classList.add('hidden');
    $('tic-waveform-editor')?.classList.add('hidden');
    document.querySelector('.pico-sfx-loop-control')?.classList.remove('hidden');
    $('pico-sfx-effect-control')?.classList.remove('hidden');
    $('sfx-volume-range-label').textContent=`Draw 0–${volumeMax} per step`;
    const loopBounds=ticLoopBounds(+$('sfx-loop-start').value||0);
    $('sfx-loop-start').max=String(loopBounds.startMax);$('sfx-loop-end').max=String(loopBounds.endMax);
    ['sfx-pitch-canvas','sfx-volume-canvas','sfx-tracker-pitch-canvas','sfx-tracker-volume-canvas','sfx-tracker-rows'].forEach(id=>$(id)?.setAttribute('aria-label',`${ticks}-step SFX ${id.includes('volume')?'volume':'editor'}`));
    document.querySelectorAll('.pico-music-ui').forEach(node=>node.classList.remove('hidden'));
    $('tic-music-editor')?.classList.add('hidden');
    $('music-preview-scope').replaceChildren(...[['pattern','Current pattern'],['flow','Song from here']].map(([value,label])=>{const option=document.createElement('option');option.value=value;option.textContent=label;return option;}));
    $('music-sequence-control')?.classList.toggle('hidden',musicSequenceCount()<2);
    $('sfx-bank-control')?.classList.toggle('hidden',audioBankCount()<2);
    $('music-bank-control')?.classList.toggle('hidden',audioBankCount()<2);
    document.querySelector('.sfx-meta-grid')?.classList.toggle('multi-bank',audioBankCount()>1);
    document.querySelector('.music-resource-controls')?.classList.toggle('hidden',audioBankCount()<2&&musicSequenceCount()<2);
    const bankIds=audioBankIds().length?audioBankIds():[0];
    if(!bankIds.includes(currentAudioBank))currentAudioBank=bankIds[0];
    replaceSelectOptions($('sfx-bank'),bankIds,id=>'Bank '+id);
    replaceSelectOptions($('music-bank'),bankIds,id=>'Bank '+id);
    replaceSelectOptions($('music-sequence'),Array.from({length:musicSequenceCount()},(_,id)=>id),id=>'Track '+id);
    $('sfx-bank').value=String(currentAudioBank);$('music-bank').value=String(currentAudioBank);
    $('music-sequence').value=String(currentTicTrack);
    musicPatternPicker?.setCount(musicFrameCount());
    document.querySelectorAll('.music-pattern-slot').forEach(button=>button.classList.toggle('hidden',+button.dataset.pattern>=musicFrameCount()));
    document.querySelectorAll('.music-pattern-flow-options button').forEach(button=>button.disabled=tic);
    buildSfx();
  }
  function drawSfxThumbnail(canvas,sfx){
    const ctx=canvas.getContext('2d'),width=canvas.width,height=canvas.height,notes=sfx?.notes||[],ticks=sfx?.tickCount||notes.length||audioCapabilities().tickCount||32,volumeMax=sfxVolumeMax(),pitchBottom=27,column=width/ticks;
    ctx.clearRect(0,0,width,height);ctx.fillStyle='#080b12';ctx.fillRect(0,0,width,height);
    const loopStart=clamp(sfx?.loopStart|0,0,ticks-1),loopEnd=clamp(sfx?.loopEnd|0,0,ticks-1);
    if(loopStart<loopEnd){ctx.fillStyle='rgba(89,106,165,.2)';ctx.fillRect(loopStart*column,1,(loopEnd-loopStart+1)*column,pitchBottom);}
    ctx.strokeStyle='rgba(167,175,189,.11)';ctx.lineWidth=1;for(let step=8;step<ticks;step+=8){const x=Math.round(step*column)+.5;ctx.beginPath();ctx.moveTo(x,1);ctx.lineTo(x,height-1);ctx.stroke();}
    let previous=null,audible=false;
    notes.forEach((note,index)=>{if(!note?.volume){previous=null;return;}audible=true;const x=(index+.5)*column,y=3+(95-clamp(note.pitch|0,0,95))/95*(pitchBottom-6),color=waveformColor(note.waveform);
      if(previous){ctx.strokeStyle=color;ctx.lineWidth=1.5;ctx.beginPath();ctx.moveTo(previous.x,previous.y);ctx.lineTo(x,y);ctx.stroke();}
      ctx.fillStyle=color;ctx.fillRect(Math.round(x)-1,Math.round(y)-1,2,2);const volumeHeight=Math.max(1,Math.round(clamp(note.volume|0,0,volumeMax)/volumeMax*6));ctx.globalAlpha=.72;ctx.fillRect(index*column,height-1-volumeHeight,Math.max(1,column-.35),volumeHeight);ctx.globalAlpha=1;previous={x,y};
    });
    if(!audible){ctx.strokeStyle='rgba(167,175,189,.22)';ctx.beginPath();ctx.moveTo(4,Math.round(pitchBottom/2)+.5);ctx.lineTo(width-4,Math.round(pitchBottom/2)+.5);ctx.stroke();}
  }
  function sfxLoopModeFromValues(start,end){return start<end?'loop':start>0&&end===0?'length':'off';}
  function updateSfxMetaControls(readLoopMode=true){
    const ticks=sfxTickCount(),bounds=sfxSpeedBounds(),id=clamp(sfxSlotPicker?.selected||0,0,sfxCount()-1),speed=sfxSpeedInputValue(),loopBounds=ticLoopBounds(+$('sfx-loop-start').value||0),start=clamp(+$('sfx-loop-start').value||0,0,loopBounds.startMax),end=clamp(+$('sfx-loop-end').value||0,0,loopBounds.endMax);
    sfxSlotPicker?.setSelection(id);
    $('sfx-speed').min=String(bounds.min);$('sfx-speed').max=String(bounds.max);$('sfx-speed').value=speed;$('sfx-speed-decrease').disabled=speed<=bounds.min;$('sfx-speed-increase').disabled=speed>=bounds.max;
    $('sfx-loop-start').max=String(loopBounds.startMax);$('sfx-loop-end').max=String(loopBounds.endMax);
    if(readLoopMode)sfxLoopMode=sfxLoopModeFromValues(start,end);
    const modeIndex={off:0,loop:1,length:2}[sfxLoopMode]||0,loopModeControl=document.querySelector('.sfx-loop-mode');loopModeControl.dataset.selected=String(modeIndex);
    document.querySelectorAll('[data-sfx-loop-mode]').forEach(button=>{const active=button.dataset.sfxLoopMode===sfxLoopMode;button.classList.toggle('active',active);button.setAttribute('aria-checked',String(active));});
    $('sfx-loop-ranges').classList.toggle('hidden',sfxLoopMode==='off');$('sfx-loop-end-bound').classList.toggle('hidden',sfxLoopMode==='length');
    $('sfx-loop-start-label').textContent=sfxLoopMode==='length'?'Steps':'Start';$('sfx-loop-start-value').textContent=String(start).padStart(2,'0');$('sfx-loop-end-value').textContent=String(end).padStart(2,'0');
    const summary=sfxLoopMode==='loop'?String(start).padStart(2,'0')+'→'+String(end).padStart(2,'0'):sfxLoopMode==='length'?'Len '+String(start).padStart(2,'0'):'Off',description=sfxLoopMode==='loop'?'Repeat steps '+start+'–'+end:sfxLoopMode==='length'?'Play first '+start+' steps':`All ${ticks} steps once`;
    $('sfx-loop-value').textContent=summary;$('sfx-loop-description').textContent=description;$('sfx-loop-trigger').setAttribute('aria-label','Playback range '+description+', open range controls');
  }
  function setSfxMetaMenu(menuId=''){
    sfxMetaMenuOpen=menuId===sfxMetaMenuOpen?'':menuId;
    $('sfx-loop-menu').classList.toggle('hidden',sfxMetaMenuOpen!=='sfx-loop-menu');
    document.querySelectorAll('[data-sfx-menu]').forEach(trigger=>trigger.setAttribute('aria-expanded',String(trigger.dataset.sfxMenu===sfxMetaMenuOpen)));
    if(sfxMetaMenuOpen)sfxSlotPicker?.setOpen(false);
  }
  function closeSfxMetaMenu(returnFocus=false){const open=sfxMetaMenuOpen;sfxMetaMenuOpen='';$('sfx-loop-menu').classList.add('hidden');document.querySelectorAll('[data-sfx-menu]').forEach(trigger=>trigger.setAttribute('aria-expanded','false'));if(returnFocus&&open)document.querySelector(`[data-sfx-menu="${open}"]`)?.focus();if(sfxSlotPicker?.open)sfxSlotPicker.setOpen(false,{focus:returnFocus});}
  function commitSfxUiChange(){const before=getResourceState();stopPreview();writeSfx();recordSfxSnapshot(before);}
  function setSfxSpeed(value){const bounds=sfxSpeedBounds();$('sfx-speed').value=clamp(Number(value),bounds.min,bounds.max);updateSfxMetaControls(false);commitSfxUiChange();}
  function setSfxLoopMode(mode){
    if(mode!=='off'&&!approveTicLaneLoopOverride())return;
    const last=sfxTickCount()-1,previous=sfxLoopMode,start=clamp(+$('sfx-loop-start').value||0,0,last),end=clamp(+$('sfx-loop-end').value||0,0,last);sfxLoopMode=['loop','length'].includes(mode)?mode:'off';
    if(sfxLoopMode==='off'){$('sfx-loop-start').value=0;$('sfx-loop-end').value=0;}
    else if(sfxLoopMode==='loop'){
      const nextStart=previous==='loop'&&start<end?clamp(start,0,ticLoopBounds(start).startMax):0,nextBounds=ticLoopBounds(nextStart);
      $('sfx-loop-start').value=nextStart;$('sfx-loop-end').value=previous==='loop'&&start<end?clamp(end,nextStart+1,nextBounds.endMax):nextBounds.endMax;
    }else{$('sfx-loop-start').value=previous==='length'?clamp(start,1,ticLoopBounds(start).startMax):previous==='loop'?clamp(end,1,ticLoopBounds(end).startMax):Math.min(isTicAudio()?15:16,last);$('sfx-loop-end').value=0;}
    updateSfxMetaControls(false);commitSfxUiChange();
  }
  function updateSfxLoopRange(changed){
    const last=sfxTickCount()-1,startMax=ticLoopBounds(0).startMax;let start=clamp(+$('sfx-loop-start').value||0,sfxLoopMode==='length'?1:0,sfxLoopMode==='length'?startMax:Math.min(startMax,last-1)),end=clamp(+$('sfx-loop-end').value||1,1,last);stopPreview();
    if(sfxLoopMode==='loop'){
      if(changed==='start'&&start>=end)end=Math.min(last,start+1);
      if(changed==='end'&&end<=start)start=Math.max(0,end-1);
      const endMax=ticLoopBounds(start).endMax;
      if(end>endMax){end=endMax;announceSfxConstraint('TIC-80 loop start and length are limited to 0–15.');}
    }
    else if(sfxLoopMode==='length')end=0;
    $('sfx-loop-start').value=start;$('sfx-loop-end').value=end;if(currentSfx){currentSfx.loopStart=start;currentSfx.loopEnd=end;}updateSfxMetaControls(false);drawSfxCharts();
  }
  function currentSfxFromUi(){
    if(!currentSfx)currentSfx=readAudioSfx(projectSections,sfxSlotPicker?.selected||0);
    const loopBounds=ticLoopBounds(+$('sfx-loop-start').value||0);currentSfx.speed=sfxSpeedInputValue();
    currentSfx.loopStart=clamp(+$('sfx-loop-start').value||0,0,loopBounds.startMax);
    currentSfx.loopEnd=clamp(+$('sfx-loop-end').value||0,0,loopBounds.endMax);
    return currentSfx;
  }
  function recordSfxSnapshot(before){if(before===getResourceState())return;sfxUndo.push(before);if(sfxUndo.length>30)sfxUndo.shift();sfxRedo=[];}
  function commitSfxMutation(mutation){const before=getResourceState();mutation();writeSfx();recordSfxSnapshot(before);}
  function undoSfx(){const prior=sfxUndo.pop();if(!prior)return;stopPreview();sfxRedo.push(getResourceState());setResourceState(prior);loadSfx();}
  function redoSfx(){const next=sfxRedo.pop();if(!next)return;stopPreview();sfxUndo.push(getResourceState());setResourceState(next);loadSfx();}
  function updateSfxSelection(){
    const note=currentSfx?.notes[selectedSfxStep]||{pitch:0,volume:0,waveform:0,effect:0};
    const extra=` · ${effectNames[note.effect&7]}`;
    $('sfx-step-summary').textContent=`Step ${String(selectedSfxStep).padStart(2,'0')} · ${SfxEditor.pitchName(note.pitch)} · Vol ${note.volume} · ${waveformName(note.waveform)}${extra}`;
    $('sfx-waveform-label').textContent=waveformName(selectedSfxInstrument);$('sfx-effect-label').textContent=effectNames[selectedSfxEffect];
    document.querySelectorAll('#sfx-instruments button').forEach((button,i)=>{const active=i===selectedSfxInstrument;button.classList.toggle('active',active);button.setAttribute('aria-pressed',String(active));});
    document.querySelectorAll('#sfx-effects button').forEach((button,i)=>{const active=i===selectedSfxEffect;button.classList.toggle('active',active);button.setAttribute('aria-pressed',String(active));});
    updateSfxTrackerPlayback();
  }
  function setSfxApplyAllPending(pending){$('sfx-apply-all').dataset.pending=String(!!pending);}
  function selectSfxStep(index,pick=false){
    selectedSfxStep=clamp(index|0,0,sfxTickCount()-1);const note=currentSfx?.notes[selectedSfxStep];
    if(pick&&note?.volume){selectedSfxInstrument=clamp(note.waveform,0,sfxWaveformCount()-1);selectedSfxEffect=isTicAudio()?0:note.effect&7;}
    updateSfxSelection();drawSfxCharts();
  }
  function selectSfxInstrument(index,apply=true){
    const next=clamp(index|0,0,sfxWaveformCount()-1),changed=next!==selectedSfxInstrument;selectedSfxInstrument=next;const note=currentSfx?.notes[selectedSfxStep];
    if(apply&&changed)setSfxApplyAllPending(true);
    if(apply&&note?.volume)commitSfxMutation(()=>{note.waveform=selectedSfxInstrument;});else updateSfxSelection();
    if(isTicAudio())drawTicWaveform();
  }
  function selectSfxEffect(index,apply=true){
    const next=clamp(index|0,0,7),changed=next!==selectedSfxEffect;selectedSfxEffect=next;const note=currentSfx?.notes[selectedSfxStep];
    if(isTicAudio()&&next!==0){selectedSfxEffect=0;announceSfxConstraint('TIC-80 has no lossless mapping for per-step PICO-8 effects.');updateSfxSelection();return;}
    if(apply&&changed)setSfxApplyAllPending(true);
    if(apply&&note?.volume)commitSfxMutation(()=>{note.effect=selectedSfxEffect;});else updateSfxSelection();
  }
  function setSfxView(view,persist=true){
    sfxView=view==='tracker'?'tracker':'pitch';
    document.querySelector('.sfx-editor-scroll').classList.toggle('tracker-mode',sfxView==='tracker');
    document.querySelector('.sfx-view-switch').dataset.selected=sfxView==='tracker'?'1':'0';
    $('sfx-view-pitch').classList.toggle('active',sfxView==='pitch');$('sfx-view-pitch').setAttribute('aria-selected',String(sfxView==='pitch'));
    $('sfx-view-tracker').classList.toggle('active',sfxView==='tracker');$('sfx-view-tracker').setAttribute('aria-selected',String(sfxView==='tracker'));
    $('sfx-pitch-workspace').classList.toggle('hidden',sfxView!=='pitch');$('sfx-tracker-workspace').classList.toggle('hidden',sfxView!=='tracker');
    if(currentSfx){currentSfx.editorMode=(currentSfx.editorMode&~1)|(sfxView==='tracker'?1:0);if(persist)writeSfx(false);}
    if(sfxView==='tracker')renderSfxTracker();else drawSfxCharts();
  }
  function setSfxId(id){const count=sfxCount();sfxUndo=[];sfxRedo=[];sfxSlotPicker?.setSelection((id+count)%count);closeSfxMetaMenu();loadSfx();}
  function selectedTicLoopLane(){return $('tic-sfx-loop-lane')?.value||'waveform';}
  function updateTicLoopInputs(){
    if(!currentSfx||!isTicAudio())return;
    const loop=currentSfx.laneLoops?.[selectedTicLoopLane()];
    $('tic-sfx-loop-start').value=loop?.start||0;$('tic-sfx-loop-length').value=loop?.length||0;
  }
  function writeTicSfxControls(){
    if(!currentSfx||!isTicAudio())return;
    $('tic-sfx-base-note').value=currentSfx.baseNote||0;$('tic-sfx-pitch-scale').value=String(currentSfx.pitchScale||1);
    $('tic-sfx-stereo-left').checked=currentSfx.stereo?.left!==false;$('tic-sfx-stereo-right').checked=currentSfx.stereo?.right!==false;
    $('tic-sfx-reverse').checked=!!currentSfx.reverseChord;updateTicLoopInputs();
  }
  function readTicSfxControls(){
    if(!currentSfx||!isTicAudio())return;
    const newBase=clamp(+$('tic-sfx-base-note').value||0,0,95);
    currentSfx.baseNote=newBase;currentSfx.pitchScale=+$('tic-sfx-pitch-scale').value===16?16:1;
    currentSfx.stereo={left:$('tic-sfx-stereo-left').checked,right:$('tic-sfx-stereo-right').checked};currentSfx.reverseChord=$('tic-sfx-reverse').checked;
    const direction=currentSfx.reverseChord?-1:1;
    currentSfx.notes.forEach(note=>{note.pitch=clamp(newBase+direction*(note.chord||0),0,95);});
    const lane=selectedTicLoopLane(),start=clamp(+$('tic-sfx-loop-start').value||0,0,15),length=clamp(+$('tic-sfx-loop-length').value||0,0,Math.min(15,30-start));
    currentSfx.laneLoops=currentSfx.laneLoops||{};currentSfx.laneLoops[lane]=length?{start,length}:null;
  }
  function loadSfx(){
    stopPreview();currentSfx=readAudioSfx(projectSections,sfxSlotPicker?.selected||0);
    if(!currentSfx)return;
    setSfxApplyAllPending(false);
    $('sfx-speed').value=Number.isFinite(currentSfx.speed)?currentSfx.speed:sfxSpeedBounds().defaultValue;$('sfx-loop-start').value=currentSfx.loopStart;$('sfx-loop-end').value=currentSfx.loopEnd;
    updateSfxMetaControls(true);
    selectedSfxStep=clamp(selectedSfxStep,0,sfxTickCount()-1);const note=currentSfx.notes[selectedSfxStep];if(note.volume){selectedSfxInstrument=clamp(note.waveform,0,sfxWaveformCount()-1);selectedSfxEffect=isTicAudio()?0:note.effect&7;}
    setSfxView((currentSfx.editorMode&1)?'tracker':'pitch',false);updateSfxSelection();drawSfxCharts();
  }
  function writeSfx(redraw=true){
    const value=currentSfxFromUi();$('sfx-speed').value=value.speed;$('sfx-loop-start').value=value.loopStart;$('sfx-loop-end').value=value.loopEnd;
    const next=writeAudioSfx(projectSections,sfxSlotPicker?.selected||0,value);setResourceState(next);
    updateSfxMetaControls(false);if(sfxSlotPicker?.open)sfxSlotPicker.refresh(getResourceState());updateSfxSelection();if(redraw)drawSfxCharts();
  }
  function buildSfx(){
    $('sfx-instruments').replaceChildren();$('sfx-effects').replaceChildren();
    Array.from({length:sfxWaveformCount()},(_,index)=>waveformName(index)).forEach((name,index)=>{const button=document.createElement('button');button.type='button';button.style.setProperty('--sfx-wave-color',waveformColor(index));button.title=name;button.setAttribute('aria-label',name+' waveform');button.append(sfxWaveIcon(index));button.onclick=()=>selectSfxInstrument(index);$('sfx-instruments').append(button);});
    effectNames.forEach((name,index)=>{const button=document.createElement('button');button.type='button';button.textContent=name;const unavailable=isTicAudio()&&index!==0;button.disabled=unavailable;button.title=unavailable?'TIC-80 has no lossless mapping for this per-step effect':name;button.setAttribute('aria-label',unavailable?name+' effect, unavailable for TIC-80':name+' effect');button.onclick=()=>selectSfxEffect(index);$('sfx-effects').append(button);});
    selectSfxInstrument(0,false);selectSfxEffect(0,false);
  }
  function sfxPitchMax(){return isTicAudio()?95:63;}
  function sfxChart(channel='pitch',target=null){const pitch=channel==='pitch',canvas=target||$(pitch?'sfx-pitch-canvas':'sfx-volume-canvas');return{canvas,ctx:canvas.getContext('2d'),left:40,top:14,right:628,bottom:canvas.height-(pitch?38:28)};}
  function previewStep(){
    if(!previewState||!previewState.kind.startsWith('sfx')||!audioContext)return-1;
    const elapsed=audioContext.currentTime-previewState.start;if(elapsed<0)return-1;
    if(Number.isInteger(previewState.singleStep))return elapsed<previewState.step?previewState.singleStep:-1;
    if(previewState.loopStart<previewState.loopEnd&&elapsed>=previewState.loopStart*previewState.step){const size=previewState.loopEnd-previewState.loopStart+1;return previewState.loopStart+(Math.floor(elapsed/previewState.step)-previewState.loopStart)%size;}
    return Math.floor(elapsed/previewState.step);
  }
  function updateSfxTrackerPlayback(){
    const playing=previewStep(),activeStep=playing>=0&&playing<sfxTickCount()?playing:selectedSfxStep,rows=Array.from(document.querySelectorAll('.sfx-tracker-row'));
    rows.forEach((row,index)=>{const isPlaying=index===playing;row.classList.toggle('active',index===activeStep);row.classList.toggle('playing',isPlaying);if(isPlaying)row.setAttribute('aria-current','step');else row.removeAttribute('aria-current');});
    if(playing<0||playing===trackerPreviewStep||sfxView!=='tracker')return;
    trackerPreviewStep=playing;const workspace=document.querySelector('.sfx-tracker-table'),row=rows[playing];if(!workspace||!row)return;
    const tableRect=workspace.getBoundingClientRect(),rowRect=row.getBoundingClientRect(),visibleTop=tableRect.top+36;
    if(rowRect.top<visibleTop)workspace.scrollTop=Math.max(0,workspace.scrollTop-(visibleTop-rowRect.top));else if(rowRect.bottom>tableRect.bottom)workspace.scrollTop+=rowRect.bottom-tableRect.bottom;
  }
  function drawSfxGrid(chart,levels,showPlaybackRange=false,showSelection=true){
    const ticks=sfxTickCount(),{ctx,left,top,right,bottom}=chart,width=right-left,height=bottom-top,column=width/ticks;
    ctx.clearRect(0,0,chart.canvas.width,chart.canvas.height);ctx.fillStyle='#080b12';ctx.fillRect(0,0,chart.canvas.width,chart.canvas.height);
    const playbackRange=showPlaybackRange?SfxEditor.playbackRange(currentSfx.loopStart,currentSfx.loopEnd,ticks):null;
    if(playbackRange){ctx.fillStyle='rgba(255,119,168,.16)';ctx.fillRect(left+playbackRange.start*column,top,playbackRange.count*column,height);}
    ctx.font='11px system-ui';ctx.textBaseline='middle';ctx.textAlign='right';
    levels.forEach(level=>{const y=bottom-level.value/levels[levels.length-1].max*height;ctx.strokeStyle='rgba(167,175,189,.18)';ctx.beginPath();ctx.moveTo(left,y);ctx.lineTo(right,y);ctx.stroke();ctx.fillStyle='#707887';ctx.fillText(level.label,left-6,y);});
    for(let step=0;step<=ticks;step++){const x=left+step*column;ctx.strokeStyle=step%4===0?'rgba(167,175,189,.25)':'rgba(167,175,189,.08)';ctx.beginPath();ctx.moveTo(x,top);ctx.lineTo(x,bottom);ctx.stroke();if(step<ticks&&step%4===0){ctx.fillStyle='#707887';ctx.textAlign='center';ctx.fillText(String(step),x+column*.5,bottom+14);ctx.textAlign='right';}}
    if(playbackRange){const x=left+playbackRange.start*column+.5,rangeWidth=playbackRange.count*column-1;ctx.strokeStyle='rgba(255,119,168,.95)';ctx.lineWidth=2;ctx.strokeRect(x,top+.5,rangeWidth,height-1);}
    const playing=previewStep();if(playing>=0&&playing<ticks){ctx.fillStyle='rgba(101,213,138,.24)';ctx.fillRect(left+playing*column,top,column,height);}
    if(showSelection&&playing<0){ctx.strokeStyle='#596aa5';ctx.lineWidth=2;ctx.strokeRect(left+selectedSfxStep*column+1,top+1,column-2,height-2);}
    ctx.strokeStyle='#343d4c';ctx.lineWidth=1;ctx.strokeRect(left+.5,top+.5,width-1,height-1);return{width,height,column};
  }
  function drawSfxPitch(canvas=$('sfx-pitch-canvas'),showSelection=true){
    if(!currentSfx)return;const max=sfxPitchMax(),levels=isTicAudio()?[{value:0,max,label:'C0'},{value:36,max,label:'C3'},{value:72,max,label:'C6'},{value:95,max,label:'B7'}]:[{value:0,max,label:'C0'},{value:24,max,label:'C2'},{value:48,max,label:'C4'},{value:60,max,label:'C5'}],chart=sfxChart('pitch',canvas),{ctx,left,top,bottom}=chart,{column,height}=drawSfxGrid(chart,levels,true,showSelection);
    currentSfx.notes.forEach((note,index)=>{const x=left+(index+.5)*column,barWidth=Math.max(5,column*.56),y=bottom-clamp(note.pitch,0,max)/max*height;if(!note.volume)return;ctx.fillStyle='#1d2b53';ctx.fillRect(x-barWidth/2,y,barWidth,bottom-y);ctx.fillStyle=waveformColor(note.waveform);ctx.fillRect(x-barWidth/2,y-4,barWidth,6);if(!isTicAudio()&&note.effect){ctx.fillStyle='#fff1e8';ctx.font='9px system-ui';ctx.textAlign='center';ctx.fillText(effectLabels[note.effect&7],x,Math.max(top+7,y-10));}});
  }
  function drawSfxVolume(canvas=$('sfx-volume-canvas'),showSelection=true){
    if(!currentSfx)return;const max=sfxVolumeMax(),middle=Math.round(max/2),chart=sfxChart('volume',canvas),{ctx,left,bottom}=chart,{column,height}=drawSfxGrid(chart,[{value:0,max,label:'0'},{value:middle,max,label:String(middle)},{value:max,max,label:String(max)}],false,showSelection);
    currentSfx.notes.forEach((note,index)=>{const x=left+(index+.5)*column,barWidth=Math.max(5,column*.58),value=clamp(note.volume,0,max),y=bottom-value/max*height;if(!value)return;ctx.fillStyle=waveformColor(note.waveform);ctx.globalAlpha=.82;ctx.fillRect(x-barWidth/2,y,barWidth,bottom-y);ctx.globalAlpha=1;ctx.fillStyle='#ff77a8';ctx.fillRect(x-barWidth/2,y-3,barWidth,4);});
  }
  function drawSfxTrackerPreview(){drawSfxPitch($('sfx-tracker-pitch-canvas'),false);drawSfxVolume($('sfx-tracker-volume-canvas'),false);}
  function ticWaveformDocument(state=projectSections){
    const document=sectionsFor(state)?.audio?.sfx,targetBank=AudioIR?.bank(document,0);
    return AudioIR?.item(targetBank?.waveforms,selectedSfxInstrument)||null;
  }
  function drawTicWaveform(){
    const canvas=$('tic-waveform-canvas');if(!canvas||!isTicAudio())return;const waveform=ticWaveformDocument(),samples=waveform?.samples||[],ctx=canvas.getContext('2d'),left=22,top=8,right=632,bottom=112,width=right-left,height=bottom-top,column=width/32;
    ctx.clearRect(0,0,canvas.width,canvas.height);ctx.fillStyle='#080b12';ctx.fillRect(0,0,canvas.width,canvas.height);
    for(let value=0;value<=15;value+=5){const y=bottom-value/15*height;ctx.strokeStyle='rgba(167,175,189,.16)';ctx.beginPath();ctx.moveTo(left,y);ctx.lineTo(right,y);ctx.stroke();ctx.fillStyle='#707887';ctx.font='10px system-ui';ctx.textAlign='right';ctx.fillText(String(value),left-5,y+3);}
    samples.forEach((value,index)=>{const x=left+index*column,y=bottom-clamp(value,0,15)/15*height;ctx.fillStyle=waveformColor(selectedSfxInstrument);ctx.fillRect(x+1,y,Math.max(2,column-2),bottom-y);});
    ctx.strokeStyle='#343d4c';ctx.strokeRect(left+.5,top+.5,width-1,height-1);
  }
  function ticWaveformPoint(event){
    const canvas=$('tic-waveform-canvas'),rect=canvas.getBoundingClientRect(),x=(event.clientX-rect.left)*canvas.width/rect.width,y=(event.clientY-rect.top)*canvas.height/rect.height,left=22,top=8,right=632,bottom=112;
    return{x:clamp(Math.floor((x-left)/(right-left)*32),0,31),sample:clamp(Math.round((bottom-y)/(bottom-top)*15),0,15)};
  }
  function paintTicWaveform(event){
    if(!isTicAudio())return;const point=ticWaveformPoint(event),prior=lastTicWaveformPoint,points=SfxEditor.interpolatePoints(prior,point,'sample',0,15,31),next=cloneSections(projectSections),document=next.audio.sfx,targetBank=AudioIR.bank(document,0),waveform=AudioIR.item(targetBank.waveforms,selectedSfxInstrument);
    points.forEach(item=>waveform.samples[item.x]=item.sample);lastTicWaveformPoint=point;setResourceState(next);drawTicWaveform();
  }
  function drawSfxCharts(){drawSfxPitch();drawSfxVolume();drawSfxTrackerPreview();drawTicWaveform();}
  function sfxPoint(event,channel){
    const ticks=sfxTickCount(),pitchMax=sfxPitchMax(),volumeMax=sfxVolumeMax(),chart=sfxChart(channel),rect=chart.canvas.getBoundingClientRect(),x=(event.clientX-rect.left)*chart.canvas.width/rect.width,y=(event.clientY-rect.top)*chart.canvas.height/rect.height,step=clamp(Math.floor((x-chart.left)/(chart.right-chart.left)*ticks),0,ticks-1);
    return channel==='pitch'?{x:step,pitch:clamp(Math.round((chart.bottom-y)/(chart.bottom-chart.top)*pitchMax),0,pitchMax)}:{x:step,volume:clamp(Math.round((chart.bottom-y)/(chart.bottom-chart.top)*volumeMax),0,volumeMax)};
  }
  function paintSfx(event,channel){
    if(!currentSfx)return;const point=sfxPoint(event,channel),prior=channel==='pitch'?lastSfxPoint:lastSfxVolumePoint,key=channel==='pitch'?'pitch':'volume',points=SfxEditor.interpolatePoints(prior,point,key,0,channel==='pitch'?sfxPitchMax():sfxVolumeMax(),sfxTickCount()-1);
    const paintChannel=sfxEraseActive?'erase':channel;
    points.forEach(item=>{
      const current=currentSfx.notes[item.x],bounds=ticPitchBounds(item.x);
      if(isTicAudio()&&paintChannel==='volume'&&!current?.volume&&item.volume>0&&(current.pitch<bounds.min||current.pitch>bounds.max)){
        announceSfxConstraint(`Set this step's pitch between ${SfxEditor.pitchName(bounds.min)} and ${SfxEditor.pitchName(bounds.max)} before raising its volume.`);
        return;
      }
      let value=item[key];
      if(isTicAudio()&&paintChannel==='pitch'){
        const constrained=clamp(value,bounds.min,bounds.max);
        if(constrained!==value)announceSfxConstraint(`TIC-80 SFX pitch is limited to a 15-semitone span (${SfxEditor.pitchName(bounds.min)}–${SfxEditor.pitchName(bounds.max)}).`);
        value=constrained;
      }
      currentSfx.notes[item.x]=SfxEditor.patchNote(current,paintChannel,value,{waveform:selectedSfxInstrument,effect:isTicAudio()?0:selectedSfxEffect,volume:sfxVolumeMax(),pitchMax:sfxPitchMax(),waveformMax:sfxWaveformCount()-1,volumeMax:sfxVolumeMax()});
    });
    selectedSfxStep=point.x;if(channel==='pitch')lastSfxPoint=point;else lastSfxVolumePoint=point;writeSfx();
  }
  function setSfxEraseActive(active){
    sfxEraseActive=!!active;const button=$('sfx-erase');button.setAttribute('aria-pressed',String(sfxEraseActive));
    $('editor-announcer').textContent=sfxEraseActive?'Erase tool selected':'Draw tool selected';
  }
  const trackerPitchClasses=['C','C♯','D','D♯','E','F','F♯','G','G♯','A','A♯','B'];
  function closeTrackerChoice(restoreFocus=true){
    if(!trackerChoiceContext)return;const trigger=trackerChoiceContext.trigger;trackerChoiceContext=null;
    $('tracker-choice-layer').classList.add('hidden');$('tracker-choice-layer').setAttribute('aria-hidden','true');$('tracker-choice-body').replaceChildren();document.body.classList.remove('tracker-choice-open');
    if(restoreFocus&&trigger?.isConnected)trigger.focus();
  }
  function trackerChoiceOption(value,label,active,onSelect,className=''){
    const button=document.createElement('button');button.type='button';button.className=`tracker-choice-option ${className}`.trim();button.dataset.value=String(value);button.setAttribute('role','option');button.setAttribute('aria-selected',String(active));button.classList.toggle('active',active);button.setAttribute('aria-label',label);button.onclick=()=>{closeTrackerChoice(false);onSelect(value);};return button;
  }
  function renderTrackerChoiceBody(){
    const context=trackerChoiceContext;if(!context)return;const body=$('tracker-choice-body');body.replaceChildren();body.dataset.kind=context.kind;
    if(context.kind==='pitch'){
      const octaves=document.createElement('div');octaves.className='tracker-octave-strip';octaves.setAttribute('role','group');octaves.setAttribute('aria-label','Octave');
      for(let octave=0;octave<=(isTicAudio()?7:5);octave++){const button=document.createElement('button');button.type='button';button.textContent='Oct '+octave;button.classList.toggle('active',octave===context.octave);button.setAttribute('aria-pressed',String(octave===context.octave));button.onclick=()=>{context.octave=octave;renderTrackerChoiceBody();};octaves.append(button);}
      const grid=document.createElement('div');grid.className='tracker-choice-grid tracker-pitch-grid';grid.setAttribute('role','listbox');grid.setAttribute('aria-label','Pitch notes');
      const bounds=ticPitchBounds(context.step);
      trackerPitchClasses.forEach((pitchClass,index)=>{const value=context.octave*12+index;if(value>sfxPitchMax())return;const name=pitchClass+context.octave,button=trackerChoiceOption(value,name,value===context.value,context.onSelect,index%12===1||index%12===3||index%12===6||index%12===8||index%12===10?'is-accidental':'');const unavailable=isTicAudio()&&(value<bounds.min||value>bounds.max);button.disabled=unavailable;button.title=unavailable?`TIC-80 range is ${SfxEditor.pitchName(bounds.min)}–${SfxEditor.pitchName(bounds.max)}`:'';button.setAttribute('aria-label',unavailable?name+', outside TIC-80 15-semitone range':name);button.innerHTML=`<strong>${pitchClass}</strong><small>${context.octave}</small>`;grid.append(button);});
      body.append(octaves,grid);
    }else{
      const grid=document.createElement('div');grid.className=`tracker-choice-grid tracker-${context.kind}-grid`;grid.setAttribute('role','listbox');
      const rawValues=context.kind==='wave'?Array.from({length:sfxWaveformCount()},(_,i)=>i):context.kind==='volume'?Array.from({length:sfxVolumeMax()+1},(_,i)=>i):context.kind==='chord'?Array.from({length:16},(_,i)=>i):context.kind==='finePitch'?Array.from({length:16},(_,i)=>i-8):effectNames.map((_,i)=>i);
      rawValues.forEach(value=>{
        const label=context.kind==='wave'?waveformName(value):context.kind==='effect'?effectNames[value]:String(value),button=trackerChoiceOption(value,String(label),value===context.value,context.onSelect),unavailable=isTicAudio()&&context.kind==='effect'&&value!==0;
        if(unavailable){button.disabled=true;button.title='TIC-80 has no lossless mapping for per-step PICO-8 effects';button.setAttribute('aria-label',label+' effect, unavailable for TIC-80');}
        if(context.kind==='wave'){button.style.setProperty('--tracker-wave-color',waveformColor(value));button.append(sfxWaveIcon(value));const name=document.createElement('span');name.textContent=label;button.append(name);}
        else if(context.kind==='volume'){const meter=document.createElement('span');meter.className='tracker-volume-meter';const level=document.createElement('i');level.style.height=`${Math.max(8,(value+1)/(sfxVolumeMax()+1)*100)}%`;meter.append(level);const number=document.createElement('strong');number.textContent=label;button.append(meter,number);}
        else if(context.kind==='chord'||context.kind==='finePitch'){const number=document.createElement('strong');number.textContent=(value>0?'+':'')+value;button.append(number);}
        else{const short=document.createElement('strong');short.textContent=effectLabels[value];const name=document.createElement('span');name.textContent=label;button.append(short,name);}
        grid.append(button);
      });body.append(grid);
    }
    requestAnimationFrame(()=>body.querySelector('.tracker-choice-option.active')?.focus());
  }
  function openTrackerChoice(kind,value,onSelect,trigger,step){
    if(trackerChoiceContext)closeTrackerChoice(false);
    trackerChoiceContext={kind,value:+value,onSelect,trigger,step,octave:Math.floor((+value||0)/12)};
    const titles={pitch:'Pitch',wave:'Waveform',volume:'Volume',effect:'Effect',chord:'Chord',finePitch:'Fine pitch'},captions={pitch:'Choose an octave, then a note',wave:'Choose a waveform',volume:`Choose a volume from 0 to ${sfxVolumeMax()}`,effect:'Choose an effect',chord:'Choose a semitone offset from 0 to 15',finePitch:'Choose a signed frequency delta from -8 to 7'};
    $('tracker-choice-title').textContent=`${titles[kind]} · Step ${String(step).padStart(2,'0')}`;$('tracker-choice-caption').textContent=captions[kind];
    $('tracker-choice-layer').classList.remove('hidden');$('tracker-choice-layer').setAttribute('aria-hidden','false');document.body.classList.add('tracker-choice-open');renderTrackerChoiceBody();
  }
  function buildTrackerChoice(kind,value,onSelect,label,step){
    const button=document.createElement('button');button.type='button';button.className=`tracker-choice-trigger tracker-choice-${kind}`;button.setAttribute('aria-label',label);button.setAttribute('aria-haspopup','dialog');
    if(kind==='wave')button.append(sfxWaveIcon(value));const text=document.createElement('span');text.textContent=kind==='pitch'?SfxEditor.pitchName(value):kind==='wave'?waveformName(value):kind==='effect'?effectNames[value&7]:(value>0&&kind==='finePitch'?'+':'')+String(value);button.append(text);button.onclick=()=>openTrackerChoice(kind,value,onSelect,button,step);return button;
  }
  function renderSfxTracker(){
    if(!currentSfx)return;const rows=$('sfx-tracker-rows'),head=$('sfx-tracker-head');rows.replaceChildren();head.replaceChildren(...['#','Pitch','Wave','Vol','FX'].map(label=>{const span=document.createElement('span');span.textContent=label;return span;}));head.classList.remove('tic80');
    currentSfx.notes.forEach((note,index)=>{const row=document.createElement('div'),step=document.createElement('button');row.className='sfx-tracker-row';step.type='button';step.textContent=String(index).padStart(2,'0');step.setAttribute('aria-label','Preview step '+index);step.onclick=()=>previewSfxStep(index).catch(error=>notify(error.message));row.append(step);
      const mutate=(key,value)=>{
        if(isTicAudio()&&key==='volume'&&+value>0&&!note.volume){const bounds=ticPitchBounds(index);if(note.pitch<bounds.min||note.pitch>bounds.max){announceSfxConstraint(`Set this step's pitch between ${SfxEditor.pitchName(bounds.min)} and ${SfxEditor.pitchName(bounds.max)} before raising its volume.`);return;}}
        if(isTicAudio()&&key==='effect'&&+value!==0){announceSfxConstraint('TIC-80 has no lossless mapping for per-step PICO-8 effects.');return;}
        commitSfxMutation(()=>{note[key]=+value;selectedSfxStep=index;});renderSfxTracker();
      };
      row.append(buildTrackerChoice('pitch',note.pitch,value=>mutate('pitch',value),'Pitch for step '+index,index));
      row.append(buildTrackerChoice('wave',note.waveform,value=>mutate('waveform',value),'Waveform for step '+index,index));
      row.append(buildTrackerChoice('volume',note.volume,value=>mutate('volume',value),'Volume for step '+index,index));
      row.append(buildTrackerChoice('effect',note.effect&7,value=>mutate('effect',value),'Effect for step '+index,index));rows.append(row);
    });updateSfxSelection();drawSfxTrackerPreview();
  }

  function ensureAudio(){const Audio=window.AudioContext||window.webkitAudioContext;if(!Audio)throw new Error('Audio preview is unavailable');if(!audioContext)audioContext=new Audio();return audioContext.resume().then(()=>audioContext);}
  function trackNode(node){previewNodes.push(node);return node;}
  function noteFrequency(pitch){return 65.406*Math.pow(2,clamp(pitch,0,95)/12);}
  function periodicWave(kind){
    const real=new Float32Array(12),imag=new Float32Array(12);
    for(let harmonic=1;harmonic<12;harmonic++)imag[harmonic]=kind==='pulse'?2*Math.sin(Math.PI*harmonic*.25)/(Math.PI*harmonic):kind==='organ'?(harmonic<=5?[1,.72,.45,.24,.12][harmonic-1]:0):kind==='tilt'?1/(harmonic*Math.sqrt(harmonic)):0;
    return audioContext.createPeriodicWave(real,imag,{disableNormalization:false});
  }
  function ticWaveSamples(index){
    const document=projectSections?.audio?.sfx,targetBank=AudioIR?.bank(document,currentAudioBank),wave=AudioIR?.item(targetBank?.waveforms,index);
    return wave?.samples||Array.from({length:32},(_,sample)=>sample<16?sample:31-sample);
  }
  function scheduleTicVoice(sound,note,start,duration){
    if(!note.volume||sound?.stereo?.left===false&&sound?.stereo?.right===false)return;
    const context=audioContext,gain=trackNode(context.createGain()),end=start+duration,level=Math.max(.0001,note.volume/15*.17);
    gain.gain.setValueAtTime(level,start);gain.gain.setValueAtTime(.0001,end);
    let output=gain;
    if(sound?.stereo?.left!==sound?.stereo?.right&&context.createStereoPanner){const pan=trackNode(context.createStereoPanner());pan.pan.value=sound.stereo.left?-1:1;gain.connect(pan);output=pan;}
    output.connect(context.destination);
    const samples=ticWaveSamples(note.waveform),buffer=context.createBuffer(1,samples.length,context.sampleRate),data=buffer.getChannelData(0);
    samples.forEach((value,index)=>data[index]=(clamp(value,0,15)-7.5)/7.5);
    const source=trackNode(context.createBufferSource()),fine=(note.finePitch||0)*(sound?.pitchScale||1)/128,frequency=noteFrequency(note.pitch+fine);
    source.buffer=buffer;source.loop=true;source.playbackRate.setValueAtTime(frequency*samples.length/context.sampleRate,start);source.connect(gain);source.start(start);source.stop(end);
  }
  function scheduleVoice(note,next,start,duration,notes=null,index=0,speed=16,sound=null){
    if(isTicAudio()){scheduleTicVoice(sound||currentSfx,note,start,duration);return;}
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
  function sfxStepSeconds(sfx){const rate=AudioIR.rateFor(sfx.profile,sfx.speed),numerator=Number(rate.numerator)||1,denominator=Number(rate.denominator)||1;return denominator/numerator;}
  function sfxLength(sfx){const count=sfx.loopStart>0&&sfx.loopEnd===0?sfx.loopStart:(sfx.tickCount||sfx.notes.length);return{count,step:sfxStepSeconds(sfx)};}
  function ticLaneIndex(sfx,lane,index){const loop=sfx.laneLoops?.[lane];return loop&&loop.length>0&&index>=loop.start?loop.start+(index-loop.start)%loop.length:index;}
  function ticNoteAt(sfx,index){
    return sfx.notes[index];
  }
  function scheduleSfx(sfx,start){const timing=sfxLength(sfx);for(let index=0;index<timing.count;index++){const note=ticNoteAt(sfx,index),next=ticNoteAt(sfx,Math.min(timing.count-1,index+1));scheduleVoice(note,next,start+index*timing.step,timing.step*.96,sfx.notes,index,sfx.speed,sfx);}return timing;}
  function fillLoopPreview(){
    if(!previewState||previewState.kind!=='sfx'||!previewState.looping)return;const state=previewState,horizon=audioContext.currentTime+2;
    while(state.scheduledUntil<horizon){const index=state.nextIndex,nextIndex=index>=state.loopEnd?state.loopStart:index+1;scheduleVoice(ticNoteAt(currentSfx,index),ticNoteAt(currentSfx,nextIndex),state.scheduledUntil,state.step*.96,currentSfx.notes,index,currentSfx.speed,currentSfx);state.scheduledUntil+=state.step;state.nextIndex=nextIndex;}
  }
  function currentMusicPreviewSegment(){if(!previewState?.kind?.startsWith('music')||!audioContext)return null;const now=audioContext.currentTime;return previewState.segments?.find(segment=>now>=segment.start&&now<segment.end)||null;}
  function updateMusicPlayingState(){
    const segment=currentMusicPreviewSegment(),pattern=segment?.pattern;document.querySelectorAll('.music-pattern-slot').forEach(button=>button.classList.toggle('playing',+button.dataset.pattern===pattern));if($('music-status')&&previewState?.kind?.startsWith('music'))$('music-status').textContent=segment?'Playing pattern '+String(pattern).padStart(2,'0')+' · step '+String(Math.max(0,Math.min(31,Math.floor((audioContext.currentTime-segment.start)/(segment.baseStep||.1))))).padStart(2,'0'):'Preparing pattern…';
  }
  function updatePreviewButtons(){
    const kind=previewState?.kind||'';$('sfx-play').setAttribute('aria-pressed',String(kind==='sfx'));
    const musicButton=$('music-preview-toggle');if(!musicButton)return;const playing=kind.startsWith('music');musicButton.setAttribute('aria-pressed',String(playing));musicButton.dataset.playing=String(playing);replaceIcons($('music-preview-icon'),[playing?'square':'play']);musicButton.querySelector('.music-preview-label').textContent=playing?'Stop':'Play';$('music-preview-scope').disabled=playing;
  }
  function stopPreview(redraw=true){cancelAnimationFrame(previewAnimation);previewAnimation=0;clearInterval(previewScheduleTimer);previewScheduleTimer=0;previewNodes.forEach(node=>{try{if(typeof node.stop==='function')node.stop();if(typeof node.disconnect==='function')node.disconnect();}catch(_){}});previewNodes=[];previewState=null;trackerPreviewStep=-1;if($('sfx-play'))updatePreviewButtons();if(redraw&&currentSfx){drawSfxCharts();updateSfxTrackerPlayback();}if(redraw&&$('music-channels')){if(!isTicAudio())drawMusicChannels();updateMusicPlayingState();if(!isTicAudio())updateMusicStatus();}}
  function animatePreview(){if(!previewState||!audioContext)return;if(Number.isFinite(previewState.end)&&audioContext.currentTime>=previewState.end){stopPreview();return;}if(previewState.kind.startsWith('sfx')){drawSfxCharts();updateSfxTrackerPlayback();}if(previewState.kind.startsWith('music')){if(!isTicAudio())drawMusicChannels();updateMusicPlayingState();}previewAnimation=requestAnimationFrame(animatePreview);}
  async function previewSfx(){
    writeSfx(false);stopPreview();await ensureAudio();const ticks=sfxTickCount(),start=audioContext.currentTime+.04,step=sfxStepSeconds(currentSfx),loopStart=clamp(currentSfx.loopStart|0,0,ticks-1),loopEnd=clamp(currentSfx.loopEnd|0,0,ticks-1),looping=!isTicAudio()&&loopStart<loopEnd;
    if(looping){previewState={kind:'sfx',start,step,count:ticks,end:Infinity,loopStart,loopEnd,looping:true,scheduledUntil:start,nextIndex:0};fillLoopPreview();previewScheduleTimer=setInterval(fillLoopPreview,500);}
    else{const timing=scheduleSfx(currentSfx,start);previewState={kind:'sfx',start,step:timing.step,count:timing.count,end:start+timing.step*timing.count,loopStart,loopEnd,looping:false};}
    updatePreviewButtons();animatePreview();
  }
  async function previewSfxStep(index){
    stopPreview();selectSfxStep(index,true);await ensureAudio();
    const step=sfxStepSeconds(currentSfx),duration=Math.max(.08,step),start=audioContext.currentTime+.025,note=ticNoteAt(currentSfx,selectedSfxStep),next=ticNoteAt(currentSfx,Math.min(sfxTickCount()-1,selectedSfxStep+1));
    scheduleVoice(note,next,start,duration*.96,currentSfx.notes,selectedSfxStep,currentSfx.speed,currentSfx);
    previewState={kind:'sfx-step',start,step:duration,count:1,end:start+duration,singleStep:selectedSfxStep,loopStart:0,loopEnd:0,looping:false};
    $('editor-announcer').textContent=note.volume?'Playing step '+String(selectedSfxStep).padStart(2,'0'):'Step '+String(selectedSfxStep).padStart(2,'0')+' is silent';
    updatePreviewButtons();animatePreview();
  }

  function musicAt(pattern,state=null){return readPicoMusic(sectionsFor(state),clamp(pattern,0,63));}
  function readMusicUi(){const existing=musicAt(currentMusicPattern);return{flags:existing.flags,channels:Array.from(document.querySelectorAll('.music-channel'),(card,index)=>({enabled:card.querySelector('.music-channel-toggle').classList.contains('active'),sfx:musicSfxPickers[index]?.selected??existing.channels[index].sfx}))};}
  function writeMusic(){setResourceState(writePicoMusic(projectSections,currentMusicPattern,readMusicUi()));}
  function recordMusicSnapshot(before){if(before===getResourceState())return;musicUndo.push(before);if(musicUndo.length>30)musicUndo.shift();musicRedo=[];updateMusicHistoryButtons();}
  function commitMusicMutation(mutator){stopPreview();const before=getResourceState(),music=MusicEditor.clonePattern(musicAt(currentMusicPattern));mutator(music);try{setResourceState(writePicoMusic(projectSections,currentMusicPattern,music));recordMusicSnapshot(before);loadMusic();}catch(error){notify(error.message);$('editor-announcer').textContent=error.message;}}
  function undoMusic(){const prior=musicUndo.pop();if(!prior)return;stopPreview();musicRedo.push(getResourceState());setResourceState(prior);loadMusic();}
  function redoMusic(){const next=musicRedo.pop();if(!next)return;stopPreview();musicUndo.push(getResourceState());setResourceState(next);loadMusic();}
  function updateMusicHistoryButtons(){if(!$('music-undo'))return;$('music-undo').disabled=!musicUndo.length;$('music-redo').disabled=!musicRedo.length;$('music-paste').disabled=!musicClipboard;if($('tic-music-undo')){$('tic-music-undo').disabled=!musicUndo.length;$('tic-music-redo').disabled=!musicRedo.length;}}
  function musicSlotSummary(id,sfx=readAudioSfx(projectSections,id)){const audible=sfx.notes.filter(note=>note.volume).length,ticks=sfx.tickCount||sfx.notes.length,loop=sfx.loopStart<sfx.loopEnd?'LOOP '+sfx.loopStart+'→'+sfx.loopEnd:sfx.loopStart>0&&sfx.loopEnd===0?'LEN '+sfx.loopStart:`${ticks} steps`;return{audible,sfx,text:audible+' notes · SPD '+sfx.speed+' · '+loop};}
  function drawMusicPatternThumbnail(canvas,music){
    const ctx=canvas.getContext('2d'),width=canvas.width,height=canvas.height,colors=['#ff77a8','#29adff','#ffa300','#00e436'];
    ctx.clearRect(0,0,width,height);ctx.fillStyle='#080b12';ctx.fillRect(0,0,width,height);
    music.channels.forEach((channel,index)=>{
      const top=index*height/4,laneHeight=height/4;
      ctx.fillStyle=index%2?'rgba(255,255,255,.025)':'rgba(255,255,255,.045)';ctx.fillRect(0,top,width,laneHeight);
      if(!channel.enabled)return;
      const sfx=readAudioSfx(projectSections,channel.sfx),ticks=sfx.tickCount||sfx.notes.length;ctx.fillStyle=colors[index];
      sfx.notes.forEach((note,step)=>{if(!note.volume)return;const x=Math.floor(step*width/ticks),y=Math.floor(top+1+(63-note.pitch)/63*Math.max(1,laneHeight-3));ctx.fillRect(x,y,Math.max(1,Math.ceil(width/ticks)),2);});
    });
    if(music.flags&1){ctx.fillStyle='#83769c';ctx.fillRect(0,0,2,height);}
    if(music.flags&2){ctx.fillStyle='#83769c';ctx.fillRect(width-2,0,2,height);}
    if(music.flags&4){ctx.fillStyle='#ffa300';ctx.fillRect(width-4,1,3,3);}
  }
  function musicPatternLabel(id,music,hasContent){const enabled=music.channels.filter(channel=>channel.enabled).length,flags=[];if(music.flags&1)flags.push('loop start');if(music.flags&2)flags.push('loop end');if(music.flags&4)flags.push('song end');return'Pattern '+String(id).padStart(2,'0')+', '+(hasContent?enabled+' active channel'+(enabled===1?'':'s'):'empty')+(flags.length?', '+flags.join(', '):'');}
  function currentMusicFlowMarks(){
    let loopStart=null,loopEnd=null,songEnd=null;
    for(let pattern=0;pattern<musicFrameCount();pattern++){const flags=musicAt(pattern).flags;if(loopStart===null&&(flags&1))loopStart=pattern;if(loopEnd===null&&(flags&2))loopEnd=pattern;if(songEnd===null&&(flags&4))songEnd=pattern;}
    return{loopStart,loopEnd,songEnd};
  }
  function renderMusicPatternFlowMenu(){
    const menu=$('music-pattern-flow-menu');
    if(musicFlowPattern===null){menu.classList.add('hidden');return;}
    const pattern=musicFlowPattern,marks=currentMusicFlowMarks(),start=$('music-pattern-flow-start'),end=$('music-pattern-flow-end'),stop=$('music-pattern-flow-stop');
    menu.classList.remove('hidden');$('music-pattern-flow-title').textContent='Pattern '+String(pattern).padStart(2,'0');
    start.setAttribute('aria-pressed',String(marks.loopStart===pattern));end.setAttribute('aria-pressed',String(marks.loopEnd===pattern));stop.setAttribute('aria-pressed',String(marks.songEnd===pattern));
  }
  function commitMusicFlowMarks(marks){
    stopPreview();const before=getResourceState();let next=cloneSections(projectSections);
    for(let pattern=0;pattern<musicFrameCount();pattern++){const music=musicAt(pattern,next);music.flags&=~7;if(pattern===marks.loopStart)music.flags|=1;if(pattern===marks.loopEnd)music.flags|=2;if(pattern===marks.songEnd)music.flags|=4;next=writePicoMusic(next,pattern,music);}
    setResourceState(next);recordMusicSnapshot(before);loadMusic();
  }
  function setMusicFlowRole(role){
    if(isTicAudio()){notify('TIC-80 cannot encode PICO-8 per-pattern playback flow.');return;}
    if(musicFlowPattern===null)return;
    const pattern=musicFlowPattern,marks=currentMusicFlowMarks(),key=role==='start'?'loopStart':role==='end'?'loopEnd':'songEnd';
    if(marks[key]===pattern)marks[key]=null;
    else{if(marks.loopStart===pattern)marks.loopStart=null;if(marks.loopEnd===pattern)marks.loopEnd=null;if(marks.songEnd===pattern)marks.songEnd=null;marks[key]=pattern;}
    commitMusicFlowMarks(marks);
  }
  function renderMusicPatternStrip(){
    const flow=currentMusicFlowMarks(),validLoop=flow.loopStart!==null&&flow.loopEnd!==null&&flow.loopStart<flow.loopEnd;
    document.querySelectorAll('.music-pattern-slot').forEach(button=>{
      const pattern=+button.dataset.pattern,music=musicAt(pattern),active=pattern===currentMusicPattern,enabled=music.channels.filter(channel=>channel.enabled).length,flagLabels=[],inLoop=validLoop&&pattern>=flow.loopStart&&pattern<=flow.loopEnd;
      button.classList.toggle('active',active);button.classList.toggle('in-loop',inLoop);button.classList.toggle('loop-start',pattern===flow.loopStart);button.classList.toggle('loop-end',pattern===flow.loopEnd);button.classList.toggle('song-end',pattern===flow.songEnd);button.setAttribute('aria-selected',String(active));
      button.querySelectorAll('.music-pattern-dots i').forEach((dot,index)=>dot.classList.toggle('on',music.channels[index].enabled));
      const badges=button.querySelector('.music-pattern-flags'),addBadge=(icon,kind,label)=>{const badge=document.createElement('span');badge.className='music-pattern-flag '+kind;badge.setAttribute('aria-label',label);badge.title=label;badge.append(iconNode(icon));badges.append(badge);};
      badges.replaceChildren();
      if(music.flags&1){addBadge('corner-down-right','start','Loop start');flagLabels.push('loop start');}
      if(music.flags&2){addBadge('undo-2','end','Loop end');flagLabels.push('loop end');}
      if(music.flags&4){addBadge('square','stop','Song end');flagLabels.push('song end');}
      renderIcons(badges);
      button.setAttribute('aria-label','Pattern '+String(pattern).padStart(2,'0')+', '+enabled+' channels'+(flagLabels.length?', '+flagLabels.join(', '):''));
    });
    updateMusicPlayingState();
  }
  function drawMusicChannel(card,index,music){
    const channel=music.channels[index],summary=musicSlotSummary(channel.sfx),canvas=card.querySelector('.music-channel-canvas'),ctx=canvas.getContext('2d'),width=canvas.width,height=canvas.height,row=height/32,segment=currentMusicPreviewSegment(),playing=!!(segment&&segment.pattern===currentMusicPattern&&channel.enabled),activeStep=playing?MusicEditor.channelStep(summary.sfx,audioContext.currentTime-segment.start):-1;
    card.classList.toggle('disabled',!channel.enabled);card.classList.toggle('playing',playing);const toggle=card.querySelector('.music-channel-toggle');toggle.classList.toggle('active',channel.enabled);toggle.setAttribute('aria-pressed',String(channel.enabled));toggle.setAttribute('aria-label',(channel.enabled?'Disable':'Enable')+' channel '+(index+1));replaceIcons(toggle,[]);musicSfxPickers[index]?.setSelection(channel.sfx);card.querySelector('.music-channel-summary').textContent=summary.text;
    ctx.clearRect(0,0,width,height);ctx.fillStyle='#080a0f';ctx.fillRect(0,0,width,height);ctx.strokeStyle='#202944';ctx.lineWidth=1;for(let step=0;step<=32;step+=8){const y=Math.round(step*row)+.5;ctx.beginPath();ctx.moveTo(0,y);ctx.lineTo(width,y);ctx.stroke();}
    summary.sfx.notes.forEach((note,step)=>{const y=step*row;if(step===activeStep){ctx.fillStyle='rgba(101,213,138,.24)';ctx.fillRect(0,y,width,row);}if(!channel.enabled||!note.volume)return;const x=12+note.pitch/63*(width-28),size=Math.max(3,2+note.volume*1.15);ctx.fillStyle=palette[[12,13,14,9,10,11,6,8][note.waveform&7]];ctx.globalAlpha=.52+note.volume/15;ctx.fillRect(Math.round(x-size/2),Math.round(y+Math.max(0,(row-size*.42)/2)),Math.round(size),Math.max(2,Math.round(Math.min(row-1,size*.42))));ctx.globalAlpha=1;});
    if(!channel.enabled){ctx.fillStyle='rgba(8,10,15,.58)';ctx.fillRect(0,0,width,height);ctx.fillStyle='#707887';ctx.font='700 20px system-ui';ctx.textAlign='center';ctx.textBaseline='middle';ctx.fillText('OFF',width/2,height/2);}canvas.setAttribute('aria-label','Channel '+(index+1)+', '+summary.text+(activeStep>=0?', playing step '+activeStep:'')+'. Activate once to select, then again to edit.');
  }
  function drawMusicChannels(){if(!$('music-channels'))return;const music=musicAt(currentMusicPattern);document.querySelectorAll('.music-channel').forEach((card,index)=>drawMusicChannel(card,index,music));}
  function updateMusicChannelSelection(){document.querySelectorAll('.music-channel').forEach((card,index)=>{const selected=index===selectedMusicChannel,canvas=card.querySelector('.music-channel-canvas');card.classList.toggle('preview-selected',selected);canvas.setAttribute('aria-pressed',String(selected));});}
  function activateMusicChannelPreview(channelIndex){
    if(selectedMusicChannel===channelIndex){openMusicSfx(channelIndex);return;}
    selectedMusicChannel=channelIndex;updateMusicChannelSelection();
    $('editor-announcer').textContent='Channel '+(channelIndex+1)+' preview selected. Activate again to edit its SFX.';
  }
  function updateMusicStatus(){if(!$('music-status')||previewState?.kind?.startsWith('music'))return;const music=musicAt(currentMusicPattern),count=music.channels.filter(channel=>channel.enabled).length;$('music-status').textContent=count?count+' active channel'+(count===1?'':'s'):'Empty pattern · enable a channel and choose an SFX.';}
  function loadMusic(scroll=false){
    currentMusicPattern=clamp(currentMusicPattern,0,musicFrameCount()-1);const music=musicAt(currentMusicPattern);
    musicPatternPicker?.setSelection(currentMusicPattern);musicSfxPickers.forEach((picker,index)=>picker.setSelection(music.channels[index].sfx));renderMusicPatternStrip();renderMusicPatternFlowMenu();drawMusicChannels();updateMusicChannelSelection();updateMusicHistoryButtons();updateMusicStatus();
    if(scroll)requestAnimationFrame(()=>document.querySelector('.music-pattern-slot.active')?.scrollIntoView({behavior:'smooth',block:'nearest',inline:'center'}));
  }
  function setMusicPattern(pattern,showFlow=false){const next=clamp(pattern,0,musicFrameCount()-1);stopPreview();musicFlowPattern=showFlow?next:null;if(next!==currentMusicPattern){currentMusicPattern=next;musicUndo=[];musicRedo=[];selectedMusicChannel=null;}loadMusic(true);}
  function openMusicSfx(channelIndex){const channel=musicAt(currentMusicPattern).channels[channelIndex];selectedMusicChannel=null;updateMusicChannelSelection();stopPreview();sfxSlotPicker?.setSelection(channel.sfx);sfxUndo=[];sfxRedo=[];loadSfx();setMode('sfx');}
  function buildMusic(){
    musicPatternPicker=new SfxSlotPicker($('music-pattern-picker'),{prefix:'music-pattern',label:'Pattern',count:64,selected:currentMusicPattern,getRenderData:()=>projectSections,getItem:(id,resources)=>readPicoMusic(resources,id),renderThumbnail:(canvas,music)=>{if(music)drawMusicPatternThumbnail(canvas,music);},hasContent:music=>!!music?.channels?.some(channel=>channel.enabled),itemLabel:(id,music,hasContent)=>music?musicPatternLabel(id,music,hasContent):'Pattern '+String(id).padStart(2,'0')+', empty',onSelect:setMusicPattern});
    for(let pattern=0;pattern<64;pattern++){const button=document.createElement('button');button.type='button';button.className='music-pattern-slot';button.dataset.pattern=pattern;button.setAttribute('role','option');const number=document.createElement('strong'),dots=document.createElement('span'),flags=document.createElement('span');number.textContent=String(pattern).padStart(2,'0');dots.className='music-pattern-dots';for(let index=0;index<4;index++)dots.append(document.createElement('i'));flags.className='music-pattern-flags';button.append(number,dots,flags);button.onclick=()=>setMusicPattern(pattern,true);$('music-pattern-strip').append(button);}
    for(let index=0;index<4;index++){
      const card=document.createElement('article');card.className='music-channel';card.dataset.channel=index;
      const head=document.createElement('div');head.className='music-channel-head';
      const title=document.createElement('strong');title.textContent='CH '+(index+1);
      const pickerRoot=document.createElement('div');pickerRoot.className='music-channel-picker';
      musicSfxPickers[index]=new SfxSlotPicker(pickerRoot,{prefix:'music-channel-'+(index+1)+'-sfx',label:'SFX',count:64,getRenderData:()=>projectSections,getItem:(id,resources)=>readAudioSfx(resources,id),renderThumbnail:(canvas,sfx)=>drawSfxThumbnail(canvas,sfx),hasContent:sfx=>!!sfx?.notes?.some(note=>note.volume),itemLabel:(id,sfx,hasContent)=>'SFX '+String(id).padStart(2,'0')+(hasContent?', '+sfx.notes.filter(note=>note.volume).length+' notes':', empty'),onSelect:value=>commitMusicMutation(music=>music.channels[index].sfx=value)});
      const toggle=document.createElement('button');toggle.type='button';toggle.className='music-channel-toggle';toggle.setAttribute('aria-label','Enable channel '+(index+1));toggle.onclick=()=>commitMusicMutation(music=>music.channels[index].enabled=!music.channels[index].enabled);
      head.append(title,pickerRoot,toggle);
      const summary=document.createElement('div');summary.className='music-channel-summary';
      const canvas=document.createElement('canvas');canvas.className='music-channel-canvas';canvas.width=240;canvas.height=256;canvas.tabIndex=0;canvas.setAttribute('role','button');canvas.onclick=()=>activateMusicChannelPreview(index);canvas.onkeydown=event=>{if(event.key==='Enter'||event.key===' '){event.preventDefault();activateMusicChannelPreview(index);}};
      card.append(head,summary,canvas);$('music-channels').append(card);
    }
  }
  function scheduleMusicChannel(sfx,start,duration){const ticks=sfx.tickCount||sfx.notes.length,step=sfxStepSeconds(sfx),loopStart=clamp(sfx.loopStart||0,0,ticks-1),loopEnd=clamp(sfx.loopEnd||0,0,ticks-1),looping=loopStart<loopEnd,count=loopStart>0&&loopEnd===0?loopStart:ticks;let index=0,elapsed=0,guard=0;while(elapsed<duration-.0001&&guard++<2048){if(!looping&&index>=count)break;const nextIndex=looping&&index>=loopEnd?loopStart:index+1,next=sfx.notes[nextIndex]||sfx.notes[index];scheduleVoice(sfx.notes[index],next,start+elapsed,Math.min(step*.96,duration-elapsed),sfx.notes,index,sfx.speed,sfx);elapsed+=step;index=nextIndex;}}
  function scheduleMusicPattern(pattern,start){const music=musicAt(pattern),duration=MusicEditor.patternDuration(music,id=>readAudioSfx(projectSections,id)),enabled=music.channels.filter(channel=>channel.enabled);enabled.forEach(channel=>scheduleMusicChannel(readAudioSfx(projectSections,channel.sfx),start,duration));const base=enabled.length?sfxStepSeconds(readAudioSfx(projectSections,enabled[0].sfx)):.1;return{pattern,start,end:start+duration,baseStep:base,music};}
  function fillMusicFlowPreview(){if(previewState?.kind!=='music-flow'||!audioContext)return;previewState.segments=previewState.segments.filter(segment=>segment.end>audioContext.currentTime-1);const horizon=audioContext.currentTime+3;let guard=0;while(previewState.nextPattern!==null&&previewState.scheduledUntil<horizon&&guard++<64){const pattern=previewState.nextPattern,music=musicAt(pattern),segment=scheduleMusicPattern(pattern,previewState.scheduledUntil);previewState.segments.push(segment);previewState.scheduledUntil=segment.end;if(MusicEditor.isPatternEmpty(music)){previewState.nextPattern=null;previewState.end=segment.end;break;}previewState.nextPattern=MusicEditor.nextPattern(pattern,musicAt);if(previewState.nextPattern===null)previewState.end=segment.end;}}
  async function previewMusic(flow=false){
    writeMusic();stopPreview();await ensureAudio();const start=audioContext.currentTime+.04;if(flow){previewState={kind:'music-flow',segments:[],scheduledUntil:start,nextPattern:currentMusicPattern,end:Infinity};fillMusicFlowPreview();previewScheduleTimer=setInterval(fillMusicFlowPreview,500);}else{const segment=scheduleMusicPattern(currentMusicPattern,start);previewState={kind:'music-pattern',segments:[segment],end:segment.end};}updatePreviewButtons();animatePreview();
  }

  const ticCommands=['none','volume','chord','jump','slide','pitch','vibrato','delay'];
  function ticPattern(id=currentTicPattern,state=null){return AudioIR.ticPattern(sectionsFor(state),clamp(id,0,59));}
  function ticSequence(id=currentTicTrack,state=null){return AudioIR.ticSequence(sectionsFor(state),clamp(id,0,7));}
  function option(value,label){const node=document.createElement('option');node.value=String(value);node.textContent=label;return node;}
  function ticNoteLabel(value){if(value===null||value===undefined)return'---';if(value==='off')return'OFF';return SfxEditor.pitchName(value);}
  function commitTicPatternMutation(mutator){
    stopPreview();const before=getResourceState(),pattern=ticPattern();mutator(pattern);setResourceState(AudioIR.writeTicPattern(projectSections,currentTicPattern,pattern));recordMusicSnapshot(before);loadTicMusic();
  }
  function commitTicSequenceMutation(mutator){
    stopPreview();const before=getResourceState(),sequence=ticSequence();mutator(sequence);setResourceState(AudioIR.writeTicSequence(projectSections,currentTicTrack,sequence));recordMusicSnapshot(before);loadTicMusic();
  }
  function buildTicMusic(){
    if(ticMusicBuilt)return;ticMusicBuilt=true;
    $('tic-music-track').replaceChildren(...Array.from({length:8},(_,id)=>option(id,`Track ${id}`)));
    $('tic-music-pattern').replaceChildren(...Array.from({length:60},(_,id)=>option(id,`Pattern ${String(id).padStart(2,'0')}`)));
    for(let frame=0;frame<16;frame++){const button=document.createElement('button');button.type='button';button.className='tic-music-frame';button.dataset.frame=String(frame);button.setAttribute('role','option');button.textContent=String(frame).padStart(2,'0');button.onclick=()=>{stopPreview();currentTicFrame=frame;loadTicMusic(true);};$('tic-music-frames').append(button);}
    for(let channel=0;channel<4;channel++){
      const label=document.createElement('label'),caption=document.createElement('span'),select=document.createElement('select');caption.textContent=`Channel ${channel+1}`;select.dataset.channel=String(channel);select.append(option('','Empty'),...Array.from({length:60},(_,id)=>option(id,`Pattern ${String(id).padStart(2,'0')}`)));
      select.onchange=()=>commitTicSequenceMutation(sequence=>{sequence.frames[currentTicFrame].channels[channel]=select.value===''?null:{kind:'pattern',id:+select.value,enabled:true};if(select.value!=='')currentTicPattern=+select.value;});label.append(caption,select);$('tic-music-frame-channels').append(label);
    }
    $('tic-music-track').onchange=()=>{stopPreview();currentTicTrack=clamp(+$('tic-music-track').value,0,7);currentTicFrame=0;musicUndo=[];musicRedo=[];loadTicMusic();};
    $('tic-music-pattern').onchange=()=>{stopPreview();currentTicPattern=clamp(+$('tic-music-pattern').value,0,59);loadTicMusic(true);};
    ['tempo','speed','rows'].forEach(field=>{$(`tic-music-${field}`).onchange=()=>commitTicSequenceMutation(sequence=>{const ranges={tempo:[1,255],speed:[1,31],rows:[1,64]},[min,max]=ranges[field];sequence[field]=clamp(+$(`tic-music-${field}`).value,min,max);});});
    $('tic-music-undo').onclick=undoMusic;$('tic-music-redo').onclick=redoMusic;
  }
  function renderTicFrames(sequence){
    document.querySelectorAll('.tic-music-frame').forEach((button,index)=>{const frame=sequence.frames[index],active=index===currentTicFrame,hasContent=frame.channels.some(source=>source?.enabled!==false);button.classList.toggle('active',active);button.classList.toggle('has-content',hasContent);button.setAttribute('aria-selected',String(active));button.setAttribute('aria-label',`Frame ${index}, ${hasContent?'contains patterns':'empty'}`);});
    const frame=sequence.frames[currentTicFrame];document.querySelectorAll('#tic-music-frame-channels select').forEach((select,index)=>{const source=frame.channels[index];select.value=source?.kind==='pattern'&&source.enabled!==false?String(source.id):'';});
  }
  function renderTicRows(pattern){
    const root=$('tic-music-tracker-rows');root.replaceChildren();
    pattern.rows.forEach((row,index)=>{
      const line=document.createElement('div'),number=document.createElement('span'),note=document.createElement('select'),sfx=document.createElement('input'),command=document.createElement('select'),p1=document.createElement('input'),p2=document.createElement('input');
      line.className='tic-tracker-row';line.dataset.row=String(index);number.textContent=String(index).padStart(2,'0');
      note.setAttribute('aria-label',`Row ${index} note`);note.append(option('','---'),option('off','OFF'),...Array.from({length:96},(_,value)=>option(value,SfxEditor.pitchName(value))));note.value=row.note===null?'':String(row.note);
      sfx.type='number';sfx.inputMode='numeric';sfx.min='0';sfx.max='63';sfx.value=String(row.sfx);sfx.setAttribute('aria-label',`Row ${index} SFX`);
      command.append(...ticCommands.map(value=>option(value,value)));command.value=row.command;command.setAttribute('aria-label',`Row ${index} command`);
      [p1,p2].forEach((input,param)=>{input.type='number';input.inputMode='numeric';input.min='0';input.max='15';input.value=String(param?row.param2:row.param1);input.setAttribute('aria-label',`Row ${index} parameter ${param+1}`);});
      note.onchange=()=>commitTicPatternMutation(next=>next.rows[index].note=note.value===''?null:note.value==='off'?'off':clamp(+note.value,0,95));
      sfx.onchange=()=>commitTicPatternMutation(next=>next.rows[index].sfx=clamp(+sfx.value,0,63));
      command.onchange=()=>commitTicPatternMutation(next=>next.rows[index].command=ticCommands.includes(command.value)?command.value:'none');
      p1.onchange=()=>commitTicPatternMutation(next=>next.rows[index].param1=clamp(+p1.value,0,15));p2.onchange=()=>commitTicPatternMutation(next=>next.rows[index].param2=clamp(+p2.value,0,15));
      line.append(number,note,sfx,command,p1,p2);root.append(line);
    });
  }
  function loadTicMusic(scroll=false){
    if(!isTicAudio())return;buildTicMusic();currentTicTrack=clamp(currentTicTrack,0,7);currentTicFrame=clamp(currentTicFrame,0,15);currentTicPattern=clamp(currentTicPattern,0,59);
    const sequence=ticSequence(),pattern=ticPattern();if(!sequence||!pattern)return;
    $('tic-music-track').value=String(currentTicTrack);$('tic-music-pattern').value=String(currentTicPattern);$('tic-music-tempo').value=String(sequence.tempo);$('tic-music-speed').value=String(sequence.speed);$('tic-music-rows').value=String(sequence.rows);
    renderTicFrames(sequence);renderTicRows(pattern);updateMusicHistoryButtons();updateTicMusicPlayingState();
    if(scroll)requestAnimationFrame(()=>document.querySelector(`.tic-tracker-row[data-row="0"]`)?.scrollIntoView({block:'nearest'}));
  }
  function ticRowDuration(sequence){return TicScheduler?TicScheduler.rowDuration(sequence):60/Math.max(1,sequence.tempo)*Math.max(1,sequence.speed)/6;}
  function ticPatternIsEmpty(pattern,rows=64){return pattern.rows.slice(0,rows).every(row=>row.note===null&&row.command==='none');}
  function ticSoundForRow(row){
    const original=readAudioSfx(projectSections,row.sfx),sound=AudioIR.clone(original),parameter=(row.param1<<4)|row.param2;
    if(typeof row.note==='number'){const delta=row.note-sound.baseNote;sound.baseNote=row.note;sound.notes.forEach(note=>note.pitch=clamp(note.pitch+delta,0,95));}
    if(row.command==='volume')sound.notes.forEach(note=>note.volume=Math.min(note.volume,row.param2));
    if(row.command==='chord')sound.notes.forEach(note=>{note.chord=clamp(note.chord+row.param2,0,15);note.pitch=clamp(sound.baseNote+(sound.reverseChord?-1:1)*note.chord,0,95);});
    if(row.command==='pitch'){const delta=parameter>=128?parameter-256:parameter;sound.notes.forEach(note=>note.pitch=clamp(note.pitch+delta/16,0,95));}
    if(row.command==='slide'){const delta=row.param2>=8?row.param2-16:row.param2;sound.notes.forEach((note,index)=>note.pitch=clamp(note.pitch+Math.round(delta*index/Math.max(1,sound.notes.length-1)),0,95));}
    if(row.command==='vibrato'){const depth=Math.max(1,row.param2),period=Math.max(1,row.param1);sound.notes.forEach((note,index)=>note.finePitch=clamp(note.finePitch+Math.round(Math.sin(index/period*Math.PI*2)*depth),-8,7));}
    return sound;
  }
  function scheduleTicPattern(patternId,start,sequence){
    const pattern=ticPattern(patternId),rowDuration=ticRowDuration(sequence),plan=TicScheduler?TicScheduler.patternEvents(pattern,sequence):{events:pattern.rows.slice(0,sequence.rows).map((row,index)=>({...row,row:index,time:index*rowDuration})),duration:rowDuration*sequence.rows};
    plan.events.forEach(event=>{if(typeof event.note==='number'){const sound=ticSoundForRow(event);scheduleSfx(sound,start+event.time);}});
    return{pattern:patternId,start,end:start+plan.duration,rowDuration,truncated:plan.truncated};
  }
  function scheduleTicFrame(sequence,frameIndex,start){
    const frame=sequence.frames[frameIndex],segments=frame.channels.filter(source=>source?.kind==='pattern'&&source.enabled!==false).map(source=>scheduleTicPattern(source.id,start,sequence)),duration=segments.length?Math.max(...segments.map(segment=>segment.end-start)):ticRowDuration(sequence)*sequence.rows;
    return{frame:frameIndex,start,end:start+duration,rowDuration:ticRowDuration(sequence),patterns:segments};
  }
  async function previewTicMusic(track){
    stopPreview();await ensureAudio();const sequence=ticSequence(),start=audioContext.currentTime+.04,segments=[];
    if(track){let cursor=start;for(let frame=currentTicFrame;frame<16;frame++){const source=sequence.frames[frame].channels,empty=source.every(item=>!item||item.enabled===false);if(empty&&segments.length)break;const segment=scheduleTicFrame(sequence,frame,cursor);segments.push(segment);cursor=segment.end;}previewState={kind:'music-tic-track',segments,end:(segments.length?segments[segments.length-1].end:start)};}
    else{const segment=scheduleTicPattern(currentTicPattern,start,sequence);previewState={kind:'music-tic-pattern',segments:[{frame:currentTicFrame,start:segment.start,end:segment.end,rowDuration:segment.rowDuration,patterns:[segment]}],end:segment.end};}
    updatePreviewButtons();animatePreview();
  }
  function updateTicMusicPlayingState(){
    document.querySelectorAll('.tic-music-frame').forEach(button=>button.classList.remove('playing'));document.querySelectorAll('.tic-tracker-row').forEach(row=>row.classList.remove('playing'));
    if(!previewState?.kind?.startsWith('music-tic')||!audioContext)return;const now=audioContext.currentTime,segment=previewState.segments?.find(item=>now>=item.start&&now<item.end);if(!segment)return;
    document.querySelector(`.tic-music-frame[data-frame="${segment.frame}"]`)?.classList.add('playing');const row=clamp(Math.floor((now-segment.start)/segment.rowDuration),0,63);document.querySelector(`.tic-tracker-row[data-row="${row}"]`)?.classList.add('playing');
  }

  codeEditor=window.createPixtridgeEditor($('code'),'',{
    onChange:updateLines,
    onState:state=>emit('selectionChanged',state),
    onFocus:state=>emit('focusChanged',state),
    onDiagnostics:items=>emit('diagnosticsChanged',{items}),
    onTokenStats:stats=>emit('tokenStatsChanged',stats),
    onCompletion:state=>emit('completionVisibilityChanged',state),
  });
  function buildColorPalette(id,colors,surface){$(id).replaceChildren();colors.forEach((color,index)=>{const button=document.createElement('button');button.type='button';button.style.background=color;button.title=(project?.target==='tic80'?'TIC-80':surface==='sprite'?'PICO-8':'Label')+' color '+index;button.setAttribute('aria-label',(project?.target==='tic80'?'TIC-80':surface==='sprite'?'PICO-8':'Label')+' color '+index);button.onclick=()=>setSurfaceColor(surface,index);$(id).append(button);});setSurfaceColor(surface,surface==='sprite'?selectedColor:selectedLabelColor);}
  spritePicker=new SpriteBankPicker($('sprite-picker'),{prefix:'sprite-picker',label:'Sprite',selected:selectedSprite,renderThumbnail:(canvas,id,lines)=>drawSpriteThumbnail(canvas,id,lines),onSelect:setSpriteSelection,onSurfaceSelect:setSpriteSurface});
  mapSpritePicker=new SpriteBankPicker($('map-sprite-picker'),{prefix:'map-sprite',label:'Map sprite',selected:+$('tile-id').value||0,renderThumbnail:(canvas,id)=>{const ctx=canvas.getContext('2d');if(!hasVisual(projectSections)){ctx.clearRect(0,0,canvas.width,canvas.height);return;}const pixels=VisualIR.readSprite(projectSections,id,currentVisualBank,project?.target==='tic80'?'tiles':'shared'),scale=canvas.width/8;ctx.imageSmoothingEnabled=false;for(let y=0;y<8;y++)for(let x=0;x<8;x++){ctx.fillStyle=palette[pixels[y*8+x]]||palette[0];ctx.fillRect(x*scale,y*scale,scale,scale);}},itemLabel:id=>'Use sprite '+String(id).padStart(3,'0')+' as map tile',onSelect:setMapTileSelection});
  spriteTools=new ToolStrip($('sprite-tools'),{label:'Tools',selected:spriteTool,items:sharedToolItems,onItem:item=>item.kind==='action'?transformSurface('r'):selectSpriteTool(item.value)});
  mapTools=new ToolStrip($('map-tools'),{label:'Tools',selected:mapTool,items:sharedToolItems,onItem:item=>item.kind==='action'?rotateMapSelection():setMapTool(item.value)});
  mapActions=new ToolStrip($('map-actions'),{label:'Actions',items:[{value:'undo',label:'Undo',icon:'undo-2',kind:'action'},{value:'clear',label:'Clear',icon:'trash-2',kind:'action'}],onItem:item=>item.value==='undo'?undoMap():clearMap()});
  buildColorPalette('palette',palette,'sprite');buildColorPalette('label-palette',labelPalette,'label');buildFlags();setSpriteSelection(selectedSprite);setMapTileSelection(+$('tile-id').value||0);setLabelZoom('fit');updateStampToolVisibility();updateMapStampVisibility();
  $('visual-bank').onchange=event=>changeVisualBank(event.target.value);
  $('map-bank').onchange=event=>changeVisualBank(event.target.value);
  $('visual-sheet').onchange=event=>{currentVisualSheet=event.target.value;surfaceSelections.sprite=null;drawSprite();};
  $('visual-palette').onchange=event=>{currentVisualPalette=event.target.value;refreshVisualPalette();drawSprite();drawMap();};
  $('visual-color').onchange=event=>{if(!hasVisual(projectSections))return;const before=getResourceState();setResourceState(PaletteCore.writeColor(projectSections,selectedColor,event.target.value.toLowerCase(),currentVisualBank,currentVisualPalette));recordVisualEdit(before);refreshVisualPalette();drawSprite();drawMap();};
  document.querySelectorAll('[data-label-zoom]').forEach(button=>button.onclick=()=>setLabelZoom(button.dataset.labelZoom));
  spriteCanvasController=new PixtridgeGridCanvas.Controller($('sprite-canvas'),{viewport:{width:8,height:8,visibleWidth:8,visibleHeight:8,minZoom:.5,maxZoom:8},getView:()=>spriteView,setView:view=>{spriteView=view;drawSurfacePixels('sprite',readSurfacePixels('sprite'));updateCanvasStatus();},onBoundaryOpacity:opacity=>{spriteBoundaryOpacity=opacity;drawSurfacePixels('sprite',readSurfacePixels('sprite'));},onStart:event=>beginSurfaceGesture('sprite',event),onMove:moveSurfaceGesture,onEnd:endSurfaceGesture,onCancel:cancelSurfaceGesture});
  const labelCanvas=$('label-canvas');labelCanvas.addEventListener('pointerdown',event=>beginSurfaceGesture('label',event));labelCanvas.addEventListener('pointermove',moveSurfaceGesture);labelCanvas.addEventListener('pointerup',endSurfaceGesture);labelCanvas.addEventListener('pointercancel',cancelSurfaceGesture);
  $('sprite-undo').onclick=undoSurface;$('sprite-redo').onclick=redoSurface;$('sprite-clear').onclick=clearSurface;
  $('sprite-flip-h').onclick=()=>transformSurface('h');$('sprite-flip-v').onclick=()=>transformSurface('v');
  $('sprite-grid').onclick=()=>{spriteGrid=!spriteGrid;$('sprite-grid').classList.toggle('active',spriteGrid);$('sprite-grid').setAttribute('aria-pressed',String(spriteGrid));drawSpriteSurface();};
  document.addEventListener('pointerdown',event=>{if(spritePicker?.open&&!spritePicker.contains(event.target))setSpriteBankOpen(false);if(mapSpritePicker?.open&&!mapSpritePicker.contains(event.target))setMapTileBankOpen(false);});
  document.addEventListener('keydown',event=>{if(event.key!=='Escape')return;if(spritePicker?.open){setSpriteBankOpen(false);spritePicker.focusToggle();}if(mapSpritePicker?.open){setMapTileBankOpen(false);mapSpritePicker.focusToggle();}});
  mapCanvasController=new PixtridgeGridCanvas.Controller($('map-canvas'),{viewport:{width:128,height:64,visibleWidth:16,visibleHeight:16,minZoom:.125,maxZoom:8},getView:()=>mapView,setView:view=>{mapView=view;drawMap();},onBoundaryOpacity:opacity=>{mapBoundaryOpacity=opacity;drawMap();},onStart:beginMapEdit,onMove:moveMapEdit,onEnd:endMapEdit,onCancel:cancelMapEdit});updateMapToolControl();
  sfxSlotPicker=new SfxSlotPicker($('sfx-slot-picker'),{prefix:'sfx-id',label:'SFX',count:64,getRenderData:()=>projectSections,getItem:(id,resources)=>readAudioSfx(resources,id),renderThumbnail:(canvas,sfx)=>drawSfxThumbnail(canvas,sfx),hasContent:sfx=>!!sfx?.notes?.some(note=>note.volume),onSelect:setSfxId,onOpenChange:open=>{if(open&&sfxMetaMenuOpen)setSfxMetaMenu('');}});
  buildSfx();
  $('tracker-choice-close').onclick=()=>closeTrackerChoice();$('tracker-choice-layer').onclick=event=>{if(event.target===$('tracker-choice-layer'))closeTrackerChoice();};
  document.querySelectorAll('[data-sfx-menu]').forEach(trigger=>trigger.onclick=()=>setSfxMetaMenu(trigger.dataset.sfxMenu));
  $('sfx-speed-decrease').onclick=()=>setSfxSpeed(sfxSpeedInputValue()-1);$('sfx-speed-increase').onclick=()=>setSfxSpeed(sfxSpeedInputValue()+1);
  $('sfx-speed').onkeydown=event=>{if(event.key==='Enter')event.target.blur();};
  $('sfx-speed').oninput=()=>{const value=Number($('sfx-speed').value),bounds=sfxSpeedBounds();if(!Number.isFinite(value)||value<bounds.min||value>bounds.max)return;stopPreview();if(currentSfx)currentSfx.speed=value;$('sfx-speed-decrease').disabled=value<=bounds.min;$('sfx-speed-increase').disabled=value>=bounds.max;};
  $('sfx-speed').onchange=()=>{$('sfx-speed').value=sfxSpeedInputValue();updateSfxMetaControls(false);commitSfxUiChange();};
  $('sfx-loop-start').oninput=()=>{sfxConstraintNoticeShown=false;updateSfxLoopRange('start');};$('sfx-loop-end').oninput=()=>{sfxConstraintNoticeShown=false;updateSfxLoopRange('end');};$('sfx-loop-start').onchange=commitSfxUiChange;$('sfx-loop-end').onchange=commitSfxUiChange;
  document.querySelectorAll('[data-sfx-loop-mode]').forEach(button=>button.onclick=()=>setSfxLoopMode(button.dataset.sfxLoopMode));
  $('tic-sfx-loop-lane').onchange=updateTicLoopInputs;
  ['tic-sfx-base-note','tic-sfx-pitch-scale','tic-sfx-stereo-left','tic-sfx-stereo-right','tic-sfx-reverse','tic-sfx-loop-start','tic-sfx-loop-length'].forEach(id=>{$(id).onchange=()=>{if(!isTicAudio())return;const before=getResourceState();readTicSfxControls();writeSfx();recordSfxSnapshot(before);};});
  document.addEventListener('pointerdown',event=>{if(sfxMetaMenuOpen&&!document.querySelector('.sfx-meta-grid').contains(event.target))closeSfxMetaMenu();});
  document.addEventListener('keydown',event=>{if(event.key!=='Escape')return;if(sfxMetaMenuOpen)closeSfxMetaMenu(true);if(trackerChoiceContext)closeTrackerChoice();});
  $('sfx-view-pitch').onclick=()=>{const before=getResourceState();setSfxView('pitch');recordSfxSnapshot(before);};$('sfx-view-tracker').onclick=()=>{const before=getResourceState();setSfxView('tracker');recordSfxSnapshot(before);};
  $('sfx-undo').onclick=undoSfx;$('sfx-redo').onclick=redoSfx;
  $('sfx-erase').onclick=()=>setSfxEraseActive(!sfxEraseActive);
  $('sfx-apply-all').onclick=()=>{commitSfxMutation(()=>currentSfx.notes.forEach(note=>{if(note.volume){note.waveform=selectedSfxInstrument;note.effect=selectedSfxEffect;}}));setSfxApplyAllPending(false);$('editor-announcer').textContent='Waveform and effect applied to all audible steps';};
  [['sfx-pitch-canvas','pitch'],['sfx-volume-canvas','volume']].forEach(([id,channel])=>{const canvas=$(id),finish=()=>{if(sfxGestureBefore!==null)recordSfxSnapshot(sfxGestureBefore);sfxGestureBefore=null;lastSfxPoint=null;lastSfxVolumePoint=null;};canvas.addEventListener('pointerdown',event=>{stopPreview();sfxGestureBefore=getResourceState();sfxConstraintNoticeShown=false;lastSfxPoint=null;lastSfxVolumePoint=null;canvas.setPointerCapture(event.pointerId);paintSfx(event,channel);});canvas.addEventListener('pointermove',event=>{if(sfxGestureBefore!==null)paintSfx(event,channel);});canvas.addEventListener('pointerup',finish);canvas.addEventListener('pointercancel',finish);});
  {
    const canvas=$('tic-waveform-canvas'),finish=()=>{if(ticWaveformGestureBefore!==null)recordSfxSnapshot(ticWaveformGestureBefore);ticWaveformGestureBefore=null;lastTicWaveformPoint=null;};
    canvas.addEventListener('pointerdown',event=>{if(!isTicAudio())return;stopPreview();ticWaveformGestureBefore=getResourceState();lastTicWaveformPoint=null;canvas.setPointerCapture(event.pointerId);paintTicWaveform(event);});
    canvas.addEventListener('pointermove',event=>{if(ticWaveformGestureBefore!==null)paintTicWaveform(event);});canvas.addEventListener('pointerup',finish);canvas.addEventListener('pointercancel',finish);
  }
  $('sfx-play').onclick=()=>previewSfx().catch(error=>notify(error.message));$('sfx-stop').onclick=()=>stopPreview();
  buildMusic();renderIcons();
  $('music-preview-toggle').onclick=()=>{if(previewState?.kind?.startsWith('music'))stopPreview();else previewMusic($('music-preview-scope').value==='flow').catch(error=>notify(error.message));};
  const changeAudioBank=value=>{stopPreview();const banks=audioBankIds();currentAudioBank=banks.includes(+value)?+value:(banks[0]||0);currentTicTrack=0;currentMusicPattern=0;sfxUndo=[];sfxRedo=[];musicUndo=[];musicRedo=[];musicFlowPattern=null;configureAudioEditor();loadSfx();loadMusic();};
  $('sfx-bank').onchange=()=>changeAudioBank($('sfx-bank').value);
  $('music-bank').onchange=()=>changeAudioBank($('music-bank').value);
  $('music-sequence').onchange=()=>{stopPreview();currentTicTrack=clamp(+$('music-sequence').value,0,musicSequenceCount()-1);currentMusicPattern=0;musicUndo=[];musicRedo=[];musicFlowPattern=null;loadMusic();};
  $('music-pattern-flow-close').onclick=()=>{musicFlowPattern=null;renderMusicPatternFlowMenu();};
  $('music-pattern-flow-start').onclick=()=>setMusicFlowRole('start');$('music-pattern-flow-end').onclick=()=>setMusicFlowRole('end');$('music-pattern-flow-stop').onclick=()=>setMusicFlowRole('stop');
  $('music-undo').onclick=undoMusic;$('music-redo').onclick=redoMusic;$('music-copy').onclick=()=>{musicClipboard=MusicEditor.clonePattern(musicAt(currentMusicPattern));updateMusicHistoryButtons();$('editor-announcer').textContent='Pattern copied';};
  $('music-paste').onclick=()=>{if(!musicClipboard)return;const pasted=MusicEditor.clonePattern(musicClipboard);if(isTicAudio()&&pasted.flags){const message='TIC-80 cannot encode PICO-8 per-pattern playback flow.';$('editor-announcer').textContent=message;notify(message);return;}commitMusicMutation(music=>{music.flags=pasted.flags;music.channels=pasted.channels;});};$('music-clear').onclick=()=>commitMusicMutation(music=>{music.flags=0;music.channels.forEach(channel=>channel.enabled=false);});
  function receive(value){
    const command=typeof value==='string'?JSON.parse(value):value;
    if(!command||typeof command.type!=='string')throw new TypeError('Invalid editor command');
    switch(command.type){
      case 'setDocument': setResourceState(command.resources||{},false);break;
      case 'insertText': codeEditor.insert(String(command.text||''),command.cursorOffset);break;
      case 'wrapSelection': codeEditor.wrap(String(command.prefix||''),String(command.suffix||''));break;
      case 'undo': codeEditor.command('undo');break;
      case 'redo': codeEditor.command('redo');break;
      case 'indent': codeEditor.command('indent');break;
      case 'format': codeEditor.command('format');break;
      case 'find': codeEditor.command('find');break;
      case 'goto': codeEditor.command('goto');break;
      case 'focusEditor': codeEditor.focus();break;
      case 'scrollToLine': codeEditor.scrollToLine(command.line,command.column);break;
      case 'setDiagnostics': codeEditor.setDiagnostics(command.items||[]);break;
      case 'setMode': setMode(command.mode);break;
      case 'selectCodeTab': selectCodeTab(command.index);break;
      case 'addCodeTab': addCodeTab(command.name);break;
      case 'deleteCodeTab': deleteCodeTab(command.index,command.name);break;
      case 'openProject': openProject(command.id,!!command.discardCurrent);break;
      case 'playProject': playProject(command.id);break;
      case 'clearProject': clearProject();break;
      case 'renameProject': renameProject(command.name);break;
      case 'run': run();break;
      case 'flushSave': flushSave();break;
      case 'setViewportInset': codeEditor.setBottomInset(command.bottom);break;
      case 'setImeVisibility': codeEditor.setImeVisible(!!command.visible);break;
      case 'restoreEditorState': codeEditor.restoreState(command);break;
      case 'showRuntimeError': showRuntimeError(command.message,command.fileIndex,command.line);break;
      case 'requestEditorState': emit('editorStateChanged',{state:codeEditor.state(),mode:currentMode});break;
      default: throw new TypeError('Unsupported editor command: '+command.type);
    }
    return true;
  }
  function request(value){
    const command=typeof value==='string'?JSON.parse(value):value;
    if(command?.type==='getDocument'){
      flushSave();
      return{resources:cloneSections(projectSections),files:serializedProjectFiles(),project:{id:project?.id||'',name:project?.name||'cart'}};
    }
    if(command?.type==='requestEditorState')return{state:codeEditor.state(),mode:currentMode,project:{id:project?.id||'',name:project?.name||'cart'}};
    throw new TypeError('Unsupported editor request');
  }
  window.pixtridgeIde={receive,request,destroy:()=>codeEditor.destroy()};
  window.app={run,setMode,flushSave,openProject,showRuntimeError};
  window.addEventListener('beforeunload',()=>{sfxSlotPicker?.destroy();codeEditor.destroy();},{once:true});
  bootstrap();
})();
