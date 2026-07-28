(function(root,factory){const common=typeof module==='object'&&module.exports,api=factory(common?require('./visual-ir.js'):root.PixtridgeVisualIR);if(common)module.exports=api;else root.PixtridgePaletteEditorCore=api;})(typeof globalThis!=='undefined'?globalThis:this,function(VisualIR){
'use strict';
return{
  ids(profile){return profile==='tic80'?['vbank0','vbank1']:['display'];},
  colors(resources,bank=0,id='display'){return VisualIR.paletteColors(resources,bank,id);},
  writeColor(resources,colorIndex,color,bank=0,id='display'){return VisualIR.writePaletteColor(resources,bank,id,colorIndex,color);},
};
});
