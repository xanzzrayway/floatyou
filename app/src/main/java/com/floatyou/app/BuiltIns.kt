package com.floatyou.app

object BuiltIns {
    val NOTES = """<!DOCTYPE html><html><head><meta name="viewport" content="width=device-width,initial-scale=1">
<style>
html,body{margin:0;height:100%;background:#fffbfe;color:#1c1b1f;font-family:sans-serif}
textarea{box-sizing:border-box;width:100%;height:100%;border:0;outline:0;padding:14px;font-size:16px;background:transparent;color:inherit;resize:none}
@media(prefers-color-scheme:dark){html,body{background:#1c1b1f;color:#e6e1e5}}
</style></head><body><textarea id="t" placeholder="Tulis catatan..."></textarea>
<script>
var t=document.getElementById('t');
try{t.value=localStorage.getItem('n')||''}catch(e){}
t.oninput=function(){try{localStorage.setItem('n',t.value)}catch(e){}};
</script></body></html>"""

    val CALC = """<!DOCTYPE html><html><head><meta name="viewport" content="width=device-width,initial-scale=1">
<style>
html,body{margin:0;height:100%;font-family:sans-serif;background:#fffbfe;color:#1c1b1f}
body{display:flex;flex-direction:column}
#d{padding:10px 16px;text-align:right;font-size:32px;min-height:46px;word-break:break-all}
#g{flex:1;display:grid;grid-template-columns:repeat(4,1fr);gap:6px;padding:8px}
button{border:0;border-radius:18px;font-size:22px;background:#e8def8;color:#1d192b}
button.o{background:#6750a4;color:#fff}
@media(prefers-color-scheme:dark){html,body{background:#1c1b1f;color:#e6e1e5}}
</style></head><body><div id="d">0</div><div id="g"></div>
<script>
var d=document.getElementById('d'),g=document.getElementById('g'),s='';
['C','(',')','/','7','8','9','*','4','5','6','-','1','2','3','+','0','.','DEL','='].forEach(function(k){
  var b=document.createElement('button');b.textContent=k;
  if('/*-+='.indexOf(k)>-1)b.className='o';
  b.onclick=function(){
    if(k=='C')s='';
    else if(k=='DEL')s=s.slice(0,-1);
    else if(k=='='){try{if(/^[0-9+\-*\/().\s]+${'$'}/.test(s))s=String(Function('return '+s)());}catch(e){s='Error'}}
    else{if(s=='Error')s='';s+=k}
    d.textContent=s||'0';
  };
  g.appendChild(b);
});
</script></body></html>"""
}
