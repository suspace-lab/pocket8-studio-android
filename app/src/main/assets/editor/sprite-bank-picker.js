(function(global){
  'use strict';

  class SpriteBankPicker {
    constructor(root,options={}){
      if(!root)throw new TypeError('SpriteBankPicker requires a root element');
      this.root=root;
      this.prefix=options.prefix||'sprite-picker';
      this.label=options.label||'Sprite';
      this.selected=this.clampSprite(options.selected||0);
      this.bank=Math.floor(this.selected/64);
      this.open=false;
      this.labelAvailable=!!options.labelAvailable;
      this.labelSelected=false;
      this.renderThumbnail=options.renderThumbnail||(()=>{});
      this.onSelect=options.onSelect||(()=>{});
      this.onSurfaceSelect=options.onSurfaceSelect||(()=>{});
      this.itemLabel=options.itemLabel||(id=>'Sprite '+String(id).padStart(3,'0'));
      this.lastRenderData=undefined;
      this.build();
      this.update();
    }

    clampSprite(value){return Math.max(0,Math.min(255,value|0));}
    clampBank(value){return Math.max(0,Math.min(3,value|0));}
    claimId(suffix){
      const id=this.prefix+'-'+suffix;
      if(document.getElementById(id))throw new Error(`SpriteBankPicker id "${id}" is already in use`);
      return id;
    }

    build(){
      this.root.classList.add('sprite-picker');
      this.root.setAttribute('aria-label',this.label+' selector');

      const bar=document.createElement('div');
      bar.className='sprite-picker-bar';

      const bankField=document.createElement('span');
      bankField.className='sprite-picker-bank-field';
      this.bankSelect=document.createElement('select');
      this.bankSelect.id=this.claimId('bank');
      this.bankSelect.className='sprite-picker-bank';
      for(let bank=0;bank<4;bank++){
        const option=document.createElement('option');
        option.value=String(bank);
        option.textContent='Bank '+bank;
        this.bankSelect.append(option);
      }
      this.labelOption=document.createElement('option');
      this.labelOption.value='label';
      this.labelOption.textContent='Label';
      if(this.labelAvailable)this.bankSelect.append(this.labelOption);
      const bankChevron=document.createElement('i');
      bankChevron.dataset.lucide='chevron-down';
      bankField.append(this.bankSelect,bankChevron);

      this.strip=document.createElement('div');
      this.strip.id=this.claimId('strip');
      this.strip.className='horizontal-choice-strip sprite-picker-strip';
      this.strip.setAttribute('role','listbox');

      this.toggle=document.createElement('button');
      this.toggle.id=this.claimId('toggle');
      this.toggle.className='icon-only sprite-picker-toggle';
      this.toggle.type='button';
      const chevron=document.createElement('i');
      chevron.dataset.lucide='chevron-down';
      this.toggle.append(chevron);

      this.grid=document.createElement('div');
      this.grid.id=this.claimId('grid');
      this.grid.className='sprite-picker-grid hidden';
      this.grid.setAttribute('role','group');
      this.toggle.setAttribute('aria-controls',this.grid.id);

      this.buildChoices(this.strip,true);
      this.buildChoices(this.grid,false);
      bar.append(bankField,this.strip,this.toggle);
      this.root.replaceChildren(bar,this.grid);

      this.bankSelect.onchange=()=>{
        if(this.bankSelect.value==='label'){
          this.setLabelSelected(true);
          this.onSurfaceSelect('label');
          return;
        }
        this.onSurfaceSelect('sprite');
        this.requestSelection(this.clampBank(this.bankSelect.value)*64);
      };
      this.toggle.onclick=()=>this.setOpen(!this.open);
    }

    buildChoices(container,inStrip){
      for(let index=0;index<64;index++){
        const button=document.createElement('button');
        const canvas=document.createElement('canvas');
        button.type='button';
        button.dataset.spriteIndex=String(index);
        if(inStrip)button.setAttribute('role','option');
        canvas.width=32;
        canvas.height=32;
        canvas.setAttribute('aria-hidden','true');
        button.append(canvas);
        button.onclick=()=>{
          this.requestSelection(this.bank*64+index);
          if(!inStrip)this.setOpen(false);
        };
        container.append(button);
      }
    }

    requestSelection(value){
      const selected=this.clampSprite(value);
      this.setSelection(selected,{scroll:true});
      this.onSelect(selected);
    }

    setSelection(value,{scroll=false}={}){
      this.labelSelected=false;
      this.selected=this.clampSprite(value);
      this.bank=Math.floor(this.selected/64);
      this.update();
      this.refresh(this.lastRenderData);
      if(scroll)this.scrollSelectedIntoView();
    }

    setBank(value){this.requestSelection(this.clampBank(value)*64);}

    setLabelAvailable(value){
      this.labelAvailable=!!value;
      if(this.labelAvailable&&!this.labelOption.isConnected)this.bankSelect.append(this.labelOption);
      if(!this.labelAvailable&&this.labelOption.isConnected)this.labelOption.remove();
      if(!this.labelAvailable)this.labelSelected=false;
      this.update();
    }

    setLabelSelected(value){
      this.labelSelected=!!value&&this.labelAvailable;
      if(this.labelSelected)this.setOpen(false);
      this.update();
    }

    setOpen(value){
      this.open=!!value;
      this.grid.classList.toggle('hidden',!this.open);
      this.updateLabels();
    }

    update(){
      this.root.classList.toggle('label-selected',this.labelSelected);
      this.bankSelect.value=this.labelSelected?'label':String(this.bank);
      this.updateLabels();
      this.updateChoiceState(this.strip,true);
      this.updateChoiceState(this.grid,false);
    }

    updateLabels(){
      if(this.labelSelected){
        this.bankSelect.setAttribute('aria-label','Cartridge label');
        this.strip.setAttribute('aria-label','Sprite choices hidden while editing the cartridge label');
        this.grid.setAttribute('aria-label','Sprite choices hidden while editing the cartridge label');
        this.toggle.setAttribute('aria-expanded','false');
        this.toggle.setAttribute('aria-label','Sprite bank choices unavailable while editing the cartridge label');
        return;
      }
      const start=this.bank*64,end=start+63;
      this.bankSelect.setAttribute('aria-label',this.label+' bank '+this.bank+', sprites '+String(start).padStart(3,'0')+' through '+String(end).padStart(3,'0'));
      this.strip.setAttribute('aria-label',this.label+'s in bank '+this.bank);
      this.grid.setAttribute('aria-label',this.label+'s in bank '+this.bank);
      this.toggle.setAttribute('aria-expanded',String(this.open));
      this.toggle.setAttribute('aria-label',(this.open?'Collapse':'Expand')+' '+this.label.toLowerCase()+' bank '+this.bank);
    }

    updateChoiceState(container,inStrip){
      container.querySelectorAll('button').forEach(button=>{
        const id=this.bank*64+(+button.dataset.spriteIndex||0);
        const active=id===this.selected;
        button.classList.toggle('active',active);
        button.setAttribute('aria-label',this.itemLabel(id));
        button.setAttribute('aria-pressed',String(active));
        if(inStrip)button.setAttribute('aria-selected',String(active));
        button.title='Sprite '+String(id).padStart(3,'0');
      });
    }

    refresh(data){
      this.lastRenderData=data;
      [this.strip,this.grid].forEach(container=>container.querySelectorAll('button').forEach(button=>{
        const id=this.bank*64+(+button.dataset.spriteIndex||0);
        this.renderThumbnail(button.querySelector('canvas'),id,data);
      }));
    }

    scrollSelectedIntoView(){
      requestAnimationFrame(()=>{
        const active=this.strip.querySelector('.active');
        if(!active)return;
        const left=active.offsetLeft-(this.strip.clientWidth-active.offsetWidth)/2;
        this.strip.scrollTo({left:Math.max(0,left),behavior:'smooth'});
      });
    }

    contains(target){return this.root.contains(target);}
    focusToggle(){this.toggle.focus();}
  }

  global.SpriteBankPicker=SpriteBankPicker;
})(window);
