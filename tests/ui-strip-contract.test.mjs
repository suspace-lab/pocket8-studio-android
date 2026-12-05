import assert from 'node:assert/strict';
import fs from 'node:fs';

const html = fs.readFileSync(new URL('../app/src/main/assets/editor/index.html', import.meta.url), 'utf8');
const css = fs.readFileSync(new URL('../app/src/main/assets/editor/styles.css', import.meta.url), 'utf8');
const app = fs.readFileSync(new URL('../app/src/main/assets/editor/app.js', import.meta.url), 'utf8');
const picker = fs.readFileSync(new URL('../app/src/main/assets/editor/sprite-bank-picker.js', import.meta.url), 'utf8');
const sfxPicker = fs.readFileSync(new URL('../app/src/main/assets/editor/sfx-slot-picker.js', import.meta.url), 'utf8');
const toolStrip = fs.readFileSync(new URL('../app/src/main/assets/editor/tool-strip.js', import.meta.url), 'utf8');

const staticIds = [...html.matchAll(/\bid="([^"]+)"/g)].map(match => match[1]);
assert.equal(new Set(staticIds).size, staticIds.length, 'index.html must not contain duplicate ids');
const generatedIds = [
  ...['sprite-picker', 'map-sprite'].flatMap(prefix => ['bank', 'strip', 'toggle', 'grid'].map(suffix => `${prefix}-${suffix}`)),
  ...['sfx-id', 'music-pattern', ...Array.from({length:4}, (_,index) => `music-channel-${index+1}-sfx`)]
    .flatMap(prefix => ['trigger', 'value', 'menu', 'grid'].map(suffix => `${prefix}-${suffix}`)),
];
for (const id of generatedIds) {
  assert.ok(!staticIds.includes(id), `generated component id conflicts with index.html: ${id}`);
}
assert.equal(new Set(generatedIds).size, generatedIds.length, 'component prefixes must generate unique ids');

