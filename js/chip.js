(function(V){
  function railW(){
    try{
      var els=document.querySelectorAll('[class*=sidebar]');
      for(var i=0;i<els.length;i++){
        var w=els[i].getBoundingClientRect().width;
        if(w>30&&w<140)return Math.round(w);
      }
    }catch(e){}
    return 56;
  }
  function savedPos(){
    try{
      var raw=localStorage.getItem('dshb-chip-pos');
      if(!raw)return null;
      var o=JSON.parse(raw);
      if(typeof o.l==='number'&&typeof o.b==='number')return o;
    }catch(e){}
    return null;
  }
  function savePos(l,b){
    try{localStorage.setItem('dshb-chip-pos',JSON.stringify({l:Math.round(l),b:Math.round(b)}));}catch(e){}
  }
  function applyPos(el,l,b){el.style.left=l+'px';el.style.right='auto';el.style.bottom=b+'px';}
  function under(el){
    var old=el.style.pointerEvents;
    el.style.pointerEvents='none';
    var r=el.getBoundingClientRect();
    var hit=null;
    try{hit=document.elementFromPoint(r.left+r.width/2,r.top+r.height/2);}catch(e){}
    el.style.pointerEvents=old;
    return hit;
  }
  function blocked(el){
    var e=under(el);
    if(!e||e===el)return false;
    try{
      if(e===document.body||e===document.documentElement)return false;
      return !!(e.closest&&e.closest('button,a,input,textarea,select,[role=button],[contenteditable=true]'));
    }catch(_){return false;}
  }
  function place(el){
    try{
      var p=savedPos();
      if(p){
        applyPos(el,p.l,p.b);
        if(!blocked(el))return;
      }
      var w=railW();
      var baseLeft=(w<=80?8:w+10);
      var fa=document.querySelector('[class*=footArea]');
      var baseBottom=10;
      if(fa&&fa.getBoundingClientRect){
        var r=fa.getBoundingClientRect();
        if(r.height>0)baseBottom=Math.max(10,Math.round(window.innerHeight-r.top)+6);
      }
      var rightLeft=Math.max(8,window.innerWidth-118);
      var cands=[[baseLeft,baseBottom],[baseLeft,baseBottom+56],[rightLeft,baseBottom],[8,baseBottom+112]];
      for(var i=0;i<cands.length;i++){
        applyPos(el,cands[i][0],cands[i][1]);
        if(!blocked(el))return;
      }
      applyPos(el,baseLeft,baseBottom);
    }catch(e){}
  }
  function injectCss(){
    if(document.getElementById('dshb-chip-css'))return;
    var st=document.createElement('style');
    st.id='dshb-chip-css';
    st.textContent=
      '#dshb-engine{position:fixed;z-index:2147482500;display:inline-flex;align-items:center;gap:7px;'+
      'padding:4px 10px 4px 8px;border-radius:999px;box-sizing:border-box;'+
      'font:500 11px/14px -apple-system,system-ui,"Segoe UI",Roboto,sans-serif;letter-spacing:.01em;'+
      'color:var(--dsw-alias-label-secondary,#61666B);'+
      'background:rgba(255,255,255,.78);'+
      'background:color-mix(in srgb,var(--dsw-alias-bg-layer-1,#fff) 80%,transparent);'+
      'border:1px solid var(--dsw-alias-border-l2,rgba(0,0,0,.10));'+
      'box-shadow:0 1px 3px rgba(15,23,42,.07),inset 0 1px 0 rgba(255,255,255,.55);'+
      'backdrop-filter:blur(10px) saturate(1.25);-webkit-backdrop-filter:blur(10px) saturate(1.25);'+
      'cursor:pointer;user-select:none;-webkit-user-select:none;white-space:nowrap;opacity:.92;touch-action:none;'+
      'transition:opacity .15s ease,box-shadow .15s ease,transform .08s ease}'+
      '#dshb-engine:hover{opacity:1;box-shadow:0 2px 9px rgba(15,23,42,.11),inset 0 1px 0 rgba(255,255,255,.6)}'+
      '#dshb-engine:active{transform:scale(.975)}'+
      '#dshb-engine .d{width:6px;height:6px;border-radius:50%;flex:none;background:var(--dsw-alias-label-tertiary,#81858C);'+
      'box-shadow:0 0 0 3px rgba(129,133,140,.14);transition:background .2s ease,box-shadow .2s ease}'+
      '#dshb-engine[data-s=ok] .d{background:var(--dsw-alias-state-success-primary,#22C55E);box-shadow:0 0 0 3px rgba(34,197,94,.16)}'+
      '#dshb-engine[data-s=update] .d{background:var(--dsw-alias-state-warn-primary,#F59E0B);box-shadow:0 0 0 3px rgba(245,158,11,.18);'+
      'animation:dshbChipPulse 1.8s ease-in-out infinite}'+
      '#dshb-engine[data-s=busy] .d{background:var(--dsw-alias-link,#4176E6);box-shadow:0 0 0 3px rgba(65,118,230,.18);'+
      'animation:dshbChipPulse 1.2s ease-in-out infinite}'+
      '#dshb-engine .s{font-weight:600;color:#8A5A00;font-size:10px;'+
      'padding:0 5px;border-radius:99px;background:var(--dsw-alias-state-warn-tertiary,#FEF5E7);display:none}'+
      '#dshb-engine[data-s=update] .s{display:inline-block}'+
      '#dshb-engine[data-hold] .d{background:var(--dsw-alias-label-tertiary,#81858C);box-shadow:0 0 0 4px rgba(129,133,140,.20)}'+
      '@keyframes dshbChipPulse{0%,100%{opacity:1}50%{opacity:.45}}';
    document.head.appendChild(st);
  }
  var suppressClick=false;
  injectCss();
  var el=document.getElementById('dshb-engine');
  if(!el){
    el=document.createElement('div');
    el.id='dshb-engine';
    el.setAttribute('data-s','unknown');
    var d=document.createElement('span');d.className='d';
    var t=document.createElement('span');t.className='t';
    var s=document.createElement('span');s.className='s';s.textContent='可更新';
    el.appendChild(d);el.appendChild(t);el.appendChild(s);
    document.body.appendChild(el);
    window.addEventListener('resize',function(){place(el);});
    try{
      new MutationObserver(function(){place(el);}).observe(document.body,{childList:true,subtree:true});
    }catch(e){}
  var drag=null,holdT=null,held=false;
  function holdCancel(){
    if(holdT){clearTimeout(holdT);holdT=null;}
    try{el.removeAttribute('data-hold');}catch(_){}
  }
  // 长按胶囊 = 重新加载页面。
  // 为什么放在页面里而不是外壳：这是 web 端的一次 location.reload()，不碰引擎进程，
  // WebView 的 onPageFinished 会照常再走一遍（开屏交接、自检、自报都在那条路上）。
  function holdFire(){
    holdT=null;
    if(document.visibilityState==='hidden')return;
    held=true;suppressClick=true;
    try{el.setAttribute('data-hold','1');}catch(_){}
    if(tv)tv.textContent='刷新中…';
    try{if(window.__dshbChipSet)window.__dshbChipSet('busy');}catch(_){}
    setTimeout(function(){try{location.reload();}catch(_){}},180);
  }
  el.addEventListener('pointerdown',function(e){
    try{e.preventDefault();}catch(_){}
    var r=el.getBoundingClientRect();
    drag={x:e.clientX,y:e.clientY,l:r.left,b:window.innerHeight-r.bottom,moved:false};
    try{el.setPointerCapture&&el.setPointerCapture(e.pointerId);}catch(_){}
    el.style.transition='none';
    holdCancel();
    holdT=setTimeout(holdFire,650);
  },true);
  el.addEventListener('pointermove',function(e){
    if(!drag)return;
    var dx=e.clientX-drag.x,dy=e.clientY-drag.y;
    if(!drag.moved&&(Math.abs(dx)+Math.abs(dy))>6){drag.moved=true;holdCancel();}
    if(!drag.moved)return;
    var l=Math.max(4,Math.min(window.innerWidth-56,drag.l+dx));
    var b=Math.max(4,Math.min(window.innerHeight-30,drag.b-dy));
    applyPos(el,l,b);
  },true);
  el.addEventListener('pointerup',function(e){
    holdCancel();
    if(!drag)return;
    var d=drag;drag=null;
    el.style.transition='';
    if(d.moved){
      var r=el.getBoundingClientRect();
      savePos(r.left,window.innerHeight-r.bottom);
      el.setAttribute('data-dragged','1');
      setTimeout(function(){el.removeAttribute('data-dragged');},300);
    }
  },true);
  el.addEventListener('pointercancel',function(){holdCancel();drag=null;},true);
  el.addEventListener('click',function(e){
    try{e.preventDefault();e.stopPropagation();}catch(_){}
    if(suppressClick){suppressClick=false;return;}
    if(held){held=false;return;}
    if(el.getAttribute('data-dragged')==='1')return;
    try{window.__dshbEPOpen&&window.__dshbEPOpen();}catch(_){}
  },true);
  }
  var tv=el.querySelector('.t');
  if(tv)tv.textContent=V?('引擎 '+V):'引擎';
  el.setAttribute('title',V?('引擎 '+V+' · 点击查看引擎更新'):'引擎未运行 · 点击查看引擎更新');
  if(!window.__dshbChipSet){
    window.__dshbChipSet=function(state){
      try{
        el.setAttribute('data-s',state==='ok'||state==='update'||state==='busy'?state:'unknown');
        if(state==='update')el.setAttribute('title','有新版本可更新 · 点击查看');
        else if(state==='ok')el.setAttribute('title','已是最新 · 点击查看引擎详情');
      }catch(e){}
    };
  }
  place(el);
  return tv?tv.textContent:'';
})(__V__)
