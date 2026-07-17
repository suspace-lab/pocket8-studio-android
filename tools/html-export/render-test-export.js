#!/usr/bin/env node
const fs=require('fs');
const path=require('path');
const vm=require('vm');
const root=path.resolve(__dirname,'../..');
const assets=path.join(root,'app/src/main/assets');
const sourcePath=process.argv[2]||path.join(root,'third_party/fake08/test/carts/invert_circfill_static.p8');
const outputPath=process.argv[3]||path.join(root,'build/html-export-test.html');
const read=file=>fs.readFileSync(file,'utf8');
const escape=value=>value.replaceAll('&','&amp;').replaceAll('<','&lt;').replaceAll('>','&gt;').replaceAll('"','&quot;');
const source=read(sourcePath);
const notices=[
  read(path.join(assets,'licenses/THIRD_PARTY_NOTICES.md')),
  read(path.join(assets,'licenses/HTML_EXPORT_TOOLCHAIN_NOTICES.md')),
  read(path.join(assets,'licenses/APACHE-2.0.txt')),
].join('\n\n');
const html=read(path.join(assets,'html-export/player.html'))
  .replaceAll('{{TITLE}}',escape(path.basename(sourcePath,path.extname(sourcePath))))
  .replace('{{CART_BASE64}}',Buffer.from(source).toString('base64'))
  .replace('{{SAVE_NAMESPACE}}','html-export-test')
  .replace('{{NOTICES}}',escape(notices))
  .replace('{{RUNTIME_JS}}',read(path.join(assets,'html-export/fake08-runtime.js')).replaceAll('</script','<\\/script'));
if(/\{\{[A-Z_]+\}\}/.test(html))throw new Error('Unresolved HTML export placeholder');
const script=html.match(/<script>([\s\S]*)<\/script>/);
if(!script)throw new Error('Exported player script is missing');
new vm.Script(script[1],{filename:'exported-player.js'});
fs.mkdirSync(path.dirname(outputPath),{recursive:true});
fs.writeFileSync(outputPath,html);
console.log(outputPath);
