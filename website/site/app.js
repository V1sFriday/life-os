(() => {
  'use strict';
  const canvas = document.getElementById('contours');
  const toggle = document.getElementById('motion-toggle');
  const context = canvas?.getContext('2d');
  const reduce = matchMedia('(prefers-reduced-motion: reduce)');
  let enabled = true;
  try { enabled = localStorage.getItem('life-os-site-motion') !== 'off'; } catch {}
  let width = 0, height = 0, frame = 0, previous = 0, phase = 0;
  const fract = n => n - Math.floor(n);
  const mix = (a,b,t) => a+(b-a)*t;
  const hash = (x,y) => fract(Math.sin(x*127.1+y*311.7)*43758.5453);
  function noise(x,y) {
    const ix=Math.floor(x),iy=Math.floor(y),fx=x-ix,fy=y-iy;
    const u=fx*fx*(3-2*fx),v=fy*fy*(3-2*fy);
    return mix(mix(hash(ix,iy),hash(ix+1,iy),u),mix(hash(ix,iy+1),hash(ix+1,iy+1),u),v);
  }
  function terrain(x,y,t) {
    x+=t*.009;y-=t*.006;
    const wx=noise(x*.72+2.1,y*.72+t*.004),wy=noise(x*.72+7.4,y*.72-t*.003);
    x+=(wx-.5)*.85;y+=(wy-.5)*.85;
    return noise(x,y)*.7+noise(x*1.93+3.7,y*1.93+8.2)*.23+noise(x*3.71+9.2,y*3.71+1.8)*.07;
  }
  function draw(t) {
    if(!context || !width || !height) return;
    context.clearRect(0,0,width,height);
    const cols=42, rows=Math.max(16,Math.round(height*.6/width*cols)),dx=width/cols,dy=height*.6/rows,top=height*.4;
    const values=Array.from({length:rows+1},(_,y)=>Array.from({length:cols+1},(_,x)=>terrain(x*dx/width*4.1,(top+y*dy)/width*3.4,t)));
    const points=new Float32Array(8),corners=new Float32Array(4);
    context.lineWidth=.8;
    for(let y=0;y<rows;y++) {
      context.beginPath();
      for(let x=0;x<cols;x++) {
        corners[0]=values[y][x];corners[1]=values[y][x+1];corners[2]=values[y+1][x+1];corners[3]=values[y+1][x];
        for(let level=3;level<=13;level++) {
          const cut=(level+.5)/17;let count=0;
          for(let edge=0;edge<4;edge++) {
            const a=corners[edge],b=corners[(edge+1)%4];
            if((a<cut)!==(b<cut)) {
              const f=(cut-a)/(b-a);
              points[count*2]=x*dx+(edge===0?dx*f:edge===1?dx:edge===2?dx*(1-f):0);
              points[count*2+1]=top+y*dy+(edge===0?0:edge===1?dy*f:edge===2?dy:dy*(1-f));count++;
            }
          }
          const rotate=count===4 && (corners[0]+corners[1]+corners[2]+corners[3])*.25>=cut;
          for(let i=0;i<count-1;i+=2) {
            const a=rotate?(i+3)%4:i,b=rotate?i:i+1;
            context.moveTo(points[a*2],points[a*2+1]);context.lineTo(points[b*2],points[b*2+1]);
          }
        }
      }
      const f=Math.min(1,(y/rows)/.65);
      context.strokeStyle=`rgba(105,139,118,${.115*f*f*(3-2*f)})`;context.stroke();
    }
  }
  function loop(timestamp) {
    frame=0;
    if(document.hidden || !enabled || reduce.matches) return;
    if(!previous) previous=timestamp;
    if(timestamp-previous>=83) {phase+=Math.min((timestamp-previous)/1000,.15)*1.6;previous=timestamp;draw(phase);}
    frame=requestAnimationFrame(loop);
  }
  function sync() {
    cancelAnimationFrame(frame);frame=0;previous=0;
    toggle?.setAttribute('aria-pressed',String(enabled));
    if(toggle) toggle.textContent=enabled?'关闭背景动态':'开启背景动态';
    if(!document.hidden && enabled && !reduce.matches && context) frame=requestAnimationFrame(loop);
  }
  function resize() {
    if(!context) return;
    width=innerWidth;height=innerHeight;
    const dpr=Math.min(devicePixelRatio||1,1.5);
    canvas.width=Math.round(width*dpr);canvas.height=Math.round(height*dpr);
    context.setTransform(dpr,0,0,dpr,0,0);draw(phase);
  }
  toggle?.addEventListener('click',()=>{enabled=!enabled;try {localStorage.setItem('life-os-site-motion',enabled?'on':'off');} catch {}sync();});
  reduce.addEventListener('change',sync);document.addEventListener('visibilitychange',sync);addEventListener('resize',resize,{passive:true});
  resize();sync();
  document.getElementById('copy-url')?.addEventListener('click',async()=>{
    const input=document.getElementById('update-url'),status=document.getElementById('copy-status');
    try {await navigator.clipboard.writeText(input.value);status.textContent='更新地址已复制。';}
    catch {input.select();status.textContent='请选择并复制上方地址。';}
  });
})();
