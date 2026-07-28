#!/usr/bin/env node
const fs=require('fs');
const path=require('path');
const vm=require('vm');
const root=path.resolve(__dirname,'../..');
const runtimePath=path.join(root,'app/src/main/assets/html-export/fake08-runtime.js');
const cartPath=process.argv[2]||path.join(root,'third_party/fake08/test/carts/invert_circfill_static.p8');

let resolveReady;
const ready=new Promise(resolve=>{resolveReady=resolve;});
globalThis.Module={noInitialRun:true,onRuntimeInitialized:resolveReady};
globalThis.document={currentScript:{src:'file://'+runtimePath}};
vm.runInThisContext(fs.readFileSync(runtimePath,'utf8'),{filename:runtimePath});

Promise.race([ready,new Promise((_,reject)=>setTimeout(()=>reject(new Error('WASM initialization timed out')),10000))]).then(()=>{
  globalThis.Module.FS.mkdir('/save');
  globalThis.Module.FS.mkdir('/save/default');
  const savePath=new TextEncoder().encode('/save/default');
  const savePointer=globalThis.Module._malloc(savePath.length);
  globalThis.Module.HEAPU8.set(savePath,savePointer);
  globalThis.Module._web_set_save_directory(savePointer,savePath.length);
  globalThis.Module._free(savePointer);
  const bytes=fs.readFileSync(cartPath);
  const pointer=globalThis.Module._malloc(bytes.length);
  globalThis.Module.HEAPU8.set(bytes,pointer);
  if(!globalThis.Module._web_init())throw new Error('FAKE-08 initialization failed');
  if(!globalThis.Module._web_load(pointer,bytes.length))throw new Error('FAKE-08 rejected the fixture cart');
  for(let i=0;i<4;i++)globalThis.Module._web_frame();
  const videoOffset=globalThis.Module._web_video_ptr()>>>1;
  const frame=globalThis.Module.HEAPU16.subarray(videoOffset,videoOffset+128*128);
  const colored=frame.reduce((count,pixel)=>count+(pixel!==0),0);
  if(colored===0)throw new Error('FAKE-08 produced an empty frame');
  const errorPointer=globalThis.Module._web_error_ptr();
  let end=errorPointer;while(globalThis.Module.HEAPU8[end])end++;
  const runtimeError=new TextDecoder().decode(globalThis.Module.HEAPU8.subarray(errorPointer,end));
  if(runtimeError)throw new Error(runtimeError);
  if(path.basename(cartPath)==='web-save.p8'){
    const saveFile='/save/default/cdata/pixtridge_html_test.p8d.txt';
    globalThis.Module._web_flush_cartdata();
    const first=globalThis.Module.FS.readFile(saveFile,{encoding:'utf8'});
    if(!first.trim())throw new Error('Cartdata flush produced an empty save');
    globalThis.Module._web_reset();for(let i=0;i<4;i++)globalThis.Module._web_frame();globalThis.Module._web_flush_cartdata();
    const second=globalThis.Module.FS.readFile(saveFile,{encoding:'utf8'});
    if(first===second)throw new Error('Cartdata was not restored and advanced after reload');
    console.log('WASM initialized; cartdata flushed, restored, and advanced after reload');
  }else console.log(`WASM initialized; cart loaded; ${colored} colored pixels rendered`);
}).catch(error=>{console.error(error);process.exitCode=1;});