assert.doesNotMatch(html, /sprite-bank-label|sprite-current-card/);
assert.match(html, /id="sprite-picker" aria-label="Sprite or label selector"/);
assert.doesNotMatch(html, /id="sprite-surface-toggle"/);
assert.match(html, /id="map-sprite-picker" class="map-sprite-picker"/);
assert.match(html, /src="sprite-bank-picker\.js"/);
assert.doesNotMatch(html, /map-bank-switch|map-tile-current|tile-picker/);
assert.match(html, /id="sprite-tools" class="sprite-tools-row"/);
assert.match(html, /id="map-tools" class="map-tools-row"/);
assert.match(html, /id="map-actions" class="map-actions-row"/);
assert.match(html, /src="tool-strip\.js"/);
assert.match(html, /src="grid-canvas\.js"/);
assert.doesNotMatch(html, /id="map-[xy]"|data-map-view-axis/);
assert.match(html, /horizontal-choice-group horizontal-choice-panel sprite-actions-group/);
assert.match(html, /id="sfx-pitch-workspace"[\s\S]*class="sfx-sound-controls"[\s\S]*id="sfx-instruments"[\s\S]*id="sfx-effects"/);
assert.ok(
  html.indexOf('class="sfx-sound-controls"') > html.indexOf('id="sfx-pitch-workspace"')
  && html.indexOf('class="sfx-sound-controls"') < html.indexOf('id="sfx-tracker-workspace"'),
  'Waveform and Effect quick choices should exist only inside the Pitch workspace',
);
assert.match(app, /Array\.from\(\{length:sfxWaveformCount\(\)\}/);
assert.match(app, /effectNames\.forEach\(\(name,index\)=>/);
assert.match(css, /\.instrument-grid button\.active,\s*\.effect-grid button\.active\s*\{[^{}]*border-color:\s*var\(--choice-border-selected\)/);
assert.match(html, /id="music-pattern-picker" class="music-pattern-picker pico-music-ui"/);
assert.match(html, /class="horizontal-choice-strip music-pattern-strip"/);
assert.doesNotMatch(html, /id="music-pattern-(?:prev|next|title)"/);
assert.doesNotMatch(html, /class="music-pattern-(?:heading|stepper)"/);
assert.doesNotMatch(html, />\s*PATTERN\s*</);
assert.match(css, /\.music-header\s*\{[^{}]*display:\s*grid;[^{}]*grid-template-columns:\s*minmax\(96px,\s*\.8fr\)\s+minmax\(88px,\s*1fr\)\s+minmax\(0,\s*2\.1fr\)/);
assert.match(app, /musicPatternPicker=new SfxSlotPicker\(\$\('music-pattern-picker'\),\{prefix:'music-pattern',label:'Pattern'/);
assert.match(app, /musicSfxPickers\[index\]=new SfxSlotPicker\(pickerRoot,\{prefix:'music-channel-'/);
assert.match(app, /canvas=card\.querySelector\('\.music-channel-canvas'\)/);
assert.match(app, /head\.append\(title,pickerRoot,toggle\)/);
assert.match(css, /\.music-channel-head\s*\{[^{}]*grid-template-columns:\s*auto\s+minmax\(0,\s*88px\)\s+30px/);
assert.match(css, /\.music-channel-toggle::before\s*\{[^{}]*border:\s*2px solid var\(--choice-border-idle\)[^{}]*border-radius:\s*50%/);
assert.match(css, /\.music-channel-toggle\.active::after\s*\{[^{}]*transform:\s*scale\(1\)/);
assert.match(app, /replaceIcons\(toggle,\[\]\)/);
assert.match(app, /text:audible\+' notes · SPD '/);
assert.doesNotMatch(app, /text:'SFX '\+String\(id\)\.padStart\(2,'0'\)\+' · '/);
assert.match(app, /canvas\.onclick=\(\)=>activateMusicChannelPreview\(index\)/);
assert.match(app, /if\(selectedMusicChannel===channelIndex\)\{openMusicSfx\(channelIndex\);return;\}/);
assert.match(css, /\.music-channel\.preview-selected \.music-channel-canvas\s*\{[^{}]*border-color:\s*var\(--choice-border-selected\)/);
assert.doesNotMatch(app, /music-channel-sfx|music-sfx-stepper|refreshMusicSfxOptions|music-edit-sfx|Edit SFX/);
assert.match(html, /id="music-preview-scope"[\s\S]*Current pattern[\s\S]*Song from here/);
assert.match(html, /id="music-preview-toggle"[^>]*aria-pressed="false"/);
assert.match(html, /id="music-preview-icon"[\s\S]*class="music-preview-label">Play/);
assert.doesNotMatch(html, /id="music-(?:play|play-flow|stop|flags)"/);
assert.match(css, /\.preview-actions\.music-transport\s*\{[^{}]*display:\s*grid;[^{}]*grid-template-columns:\s*minmax\(0,\s*1\.7fr\)\s+minmax\(72px,\s*1fr\)/);
assert.doesNotMatch(css, /\.music-transport\s*\{[^{}]*flex-basis:\s*100%/);
assert.ok(
  html.indexOf('id="music-pattern-flow-menu"') < html.indexOf('class="music-actions pico-music-ui"')
  && html.indexOf('class="music-actions pico-music-ui"') < html.indexOf('id="music-status"')
  && html.indexOf('id="music-status"') < html.indexOf('id="music-channels"'),
  'Pattern flow menu, actions, status, and channels should remain in reading order',
);
assert.doesNotMatch(html, /id="music-flow"|Playback flow<\/strong>|id="music-loop-(?:toggle|start|end)"|id="music-song-end"/);
assert.match(html, /id="music-pattern-flow-menu" class="music-pattern-flow-menu hidden"/);
assert.match(html, /id="music-pattern-flow-start"[^>]*aria-pressed="false"/);
assert.match(html, /id="music-pattern-flow-end"[^>]*aria-pressed="false"/);
assert.match(html, /id="music-pattern-flow-stop"[^>]*aria-pressed="false"/);
assert.doesNotMatch(html, /id="music-pattern-flow-clear"|music-pattern-flow-hint/);
assert.match(css, /\.music-pattern-flow-options\s*\{[^{}]*grid-template-columns:\s*repeat\(3,\s*minmax\(0,\s*1fr\)\)/);
assert.doesNotMatch(app, /flowRoleAvailability|music-pattern-flow-clear|music-pattern-flow-hint/);
assert.match(app, /if\(marks\[key\]===pattern\)marks\[key\]=null/);
assert.match(app, /if\(marks\.loopStart===pattern\)marks\.loopStart=null;if\(marks\.loopEnd===pattern\)marks\.loopEnd=null;if\(marks\.songEnd===pattern\)marks\.songEnd=null;marks\[key\]=pattern/);
assert.match(app, /button\.onclick=\(\)=>setMusicPattern\(pattern,true\)/);
assert.match(css, /\.music-pattern-slot\.in-loop\s*\{/);
assert.match(app, /addBadge\('corner-down-right','start','Loop start'\)/);
assert.match(app, /addBadge\('undo-2','end','Loop end'\)/);
assert.match(app, /addBadge\('square','stop','Song end'\)/);
assert.match(css, /\.music-pattern-flag\.stop\s*\{/);
assert.doesNotMatch(css, /\.music-pattern-slot\.(?:loop-start|loop-end)\s*\{[^{}]*box-shadow/);
assert.doesNotMatch(css, /\.music-pattern-slot\.song-end::after/);
assert.match(app, /function commitMusicFlowMarks\(marks\)/);
assert.match(app, /replaceIcons\(\$\('music-preview-icon'\),\[playing\?'square':'play'\]\)/);
assert.ok(
  html.indexOf('id="sfx-slot-picker"') < html.indexOf('id="sfx-loop-trigger"')
  && html.indexOf('id="sfx-loop-trigger"') < html.indexOf('id="sfx-speed-decrease"'),
  'SFX metadata controls should be ordered SFX, Loop, Speed',
);
assert.match(html, /id="sfx-speed-decrease"[^>]*aria-label="Decrease SFX speed"/);
assert.match(html, /id="sfx-speed" type="number" inputmode="numeric"[^>]*min="1" max="255"/);
assert.match(html, /id="sfx-speed-increase"[^>]*aria-label="Increase SFX speed"/);
assert.doesNotMatch(html, /sfx-speed-(?:trigger|menu|slider|presets)/);
assert.match(html, /id="sfx-slot-picker" class="sfx-meta-control"/);
assert.match(html, /src="sfx-slot-picker\.js"/);
assert.doesNotMatch(html, /sfx-id-preview|sfx-id-field|sfx-id-expand/);
assert.doesNotMatch(html, /Drawing tips|sfx-view-hint|class="sfx-more"/);
assert.doesNotMatch(css, /\.sfx-more(?:\s|[.{:#[])/);
assert.match(app, /left:40,top:14,right:628,bottom:canvas\.height-\(pitch\?38:28\)/);
assert.match(html, /id="sfx-erase" type="button" aria-pressed="false"/);
assert.match(html, /id="sfx-apply-all" type="button" data-pending="false"/);
assert.match(css, /\.sfx-edit-actions\s*\{[^{}]*grid-template-columns:\s*repeat\(4,\s*minmax\(0,\s*1fr\)\)/);
assert.match(css, /#sfx-erase\[aria-pressed="true"\]/);
assert.match(css, /#sfx-apply-all\[data-pending="true"\]/);
assert.doesNotMatch(css, /#sfx-apply-all\s*\{[^{}]*(?:background|box-shadow)/);
assert.match(app, /const paintChannel=sfxEraseActive\?'erase':channel/);
assert.match(app, /\$\('sfx-erase'\)\.onclick=\(\)=>setSfxEraseActive\(!sfxEraseActive\)/);
assert.match(app, /if\(apply&&changed\)setSfxApplyAllPending\(true\)/);
assert.match(app, /setSfxApplyAllPending\(false\);.*applied to all audible steps/);
assert.match(css, /\.sfx-meta-grid\s*\{[^{}]*grid-template-columns:\s*minmax\(0,\s*\.85fr\)\s+minmax\(0,\s*\.85fr\)\s+minmax\(0,\s*1\.3fr\)/);
assert.match(css, /\.sfx-speed-input\s*\{[^{}]*line-height:\s*1\.08;[^{}]*text-align:\s*center/);
assert.match(css, /\.sfx-speed-input \.panel-label\s*\{[^{}]*font-size:\s*10px;[^{}]*letter-spacing:\s*\.1em/);
assert.match(css, /\.sfx-speed-input input\s*\{[^{}]*font-size:\s*15px;[^{}]*font-weight:\s*700;[^{}]*text-align:\s*center/);
assert.match(css, /\.sfx-tracker-head,\s*\.sfx-tracker-row\s*\{[^{}]*grid-template-columns:\s*40px\s+minmax\(54px,\s*\.72fr\)\s+minmax\(78px,\s*1\.15fr\)\s+minmax\(42px,\s*\.48fr\)\s+minmax\(66px,\s*1fr\)/);
assert.match(css, /\.sfx-tracker-head,\s*\.sfx-tracker-row\s*\{[^{}]*width:\s*100%;[^{}]*min-width:\s*0/);
assert.doesNotMatch(css, /\.sfx-tracker-head,\s*\.sfx-tracker-row\s*\{[^{}]*min-width:\s*430px/);
assert.match(html, /id="sfx-tracker-pitch-canvas"[^>]*Read-only pitch preview/);
assert.match(html, /id="sfx-tracker-volume-canvas"[^>]*Read-only volume preview/);
assert.match(css, /\.sfx-tracker-workspace\s*\{[^{}]*flex:\s*1;[^{}]*min-height:\s*0;[^{}]*overflow:\s*hidden/);
assert.match(css, /\.sfx-tracker-table\s*\{[^{}]*flex:\s*1;[^{}]*overflow:\s*auto/);
assert.match(css, /#sfx-tracker-pitch-canvas,\s*#sfx-tracker-volume-canvas\s*\{[^{}]*border:\s*0;[^{}]*border-radius:\s*0/);
assert.match(css, /\.sfx-tracker-row\.playing\s*\{[^{}]*rgba\(101,213,138,[^)]+\)[^{}]*#65d58a/);
assert.match(css, /\.sfx-tracker-row\.playing > button\s*\{[^{}]*#65d58a/);
assert.match(app, /rgba\(101,213,138,\.24\)/);
assert.match(app, /if\(showSelection&&playing<0\)\{ctx\.strokeStyle='#596aa5'/);
assert.match(css, /\.sfx-view-switch::before\s*\{[^{}]*background:\s*var\(--accent-soft\);[^{}]*box-shadow:\s*none/);
assert.match(html, /id="tracker-choice-layer" class="tracker-choice-layer hidden"/);
assert.match(html, /id="tracker-choice-body" class="tracker-choice-body"/);
assert.doesNotMatch(app, /buildTrackerSelect/);
assert.match(app, /buildTrackerChoice\('pitch'/);
assert.match(app, /buildTrackerChoice\('wave'/);
assert.match(app, /buildTrackerChoice\('volume'/);
assert.match(app, /buildTrackerChoice\('effect'/);
assert.match(app, /function updateSfxTrackerPlayback\(\)/);
assert.match(app, /row\.classList\.toggle\('playing',isPlaying\)/);
assert.match(app, /const tableRect=workspace\.getBoundingClientRect\(\),rowRect=row\.getBoundingClientRect\(\)/);
assert.match(app, /step\.onclick=\(\)=>previewSfxStep\(index\)\.catch/);
assert.match(app, /function previewSfxStep\(index\)/);
assert.match(app, /kind:'sfx-step'/);
assert.match(app, /trackerPitchClasses=\['C','C♯','D','D♯','E','F','F♯','G','G♯','A','A♯','B'\]/);
assert.match(css, /\.tracker-wave-grid\s*\{[^{}]*grid-template-columns:\s*repeat\(4,\s*minmax\(0,\s*1fr\)\)/);
assert.match(css, /\.tracker-volume-grid\s*\{[^{}]*grid-template-columns:\s*repeat\(4,\s*minmax\(0,\s*1fr\)\)/);
assert.match(css, /\.tracker-effect-grid\s*\{[^{}]*grid-template-columns:\s*repeat\(2,\s*minmax\(0,\s*1fr\)\)/);
assert.match(sfxPicker, /class SfxSlotPicker/);
assert.match(sfxPicker, /this\.prefix=options\.prefix\|\|'sfx-slot'/);
assert.match(sfxPicker, /this\.trigger\.id=this\.claimId\('trigger'\)/);
assert.match(sfxPicker, /this\.trigger\.setAttribute\('aria-controls',this\.menu\.id\)/);
assert.match(sfxPicker, /this\.trigger\.onclick=\(\)=>this\.setOpen\(!this\.open\)/);
assert.match(sfxPicker, /this\.grid\.append\(button\)/);
assert.match(sfxPicker, /requestSelection\(value\)/);
assert.match(sfxPicker, /global\.SfxSlotPicker=SfxSlotPicker/);
assert.match(app, /new SfxSlotPicker\(\$\('sfx-slot-picker'\),\{prefix:'sfx-id'/);
assert.match(app, /\$\('tic-sfx-controls'\)\?\.classList\.add\('hidden'\)/);
assert.match(app, /document\.querySelector\('\.pico-sfx-loop-control'\)\?\.classList\.remove\('hidden'\)/);
assert.match(app, /document\.querySelectorAll\('\.pico-music-ui'\)\.forEach\(node=>node\.classList\.remove\('hidden'\)\)/);
assert.match(app, /\$\('tic-music-editor'\)\?\.classList\.add\('hidden'\)/);
assert.match(app, /musicPatternPicker\?\.setCount\(musicFrameCount\(\)\)/);
assert.match(html, /id="music-sequence-control"/);
assert.match(app, /function ticPitchBounds\(step\)\{return isTicAudio\(\)\?SfxEditor\.pitchWindow/);
assert.match(app, /isTicAudio\(\)&&context\.kind==='effect'&&value!==0/);
assert.match(app, /button\.disabled=unavailable;button\.title=unavailable\?'TIC-80 has no lossless mapping/);
assert.match(app, /function ticLoopBounds\(start=0\)/);
assert.match(app, /function approveTicLaneLoopOverride\(\)/);
assert.doesNotMatch(app, /isDisabled:id=>isTicAudio\(\)&&id>=60/);
assert.match(sfxPicker, /this\.isDisabled=options\.isDisabled/);
assert.match(sfxPicker, /button\.disabled=disabled/);
assert.match(app, /visualUndo=\[\];visualRedo=\[\]/);
assert.match(app, /surfaceSelections\.sprite=null;surfaceSelections\.label=null;mapSelection=null/);
assert.doesNotMatch(app, /PixtridgeCart|readResourceFlag|writeResourceFlag/);

const horizontalOverflowRules = [...css.matchAll(/([^{}]+)\{[^{}]*overflow-x:\s*auto/g)].map(match => match[1].trim());
assert.deepEqual(horizontalOverflowRules, ['.horizontal-choice-strip', '.visual-profile-controls', '.tic-music-frames']);
assert.equal((app.match(/new SpriteBankPicker/g)||[]).length, 2);
assert.equal((app.match(/new ToolStrip/g)||[]).length, 3);
assert.match(toolStrip, /class ToolStrip/);
assert.match(toolStrip, /horizontal-choice-strip tool-strip-items/);
assert.match(app, /items:sharedToolItems/g);
assert.equal((app.match(/items:sharedToolItems/g)||[]).length,2);
assert.match(app, /new PixtridgeGridCanvas\.Controller\(\$\('sprite-canvas'\)/);
assert.match(app, /new PixtridgeGridCanvas\.Controller\(\$\('map-canvas'\)/);
assert.match(app, /prefix:'sprite-picker'/);
assert.match(app, /prefix:'map-sprite'/);
assert.match(picker, /class SpriteBankPicker/);
assert.match(picker, /claimId\(suffix\)/);
assert.match(picker, /document\.getElementById\(id\)/);
assert.match(sfxPicker, /claimId\(suffix\)/);
assert.match(sfxPicker, /document\.getElementById\(id\)/);
assert.match(picker, /this\.labelOption\.textContent='Label'/);
assert.match(picker, /this\.onSurfaceSelect\('label'\)/);
assert.match(app, /onSurfaceSelect:setSpriteSurface/);
assert.match(css, /\.sprite-picker\.label-selected \.sprite-picker-strip/);
assert.match(picker, /buildChoices\(this\.strip,true\)/);
assert.match(picker, /buildChoices\(this\.grid,false\)/);
assert.match(app, /ensureSelectedSpriteVisible/);
assert.match(css, /--choice-border-idle:\s*var\(--border-strong\)/);
assert.match(css, /--choice-border-selected:\s*var\(--text-primary\)/);
assert.match(css, /\.sprite-picker-strip button\s*\{[^{}]*border:\s*2px solid var\(--choice-border-idle\)/);
assert.match(css, /\.sprite-picker-strip button\.active\s*\{\s*border-color:\s*var\(--choice-border-selected\);\s*\}/);
assert.match(css, /\.map-sprite-picker \.sprite-picker-grid\s*\{[^{}]*bottom:/);

for (const activeSelector of [
  '.sprite-picker-strip button.active',
  '.sprite-picker-grid button.active',
  '#palette button.active, #label-palette button.active',
  '.music-pattern-slot.active',
  '.sfx-slot-grid button.active',
]) {
  const escapedSelector = activeSelector.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
  const rule = css.match(new RegExp(`${escapedSelector}\\s*\\{([^{}]*)\\}`));
  assert.ok(rule, `missing selected choice rule: ${activeSelector}`);
  assert.match(rule[1], /border-color:\s*var\(--choice-border-selected\)/);
  assert.doesNotMatch(rule[1], /accent-primary/);
}

console.log('ui-strip-contract: Sprite bank strip and shared horizontal choice layout passed');
