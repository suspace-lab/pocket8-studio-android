import assert from 'node:assert/strict';
import fs from 'node:fs';
import vm from 'node:vm';

const source=fs.readFileSync(new URL('../app/src/main/assets/editor/grid-canvas.js',import.meta.url),'utf8');
const context={globalThis:{},Map,setTimeout,clearTimeout};
vm.runInNewContext(source,context);
const Grid=context.globalThis.PixtridgeGridCanvas;

const map={width:128,height:64,visibleWidth:16,visibleHeight:16,minZoom:.125,maxZoom:8};
assert.deepEqual({...Grid.normalize({x:-4,y:70,zoom:99},map)},{x:0,y:62,zoom:8});
assert.deepEqual({...Grid.visibleSize({zoom:1},map)},{width:16,height:16,zoom:1});
assert.deepEqual({...Grid.visibleSize({zoom:8},map)},{width:2,height:2,zoom:8});
assert.deepEqual({...Grid.normalize({x:50,y:20,zoom:.01},map)},{x:0,y:-32,zoom:.125});
assert.deepEqual({...Grid.visibleSize({zoom:.125},map)},{width:128,height:128,zoom:.125});
assert.deepEqual({...Grid.screenToGrid({x:10,y:6,zoom:2},.5,.5,map)},{x:14,y:10});
assert.deepEqual({...Grid.fromPinch({x:10,y:6,zoom:2},{x:.5,y:.5},{x:.5,y:.5},2,map)},{x:12,y:8,zoom:4});
assert.deepEqual({...Grid.fromPinch({x:10,y:6,zoom:2},{x:.5,y:.5},{x:.75,y:.25},1,map)},{x:8,y:8,zoom:2});

const sprite={width:8,height:8,visibleWidth:8,visibleHeight:8,minZoom:.5,maxZoom:8};
assert.deepEqual({...Grid.fromPinch({x:0,y:0,zoom:1},{x:.5,y:.5},{x:.5,y:.5},2,sprite)},{x:2,y:2,zoom:2});
assert.deepEqual({...Grid.screenToGrid({x:2,y:2,zoom:2},.5,.5,sprite)},{x:4,y:4});
assert.deepEqual({...Grid.normalize({x:2,y:2,zoom:.25},sprite)},{x:-4,y:-4,zoom:.5});

const boundaryRects=[],context2d={clearRect(){},fillRect(){},save(){},restore(){},beginPath(){},moveTo(){},lineTo(){},stroke(){},setLineDash(){},strokeRect(...args){boundaryRects.push(args);}};
Grid.render({canvas:{width:16,height:16,getContext:()=>context2d},view:{x:0,y:0,zoom:.5},...sprite,grid:false,boundaryOpacity:1,colorAt:()=> '#000'});
assert.deepEqual(boundaryRects.at(-1),[4.5,4.5,7,7]);
boundaryRects.length=0;
Grid.render({canvas:{width:16,height:16,getContext:()=>context2d},view:{x:0,y:0,zoom:1},...sprite,grid:false,colorAt:()=> '#000'});
assert.equal(boundaryRects.length,0);
Grid.render({canvas:{width:16,height:16,getContext:()=>context2d},view:{x:0,y:0,zoom:.5},...sprite,grid:false,colorAt:()=> '#000'});
assert.deepEqual(boundaryRects.at(-1),[4.5,4.5,7,7]);

const handlers={},events=[];
const canvas={addEventListener:(name,handler)=>handlers[name]=handler,setPointerCapture:()=>{},getBoundingClientRect:()=>({left:0,top:0,width:100,height:100})};
new Grid.Controller(canvas,{viewport:sprite,getView:()=>({x:0,y:0,zoom:1}),setView:view=>events.push(['view',view]),onStart:()=>events.push(['start']),onMove:()=>events.push(['move']),onEnd:()=>events.push(['end']),onCancel:()=>events.push(['cancel'])});
const touch=(type,id,x,y)=>handlers[type]({pointerId:id,clientX:x,clientY:y,pointerType:'touch',buttons:1,preventDefault(){}});
touch('pointerdown',1,20,20);touch('pointerup',1,20,20);
assert.deepEqual(events.map(event=>event[0]),['start','end']);
events.length=0;touch('pointerdown',1,20,20);touch('pointerdown',2,80,80);touch('pointermove',2,90,90);touch('pointerup',2,90,90);touch('pointerup',1,20,20);
assert.deepEqual(events.map(event=>event[0]),['view']);

console.log('grid-canvas: shared Sprite/Map zoom, pan, coordinate mapping and clamping passed');
