(function(root,factory){const common=typeof module==='object'&&module.exports,api=factory(common?require('./visual-ir.js'):root.PixtridgeVisualIR);if(common)module.exports=api;else root.PixtridgeMapEditorCore=api;})(typeof globalThis!=='undefined'?globalThis:this,function(VisualIR){
'use strict';
return{
  read(resources,bank=0,id=0){return VisualIR.readMap(resources,bank,id);},
  write(resources,cells,bank=0,id=0){return VisualIR.writeMap(resources,bank,id,cells);},
  tileSheet(profile){return profile==='tic80'?'tiles':'shared';},
};
});
