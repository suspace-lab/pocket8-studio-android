(function(root,factory){const common=typeof module==='object'&&module.exports,api=factory(common?require('./visual-ir.js'):root.PixtridgeVisualIR);if(common)module.exports=api;else root.PixtridgeArtworkEditorCore=api;})(typeof globalThis!=='undefined'?globalThis:this,function(VisualIR){
'use strict';
return{
  read(resources,id='cartridge-label'){return VisualIR.readArtwork(resources,id);},
  write(resources,pixels,id='cartridge-label'){return VisualIR.writeArtwork(resources,id,pixels);},
  available(resources,id='cartridge-label'){return !!VisualIR.readArtwork(resources,id);},
};
});
