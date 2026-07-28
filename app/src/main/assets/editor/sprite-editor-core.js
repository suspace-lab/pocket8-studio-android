(function(root,factory){const common=typeof module==='object'&&module.exports,api=factory(common?require('./visual-ir.js'):root.PixtridgeVisualIR);if(common)module.exports=api;else root.PixtridgeSpriteEditorCore=api;})(typeof globalThis!=='undefined'?globalThis:this,function(VisualIR){
'use strict';
const requireIr=()=>{if(!VisualIR)throw new Error('Visual IR is required');};
function flagId(profile,sheet,id){return profile==='tic80'&&sheet==='sprites'?(id|0)+256:id|0;}
return{
  read(resources,{bank=0,sheet='shared',id=0}={}){requireIr();return VisualIR.readSprite(resources,id,bank,sheet);},
  write(resources,pixels,{bank=0,sheet='shared',id=0}={}){requireIr();return VisualIR.writeSprite(resources,id,pixels,bank,sheet);},
  readFlag(resources,{profile='pico8-compatible',bank=0,sheet='shared',id=0}={}){requireIr();return VisualIR.readFlag(resources,flagId(profile,sheet,id),bank);},
  writeFlag(resources,value,{profile='pico8-compatible',bank=0,sheet='shared',id=0}={}){requireIr();return VisualIR.writeFlag(resources,flagId(profile,sheet,id),value,bank);},
  flagId,
};
});
