(function(global){
  'use strict';

  class SfxSlotPicker {
    constructor(root,options={}){
      if(!root)throw new TypeError('SfxSlotPicker requires a root element');
      this.root=root;
      this.prefix=options.prefix||'sfx-slot';
      this.label=options.label||'SFX';
      this.count=Math.max(1,options.count|0||64);
      this.selected=this.clamp(options.selected||0);
      this.open=false;
      this.getRenderData=options.getRenderData||(()=>undefined);
      this.getItem=options.getItem||((id,data)=>data?.[id]);
      this.renderThumbnail=options.renderThumbnail||(()=>{});
      this.hasContent=options.hasContent||(()=>false);
      this.itemLabel=options.itemLabel||((id,item,hasContent)=>this.label+' '+String(id).padStart(2,'0')+(hasContent?', contains notes':', empty'));
      this.onSelect=options.onSelect||(()=>{});
      this.onOpenChange=options.onOpenChange||(()=>{});
      this.onDocumentPointerDown=event=>{if(this.open&&!this.contains(event.target))this.setOpen(false);};
      this.onDocumentKeyDown=event=>{if(event.key==='Escape'&&this.open)this.setOpen(false,{focus:true});};
      this.build();
      this.update();
      document.addEventListener('pointerdown',this.onDocumentPointerDown);
      document.addEventListener('keydown',this.onDocumentKeyDown);
    }

    clamp(value){return Math.max(0,Math.min(this.count-1,value|0));}

    build(){
      this.root.classList.add('sfx-slot-picker');

      this.trigger=document.createElement('button');
      this.trigger.id=this.prefix+'-trigger';
      this.trigger.className='sfx-meta-trigger';
      this.trigger.type='button';
      this.trigger.setAttribute('aria-haspopup','dialog');
      this.trigger.setAttribute('aria-controls',this.prefix+'-menu');

      const copy=document.createElement('span'),label=document.createElement('span');
      copy.className='sfx-meta-copy';
      label.className='panel-label';
      label.textContent=this.label;
      this.value=document.createElement('strong');
      this.value.id=this.prefix+'-value';
      copy.append(label,this.value);
      const chevron=document.createElement('i');
      chevron.dataset.lucide='chevron-down';
      this.trigger.append(copy,chevron);

      this.menu=document.createElement('div');
      this.menu.id=this.prefix+'-menu';
      this.menu.className='sfx-popover sfx-slot-popover hidden';
      this.menu.setAttribute('role','dialog');
      this.menu.setAttribute('aria-label','Choose '+this.label+' slot');

      const heading=document.createElement('div'),title=document.createElement('strong'),count=document.createElement('span');
      heading.className='sfx-popover-heading';
      title.textContent='Choose '+this.label;
      count.textContent=this.count+' slots';
      heading.append(title,count);

      this.grid=document.createElement('div');
      this.grid.id=this.prefix+'-grid';
      this.grid.className='sfx-slot-grid';
      this.grid.setAttribute('role','listbox');
      this.grid.setAttribute('aria-label',this.label+' slots');
      for(let id=0;id<this.count;id++){
        const button=document.createElement('button'),canvas=document.createElement('canvas'),number=document.createElement('span');
        button.type='button';
        button.dataset.slotId=String(id);
        button.setAttribute('role','option');
        canvas.className='sfx-slot-thumbnail';
        canvas.width=64;
        canvas.height=36;
        canvas.setAttribute('aria-hidden','true');
        number.className='sfx-slot-number';
        number.textContent=String(id).padStart(2,'0');
        button.append(canvas,number);
        button.onclick=()=>this.requestSelection(id);
        this.grid.append(button);
      }
      this.menu.append(heading,this.grid);
      this.root.replaceChildren(this.trigger,this.menu);
      this.trigger.onclick=()=>this.setOpen(!this.open);
    }

    requestSelection(value){
      const selected=this.clamp(value);
      this.setSelection(selected);
      this.setOpen(false);
      this.onSelect(selected);
    }

    setSelection(value){
      this.selected=this.clamp(value);
      this.update();
    }

    setOpen(value,{focus=false}={}){
      const next=!!value;
      if(next===this.open){
        if(focus)this.trigger.focus();
        return;
      }
      this.open=next;
      this.menu.classList.toggle('hidden',!this.open);
      this.update();
      if(this.open)this.refresh(this.getRenderData());
      if(focus)this.trigger.focus();
      this.onOpenChange(this.open);
    }

    update(){
      this.value.textContent=String(this.selected).padStart(2,'0');
      this.trigger.setAttribute('aria-expanded',String(this.open));
      this.trigger.setAttribute('aria-label',this.label+' slot '+String(this.selected).padStart(2,'0')+', '+(this.open?'close':'open')+' slot picker');
      this.grid.querySelectorAll('button').forEach(button=>{
        const active=(+button.dataset.slotId||0)===this.selected;
        button.classList.toggle('active',active);
        button.setAttribute('aria-selected',String(active));
      });
    }

    refresh(data){
      this.grid.querySelectorAll('button').forEach(button=>{
        const id=+button.dataset.slotId||0,item=this.getItem(id,data),hasContent=!!this.hasContent(item,id);
        button.classList.toggle('has-notes',hasContent);
        button.setAttribute('aria-label',this.itemLabel(id,item,hasContent));
        this.renderThumbnail(button.querySelector('canvas'),item,id);
      });
      this.update();
    }

    contains(target){return this.root.contains(target);}

    destroy(){
      document.removeEventListener('pointerdown',this.onDocumentPointerDown);
      document.removeEventListener('keydown',this.onDocumentKeyDown);
    }
  }

  global.SfxSlotPicker=SfxSlotPicker;
})(window);
