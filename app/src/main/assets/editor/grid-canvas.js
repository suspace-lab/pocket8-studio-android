(function(global){
  'use strict';

  const clamp=(value,min,max)=>Math.max(min,Math.min(max,value));
  const config=value=>({
    width:Math.max(1,Number(value?.width)||1),
    height:Math.max(1,Number(value?.height)||1),
    visibleWidth:Math.max(1,Number(value?.visibleWidth)||Number(value?.width)||1),
    visibleHeight:Math.max(1,Number(value?.visibleHeight)||Number(value?.height)||1),
    minZoom:Math.max(.01,Number(value?.minZoom)||1),
    maxZoom:Math.max(1,Number(value?.maxZoom)||8),
  });

  function visibleSize(view,options){
    const settings=config(options),zoom=clamp(Number(view?.zoom)||1,settings.minZoom,settings.maxZoom);
    return{width:settings.visibleWidth/zoom,height:settings.visibleHeight/zoom,zoom};
  }

  function normalize(view,options){
    const settings=config(options),visible=visibleSize(view,settings);
    return{
      x:visible.width>=settings.width?(settings.width-visible.width)/2:clamp(Number(view?.x)||0,0,settings.width-visible.width),
      y:visible.height>=settings.height?(settings.height-visible.height)/2:clamp(Number(view?.y)||0,0,settings.height-visible.height),
      zoom:visible.zoom,
    };
  }

  function screenToGrid(view,nx,ny,options){
    const next=normalize(view,options),visible=visibleSize(next,options);
    return{x:next.x+clamp(nx,0,1)*visible.width,y:next.y+clamp(ny,0,1)*visible.height};
  }

  function fromPinch(start,startCenter,currentCenter,distanceScale,options){
    const initial=normalize(start,options),anchor=screenToGrid(initial,startCenter.x,startCenter.y,options),settings=config(options),nextZoom=clamp(initial.zoom*(Number(distanceScale)||1),settings.minZoom,settings.maxZoom),visible=visibleSize({zoom:nextZoom},settings);
    return normalize({x:anchor.x-currentCenter.x*visible.width,y:anchor.y-currentCenter.y*visible.height,zoom:nextZoom},settings);
  }

  function render(options){
    const canvas=options.canvas,ctx=canvas.getContext('2d'),settings=config(options),view=normalize(options.view,settings),visible=visibleSize(view,settings),scaleX=canvas.width/visible.width,scaleY=canvas.height/visible.height;
    ctx.imageSmoothingEnabled=false;ctx.clearRect(0,0,canvas.width,canvas.height);ctx.fillStyle=options.workspaceColor||'#070A11';ctx.fillRect(0,0,canvas.width,canvas.height);
    ctx.save();ctx.strokeStyle=options.workspaceStripeColor||'rgba(89,106,165,.2)';ctx.lineWidth=options.workspaceStripeWidth||2;const stripeStep=options.workspaceStripeStep||7;for(let offset=-canvas.height;offset<canvas.width+canvas.height;offset+=stripeStep){ctx.beginPath();ctx.moveTo(offset,0);ctx.lineTo(offset-canvas.height,canvas.height);ctx.stroke();}ctx.restore();
    for(let py=0;py<canvas.height;py++)for(let px=0;px<canvas.width;px++){
      const x=view.x+(px+.5)*visible.width/canvas.width,y=view.y+(py+.5)*visible.height/canvas.height;
      if(x<0||x>=settings.width||y<0||y>=settings.height)continue;ctx.fillStyle=options.colorAt(x,y);ctx.fillRect(px,py,1,1);
    }
    const contentX=-view.x*scaleX,contentY=-view.y*scaleY,contentWidth=settings.width*scaleX,contentHeight=settings.height*scaleY,contentLeft=clamp(contentX,0,canvas.width),contentRight=clamp(contentX+contentWidth,0,canvas.width),contentTop=clamp(contentY,0,canvas.height),contentBottom=clamp(contentY+contentHeight,0,canvas.height);
    if(options.grid!==false){
      ctx.strokeStyle=options.gridColor||'rgba(167,175,189,.22)';ctx.lineWidth=options.gridLineWidth||.35;
      for(let x=Math.max(0,Math.ceil(view.x));x<=Math.min(settings.width,view.x+visible.width);x++){const p=(x-view.x)*scaleX+.175;ctx.beginPath();ctx.moveTo(p,contentTop);ctx.lineTo(p,contentBottom);ctx.stroke();}
      for(let y=Math.max(0,Math.ceil(view.y));y<=Math.min(settings.height,view.y+visible.height);y++){const p=(y-view.y)*scaleY+.175;ctx.beginPath();ctx.moveTo(contentLeft,p);ctx.lineTo(contentRight,p);ctx.stroke();}
    }
    if(options.selection){
      const selection=options.selection;ctx.save();ctx.strokeStyle=options.selectionColor||'#ffec27';ctx.lineWidth=options.selectionLineWidth||2;ctx.setLineDash(options.selectionDash||[5,3]);ctx.strokeRect((selection.x0-view.x)*scaleX+.5,(selection.y0-view.y)*scaleY+.5,(selection.x1-selection.x0+1)*scaleX-1,(selection.y1-selection.y0+1)*scaleY-1);ctx.restore();
    }
    const viewportExceedsContent=view.x<-.0001||view.y<-.0001||view.x+visible.width>settings.width+.0001||view.y+visible.height>settings.height+.0001;
    const boundaryOpacity=viewportExceedsContent?1:clamp(Number(options.boundaryOpacity)||0,0,1);
    if(options.boundary!==false&&boundaryOpacity>0){ctx.save();ctx.globalAlpha=boundaryOpacity;ctx.strokeStyle=options.boundaryColor||'rgba(241,243,245,.92)';ctx.lineWidth=options.boundaryLineWidth||1.5;ctx.setLineDash([]);ctx.strokeRect(contentX+.5,contentY+.5,contentWidth-1,contentHeight-1);ctx.restore();}
    return view;
  }

  class GridCanvasController{
    constructor(canvas,options){
      this.canvas=canvas;this.options=options;this.pointers=new Map();this.gesture=null;this.pending=null;this.timer=0;this.suppress=false;this.boundaryOpacity=0;this.boundaryFrame=0;this.boundaryTimer=0;this.bind();
    }
    pointer(event){return{id:event.pointerId,pointerId:event.pointerId,x:event.clientX,y:event.clientY,clientX:event.clientX,clientY:event.clientY,type:event.pointerType,pointerType:event.pointerType,buttons:event.buttons||1,preventDefault:()=>event.preventDefault()};}
    normalizedCenter(a,b){const rect=this.canvas.getBoundingClientRect();return{x:((a.x+b.x)/2-rect.left)/rect.width,y:((a.y+b.y)/2-rect.top)/rect.height};}
    startSingle(pointer){if(this.pending?.started||this.suppress)return;this.pending={...this.pending,pointerId:pointer.id,started:true};this.options.onStart?.(pointer);}
    setBoundaryOpacity(value){const next=clamp(value,0,1);if(Math.abs(next-this.boundaryOpacity)<.12&&next!==0&&next!==1)return;this.boundaryOpacity=next;this.options.onBoundaryOpacity?.(next);}
    animateBoundary(target,duration){
      if(!this.options.onBoundaryOpacity)return;cancelAnimationFrame(this.boundaryFrame);const initial=this.boundaryOpacity,started=performance.now(),step=now=>{const progress=clamp((now-started)/duration,0,1),eased=1-Math.pow(1-progress,3);this.setBoundaryOpacity(initial+(target-initial)*eased);if(progress<1)this.boundaryFrame=requestAnimationFrame(step);};this.boundaryFrame=requestAnimationFrame(step);
    }
    revealBoundary(){clearTimeout(this.boundaryTimer);this.animateBoundary(1,180);}
    dismissBoundary(){clearTimeout(this.boundaryTimer);this.boundaryTimer=setTimeout(()=>this.animateBoundary(0,260),420);}
    beginGesture(){
      const pointers=[...this.pointers.values()];if(pointers.length<2)return;clearTimeout(this.timer);if(this.pending?.started)this.options.onCancel?.();this.pending=null;this.suppress=true;
      this.gesture={view:{...this.options.getView()},center:this.normalizedCenter(pointers[0],pointers[1]),distance:Math.max(1,Math.hypot(pointers[0].x-pointers[1].x,pointers[0].y-pointers[1].y))};
      this.revealBoundary();
    }
    updateGesture(){
      if(!this.gesture||this.pointers.size<2)return;const pointers=[...this.pointers.values()],center=this.normalizedCenter(pointers[0],pointers[1]),distance=Math.max(1,Math.hypot(pointers[0].x-pointers[1].x,pointers[0].y-pointers[1].y));
      this.options.setView(fromPinch(this.gesture.view,this.gesture.center,center,distance/this.gesture.distance,this.options.viewport));
    }
    bind(){
      this.canvas.addEventListener('pointerdown',event=>{
        event.preventDefault();this.canvas.setPointerCapture(event.pointerId);const pointer=this.pointer(event);this.pointers.set(event.pointerId,pointer);
        if(event.pointerType!=='touch'){this.pending={pointerId:pointer.id,started:false,startX:pointer.x,startY:pointer.y};this.startSingle(pointer);return;}
        if(this.pointers.size>=2){this.beginGesture();return;}
        this.suppress=false;this.pending={pointerId:pointer.id,started:false,startX:pointer.x,startY:pointer.y};clearTimeout(this.timer);this.timer=setTimeout(()=>{const current=this.pointers.get(pointer.id);if(current&&this.pointers.size===1)this.startSingle(current);},110);
      });
      this.canvas.addEventListener('pointermove',event=>{
        const pointer=this.pointers.get(event.pointerId);if(!pointer)return;pointer.x=pointer.clientX=event.clientX;pointer.y=pointer.clientY=event.clientY;pointer.buttons=event.buttons||1;
        if(this.gesture){this.updateGesture();return;}
        if(event.pointerType==='touch'&&this.pending&&!this.pending.started&&Math.hypot(pointer.x-this.pending.startX,pointer.y-this.pending.startY)>6)this.startSingle(pointer);
        if(this.pending?.started&&(event.pointerType!=='mouse'||event.buttons))this.options.onMove?.(pointer);
      });
      const end=event=>{
        const pointer=this.pointers.get(event.pointerId);this.pointers.delete(event.pointerId);clearTimeout(this.timer);
        if(this.gesture){if(this.pointers.size<2){this.gesture=null;this.dismissBoundary();}if(!this.pointers.size)this.suppress=false;this.pending=null;return;}
        if(!this.pending){if(!this.pointers.size)this.suppress=false;return;}
        if(this.pending&&!this.pending.started&&pointer&&!this.suppress)this.startSingle(pointer);
        if(this.pending?.started)this.options.onEnd?.();else this.options.onCancel?.();this.pending=null;if(!this.pointers.size)this.suppress=false;
      };
      this.canvas.addEventListener('pointerup',end);this.canvas.addEventListener('pointercancel',event=>{this.pointers.delete(event.pointerId);clearTimeout(this.timer);if(this.pending?.started)this.options.onCancel?.();if(this.gesture)this.dismissBoundary();this.gesture=null;this.pending=null;this.suppress=false;});
    }
  }

  global.PixtridgeGridCanvas={normalize,visibleSize,screenToGrid,fromPinch,render,Controller:GridCanvasController};
})(typeof window==='undefined'?globalThis:window);
