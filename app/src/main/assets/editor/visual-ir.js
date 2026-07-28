(function(root,factory){const api=factory();if(typeof module==='object'&&module.exports)module.exports=api;else root.PixtridgeVisualIR=api;})(typeof globalThis!=='undefined'?globalThis:this,function(){
'use strict';
const clone=value=>JSON.parse(JSON.stringify(value));
const visual=resources=>resources?.visual||null;
const profile=resources=>visual(resources)?.sprites?.profile?.id||'pico8-compatible';
const collection=(items,key,value)=>Array.isArray(items)?items.find(item=>item?.[key]===value)||null:null;
const bank=(document,id)=>collection(document?.banks,'id',id);
const sheet=(resources,bankId,sheetId)=>collection(bank(visual(resources)?.sprites,bankId)?.sheets,'id',sheetId);
const mapItem=(resources,bankId=0,mapId=0)=>collection(bank(visual(resources)?.tilemaps,bankId)?.maps,'id',mapId);
const paletteItem=(resources,bankId,id)=>visual(resources)?.palettes?.palettes?.find(item=>item?.bank===bankId&&item?.id===id)||null;
const bytesToBase64=bytes=>{
  if(typeof Buffer!=='undefined')return Buffer.from(bytes).toString('base64');
  let binary='';for(let index=0;index<bytes.length;index++)binary+=String.fromCharCode(bytes[index]);return btoa(binary);
};
const base64ToBytes=value=>{
  if(typeof Buffer!=='undefined')return new Uint8Array(Buffer.from(String(value||''),'base64'));
  const binary=atob(String(value||'')),result=new Uint8Array(binary.length);for(let index=0;index<binary.length;index++)result[index]=binary.charCodeAt(index);return result;
};
function decodeRaster(raster){
  if(!raster||raster.encoding!=='base64-u8-rows')throw new TypeError('Visual raster is missing');
  const width=raster.width|0,height=raster.height|0,result=new Uint8Array(width*height);
  if(!Array.isArray(raster.rows)||raster.rows.length!==height)throw new RangeError('Visual raster row count is invalid');
  for(let y=0;y<height;y++){const row=base64ToBytes(raster.rows[y]);if(row.length!==width)throw new RangeError(`Visual raster row ${y} has ${row.length} values, expected ${width}`);result.set(row,y*width);}
  return result;
}
function encodeRaster(width,height,values){
  const bytes=values instanceof Uint8Array?values:new Uint8Array(values||[]);if(bytes.length!==width*height)throw new RangeError('Visual raster dimensions do not match');
  return{encoding:'base64-u8-rows',width,height,rows:Array.from({length:height},(_,y)=>bytesToBase64(bytes.subarray(y*width,(y+1)*width)))};
}
function selectedSheetId(resources,requested){
  const sheets=bank(visual(resources)?.sprites,0)?.sheets||[];return sheets.some(item=>item.id===requested)?requested:(sheets[0]?.id||'shared');
}
function readMap(resources,bankId=0,mapId=0){
  const item=mapItem(resources,bankId,mapId);if(!item)throw new RangeError(`Missing map ${bankId}/${mapId}`);
  const layer=item.layers?.[0];return{width:item.width,height:item.height,cells:decodeRaster(layer.cells),item:clone(item)};
}
function writeMap(resources,bankId,mapId,cells){
  const next=clone(resources),item=mapItem(next,bankId,mapId);if(!item)throw new RangeError(`Missing map ${bankId}/${mapId}`);
  item.layers[0].cells=encodeRaster(item.width,item.height,cells);return next;
}
function readSprite(resources,id,bankId=0,sheetId='shared'){
  id=Math.max(0,Math.min(255,id|0));const profileId=profile(resources);
  if(profileId==='pico8-compatible'&&id>=128){
    const {cells}=readMap(resources,0,0),pixels=new Uint8Array(64),originX=(id%16)*8,originY=Math.floor(id/16)*8;
    for(let y=0;y<8;y++)for(let x=0;x<8;x++){
      const sx=originX+x,sy=originY+y,mapY=32+Math.floor((sy-64)/2),mapX=(sy&1)*64+Math.floor(sx/2),packed=cells[mapY*128+mapX];
      pixels[y*8+x]=(sx&1)?packed>>>4:packed&15;
    }
    return pixels;
  }
  const target=sheet(resources,bankId,sheetId)||sheet(resources,bankId,selectedSheetId(resources,sheetId));if(!target)throw new RangeError(`Missing sheet ${bankId}/${sheetId}`);
  const raster=decodeRaster(target.raster),pixels=new Uint8Array(64),ox=(id%target.columns)*target.tileWidth,oy=Math.floor(id/target.columns)*target.tileHeight;
  for(let y=0;y<target.tileHeight;y++)for(let x=0;x<target.tileWidth;x++)pixels[y*target.tileWidth+x]=raster[(oy+y)*target.raster.width+ox+x];
  return pixels;
}
function writeSprite(resources,id,pixels,bankId=0,sheetId='shared'){
  id=Math.max(0,Math.min(255,id|0));const next=clone(resources),values=pixels instanceof Uint8Array?pixels:new Uint8Array(pixels||[]);
  if(values.length!==64)throw new RangeError('Sprite requires 64 pixels');
  if(profile(next)==='pico8-compatible'&&id>=128){
    const map=readMap(next,0,0),originX=(id%16)*8,originY=Math.floor(id/16)*8;
    for(let y=0;y<8;y++)for(let x=0;x<8;x++){
      const sx=originX+x,sy=originY+y,mapY=32+Math.floor((sy-64)/2),mapX=(sy&1)*64+Math.floor(sx/2),index=mapY*128+mapX,value=values[y*8+x]&15;
      map.cells[index]=(sx&1)?(map.cells[index]&15)|(value<<4):(map.cells[index]&240)|value;
    }
    return writeMap(next,0,0,map.cells);
  }
  const target=sheet(next,bankId,sheetId)||sheet(next,bankId,selectedSheetId(next,sheetId));if(!target)throw new RangeError(`Missing sheet ${bankId}/${sheetId}`);
  const raster=decodeRaster(target.raster),ox=(id%target.columns)*target.tileWidth,oy=Math.floor(id/target.columns)*target.tileHeight;
  for(let y=0;y<target.tileHeight;y++)for(let x=0;x<target.tileWidth;x++)raster[(oy+y)*target.raster.width+ox+x]=values[y*target.tileWidth+x];
  target.raster=encodeRaster(target.raster.width,target.raster.height,raster);return next;
}
function readFlag(resources,id,bankId=0){
  const values=bank(visual(resources)?.sprites,bankId)?.flags?.values||[];return values[id|0]||0;
}
function writeFlag(resources,id,value,bankId=0){
  const next=clone(resources),target=bank(visual(next)?.sprites,bankId);if(!target)throw new RangeError(`Missing sprite bank ${bankId}`);target.flags.values[id|0]=value&255;return next;
}
function readArtwork(resources,id='cartridge-label'){
  const item=collection(visual(resources)?.artwork?.items,'id',id);return item?decodeRaster(item.raster):null;
}
function writeArtwork(resources,id,pixels){
  const next=clone(resources),item=collection(visual(next)?.artwork?.items,'id',id);if(!item)throw new RangeError(`Missing artwork ${id}`);item.raster=encodeRaster(item.raster.width,item.raster.height,pixels);return next;
}
function paletteColors(resources,bankId=0,id='display'){return clone(paletteItem(resources,bankId,id)?.colors||[]);}
function writePaletteColor(resources,bankId,id,index,color){
  const next=clone(resources),item=paletteItem(next,bankId,id);if(!item)throw new RangeError(`Missing palette ${bankId}/${id}`);if(!/^#[0-9a-f]{6}$/.test(color))throw new TypeError('Palette color must be lowercase #rrggbb');item.colors[index|0]=color;return next;
}
function sheetIds(resources,bankId=0){return(bank(visual(resources)?.sprites,bankId)?.sheets||[]).map(item=>item.id);}
function bankIds(resources){return(visual(resources)?.sprites?.banks||[]).map(item=>item.id);}
return{clone,visual,profile,decodeRaster,encodeRaster,bankIds,sheetIds,paletteColors,writePaletteColor,readSprite,writeSprite,readFlag,writeFlag,readMap,writeMap,readArtwork,writeArtwork};
});
