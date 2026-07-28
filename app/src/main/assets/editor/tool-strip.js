(function(global){
  'use strict';

  class ToolStrip {
    constructor(root,options={}){
      if(!root)throw new TypeError('ToolStrip requires a root element');
      this.root=root;
      this.label=options.label||'Tools';
      this.items=options.items||[];
      this.onItem=options.onItem||(()=>{});
      this.selected=options.selected||'';
      this.build();
      this.setSelected(this.selected);
    }

    build(){
      this.root.classList.add('tool-strip','horizontal-choice-group','horizontal-choice-panel');
      const heading=document.createElement('div');
      heading.className='horizontal-choice-heading';
      const label=document.createElement('span');
      label.className='panel-label';
      label.textContent=this.label;
      heading.append(label);

      this.strip=document.createElement('div');
      this.strip.className='horizontal-choice-strip tool-strip-items';
      this.strip.setAttribute('role','toolbar');
      this.strip.setAttribute('aria-label',this.label);

      this.items.forEach(item=>{
        const button=document.createElement('button');
        button.type='button';
        button.dataset.toolValue=item.value;
        button.dataset.toolKind=item.kind||'choice';
        if(item.id)button.id=item.id;
        if(item.hidden)button.classList.add('hidden');
        const icon=document.createElement('i');
        icon.dataset.lucide=item.icon;
        button.append(icon,document.createTextNode(item.label));
        button.onclick=()=>this.onItem(item);
        this.strip.append(button);
      });

      this.root.replaceChildren(heading,this.strip);
    }

    setSelected(value){
      this.selected=value;
      this.strip.querySelectorAll('button').forEach(button=>{
        const active=button.dataset.toolKind==='choice'&&button.dataset.toolValue===value;
        button.classList.toggle('active',active);
        button.setAttribute('aria-pressed',String(active));
      });
    }

    setHidden(value,hidden){
      this.strip.querySelector(`[data-tool-value="${value}"]`)?.classList.toggle('hidden',!!hidden);
    }

    scrollSelectedIntoView(){
      requestAnimationFrame(()=>this.strip.querySelector('.active')?.scrollIntoView({behavior:'smooth',block:'nearest',inline:'center'}));
    }
  }

  global.ToolStrip=ToolStrip;
})(window);
